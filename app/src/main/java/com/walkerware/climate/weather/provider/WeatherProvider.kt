package com.walkerware.climate.weather.provider

import androidx.annotation.StringRes
import com.walkerware.climate.R
import com.walkerware.climate.weather.model.CityResult
import com.walkerware.climate.weather.model.WeatherLocation
import com.walkerware.climate.weather.model.WeatherSnapshot

internal const val MAX_FORECAST_HOURS = 48

interface WeatherProvider {
    val id: String
    val displayName: String
    val requiresApiKey: Boolean
    val signupUrl: String?
    val minRefreshMinutes: Int get() = 0
    @get:StringRes val attributionRes: Int? get() = null
    @get:StringRes val descriptionRes: Int
    @get:StringRes val coverageRes: Int get() = R.string.provider_worldwide
    val hasDailyForecast: Boolean get() = true
    val hasAlerts: Boolean get() = false

    fun covers(location: WeatherLocation): Boolean = true

    suspend fun fetch(location: WeatherLocation, apiKey: String?): WeatherSnapshot

    suspend fun searchCities(query: String, apiKey: String?): List<CityResult>
}

class WeatherProviderException(val reason: Reason, message: String? = null) : Exception(message) {
    enum class Reason { INVALID_KEY, RATE_LIMITED, NETWORK, BAD_RESPONSE }
}

object WeatherProviders {
    val all: List<WeatherProvider> = listOf(
        OpenMeteoProvider(),
        MetNorwayProvider(),
        NwsProvider(),
        ImgwProvider(),
        PirateWeatherProvider(),
        TomorrowIoProvider(),
        VisualCrossingProvider(),
        OpenWeatherMapProvider(),
        WeatherApiProvider(),
        AccuWeatherProvider(),
        WeatherChannelProvider(),
        YandexWeatherProvider(),
    )

    val default: WeatherProvider get() = all.first()

    fun byId(id: String?): WeatherProvider = all.firstOrNull { it.id == id } ?: default

    // Users who set up a WeatherAPI key before other sources existed keep using it until they pick another.
    fun resolve(savedId: String?, apiKey: String?): WeatherProvider =
        if (savedId == null && !apiKey.isNullOrBlank()) byId("weatherapi") else byId(savedId)
}
