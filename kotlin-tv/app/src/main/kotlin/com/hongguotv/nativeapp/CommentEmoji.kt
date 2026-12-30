// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ImageSpan

/**
 * Generic Fluent emoji illustrations, not the platform's original stickers. Unknown tags remain
 * intact.
 */
class CommentEmoji(private val context: Context) {
    private val names =
        mapOf(
            "笑哭" to "1f602",
            "微笑" to "1f642",
            "呲牙" to "1f601",
            "大笑" to "1f606",
            "流泪" to "1f622",
            "大哭" to "1f62d",
            "赞" to "1f44d",
            "点赞" to "1f44d",
            "鼓掌" to "1f44f",
            "爱心" to "2764-fe0f",
            "比心" to "2764-fe0f",
            "玫瑰" to "1f339",
            "捂脸" to "1f926",
            "偷笑" to "1f92d",
            "思考" to "1f914",
            "害羞" to "1f60a",
            "发怒" to "1f620",
            "惊讶" to "1f62e",
        )
    private val cache = mutableMapOf<String, android.graphics.Bitmap>()

    /**
     * safe12: danmaku text carries the same bracketed Chinese placeholders
     * (e.g. [笑哭]) as comments, but the danmaku canvas drew them literally,
     * so viewers saw Chinese words instead of emoji icons. [segments] splits
     * text into plain runs, bundled-image emoji (known names) and Unicode
     * emoji (wider name table, drawn with the system emoji fallback font);
     * unknown tags stay as literal text.
     */
    sealed interface Segment {
        data class Text(val value: String) : Segment
        data class Image(val file: String) : Segment
    }

    private val unicodeNames =
        mapOf(
            "可爱" to "\uD83E\uDD7A", "得意" to "\uD83D\uDE0F", "闭嘴" to "\uD83E\uDD10",
            "睡" to "\uD83D\uDE34", "尴尬" to "\uD83D\uDE05", "调皮" to "\uD83D\uDE1C",
            "难过" to "\uD83D\uDE1E", "酷" to "\uD83D\uDE0E", "冷汗" to "\uD83D\uDE13",
            "抓狂" to "\uD83D\uDE16", "吐" to "\uD83E\uDD2E", "可怜" to "\uD83E\uDD7A",
            "白眼" to "\uD83D\uDE44", "傲慢" to "\uD83D\uDE24", "饥饿" to "\uD83E\uDD24",
            "困" to "\uD83D\uDE2A", "惊恐" to "\uD83D\uDE31", "流汗" to "\uD83D\uDE30",
            "憨笑" to "\uD83D\uDE04", "悠闲" to "\uD83D\uDE0C", "奋斗" to "\uD83D\uDE24",
            "咒骂" to "\uD83E\uDD2C", "疑问" to "\u2753", "嘘" to "\uD83E\uDD2B",
            "晕" to "\uD83D\uDE35", "衰" to "\uD83D\uDE29", "骷髅" to "\uD83D\uDC80",
            "敲打" to "\uD83D\uDD28", "再见" to "\uD83D\uDC4B", "擦汗" to "\uD83D\uDE13",
            "抠鼻" to "\uD83E\uDD14", "糗大了" to "\uD83D\uDE33", "坏笑" to "\uD83D\uDE0F",
            "哈欠" to "\uD83E\uDD71", "鄙视" to "\uD83D\uDE12", "委屈" to "\uD83E\uDD7A",
            "快哭了" to "\uD83D\uDE22", "阴险" to "\uD83D\uDE08", "亲亲" to "\uD83D\uDE18",
            "吓" to "\uD83D\uDE28", "菜刀" to "\uD83D\uDD2A", "西瓜" to "\uD83C\uDF49",
            "啤酒" to "\uD83C\uDF7A", "篮球" to "\uD83C\uDFC0", "咖啡" to "\u2615",
            "饭" to "\uD83C\uDF5A", "猪头" to "\uD83D\uDC37", "凋谢" to "\uD83E\uDD40",
            "示爱" to "\uD83D\uDE0D", "心碎" to "\uD83D\uDC94", "蛋糕" to "\uD83C\uDF82",
            "闪电" to "\u26A1", "炸弹" to "\uD83D\uDCA3", "刀" to "\uD83D\uDD2A",
            "足球" to "\u26BD", "便便" to "\uD83D\uDCA9", "月亮" to "\uD83C\uDF19",
            "太阳" to "\u2600\uFE0F", "礼物" to "\uD83C\uDF81", "拥抱" to "\uD83E\uDD17",
            "强" to "\uD83D\uDC4D", "弱" to "\uD83D\uDC4E", "握手" to "\uD83E\uDD1D",
            "胜利" to "\u270C\uFE0F", "抱拳" to "\uD83D\uDE4F", "拳头" to "\u270A",
            "差劲" to "\uD83D\uDC4E", "爱你" to "\uD83E\uDEF6", "爱情" to "\uD83D\uDC95",
            "飞吻" to "\uD83D\uDE18", "跳跳" to "\uD83D\uDC83", "发抖" to "\uD83E\uDD76",
            "转圈" to "\uD83D\uDD04", "磕头" to "\uD83D\uDE47", "挥手" to "\uD83D\uDC4B",
            "激动" to "\uD83E\uDD29", "献吻" to "\uD83D\uDE18", "流口水" to "\uD83E\uDD24",
            "星星眼" to "\uD83E\uDD29", "晕乎乎" to "\uD83D\uDE35", "翻白眼" to "\uD83D\uDE44",
            "无语" to "\uD83D\uDE10", "汗" to "\uD83D\uDE05", "裂开" to "\uD83D\uDE2C",
            "吃瓜" to "\uD83C\uDF49", "狗头" to "\uD83D\uDC36", "猫头" to "\uD83D\uDC31",
            "火" to "\uD83D\uDD25", "666" to "\uD83D\uDC4D",
        )

