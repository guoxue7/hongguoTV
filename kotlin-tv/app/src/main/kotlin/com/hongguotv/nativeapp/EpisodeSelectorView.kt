// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.*

/**
 * safe8: every episode in one grid (no 20-episode groups). Watched episodes
 * are dimmed with a check, the episode being watched is highlighted, the
 * rest are normal. [gridHeightDp] > 0 caps the grid in its own scroll area
 * (playback panel); 0 lets it grow inside the detail page scroll.
 */
internal class EpisodeSelectorView(
    context: Context,
    count: Int,
    private val current: Int,
    private val lastWatched: Int?,
    private val lastCompleted: Boolean,
    onJump: (Int, View) -> Unit,
    onSelect: (Int) -> Unit,
    private val transparent: Boolean = false,
    private val showJump: Boolean = true,
    columns: Int = 10,
    private val touchMode: Boolean = false,
    private val allWatched: Boolean = false,
    gridHeightDp: Int = 0,
) : LinearLayout(context) {
    val episodes = mutableListOf<View>()
    val jump: TextView
    private var focusedEpisode = current.coerceIn(0, (count - 1).coerceAtLeast(0))
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    private fun watched(index: Int): Boolean = when {
        index == current -> false
        allWatched -> true
        lastWatched == null -> false
        lastCompleted -> index <= lastWatched
        else -> index < lastWatched
    }

    init {
        orientation = VERTICAL
        val header = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(context).apply {
            text = if (touchMode) "点按集数播放" else "高亮为正在观看 · ✓ 为已观看 · 方向键选择，确定播放"
            textSize = 12f
            setTextColor(TvStyle.muted)
        }, LayoutParams(0, -2, 1f))
        jump = TextView(context).apply {
            id = View.generateViewId()
            text = "跳转集数"
            textSize = 13f
            gravity = Gravity.CENTER
            isFocusable = true
            isFocusableInTouchMode = !touchMode
            isClickable = true
            setTextColor(TvStyle.text)
            setPadding(dp(14), dp(6), dp(14), dp(6))
            fun paint() {
                background = TvStyle.card(context, hasFocus(), false)
            }
            setOnFocusChangeListener { _, _ -> paint() }
            setOnClickListener { onJump(focusedEpisode, this) }
            paint()
        }
        if (showJump) header.addView(jump, LayoutParams(-2, dp(40)))
        addView(header, LayoutParams(-1, dp(46)))

        val grid = LinearLayout(context).apply { orientation = VERTICAL }
        (0 until count).chunked(columns).forEach { numbers ->
            val row = LinearLayout(context)
            numbers.forEach { index ->
                val isCurrent = index == current
                val isWatched = watched(index)
                val cell = TextView(context).apply {
                    id = View.generateViewId()
                    tag = "episode-$index"
                    text = "${index + 1}" + when {
                        isCurrent -> "\n正在看"
                        isWatched -> "\n✓ 已看"
                        else -> ""
                    }
                    textSize = 12f
                    includeFontPadding = false
                    gravity = Gravity.CENTER
                    isFocusable = true
                    isFocusableInTouchMode = !touchMode
                    isClickable = true
                    isSelected = isCurrent
                    contentDescription = "第 ${index + 1} 集" + when {
                        isCurrent -> "，正在观看"
                        isWatched -> "，已观看"
                        else -> ""
                    }
                    setPadding(dp(2), dp(3), dp(2), dp(3))
                    fun paint() {
                        background = when {
                            hasFocus() -> TvStyle.shape(context, TvStyle.text, radius = 12)
                            isCurrent -> TvStyle.shape(context, TvStyle.accent, radius = 12)
                            transparent -> TvStyle.shape(context, Color.TRANSPARENT, radius = 12)
                            else -> TvStyle.card(context, false, false)
                        }
                        setTextColor(when {
                            hasFocus() -> TvStyle.background
                            isCurrent -> Color.WHITE
                            isWatched -> TvStyle.muted
                            else -> TvStyle.text
                        })
                        alpha = if (isWatched && !hasFocus()) 0.55f else 1f
                        setTypeface(null, if (isCurrent) Typeface.BOLD else Typeface.NORMAL)
                    }
                    setOnFocusChangeListener { view, focused ->
                        if (focused) {
                            focusedEpisode = index
                            view.requestRectangleOnScreen(
                                android.graphics.Rect(0, 0, view.width, view.height), false)
                        }
                        paint()
                    }
                    setOnClickListener { onSelect(index) }
                    paint()
                }
                row.addView(cell, LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(6) })
                episodes += cell
            }
            repeat(columns - numbers.size) {
                row.addView(Space(context), LayoutParams(0, dp(52), 1f).apply { rightMargin = dp(6) })
            }
            grid.addView(row, LayoutParams(-1, dp(60)))
        }
        if (gridHeightDp > 0) {
            addView(ScrollView(context).apply {
                isVerticalScrollBarEnabled = false
                isFocusable = false
                addView(grid, FrameLayout.LayoutParams(-1, -2))
            }, LayoutParams(-1, dp(gridHeightDp)))
        } else addView(grid)

        jump.nextFocusLeftId = jump.id
        jump.nextFocusRightId = jump.id
        jump.nextFocusUpId = jump.id
        jump.nextFocusDownId = episodes.getOrNull(focusedEpisode)?.id ?: jump.id
        episodes.forEachIndexed { i, cell ->
            cell.nextFocusLeftId = if (i % columns == 0) cell.id else episodes[i - 1].id
            cell.nextFocusRightId =
                if (i % columns == columns - 1 || i == episodes.lastIndex) cell.id else episodes[i + 1].id
            cell.nextFocusUpId = if (i >= columns) episodes[i - columns].id
                else if (showJump) jump.id else cell.id
            cell.nextFocusDownId = episodes.getOrNull(i + columns)?.id ?: cell.id
        }
    }
}
