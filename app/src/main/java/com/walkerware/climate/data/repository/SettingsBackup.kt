package com.walkerware.climate.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.walkerware.climate.utils.CompatibilityMode
import com.walkerware.climate.utils.HapticUtil
import com.walkerware.climate.weather.WeatherRepository
import com.walkerware.climate.weather.notify.WeatherNotifications
import com.walkerware.climate.weather.widget.WeatherWidgetUpdater
import com.walkerware.climate.weather.work.WeatherScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

object SettingsBackup {
    const val MIME_TYPE = "application/json"
    const val FILE_NAME = "climate-backup.json"

    private const val APP = "climate"
    private const val LEGACY_APP = "overcast"
    private const val VERSION = 2
    private const val WIDGET_PREFS = "overcast_widget_prefs"

    suspend fun export(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        // v2 backs up everything portable: main settings, per-widget settings
        // and provider API keys (keep the file private — it contains keys).
        val root = JSONObject()
            .put("app", APP)
            .put("version", VERSION)
            .put("settings", encodeAll(prefs(context)) { isPortable(it) })
            .put("widgetSettings", encodeAll(widgetPrefs(context)) { true })
            .put("apiKeys", encodeAll(apiKeyPrefs(context)) { true })
        val stream = context.contentResolver.openOutputStream(uri, "wt") ?: throw IOException("Can't open backup file")
        stream.bufferedWriter().use { it.write(root.toString(2)) }
    }

    suspend fun restore(context: Context, uri: Uri) {
        val app = context.applicationContext
        withContext(Dispatchers.IO) {
            val stream = app.contentResolver.openInputStream(uri) ?: throw IOException("Can't open backup file")
            val root = JSONObject(stream.bufferedReader().use { it.readText() })
            if (root.optString("app") !in setOf(APP, LEGACY_APP) || root.optInt("version") !in 1..VERSION) throw IOException("Not a Climate backup")
            val settings = root.getJSONObject("settings")
            val restored = settings.keys().asSequence()
                .filter(::isPortable)
                .associateWith { decode(settings.getJSONObject(it)) }

            val prefs = prefs(app)
            val editor = prefs.edit()
            prefs.all.keys.filter(::isPortable).forEach { editor.remove(it) }
            restored.forEach { (key, value) -> editor.putValue(key, value) }
            if (!editor.commit()) throw IOException("Can't save restored settings")
            SettingsRepository.keepOldDefaults(app)

            // v2 sections; v1 backups leave widgets/keys untouched.
            root.optJSONObject("widgetSettings")?.let { restoreInto(widgetPrefs(app), it) }
            root.optJSONObject("apiKeys")?.let { restoreInto(apiKeyPrefs(app), it) }
        }
        withContext(Dispatchers.Main) {
            CompatibilityMode.initialize(app)
            HapticUtil.initialize(app)
        }
        WeatherScheduler.schedule(app, SettingsRepository(app).getWeatherRefreshMinutes())
        WeatherNotifications.scheduleSummaries(app)
        WeatherRepository.clear(app)
        WeatherWidgetUpdater.updateAll(app)
        WeatherWidgetUpdater.refreshPreview(app)
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { WeatherRepository.refresh(app, force = true) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(SettingsRepository.PREFS_NAME, Context.MODE_PRIVATE)

    private fun widgetPrefs(context: Context) = context.getSharedPreferences(WIDGET_PREFS, Context.MODE_PRIVATE)

    private fun apiKeyPrefs(context: Context) = context.getSharedPreferences(SettingsRepository.API_KEYS_PREFS_NAME, Context.MODE_PRIVATE)

    // Transient keys stay out; everything else in main settings (including
    // any api_key-named keys) is backed up, as are widget prefs and the
    // separate API-key store in full.
    private fun isPortable(key: String): Boolean =
        !key.startsWith(SettingsRepository.KEY_AI_BASE_URL) &&
            !key.startsWith("debug_") &&
            key != SettingsRepository.KEY_LAST_RAIN_ALERT

    private fun encodeAll(prefs: SharedPreferences, filter: (String) -> Boolean): JSONObject {
        val out = JSONObject()
        prefs.all.forEach { (key, value) ->
            if (value != null && filter(key)) out.put(key, encode(value))
        }
        return out
    }

    private fun restoreInto(prefs: SharedPreferences, section: JSONObject) {
        val restored = section.keys().asSequence().mapNotNull { key ->
            runCatching { key to decode(section.getJSONObject(key)) }.getOrNull()
        }.toMap()
        val editor = prefs.edit().clear()
        restored.forEach { (key, value) -> editor.putValue(key, value) }
        if (!editor.commit()) throw IOException("Can't save restored settings")
    }

    private fun encode(value: Any): JSONObject {
        val type = when (value) {
            is Boolean -> "boolean"
            is Int -> "int"
            is Long -> "long"
            is Float -> "float"
            is Set<*> -> "set"
            else -> "string"
        }
        return JSONObject().put("type", type).put(
            "value",
            when (value) {
                is Float -> value.toDouble()
                is Set<*> -> JSONArray(value)
                else -> value
            },
        )
    }

    private fun decode(entry: JSONObject): Any = when (val type = entry.getString("type")) {
        "boolean" -> entry.getBoolean("value")
        "int" -> entry.getInt("value")
        "long" -> entry.getLong("value")
        "float" -> entry.getDouble("value").toFloat()
        "set" -> entry.getJSONArray("value").let { array -> List(array.length()) { array.getString(it) }.toSet() }
        "string" -> entry.getString("value")
        else -> throw IOException("Unknown setting type $type")
    }

    private fun SharedPreferences.Editor.putValue(key: String, value: Any) {
        when (value) {
            is Boolean -> putBoolean(key, value)
            is Int -> putInt(key, value)
            is Long -> putLong(key, value)
            is Float -> putFloat(key, value)
            is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
            else -> putString(key, value.toString())
        }
    }
}
