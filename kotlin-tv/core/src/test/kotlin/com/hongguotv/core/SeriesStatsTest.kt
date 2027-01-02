// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.core

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SeriesStatsTest {
    @Test
    fun parsesOfficialMultiDetailCounters() {
        val stats = SeriesStats.parse(
            JSONObject(
                """{"book_id":"7722809479158320153","exposed_hot_value":1.686670161808091E7,""" +
                    """"all_bookshelf_count":316215,"score":8.0}""",
            ),
        )
        assertEquals(16866701L, stats.heat)
        assertEquals(316215L, stats.collectCount)
        assertEquals(8.0, stats.score, 0.001)
    }

    @Test
    fun formatsCountsWithWanAndYi() {
        assertEquals("0", SeriesStats.formatCount(0))
        assertEquals("9999", SeriesStats.formatCount(9999))
        assertEquals("1万", SeriesStats.formatCount(10000))
        assertEquals("31.6万", SeriesStats.formatCount(316215))
        assertEquals("1686.7万", SeriesStats.formatCount(16866701))
        assertEquals("1.2亿", SeriesStats.formatCount(123456789))
    }

    @Test
    fun likedToggleAndBackupRoundtrip() {
        val index = LibraryIndex(
            BackupData(emptyList(), emptyList(), emptySet(), emptyList(), BackupSettings()),
        )
        assertFalse(index.liked("123"))
        assertTrue(index.toggleLiked("123"))
        assertTrue(index.liked("123"))
        assertFalse(index.toggleLiked("123"))
        assertTrue(index.toggleLiked("456"))
        val restored = LibraryBackup.decode(LibraryBackup.encode(index.snapshot()))
        assertEquals(setOf("456"), restored.liked)
    }

    @Test
    fun statsLineAlwaysShowsHeatSlot() {
        // safe15: 热度 must never be silently blank in series info.
        assertEquals("🔥 热度 …   ☆ 收藏 …", SeriesStats.line(null, exhausted = false))
        assertEquals("🔥 热度 暂无   ☆ 收藏 暂无", SeriesStats.line(null, exhausted = true))
        assertEquals(
            "🔥 热度 1686.7万   ☆ 收藏 31.6万",
            SeriesStats.line(SeriesStats(16866701, 316215), exhausted = false),
        )
        assertEquals(
            "🔥 热度 暂无   ☆ 收藏 暂无",
            SeriesStats.line(SeriesStats(0, 0), exhausted = false),
        )
    }
}
