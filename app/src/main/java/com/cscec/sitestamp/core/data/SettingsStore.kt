package com.cscec.sitestamp.core.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "sitestamp_settings")

/** 字段 sticky 记忆 + 最近使用值（DataStore Preferences）。 */
class SettingsStore(private val context: Context) {
    private val stickyKey = stringPreferencesKey("sticky_fields")
    private val recentKey = stringPreferencesKey("recent_values")

    val sticky: Flow<Map<String, String>> = context.dataStore.data.map { prefs ->
        parseStringMap(prefs[stickyKey])
    }

    val recent: Flow<Map<String, List<String>>> = context.dataStore.data.map { prefs ->
        parseListMap(prefs[recentKey])
    }

    suspend fun setSticky(key: String, value: String) {
        context.dataStore.edit { prefs ->
            val map = parseStringMap(prefs[stickyKey]).toMutableMap()
            map[key] = value
            val root = JSONObject()
            map.forEach { (k, v) -> root.put(k, v) }
            prefs[stickyKey] = root.toString()
        }
    }

    suspend fun pushRecent(key: String, value: String) {
        val v = value.trim()
        if (v.isEmpty()) return
        context.dataStore.edit { prefs ->
            val map = parseListMap(prefs[recentKey]).toMutableMap()
            val list = (listOf(v) + (map[key] ?: emptyList()).filter { it != v }).take(6)
            map[key] = list
            val root = JSONObject()
            map.forEach { (k, values) -> root.put(k, JSONArray(values)) }
            prefs[recentKey] = root.toString()
        }
    }

    private fun parseStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val o = JSONObject(raw)
            val out = HashMap<String, String>()
            o.keys().forEach { k -> out[k] = o.optString(k, "") }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun parseListMap(raw: String?): Map<String, List<String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val o = JSONObject(raw)
            val out = HashMap<String, List<String>>()
            o.keys().forEach { k ->
                val arr = o.optJSONArray(k) ?: return@forEach
                out[k] = (0 until arr.length()).map { arr.optString(it, "") }.filter { it.isNotEmpty() }
            }
            out
        } catch (_: Exception) {
            emptyMap()
        }
    }
}
