// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.core

import org.json.JSONObject

/**
 * safe13: real per-series counters from the official multi-detail payload
 * (verified live 2026-12-31): exposed_hot_value = 热度,
 * all_bookshelf_count = 收藏数. Comment total comes from the comment API
 * (common_list_info.total). No official like-count field was found in any
 * probed payload, so there is deliberately no digg count here.
 */
data class SeriesStats(
    val heat: Long = 0,
    val collectCount: Long = 0,
    val score: Double = 0.0,
) {
    companion object {
        fun parse(row: JSONObject): SeriesStats = SeriesStats(
            heat = row.optDouble("exposed_hot_value", 0.0).toLong().coerceAtLeast(0),
            collectCount = row.optLong("all_bookshelf_count", 0).coerceAtLeast(0),
            score = row.optDouble("score", 0.0).coerceAtLeast(0.0),
        )

        /** 316215 -> 31.6万； 123456789 -> 1.2亿； small counts stay exact. */
        fun formatCount(value: Long): String = when {
            value < 10_000 -> value.toString()
            value < 100_000_000 -> trim(value / 10_000.0) + "万"
            else -> trim(value / 100_000_000.0) + "亿"
        }

        private fun trim(value: Double): String {
            val text = String.format(java.util.Locale.US, "%.1f", value)
            return if (text.endsWith(".0")) text.dropLast(2) else text
        }
    }
}
