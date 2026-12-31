// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.app.Activity
import android.app.Dialog
import android.graphics.*
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.*
import androidx.media3.common.Player
import com.hongguotv.core.*
import java.util.concurrent.Executors
import org.json.JSONObject

/** Owns only anonymous social reads. Playback and account writes are independent. */
class TvSocial(
    private val activity: Activity,
    private val player: () -> Player?,
    private val identity: () -> Pair<String, String>?,
    private val readComments: (String, String, String) -> JSONObject = AppCommentPages()::read,
    private val readReviews: (String, String) -> JSONObject =
        PublicComments(TlsCompat.apply(okhttp3.OkHttpClient.Builder()).build())::read,
) {
    private companion object {
        const val DEFAULT_FONT_DP = 14
        const val MIN_FONT_DP = 8
        const val MAX_FONT_DP = 40
        const val DEFAULT_TRAVEL_MS = 7000
        const val DEFAULT_OPACITY = 85
        const val DEFAULT_STROKE_DP = 2
        const val DEFAULT_LINE_HEIGHT_TENTHS = 16
        const val MAX_LANES = 12
    }

    private val emoji = CommentEmoji(activity)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newFixedThreadPool(2)
    private val timed = TimedComments()
    private val prefs = activity.getSharedPreferences("social", 0).also {
        // One-time migration (safe2): new danmaku defaults font 10 / top quarter,
        // applied once to existing installs; later user changes are never overwritten.
        if (!it.getBoolean("danmaku_defaults_v2", false)) {
            it.edit().putInt("font", DEFAULT_FONT_DP)
                .putString("area", DanmakuArea.TOP_QUARTER.preference)
                .putBoolean("danmaku_defaults_v2", true).apply()
        }
        // One-time migration (safe4): danmaku font default becomes 14 once;
        // later user changes are never overwritten.
        if (!it.getBoolean("danmaku_defaults_v3", false)) {
            it.edit().putInt("font", DEFAULT_FONT_DP)
                .putBoolean("danmaku_defaults_v3", true).apply()
        }
    }
    private var active = false
    private var key: Pair<String, String>? = null
    private var scope: RequestScope? = null
    private var commentScope: RequestScope? = null
    private var generation = 0
    private var dialog: Dialog? = null
    val showing: Boolean get() = dialog?.isShowing == true
    private var overlay: BulletView? = null
    private var loading = false
    private var failedAt = 0L
    private var timedStatus = "尚未读取"
    private val pages = linkedMapOf<Long, JSONObject>()
    // safe10: last good first page per (series, episode, mode), shown if a
    // later open fails after retries instead of an empty error.
    private val commentCache = linkedMapOf<String, JSONObject>()

    private fun dp(n: Int) = (n * activity.resources.displayMetrics.density).toInt()

    private val tick =
        object : Runnable {
            override fun run() {
                if (!active) return
                val next = identity()
                if (next != key) {
                    reset()
                    key = next
                }
                val p = player()
                overlay?.running = p?.isPlaying == true
                overlay?.invalidate()
                if (
                    p != null &&
                        next != null &&
                        prefs.getBoolean("enabled", true) &&
                        !loading &&
                        p.duration in 1..86400000 &&
                        p.currentPosition < p.duration &&
                        (failedAt == 0L ||
                            android.os.SystemClock.elapsedRealtime() - failedAt > 15000)
                ) {
                    TimedCommentWindows.next(pages.values.toList(), p.currentPosition, p.duration)
                        ?.let { loadTimed(next, it, p.duration) }
                }
                main.postDelayed(this, 500)
            }
        }

    fun attach(root: android.widget.FrameLayout) {
        overlay?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) }
        overlay = BulletView().also { root.addView(it, FrameLayout.LayoutParams(-1, -1)) }
        updateOverlayRows()
    }

    fun foreground(value: Boolean) {
        active = value
        main.removeCallbacks(tick)
        if (value) main.post(tick)
        else {
            reset()
            overlay?.running = false
            overlay?.invalidate()
        }
    }

    fun reset(keepDialog: Boolean = false) {
        generation++
        scope?.cancel()
        scope = null
        commentScope?.cancel()
        commentScope = null
        loading = false
        failedAt = 0
        pages.clear()
        timedStatus = "尚未读取"
        overlay?.setRows(emptyList())
        if (!keepDialog) {
            dialog?.dismiss()
            dialog = null
        }
        key = if (keepDialog) identity() else null
    }

    fun destroy() {
        foreground(false)
        worker.shutdownNow()
    }

    private fun updateOverlayRows() {
        val view = overlay ?: return
        view.setRows(pages.values.flatMap { page ->
            val rows = page.getJSONArray("items")
            (0 until rows.length()).map { rows.getJSONObject(it) }
        })
    }

    private fun loadTimed(ids: Pair<String, String>, start: Long, duration: Long) {
        loading = true
        val ticket = generation
        val request = RequestScope()
        scope = request
        // 在主线程取相邻区间游标，工作线程不读取正在变化的页面缓存。
        val cursor = pages.values.filter { it.optLong("nextMS") == start }
            .maxByOrNull { it.optLong("startMS") }?.optString("nextCursor").orEmpty()
        worker.submit {
            try {
                val page = request.run { timed.read(ids.first, ids.second, start, duration, cursor) }
                main.post {
                    if (ticket != generation || !active) return@post
                    loading = false
                    pages[start] = page
                    timedStatus = "最近区间 ${start / 1000}–${page.getLong("nextMS") / 1000} 秒：接口 ${page.optInt("rawCount", -1)} 条，有效 ${page.getJSONArray("items").length()} 条"
                    while (pages.size > 128) pages.remove(
                        pages.keys.maxBy { kotlin.math.abs(it - start) }
                    )
                    updateOverlayRows()
                }
            } catch (_: Exception) {
                main.post {
                    if (ticket == generation) {
                        loading = false
                        failedAt = android.os.SystemClock.elapsedRealtime()
                        timedStatus = "读取失败，等待重试"
                    }
                }
            }
        }
    }

    private fun label(text: String, size: Float = 18f) =
        TextView(activity).apply {
            this.text = text
            textSize = size
            setTextColor(TvStyle.text)
            setPadding(dp(12), dp(9), dp(12), dp(9))
        }

    private fun button(text: String, size: Float = 15f, action: () -> Unit) =
        label(text, size).apply {
            isFocusable = true
            isFocusableInTouchMode = false
            minHeight = dp(48)
            background = TvStyle.card(activity, false)
            setOnFocusChangeListener { _, focus -> background = TvStyle.card(activity, focus) }
            setOnClickListener { action() }
        }

    /** safe14: direct danmaku on/off for the player menu up/down selection. */
    fun danmakuEnabled(): Boolean = prefs.getBoolean("enabled", true)

    fun setDanmakuEnabled(value: Boolean) {
        prefs.edit().putBoolean("enabled", value).apply()
        overlay?.invalidate()
    }

    fun settings(anchor: View) {
        dialog?.dismiss()
        val d = Dialog(activity)
        dialog = d
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val body =
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(12), dp(18), dp(12))
                background = TvVisual.panel(activity)
            }
        body.addView(label("弹幕设置", 22f))
        val refreshers = mutableListOf<() -> Unit>()
        fun refreshOptions() {
            refreshers.forEach { it() }
            overlay?.updateLayout()
        }
        fun option(title: () -> String, parent: LinearLayout = body, action: () -> Unit): TextView {
            val row = button(title()) {
                action()
                refreshOptions()
            }
            refreshers += { row.text = title() }
            parent.addView(row)
            return row
        }
        fun <T> cycle(
            steps: List<T>,
            current: () -> T,
            title: (T) -> String,
            parent: LinearLayout = body,
            save: (T) -> Unit,
        ) {
            fun step(direction: Int) {
                val index = steps.indexOf(current())
                val next = if (index >= 0) (index + direction + steps.size) % steps.size
                    else if (direction > 0) 0 else steps.lastIndex
                save(steps[next])
            }
            option({ title(current()) }, parent) { step(1) }.setOnKeyListener { _, key, event ->
                val direction = when (key) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> -1
                    KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                    else -> return@setOnKeyListener false
                }
                if (event.action == KeyEvent.ACTION_DOWN) {
                    step(direction)
                    refreshOptions()
                }
                true
            }
        }
        fun numberOption(
            key: String,
            default: Int,
            steps: Iterable<Int>,
            title: (Int) -> String,
            parent: LinearLayout = body,
        ) {
            cycle(steps.toList(), { prefs.getInt(key, default) }, title, parent) {
                prefs.edit().putInt(key, it).apply()
            }
        }
        fun section(title: String): LinearLayout {
            val content = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = View.GONE
                setPadding(dp(10), 0, 0, 0)
            }
            lateinit var opener: TextView
            opener = button("$title ▸") {
                val expanded = content.visibility != View.VISIBLE
                content.visibility = if (expanded) View.VISIBLE else View.GONE
                opener.text = "$title ${if (expanded) "▾" else "▸"}"
            }
            body.addView(opener)
            body.addView(content)
            return content
        }
        option({ "弹幕：${if(prefs.getBoolean("enabled",true)) "开" else "关"}" }) {
            prefs.edit().putBoolean("enabled", !prefs.getBoolean("enabled", true)).apply()
        }
        cycle(DanmakuArea.entries, { DanmakuArea.fromPreference(prefs.getString("area", null)) },
            { "显示区域：${it.label}" }) {
            prefs.edit().putString("area", it.preference).apply()
        }
        numberOption("lanes", 0, 0..MAX_LANES, { "行数上限：${if (it > 0) "$it 行" else "自动"}" })
        cycle(DanmakuDensity.entries, { DanmakuDensity.fromPreference(prefs.getString("density", null)) },
            { "密度：${it.label}" }) {
            prefs.edit().putString("density", it.preference).apply()
        }
        numberOption("font", DEFAULT_FONT_DP, MIN_FONT_DP..MAX_FONT_DP step 2, { "字号：$it" })
        numberOption("alpha", DEFAULT_OPACITY, 20..100 step 5, { "不透明度：$it%" })
        numberOption("travel", DEFAULT_TRAVEL_MS, listOf(5000, 7000, 9000, 12000, 15000),
            { "滚动时长：${it / 1000} 秒" })
        option({ "防重叠：${if (prefs.getBoolean("avoidOverlap", true)) "开" else "关"}" }) {
            prefs.edit().putBoolean("avoidOverlap", !prefs.getBoolean("avoidOverlap", true)).apply()
        }
        val advanced = section("更多设置")
        numberOption("lineHeight", DEFAULT_LINE_HEIGHT_TENTHS, 12..20 step 2,
            { "弹幕行高：${it / 10f}×" }, advanced)
        numberOption("stroke", DEFAULT_STROKE_DP, 0..3, { "描边粗细：${if (it == 0) "关" else it}" }, advanced)
        option({ "相同弹幕合并：${if (prefs.getBoolean("merge", true)) "开" else "关"}" }, advanced) {
            prefs.edit().putBoolean("merge", !prefs.getBoolean("merge", true)).apply()
        }
        val troubleshooting = section("弹幕排查")
        troubleshooting.addView(
            button("重新读取弹幕") {
                timed.clearCache()
                reset(keepDialog = true)
            }
        )
        troubleshooting.addView(button("查看读取诊断") {
            val counts = pages.values.flatMap { page ->
                val rows = page.getJSONArray("items")
                (0 until rows.length()).map { rows.getJSONObject(it).optString("id") }
            }.distinct().size
            val report = "弹幕诊断 D3\n$timedStatus\n缓存 ${pages.size} 段，去重 $counts 条\n" +
                (overlay?.diagnostics() ?: "画布尚未创建")
            val diagnostics = android.app.AlertDialog.Builder(activity).setTitle("弹幕读取诊断")
                .setMessage(report).setPositiveButton("关闭", null).show()
            TvVisual.styleAlertDialog(diagnostics)
        })
        body.addView(label("方向键左右调节选项", 14f))
        body.addView(button("关闭") { d.dismiss() })
        d.setContentView(ScrollView(activity).apply { addView(body) })
        d.setOnDismissListener {
            if (dialog === d) dialog = null
            if (anchor.isAttachedToWindow) anchor.requestFocus()
        }
        d.show()
        d.window?.setLayout(minOf(dp(440), activity.resources.displayMetrics.widthPixels), -2)
        body.getChildAt(1).requestFocus()
    }

    /** safe9: comments & reviews as an embeddable section (series-info page). */
    fun commentsSection(target: Pair<String, String>? = null): Pair<View, () -> Unit>? {
        val ids = target ?: identity() ?: return null
        return buildComments(ids, inDialog = false) {}
    }

    fun showComments(anchor: View, target: Pair<String, String>? = null) {
        val ids = target ?: identity() ?: return
        dialog?.dismiss()
        val d = Dialog(activity)
        dialog = d
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val (body, dispose) = buildComments(ids, inDialog = true) { d.dismiss() }
        d.setContentView(body)
        d.setOnDismissListener {
            dispose()
            if (dialog === d) dialog = null
            if (anchor.isAttachedToWindow) anchor.requestFocus()
        }
        d.show()
        val display = activity.resources.displayMetrics
        val width = if (player() != null && display.widthPixels > display.heightPixels) display.widthPixels / 3
            else display.widthPixels * 65 / 100
        d.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setGravity(Gravity.END)
            setDimAmount(0f)
            setLayout(minOf(dp(500), width), -1)
        }
    }

    private fun buildComments(
        ids: Pair<String, String>,
        inDialog: Boolean,
        close: () -> Unit,
    ): Pair<View, () -> Unit> {
        commentScope?.cancel()
        key = ids
        val ticket = ++generation
        // The timed read belongs to the old generation as well.
        scope?.cancel()
        loading = false
        var cursor = ""
        var more = true
        var busy = false
        var reviewMode = false
        var disposed = false
        var pageGeneration = 0
        val seen = mutableSetOf<String>()
        val cursors = mutableSetOf<String>()
        val body =
            LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(16), dp(12), dp(16), dp(12))
                if (inDialog) background = TvVisual.panel(activity)
            }
        body.addView(label("评论与剧评", 18f))
        val tabs = LinearLayout(activity)
        body.addView(tabs)
        val status = label("匿名读取", 12f)
        body.addView(status)
        val scroll = ScrollView(activity)
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        if (inDialog) {
            scroll.addView(list)
            body.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            // Embedded in the series-info page: the outer page scrolls, so the
            // comment list flows inline and stays D-pad navigable.
            body.addView(list)
        }
        lateinit var load: TextView
        lateinit var read: () -> Unit
        fun addRow(row: JSONObject) {
            val created = row.optLong("created")
            val date =
                if (created > 0)
                    java.text
                        .SimpleDateFormat("yyyy-MM-dd", java.util.Locale.CHINA)
                        .format(java.util.Date(created * 1000))
                else ""
            val author = row.optString("author").ifBlank { "红果用户" }
            val content = row.optString("content")
            val card =
                LinearLayout(activity).apply {
                    orientation = LinearLayout.VERTICAL
                    isFocusable = true
                    isFocusableInTouchMode = false
                    setPadding(dp(10), dp(7), dp(10), dp(8))
                    background = TvStyle.card(activity, false)
                    contentDescription = "$author，$content"
                    setOnFocusChangeListener { _, focused ->
                        background = TvStyle.card(activity, focused)
                    }
                }
            card.addView(
                label(if (date.isBlank()) author else "$author  ·  $date", 12f).apply {
                    setTextColor(TvStyle.muted)
                    setPadding(0, 0, 0, dp(4))
                }
            )
            card.addView(
                label("", 15f).apply {
                    text = emoji.render(content, textSize * 1.2f)
                    setPadding(0, 0, 0, 0)
                    setLineSpacing(dp(3).toFloat(), 1f)
                }
            )
            card.setOnClickListener {
                val expanded =
                    android.app.AlertDialog.Builder(activity)
                        .setTitle(author)
                        .setMessage(emoji.render(content, dp(20).toFloat()))
                        .setPositiveButton("关闭", null)
                        .create()
                expanded.setOnDismissListener { if (card.isAttachedToWindow) card.requestFocus() }
                expanded.show()
                TvVisual.styleAlertDialog(expanded)
            }
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
        read = {
            if (!busy && more && !disposed) {
                busy = true
                load.text = "正在读取…"
                val sent = cursor
                val mode = reviewMode
                val batch = pageGeneration
                val request = RequestScope()
                commentScope = request
                worker.submit {
                    // safe10: comment endpoints fail transiently (signed app
                    // API / website pages); retry with backoff instead of
                    // making the viewer press confirm repeatedly.
                    var page: JSONObject? = null
                    var attempt = 0
                    while (page == null && attempt < 3 && !disposed && !request.isCancelled) {
                        attempt++
                        try {
                            page = request.run {
                                if (mode)
                                    readReviews(ids.first, ids.second).getJSONObject("reviews")
                                else readComments(ids.first, ids.second, sent)
                            }
                        } catch (_: Exception) {
                            if (attempt < 3 && !disposed && !request.isCancelled) {
                                main.post {
                                    if (!disposed && ticket == generation &&
                                        batch == pageGeneration && mode == reviewMode
                                    ) load.text = "正在重试（$attempt/3）…"
                                }
                                try { Thread.sleep(800L * attempt) }
                                catch (_: InterruptedException) { break }
                            }
                        }
                    }
                    val result = page
                    main.post {
                        if (
                            disposed ||
                                ticket != generation ||
                                batch != pageGeneration ||
                                mode != reviewMode
                        )
                            return@post
                        busy = false
                        val cacheKey = "${ids.first}/${ids.second}/$mode"
                        val effective = result ?: if (seen.isEmpty()) commentCache[cacheKey] else null
                        if (effective == null) {
                            load.text = "加载失败，按确认重试"
                            status.text = "保留已有评论，重试使用原游标"
                            return@post
                        }
                        if (result != null && sent.isBlank())
                            synchronized(commentCache) {
                                commentCache[cacheKey] = result
                                while (commentCache.size > 8)
                                    commentCache.remove(commentCache.keys.first())
                            }
                        val previousScroll = scroll.scrollY
                        val rows = effective.getJSONArray("items")
                        for (i in 0 until rows.length()) {
                            val row = rows.getJSONObject(i)
                            if (seen.add(row.getString("id"))) addRow(row)
                        }
                        if (inDialog) scroll.post { if (!disposed) scroll.scrollTo(0, previousScroll) }
                        more = result != null && !mode && effective.getBoolean("hasMore")
                        if (more) {
                            val next = effective.getString("nextCursor")
                            if (!cursors.add(next)) {
                                more = false
                                status.text = "游标重复，停止自动加载；可重新打开重试。"
                            }
                            cursor = next
                        }
                        status.text =
                            if (result == null) "网络不稳，显示上次读取的评论"
                            else if (mode) "官网节选 ${seen.size} 条 / 共 ${effective.optLong("total")} 条"
                            else "已加载 ${seen.size} 条 / 共 ${effective.optLong("total")} 条"
                        load.text = if (more) "加载更多评论" else if (mode) "官网剧评节选已读完" else "已到末尾"
                    }
                }
            }
        }
        fun select(mode: Boolean) {
            pageGeneration++
            commentScope?.cancel()
            reviewMode = mode
            busy = false
            cursor = ""
            more = true
            seen.clear()
            cursors.clear()
            list.removeAllViews()
            read()
        }
        tabs.addView(button("本集评论") { select(false) }, LinearLayout.LayoutParams(0, -2, 1f))
        tabs.addView(button("整剧剧评") { select(true) }, LinearLayout.LayoutParams(0, -2, 1f))
        load = button("加载更多评论") { read() }
        body.addView(load)
        body.addView(label("上下浏览，到底继续加载。发送、回复未接入。", 11f))
        if (inDialog) body.addView(button("关闭") { close() })
        if (inDialog) scroll.viewTreeObserver.addOnScrollChangedListener {
            val y = scroll.scrollY
            if (!reviewMode && y > 0 && y + scroll.height >= list.height - dp(80)) read()
        }
        if (inDialog) tabs.getChildAt(0).requestFocus()
        read()
        return body to {
            disposed = true
            commentScope?.cancel()
        }
    }

    private inner class BulletView : View(activity) {
        var running = false
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = Typeface.DEFAULT_BOLD
            color = Color.WHITE
        }
        private val outline = Paint(fill).apply {
            style = Paint.Style.STROKE
            strokeJoin = Paint.Join.ROUND
            color = Color.BLACK
        }
        private var items: List<DanmakuItem> = emptyList()
        private var scheduled: List<ScheduledDanmaku> = emptyList()
        private var region = DanmakuRegion(0, 0)
        private var travelMs = DEFAULT_TRAVEL_MS
        private var firstBaseline = 0f
        private var lineHeightPx = 0
        // safe12: parsed emoji segments per display text, rebuilt on layout.
        private val segmentCache = mutableMapOf<String, List<CommentEmoji.Segment>>()

        private fun segmentsOf(text: String): List<CommentEmoji.Segment> =
            segmentCache.getOrPut(text) { emoji.segments(text) }

        private fun emojiSizePx(): Float = fill.textSize * 1.15f

        private fun measureDisplay(text: String): Float =
            segmentsOf(text).sumOf { segment ->
                when (segment) {
                    is CommentEmoji.Segment.Text -> fill.measureText(segment.value).toDouble()
                    is CommentEmoji.Segment.Image -> emojiSizePx().toDouble()
                }
            }.toFloat()

        fun setRows(values: List<JSONObject>) {
            if (segmentCache.size > 512) segmentCache.clear()
            items = values.mapNotNull {
                val text = it.optString("text").trim()
                val at = it.optLong("timeMS", -1)
                if (text.isEmpty() || at < 0) null
                else DanmakuItem(it.optString("id"), text, at)
            }
            updateLayout()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            updateLayout()
        }

        fun updateLayout() {
            val textSizePx = dp(prefs.getInt("font", DEFAULT_FONT_DP).coerceIn(MIN_FONT_DP, MAX_FONT_DP))
            val strokePx = dp(prefs.getInt("stroke", DEFAULT_STROKE_DP).coerceIn(0, 3))
            val alpha = prefs.getInt("alpha", DEFAULT_OPACITY).coerceIn(20, 100) * 255 / 100
            fill.textSize = textSizePx.toFloat()
            fill.alpha = alpha
            outline.textSize = fill.textSize
            outline.alpha = alpha
            outline.strokeWidth = strokePx.toFloat()

            val metrics = fill.fontMetricsInt
            val textHeightPx = (metrics.bottom - metrics.top + strokePx).coerceAtLeast(1)
            val lineHeightTenths = prefs.getInt("lineHeight", DEFAULT_LINE_HEIGHT_TENTHS).coerceIn(12, 20)
            lineHeightPx = maxOf(textHeightPx, (textSizePx * lineHeightTenths + 9) / 10)
            region = DanmakuArea.fromPreference(prefs.getString("area", null)).region(
                viewHeightPx = height,
                topInsetPx = minOf(dp(65), height / 8),
                bottomInsetPx = minOf(dp(44), height / 8),
                textHeightPx = textHeightPx,
            )
            firstBaseline = region.topPx - metrics.top + strokePx / 2f
            travelMs = prefs.getInt("travel", DEFAULT_TRAVEL_MS).coerceIn(1000, 30000)
            val configured = prefs.getInt("lanes", 0)
            val maxRows = if (configured > 0) minOf(configured, MAX_LANES) else MAX_LANES
            val lanes = region.laneCount(textHeightPx, lineHeightPx, maxRows)
            scheduled = DanmakuLayout.assign(
                items = items,
                lanes = lanes,
                travelMs = travelMs,
                viewportWidthPx = width,
                gapPx = dp(8) + strokePx,
                merge = prefs.getBoolean("merge", true),
                allowOverlap = !prefs.getBoolean("avoidOverlap", true),
                density = DanmakuDensity.fromPreference(prefs.getString("density", null)),
                measureText = ::measureDisplay,
            )
            invalidate()
        }

        fun diagnostics(): String {
            val now = player()?.currentPosition ?: 0
            val visible = DanmakuLayout.firstStartingAfter(scheduled, now) -
                DanmakuLayout.firstStartingAfter(scheduled, now - travelMs)
            return "合并排程 ${scheduled.size} 条，当前时间范围内 $visible 条\n播放 ${now / 1000} 秒，画布 ${width}×${height}"
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val p = player() ?: return
            if (!active || scheduled.isEmpty() || !prefs.getBoolean("enabled", true)) return
            val now = p.currentPosition
            val first = DanmakuLayout.firstStartingAfter(scheduled, now - travelMs)
            val end = DanmakuLayout.firstStartingAfter(scheduled, now)
            if (first < end) {
                val saveCount = canvas.save()
                canvas.clipRect(0, region.topPx, width, region.topPx + region.heightPx)
                val hasOutline = outline.strokeWidth > 0f
                for (index in first until end) {
                    val item = scheduled[index]
                    var x = item.xAt(now, width)
                    val y = firstBaseline + item.lane * lineHeightPx
                    // safe12: draw emoji placeholders as icons, not Chinese text.
                    for (segment in segmentsOf(item.text)) {
                        when (segment) {
                            is CommentEmoji.Segment.Text -> {
                                if (hasOutline) canvas.drawText(segment.value, x, y, outline)
                                canvas.drawText(segment.value, x, y, fill)
                                x += fill.measureText(segment.value)
                            }
                            is CommentEmoji.Segment.Image -> {
                                val size = emojiSizePx()
                                emoji.bitmap(segment.file)?.let { bitmap ->
                                    val top = y - fill.textSize * 0.88f
                                    canvas.drawBitmap(
                                        bitmap,
                                        null,
                                        RectF(x, top, x + size, top + size),
                                        fill,
                                    )
                                }
                                x += size
                            }
                        }
                    }
                }
                canvas.restoreToCount(saveCount)
            }
            if (running && isAttachedToWindow) postInvalidateOnAnimation()
        }
    }
}
