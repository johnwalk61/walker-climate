/*
 * Copyright (c) 2026 WalkerWare
 * License: MIT License
 *
 * Feature Module: Weather Sharing
 * File: WeatherContentProvider.kt
 * Description: Lets other apps read the weather and icons once the user allows it. Documented in docs/WEATHER_API.md.
 */

package com.walkerware.climate.weather.share

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import org.json.JSONArray
import org.json.JSONObject
import androidx.core.graphics.drawable.toBitmap
import com.walkerware.climate.BuildConfig
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.weather.DemoMode
import com.walkerware.climate.weather.WeatherFormat
import com.walkerware.climate.weather.WeatherRepository
import com.walkerware.climate.weather.WeatherTime
import com.walkerware.climate.weather.WeatherUnits
import com.walkerware.climate.weather.icons.WeatherIconPacks
import com.walkerware.climate.weather.icons.WeatherIconSet
import com.walkerware.climate.weather.model.WeatherCondition
import com.walkerware.climate.weather.provider.WeatherProviders
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.runBlocking

// Reading is guarded by the READ_WEATHER permission in the manifest, which Android asks the user about for each app.
class WeatherContentProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    /**
     * Legacy Climate feed: Walker Island and Walker Info read one JSON
     * payload via call("weather_json") (metric "si" units, Pirate-style icon
     * names, fractions for humidity/chance-of-rain). Synthesised from the
     * Overcast snapshot so those apps keep working unchanged. The cursor
     * tables above remain the documented public API.
     */
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        if (method != "weather_json") return null
        val app = requireNotNull(context).applicationContext
        val location = runBlocking {
            WeatherRepository.ensureLoaded(app)
            WeatherRepository.lastKnownLocation(app)
        }
        val snapshot = WeatherRepository.state.value.snapshot ?: return emptyWeatherJson()
        val now = System.currentTimeMillis()
        val current = snapshot.atTime(now) { WeatherFormat.conditionLabel(app, it) }
        val root = JSONObject()
        root.put("fetchedAt", snapshot.updatedAt)
        root.put("units", "si")
        root.put("provider", snapshot.providerId)
        root.put("latitude", location?.latitude ?: 0.0)
        root.put("longitude", location?.longitude ?: 0.0)
        root.put("placeName", DemoMode.name(snapshot.locationName))

        val cur = JSONObject()
        cur.put("temperature", current.tempC)
        cur.put("apparentTemperature", current.feelsLikeC)
        cur.put("summary", current.conditionText.ifBlank { WeatherFormat.conditionLabel(app, current.condition) })
        cur.put("icon", pirateIcon(current.condition, current.isDay))
        current.humidity?.let { cur.put("humidity", it / 100.0) }
        cur.put("windSpeed", current.windKph / 3.6)
        current.extras?.windGustKph?.let { cur.put("windGust", it / 3.6) }
        current.extras?.windDirectionDeg?.let { cur.put("windBearing", it) }
        current.extras?.dewPointC?.let { cur.put("dewPoint", it) }
        current.extras?.pressureHpa?.let { cur.put("pressure", it) }
        current.extras?.visibilityKm?.let { cur.put("visibility", it) }
        current.extras?.cloudCover?.let { cur.put("cloudCover", it / 100.0) }
        current.extras?.uvIndex?.let { cur.put("uvIndex", it) }
        current.extras?.precipitationMm?.let { cur.put("precipIntensity", it) }
        current.chanceOfRain?.let { cur.put("precipProbability", it / 100.0) }
        root.put("currently", cur)

        val hourlyArr = JSONArray()
        snapshot.upcomingHours(now).forEach { h ->
            val o = JSONObject()
            o.put("epoch", h.timeMillis / 1000)
            o.put("icon", pirateIcon(h.condition, h.isDay))
            o.put("temperature", h.tempC)
            h.feelsLikeC?.let { o.put("apparentTemperature", it) }
            o.put("precipProbability", h.chanceOfRain / 100.0)
            h.precipitationMm?.let { o.put("precipIntensity", it) }
            h.windKph?.let { o.put("windSpeed", it / 3.6) }
            h.windGustKph?.let { o.put("windGust", it / 3.6) }
            h.humidity?.let { o.put("humidity", it / 100.0) }
            h.uvIndex?.let { o.put("uvIndex", it) }
            h.cloudCover?.let { o.put("cloudCover", it / 100.0) }
            hourlyArr.put(o)
        }
        root.put("hourly", hourlyArr)

        val dailyArr = JSONArray()
        snapshot.upcomingDays(now).forEach { d ->
            val o = JSONObject()
            o.put("epoch", d.dayMillis / 1000)
            o.put("icon", pirateIcon(d.condition, true))
            o.put("tempHigh", d.highC)
            o.put("tempLow", d.lowC)
            o.put("precipProbability", d.chanceOfRain / 100.0)
            d.precipitationMm?.let { o.put("precipAccumulation", it) }
            d.windMaxKph?.let { o.put("windSpeed", it / 3.6) }
            o.put("sunriseEpoch", (d.sunriseMillis ?: 0L) / 1000)
            o.put("sunsetEpoch", (d.sunsetMillis ?: 0L) / 1000)
            d.uvIndex?.let { o.put("uvIndex", it) }
            dailyArr.put(o)
        }
        root.put("daily", dailyArr)

        val alertsArr = JSONArray()
        snapshot.activeAlerts(now).forEach { a ->
            val o = JSONObject()
            o.put("title", a.headline.ifBlank { a.event })
            o.put("severity", a.severity.name.lowercase())
            o.put("startEpoch", (a.effectiveMillis ?: 0L) / 1000)
            o.put("endEpoch", (a.expiresMillis ?: 0L) / 1000)
            o.put("description", a.description)
            o.put("areas", a.source.orEmpty())
            alertsArr.put(o)
        }
        root.put("alerts", alertsArr)
        return Bundle().apply { putString("json", root.toString()) }
    }

    private fun emptyWeatherJson(): Bundle = Bundle().apply { putString("json", "{}") }

    private fun pirateIcon(condition: WeatherCondition, isDay: Boolean): String = when (condition) {
        WeatherCondition.CLEAR -> if (isDay) "clear-day" else "clear-night"
        WeatherCondition.PARTLY_CLOUDY -> if (isDay) "partly-cloudy-day" else "partly-cloudy-night"
        WeatherCondition.CLOUDY -> "cloudy"
        WeatherCondition.FOG -> "fog"
        WeatherCondition.DRIZZLE -> "drizzle"
        WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> "rain"
        WeatherCondition.SLEET -> "sleet"
        WeatherCondition.SNOW -> "snow"
        WeatherCondition.HAIL -> "hail"
        WeatherCondition.THUNDERSTORM -> "thunderstorm"
        WeatherCondition.UNKNOWN -> "cloudy"
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val app = requireNotNull(context).applicationContext
        val match = MATCHER.match(uri)
        require(match in CURRENT..ALERTS) { "Unknown uri $uri" }
        runBlocking { WeatherRepository.ensureLoaded(app) }
        val table = table(app, match)
        val columns = projection?.toList() ?: table.columns
        val indices = columns.map { name -> table.columns.indexOf(name).also { require(it >= 0) { "Unknown column $name" } } }
        return MatrixCursor(columns.toTypedArray(), table.rows.size).apply {
            table.rows.forEach { row -> addRow(indices.map { row[it] }) }
            setNotificationUri(app.contentResolver, URI)
        }
    }

    private fun table(app: Context, match: Int): SharedTable {
        val now = System.currentTimeMillis()
        val settings = SettingsRepository(app)
        val snapshot = WeatherRepository.state.value.snapshot
        val icons = iconSet(app, settings)
        val shared = SharedWeather(
            now = now,
            zone = WeatherTime.zoneOf(snapshot),
            label = { WeatherFormat.conditionLabel(app, it) },
            iconUri = { condition, isDay -> iconUri(condition, isDay, icons.id) },
            iconTintable = { condition, isDay -> icons.art(condition, isDay).tintable },
        )
        return when (match) {
            CURRENT -> shared.current(
                snapshot?.atTime(now) { WeatherFormat.conditionLabel(app, it) },
                location = DemoMode.name(snapshot?.locationName.orEmpty()),
                source = snapshot?.let { WeatherProviders.byId(it.providerId).displayName }.orEmpty(),
                units = WeatherUnits.from(settings),
            )
            HOURLY -> shared.hourly(snapshot)
            DAILY -> shared.daily(snapshot)
            else -> shared.alerts(snapshot)
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val app = requireNotNull(context).applicationContext
        if (MATCHER.match(uri) != ICON || mode != "r") throw FileNotFoundException("Can't open $uri")
        val (_, name, time) = uri.pathSegments
        val condition = WeatherCondition.entries.firstOrNull { it.key == name } ?: throw FileNotFoundException("Unknown condition $name")
        val art = iconSet(app, SettingsRepository(app)).art(condition, isDay = time != NIGHT)
        val drawable = WeatherIconPacks.drawable(app, art) ?: throw FileNotFoundException("No icon for $name")
        if (art.tintable) drawable.setTint(Color.WHITE)
        val icon = drawable.toBitmap(ICON_PX, ICON_PX)
        return openPipeHelper(uri, ICON_TYPE, null, icon) { output, _, _, _, bitmap ->
            // The reader may close its end early.
            try {
                ParcelFileDescriptor.AutoCloseOutputStream(output).use { bitmap?.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } catch (_: IOException) {
            }
        }
    }

    override fun getType(uri: Uri): String? = when (MATCHER.match(uri)) {
        CURRENT -> "vnd.android.cursor.item/vnd.$AUTHORITY.current"
        HOURLY -> "vnd.android.cursor.dir/vnd.$AUTHORITY.hourly"
        DAILY -> "vnd.android.cursor.dir/vnd.$AUTHORITY.daily"
        ALERTS -> "vnd.android.cursor.dir/vnd.$AUTHORITY.alerts"
        ICON -> ICON_TYPE
        else -> null
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException()

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()

    private fun iconSet(app: Context, settings: SettingsRepository): WeatherIconSet = WeatherIconPacks.resolve(app, settings.getWeatherIconStyle())

    // The style is part of the address so apps that cache images load the new one after it changes.
    private fun iconUri(condition: WeatherCondition, isDay: Boolean, style: String): String =
        URI.buildUpon().appendPath("icon").appendPath(condition.key).appendPath(if (isDay) DAY else NIGHT).appendQueryParameter("style", style).build().toString()

    companion object {
        const val AUTHORITY = "${BuildConfig.APPLICATION_ID}.weather"
        const val PERMISSION = "${BuildConfig.APPLICATION_ID}.permission.READ_WEATHER"
        const val ACTION_UPDATED = "${BuildConfig.APPLICATION_ID}.action.WEATHER_UPDATED"
        val URI: Uri = Uri.parse("content://$AUTHORITY")

        private const val CURRENT = 1
        private const val HOURLY = 2
        private const val DAILY = 3
        private const val ALERTS = 4
        private const val ICON = 5
        private const val DAY = "day"
        private const val NIGHT = "night"
        private const val ICON_PX = 256
        private const val ICON_TYPE = "image/png"

        private val MATCHER = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, "current", CURRENT)
            addURI(AUTHORITY, "hourly", HOURLY)
            addURI(AUTHORITY, "daily", DAILY)
            addURI(AUTHORITY, "alerts", ALERTS)
            addURI(AUTHORITY, "icon/*/*", ICON)
        }
    }
}
