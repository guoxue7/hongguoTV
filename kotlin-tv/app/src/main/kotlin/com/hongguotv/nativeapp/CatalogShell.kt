// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.content.Context
import android.graphics.Color
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.Space
import android.widget.TextView

internal interface HandlesHorizontalKeys

/** Fixed navigation rail. Content geometry never changes when the rail gains focus. */
internal class CatalogShell(
    context: Context,
    private val phone: (View) -> Unit = {},
    private val account: (View) -> Unit = {},
    private val navigate: (Int) -> Unit,
) : FrameLayout(context) {
    val body = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val rail = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val destinations = listOf(0 to "首页", 8 to "随心看", 1 to "找剧", 7 to "搜索", 2 to "排行榜", 3 to "我的", 6 to "设置")
    private val buttons = mutableListOf<TextView>()
    private lateinit var accountButton: TextView
    // safe8: visual order is destinations..., 账号, 设置 (swapped at the rail bottom).
    private val focusables: List<TextView>
        get() = buttons.dropLast(1) + accountButton + buttons.takeLast(1)
    private var accountPanel: LinearLayout? = null
    private val accountPanelRows = mutableListOf<TextView>()
    val accountPanelOpen: Boolean get() = accountPanel != null

    /** 侧栏下部账号入口：显示当前昵称，未登录显示「登录账号」。 */
    fun setAccountLabel(label: String) {
        if (::accountButton.isInitialized) accountButton.text = label
    }
    private var remembered: View? = null
    private var selectedDestination = 0
    val navigation: List<TextView>
        get() = (0..8).map { index -> buttons[destinations.indexOfFirst { it.first == if (index in 3..5) 3 else index }] }

    val hasNavigationFocus: Boolean get() = rail.hasFocus()

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    init {
        val compact = resources.configuration.screenHeightDp < 480
        setBackgroundColor(TvStyle.background)
        val horizontal = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        addView(horizontal, LayoutParams(-1, -1))
        // safe15: overscan-safe insets — the brand art fills its bitmap
        // edge to edge, so keep it well inside the TV safe area or the
        // top-left icon looks clipped on entry.
        rail.setPadding(dp(16), dp(if (compact) 16 else 28), dp(12), dp(if (compact) 16 else 20))
        rail.setBackgroundColor(TvStyle.background)
        rail.addView(ImageView(context).apply {
            setImageResource(R.drawable.brand_mark)
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            setPadding(dp(10), dp(4), dp(10), dp(4))
            contentDescription = "红果TV"
            isFocusable = false
            (drawable as? android.graphics.drawable.BitmapDrawable)?.isFilterBitmap = false
        }, LinearLayout.LayoutParams(-1, dp(if (compact) 40 else 52)).apply { bottomMargin = dp(if (compact) 12 else 24) })
        accountButton = TextView(context).apply {
            id = View.generateViewId()
            text = "登录账号"
            contentDescription = "切换或登录账号"
            textSize = if (compact) 13f else 15f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            isFocusable = true
            isClickable = true
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(if (compact) 6 else 10), dp(8), dp(if (compact) 6 else 10))
            compoundDrawablePadding = dp(9)
            setCompoundDrawablesWithIntrinsicBounds(TvGlyph(16, dp(18), TvStyle.muted), null, null, null)
            setOnFocusChangeListener { _, _ -> paintNavigation(this) }
            setOnClickListener { account(this) }
            paintNavigation(this)
        }
        destinations.forEach { (index, label) ->
            if (index == 6) {
                rail.addView(Space(context), LinearLayout.LayoutParams(1, 0, 1f))
                // safe8: 账号 above 设置 at the bottom of the rail.
                rail.addView(accountButton, LinearLayout.LayoutParams(-1, dp(if (compact) 32 else 44)).apply {
                    bottomMargin = dp(if (compact) 2 else 6)
                })
            }
            val button = TextView(context).apply {
                id = View.generateViewId()
                text = label
                textSize = if (compact) 13f else 14f
                maxLines = 1
                isFocusable = true
                isClickable = true
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(if (compact) 6 else 10), dp(8), dp(if (compact) 6 else 10))
                compoundDrawablePadding = dp(9)
                setCompoundDrawablesWithIntrinsicBounds(TvGlyph(index, dp(18), TvStyle.muted), null, null, null)
                isSelected = index == selectedDestination
                fun paint() {
                    paintNavigation(this)
                }
                setOnFocusChangeListener { _, _ -> paint() }
                setOnClickListener { closeAccountPanel(refocus = false); if (index != selectedDestination) navigate(index) else restoreContent() }
                paint()
            }
            buttons += button
            rail.addView(button, LinearLayout.LayoutParams(-1, dp(if (compact) 28 else 38)).apply { bottomMargin = dp(if (compact) 2 else 6) })
        }
        val railScroll = ScrollView(context).apply {
            isFillViewport = true
            isFocusable = false
            isVerticalScrollBarEnabled = false
            addView(rail, FrameLayout.LayoutParams(-1, -2))
        }
        horizontal.addView(railScroll, LinearLayout.LayoutParams(dp(112), -1))
        body.setPadding(dp(24), dp(18), dp(24), dp(16))
        horizontal.addView(body, LinearLayout.LayoutParams(0, -1, 1f))
    }


    /** safe8: account switch menu as a side panel right of the rail, not a modal. */
    fun showAccountPanel(items: List<Pair<String, () -> Unit>>) {
        closeAccountPanel(refocus = false)
        val compact = resources.configuration.screenHeightDp < 480
        val panel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = TvStyle.shape(context, TvStyle.surface, TvStyle.outline, radius = 14)
            elevation = dp(8).toFloat()
        }
        panel.addView(TextView(context).apply {
            text = "切换账号"
            textSize = 13f
            setTextColor(TvStyle.muted)
            setPadding(dp(10), dp(2), dp(10), dp(8))
        })
        accountPanelRows.clear()
        items.forEach { (label, action) ->
            val row = TextView(context).apply {
                id = View.generateViewId()
                text = label
                textSize = if (compact) 14f else 16f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                isFocusable = true
                isClickable = true
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(8), dp(12), dp(8))
                fun paint() {
                    background = TvStyle.shape(context,
                        if (hasFocus()) TvStyle.text else Color.TRANSPARENT, radius = 10)
                    setTextColor(if (hasFocus()) TvStyle.background else TvStyle.text)
                }
                setOnFocusChangeListener { _, _ -> paint() }
                setOnClickListener { action() }
                paint()
            }
            accountPanelRows += row
            panel.addView(row, LinearLayout.LayoutParams(-1, dp(if (compact) 38 else 46)))
        }
        accountPanel = panel
        addView(panel, LayoutParams(dp(270), -2, android.view.Gravity.BOTTOM or android.view.Gravity.START).apply {
            leftMargin = dp(118)
            bottomMargin = dp(if (compact) 10 else 16)
        })
        // Post so focus lands after the panel is laid out.
        accountPanelRows.firstOrNull()?.let { row -> row.post { if (accountPanel === panel) row.requestFocus() } }
    }

    fun closeAccountPanel(refocus: Boolean = true): Boolean {
        val panel = accountPanel ?: return false
        accountPanel = null
        accountPanelRows.clear()
        removeView(panel)
        if (refocus) accountButton.requestFocus()
        return true
    }

    private fun paintNavigation(button: TextView) {
        val focused = button.hasFocus()
        val ink = if (focused) TvStyle.background else if (button.isSelected) TvStyle.accent else TvStyle.muted
        button.background = TvStyle.shape(context,
            if (focused) TvStyle.text else if (button.isSelected) TvStyle.raised else Color.TRANSPARENT,
            radius = 12)
        button.setTextColor(ink)
        button.typeface = if (button.isSelected || focused) android.graphics.Typeface.DEFAULT_BOLD else android.graphics.Typeface.DEFAULT
        (button.compoundDrawables[0] as? TvGlyph)?.let { it.ink = ink; it.invalidateSelf() }
    }

    fun select(index: Int) {
        selectedDestination = if (index in 3..5) 3 else index
        buttons.forEachIndexed { i, button ->
            button.isSelected = destinations[i].first == selectedDestination
            paintNavigation(button)
        }
    }

    fun clearBody() {
        remembered = null
        body.removeAllViews()
    }

    private fun inContent(view: View?): Boolean {
        var current = view
        while (current != null) {
            if (current === body) return true
            current = current.parent as? View
        }
        return false
    }

    override fun requestChildFocus(child: View, focused: View) {
        if (inContent(focused)) remembered = focused
        super.requestChildFocus(child, focused)
    }

    fun restoreContent(): Boolean {
        val target = remembered?.takeIf { inContent(it) && it.isShown && it.isFocusable }
            ?: body.getFocusables(FOCUS_FORWARD).firstOrNull()
        return target?.requestFocus() == true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val focused = findFocus()
        if (accountPanel != null && focused in accountPanelRows) {
            // safe9 fix: handle confirm explicitly. The old code let ACTION_DOWN
            // through to the row but swallowed ACTION_UP, and a TextView click
            // fires on ACTION_UP, so accounts could never be selected.
            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0)
                        focused?.performClick()
                    return true
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_BACK -> {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        val i = accountPanelRows.indexOf(focused)
                        when (event.keyCode) {
                            KeyEvent.KEYCODE_DPAD_UP ->
                                accountPanelRows[(i - 1).coerceAtLeast(0)].requestFocus()
                            KeyEvent.KEYCODE_DPAD_DOWN ->
                                accountPanelRows[(i + 1).coerceAtMost(accountPanelRows.lastIndex)].requestFocus()
                            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_BACK -> closeAccountPanel()
                            else -> Unit
                        }
                    }
                    return true
                }
                else -> return super.dispatchKeyEvent(event)
            }
        }
        val index = focusables.indexOf(focused)
        if (index >= 0 && event.keyCode in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)) {
            if (event.action == KeyEvent.ACTION_DOWN) when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> focusables[(index - 1).coerceAtLeast(0)].requestFocus()
                KeyEvent.KEYCODE_DPAD_DOWN -> focusables[(index + 1).coerceAtMost(focusables.lastIndex)].requestFocus()
                KeyEvent.KEYCODE_DPAD_RIGHT -> restoreContent()
            }
            return true
        }
        // Resolve vertical movement inside the content first, independent of the rail's
        // geometry and stale nextFocus IDs. At the top, provide a direct route home.
        val vertical = event.keyCode == KeyEvent.KEYCODE_DPAD_UP || event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN
        if (event.action == KeyEvent.ACTION_DOWN && vertical && inContent(focused) &&
            focused !is android.widget.AbsListView) {
            val direction = if (event.keyCode == KeyEvent.KEYCODE_DPAD_UP) FOCUS_UP else FOCUS_DOWN
            val next = focused?.focusSearch(direction)
            if (next == null || next === focused || !inContent(next)) {
                val contentTarget = android.view.FocusFinder.getInstance()
                    .findNextFocus(body, focused, direction)
                    ?.takeIf { it !== focused && inContent(it) }
                if (contentTarget != null) contentTarget.requestFocus()
                else if (direction == FOCUS_UP) navigation[selectedDestination].requestFocus()
                return true
            }
        }
        if (event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT &&
            inContent(focused) && focused !is android.widget.AbsListView && focused !is HandlesHorizontalKeys) {
            val next = focused?.focusSearch(FOCUS_LEFT)
            if (next == null || !inContent(next) || next === focused) {
                navigation[selectedDestination].requestFocus()
                return true
            }
        }
        val handled = super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN && vertical && inContent(focused) && !inContent(findFocus())) {
            focused?.requestFocus()
            return true
        }
        return handled
    }
}
