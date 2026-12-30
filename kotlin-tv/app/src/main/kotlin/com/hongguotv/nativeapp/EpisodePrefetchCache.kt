// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.content.Context
import android.os.StatFs
import java.io.File

/**
 * safe13: dedicated next-episode prefetch cache under cacheDir/prefetch.
 * Only raw media prefixes live here, so sweeping it can never touch account
 * or settings data. Bounds: one episode file, at most [MAX_BYTES]; prefetch
 * is skipped when free space is low. Cleanup: startup sweep, episode-start
 * sweep keeping current+next, leaving the player, and app exit.
 */
internal object EpisodePrefetchCache {
    const val MAX_BYTES: Long = 128L * 1024 * 1024
    private const val MIN_FREE_BYTES: Long = 1024L * 1024 * 1024

    private fun dir(context: Context): File = File(context.cacheDir, "prefetch")

    fun fileFor(context: Context, episodeId: String, quality: Int): File =
        File(dir(context), "ep-$episodeId-$quality.bin")

    /** Enough room to cache without crowding the device. */
    fun hasRoom(context: Context): Boolean = try {
        val stat = StatFs(context.cacheDir.absolutePath)
        stat.availableBytes > MIN_FREE_BYTES && stat.availableBytes > MAX_BYTES * 2
    } catch (_: Exception) {
        false
    }

    /** Delete every cache file except [keep] (historical/stale sweep). */
    fun sweep(context: Context, keep: Set<File> = emptySet()) {
        try {
            val keepPaths = keep.map { it.absolutePath }.toSet()
            dir(context).listFiles()?.forEach { file ->
                if (file.absolutePath !in keepPaths) file.delete()
            }
        } catch (_: Exception) {
        }
    }

    fun clearAll(context: Context) = sweep(context)

    /** Episode-start sweep: keep only current/next episode files. */
    fun sweepKeeping(context: Context, episodeIds: Set<String>) {
        try {
            dir(context).listFiles()?.forEach { file ->
                if (episodeIds.none { file.name.startsWith("ep-$it-") }) file.delete()
            }
        } catch (_: Exception) {
        }
    }
}
