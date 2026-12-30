// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import com.hongguotv.core.Rendition
import com.hongguotv.core.VideoTracks

/** Temporary per-episode limits, shared by the feed and full player. User preferences stay intact. */
internal class PlaybackQualityRecovery(private val enabled: () -> Boolean = { true }) {
    private val limits = linkedMapOf<String, Int>()
    // safe12: one-off「本次降低」limits from the network hint; apply even
    // when the auto-downgrade setting is off, and never persist as a setting.
    private val forcedLimits = linkedMapOf<String, Int>()

    @Synchronized fun maximum(id: String?, requested: Int): Int {
        val forced = forcedLimits[id]
        val auto = if (enabled()) limits[id] else null
        return minOf(requested, forced ?: requested, auto ?: requested)
    }
    @Synchronized fun limited(id: String?): Boolean = id in forcedLimits || (enabled() && id in limits)
    @Synchronized fun clear() { limits.clear(); forcedLimits.clear() }

    @Synchronized fun accepts(id: String, track: VideoTracks.Track?): Boolean {
        val limit = forcedLimits[id] ?: (if (enabled()) limits[id] else null) ?: return true
        return track != null && track.width > 0 && track.height > 0 &&
            minOf(track.width, track.height) <= limit
    }

    @Synchronized fun reduceAfterDecoderFailure(id: String, quality: Int, track: VideoTracks.Track?): Boolean {
        if (!enabled()) return false
        val codedSize = track?.let { minOf(it.width, it.height).takeIf { size -> size > 0 } }
        val failedQuality = listOfNotNull(quality.takeIf { it > 0 }, codedSize).minOrNull() ?: return false
        // A manifest label may overstate the resolution. Reopen below the failed coded size.
        val ceiling = minOf(failedQuality - 1, limits[id] ?: Int.MAX_VALUE)
        if (ceiling <= 0 || ceiling == limits[id]) return false
        rememberLimit(id, ceiling)
        return true
    }

    /** safe12: lower once at the viewer's request, auto setting untouched. */
    @Synchronized fun reduceOnce(
        id: String,
        currentQuality: Int,
        track: VideoTracks.Track?,
        tiers: List<Rendition>,
        supports: (Rendition) -> Boolean,
    ): Boolean = reduceInternal(id, currentQuality, track, tiers, supports, forced = true)

    @Synchronized fun reduce(
        id: String,
        currentQuality: Int,
        track: VideoTracks.Track?,
        tiers: List<Rendition>,
        supports: (Rendition) -> Boolean,
    ): Boolean = reduceInternal(id, currentQuality, track, tiers, supports, forced = false)

    @Synchronized private fun reduceInternal(
        id: String,
        currentQuality: Int,
        track: VideoTracks.Track?,
        tiers: List<Rendition>,
        supports: (Rendition) -> Boolean,
        forced: Boolean,
    ): Boolean {
        if (!forced && !enabled()) return false
        // Some 720P/540P labels contain the same 480x854 video. Require a lower coded-size
        // ceiling, not merely a different label. The MP4 header is revalidated when reopened.
        val current = listOfNotNull(currentQuality.takeIf { it > 0 }, forcedLimits[id], limits[id],
            track?.let { minOf(it.width, it.height).takeIf { size -> size > 0 } }).minOrNull() ?: return false
        val ceiling = listOf(720, 480, 360).firstOrNull { it < current } ?: return false
        val lower = tiers.filter {
            val width = it.width
            val height = it.height
            it.quality in 1..ceiling &&
                (width == null || height == null || minOf(width, height) <= ceiling) && supports(it)
        }.maxByOrNull { it.quality } ?: return false
        if (forced) {
            forcedLimits.remove(id)
            forcedLimits[id] = lower.quality
            while (forcedLimits.size > 16) forcedLimits.remove(forcedLimits.keys.first())
        } else rememberLimit(id, lower.quality)
        return true
    }

    private fun rememberLimit(id: String, maximum: Int) {
        limits.remove(id)
        limits[id] = maximum
        while (limits.size > 16) limits.remove(limits.keys.first())
    }
}