    fun bitmap(file: String): android.graphics.Bitmap? =
        cache[file]
            ?: runCatching {
                    context.assets.open("comment_emoji/$file.webp").use {
                        BitmapFactory.decodeStream(it)
                    }
                }
                .getOrNull()
                ?.also { cache[file] = it }

    fun segments(text: String): List<Segment> {
        val pattern = Regex("""(?:\[|［|【)([^\]］】]{1,20})(?:\]|］|】)""")
        val out = mutableListOf<Segment>()
        var cursor = 0
        for (match in pattern.findAll(text)) {
            val name = match.groupValues[1]
            val file = names[name]
            val unicode = if (file == null) unicodeNames[name] else null
            if (file == null && unicode == null) continue
            if (match.range.first > cursor)
                out += Segment.Text(text.substring(cursor, match.range.first))
            out += if (file != null) Segment.Image(file) else Segment.Text(unicode!!)
            cursor = match.range.last + 1
        }
        if (cursor < text.length) out += Segment.Text(text.substring(cursor))
        if (out.isEmpty()) out += Segment.Text(text)
        return out
    }

    fun render(text: String, size: Float): CharSequence {
        // safe12: wider name table becomes Unicode emoji in comments too.
        val substituted = Regex("""(?:\[|［|【)([^\]］】]{1,20})(?:\]|］|】)""")
            .replace(text) { match ->
                val name = match.groupValues[1]
                if (name in names) match.value else unicodeNames[name] ?: match.value
            }
        val result = SpannableStringBuilder(substituted)
        val pattern = Regex("""(?:\[|［|【)([^\]］】]{1,20})(?:\]|］|】)""")
        for (match in pattern.findAll(substituted)) {
            val file = names[match.groupValues[1]] ?: continue
            val bitmap =
                cache[file]
                    ?: runCatching {
                            context.assets.open("comment_emoji/$file.webp").use {
                                BitmapFactory.decodeStream(it)
                            }
                        }
                        .getOrNull()
                        ?.also { cache[file] = it }
                    ?: continue
            val drawable =
                BitmapDrawable(context.resources, bitmap).apply {
                    setBounds(0, 0, size.toInt(), size.toInt())
                }
            result.setSpan(
                ImageSpan(drawable, ImageSpan.ALIGN_BOTTOM),
                match.range.first,
                match.range.last + 1,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE,
            )
        }
        return result
    }
}
