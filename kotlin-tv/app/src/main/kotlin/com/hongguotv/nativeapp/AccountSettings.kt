// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * Per-account settings (safe4): playback, danmaku and display settings are
 * snapshotted per account id and re-applied when the account in use changes.
 * The signed-out state uses the "__global__" snapshot. Live preference files
 * always hold the settings of the account currently applied; [appliedId]
 * records whose settings those are, so a relaunch does not mix them up.
 * Settings are not credentials and stay outside the encrypted account store.
 */
internal object AccountSettings {
    const val GLOBAL = "__global__"
    private const val STORE = "account-settings-v1"
    private const val APPLIED = "__applied__"

    // Preference files snapshotted besides the library settings, which go
    // through Library so its in-memory state stays in sync.
    private val files = listOf("social", "appearance", "interface")

    private fun store(context: Context): SharedPreferences =
        context.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    fun appliedId(context: Context): String? = store(context).getString(APPLIED, null)

    /**
     * safe5 one-time migration: 「看完整部后自动接相关剧单下一部」 defaults ON.
     * Rewrites every saved account snapshot once so a later account switch
     * cannot restore the old OFF value; user changes after this are kept.
     */
    fun migrateSeriesAutoplay(context: Context, library: Library) {
        val prefs = store(context)
        if (prefs.getBoolean("series_autoplay_default_v1", false)) return
        val edit = prefs.edit()
        prefs.all.forEach { (key, value) ->
            if (key == APPLIED || value !is String) return@forEach
            val root = runCatching { JSONObject(value) }.getOrNull() ?: return@forEach
            val lib = root.optJSONObject("library") ?: JSONObject().also { root.put("library", it) }
            lib.put("seriesAutoplay", JSONObject().put("t", "b").put("v", true))
            edit.putString(key, root.toString())
        }
        edit.putBoolean("series_autoplay_default_v1", true).apply()
        library.seriesAutoplay = true
    }

    fun markApplied(context: Context, id: String) {
        store(context).edit().putString(APPLIED, id).apply()
    }

    private fun encode(values: Map<String, *>): JSONObject {
        val out = JSONObject()
        values.forEach { (key, value) ->
            val cell = when (value) {
                is Boolean -> JSONObject().put("t", "b").put("v", value)
                is Int -> JSONObject().put("t", "i").put("v", value)
                is Long -> JSONObject().put("t", "l").put("v", value)
                is Float -> JSONObject().put("t", "f").put("v", value.toDouble())
                is String -> JSONObject().put("t", "s").put("v", value)
                is Set<*> -> JSONObject().put("t", "set")
                    .put("v", JSONArray(value.filterIsInstance<String>()))
                else -> null
            }
            if (cell != null) out.put(key, cell)
        }
        return out
    }

    private fun decode(json: JSONObject?): Map<String, Any?> {
        if (json == null) return emptyMap()
        val out = mutableMapOf<String, Any?>()
        json.keys().forEach { key ->
            val cell = json.optJSONObject(key) ?: return@forEach
            out[key] = when (cell.optString("t")) {
                "b" -> cell.optBoolean("v")
                "i" -> cell.optInt("v")
                "l" -> cell.optLong("v")
                "f" -> cell.optDouble("v").toFloat()
                "s" -> cell.optString("v")
                "set" -> cell.optJSONArray("v")?.let { array ->
                    (0 until array.length()).mapNotNull { array.optString(it).ifBlank { null } }
                        .toSet()
                } ?: emptySet<String>()
                else -> null
            }
        }
        return out
    }

    /** Save the live settings as [id]'s snapshot. */
    fun save(context: Context, id: String, library: Library) {
        val root = JSONObject().put("library", encode(library.settingsSnapshot()))
            .put("personal", encode(library.personalSnapshot()))
        files.forEach { name ->
            root.put(name, encode(context.getSharedPreferences(name, Context.MODE_PRIVATE).all))
        }
        store(context).edit().putString(id, root.toString()).apply()
    }

    /**
     * Apply [id]'s snapshot to the live settings. Returns false when the
     * account has no snapshot yet; the caller then keeps (inherits) the
     * current live settings for that account.
     */
    fun load(context: Context, id: String, library: Library): Boolean {
        val raw = store(context).getString(id, null)
        if (raw == null) {
            // safe6: a first-use account inherits settings but never the
            // previous account's history/favorites/searches/home cache.
            library.applyPersonal(emptyMap())
            return false
        }
        val root = runCatching { JSONObject(raw) }.getOrNull()
        if (root == null) {
            library.applyPersonal(emptyMap())
            return false
        }
        // Snapshots saved before safe6 have no personal section: treat as a
        // clean account rather than leaking the previous account's data.
        library.applyPersonal(decode(root.optJSONObject("personal")))
        library.applySettings(decode(root.optJSONObject("library")))
        files.forEach { name ->
            val values = decode(root.optJSONObject(name))
            val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val edit = prefs.edit()
            // Replace the whole file so keys the other account set do not leak.
            prefs.all.keys.forEach { if (it !in values) edit.remove(it) }
            values.forEach { (key, value) ->
                when (value) {
                    is Boolean -> edit.putBoolean(key, value)
                    is Int -> edit.putInt(key, value)
                    is Long -> edit.putLong(key, value)
                    is Float -> edit.putFloat(key, value)
                    is String -> edit.putString(key, value)
                    else -> edit.remove(key)
                }
            }
            edit.commit()
        }
        return true
    }
}
