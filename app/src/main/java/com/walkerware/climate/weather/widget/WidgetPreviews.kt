package com.walkerware.climate.weather.widget

import android.content.Context
import android.text.format.DateFormat
import com.walkerware.climate.R
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.ui.features.weather.atSkyTime
import com.walkerware.climate.weather.WeatherFormat
import com.walkerware.climate.weather.WeatherIconStyle
import com.walkerware.climate.weather.WeatherTime
import com.walkerware.climate.weather.WeatherUnits
import com.walkerware.climate.weather.effects.WeatherEffectSpec
import com.walkerware.climate.weather.icons.WeatherIconArt
import com.walkerware.climate.weather.icons.WeatherIconPacks
import com.walkerware.climate.weather.icons.WeatherIconSet
import com.walkerware.climate.weather.model.WeatherCondition
import com.walkerware.climate.weather.model.WeatherExtras
import com.walkerware.climate.weather.model.WeatherSnapshot
import java.util.Calendar
import java.util.Date
import java.util.Locale

private const val HOUR_MS = 60 * 60_000L
private const val SUNRISE_HOUR = 6f
private const val SUNSET_HOUR = 18.5f

// Made-up weather for the widget picker, drawn by the same code as the live widgets and in the user's units and icon style,
// or Fluent icons when no style has been picked.
internal class WidgetSample(private val context: Context, condition: WeatherCondition, hour: Float, tempC: Double = 21.0, windKph: Double = 12.0) {
    private val midnight = WeatherTime.calendar().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val weather: WidgetWeather

    init {
        val settings = SettingsRepository(context)
        val now = at(hour)
        val snapshot = WeatherSnapshot(
            locationName = "",
            region = "",
            tempC = tempC,
            feelsLikeC = tempC,
            condition = condition,
            conditionText = "",
            isDay = true,
            humidity = null,
            windKph = windKph,
            chanceOfRain = null,
            highC = tempC,
            lowC = tempC,
            hourly = emptyList(),
            alerts = emptyList(),
            updatedAt = now,
            providerId = "",
            extras = WeatherExtras(sunriseMillis = at(SUNRISE_HOUR), sunsetMillis = at(SUNSET_HOUR)),
        ).atSkyTime(now)
        weather = WidgetWeather(
            snapshot = snapshot,
            now = now,
            timeOverride = null,
            units = WeatherUnits.from(settings),
            style = settings.getString(SettingsRepository.KEY_WEATHER_ICON_STYLE)?.let { WeatherIconPacks.resolve(context, it) } ?: WeatherIconStyle.FLUENT_3D,
            effectSpec = WeatherEffectSpec.from(snapshot),
        )
    }

    val style: WeatherIconSet get() = weather.style
    val icon: WeatherIconArt get() = weather.snapshot!!.let { style.art(it.condition, it.isDay) }
    val temperature: String get() = temperature(weather.snapshot!!.tempC)

    fun temperature(celsius: Double): String = WeatherFormat.temperature(celsius, weather.units.temperature)

    fun hours(vararg hours: Pair<Double, WeatherCondition>): List<ForecastItem> {
        val format = WeatherTime.formatter(if (DateFormat.is24HourFormat(context)) "HH:mm" else "ha")
        val first = weather.now - (weather.now - midnight) % HOUR_MS
        return hours.mapIndexed { index, (celsius, condition) ->
            val time = first + index * HOUR_MS
            val isDay = weather.snapshot!!.atSkyTime(time).isDay
            ForecastItem(
                label = if (index == 0) context.getString(R.string.widget_hourly_now) else format.format(Date(time)).lowercase(Locale.getDefault()),
                icon = style.art(condition, isDay),
                primary = temperature(celsius),
            )
        }
    }

    fun days(vararg days: Triple<Double, Double, WeatherCondition>): List<ForecastItem> {
        val format = WeatherTime.formatter("EEE")
        val day = WeatherTime.calendar(midnight)
        return days.mapIndexed { index, (high, low, condition) ->
            if (index > 0) day.add(Calendar.DAY_OF_YEAR, 1)
            ForecastItem(
                label = if (index == 0) context.getString(R.string.weather_detail_today) else format.format(day.time),
                icon = style.art(condition, true),
                primary = temperature(high),
                secondary = temperature(low),
            )
        }
    }

    private fun at(hour: Float): Long = midnight + (hour * HOUR_MS).toLong()
}
