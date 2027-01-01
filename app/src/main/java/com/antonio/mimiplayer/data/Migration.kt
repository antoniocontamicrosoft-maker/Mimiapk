package com.antonio.mimiplayer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Migração idempotente dos dados antigos (SharedPreferences) para o Room.
 * Roda uma vez; os dados originais são preservados como backup.
 */
suspend fun migrateLegacyData(context: Context) {
    val prefs = context.getSharedPreferences("mimi", Context.MODE_PRIVATE)
    if (prefs.getBoolean("roomMigrated", false)) return
    val dao = MimiDatabase.get(context).dao()
    val now = System.currentTimeMillis()
    prefs.getStringSet("favorites", emptySet())?.forEach { key ->
        dao.insertFavorite(FavoriteEntity(key, now))
    }
    prefs.getString("playlistsJson", null)?.let { json ->
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                dao.insertPlaylist(PlaylistEntity(
                    name = obj.optString("name", "Playlist"),
                    songKeysJson = obj.optJSONArray("songs")?.toString() ?: "[]"
                ))
            }
        } catch (e: Exception) { /* backup continua nas prefs */ }
    }
    prefs.getString("playCounts", null)?.let { json ->
        try {
            val obj = JSONObject(json)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                dao.upsertHistory(HistoryEntity(key, obj.optInt(key, 0), now))
            }
        } catch (e: Exception) { /* idem */ }
    }
    prefs.edit().putBoolean("roomMigrated", true).apply()
}
