package com.walkerware.climate.weather.icons

import android.content.Context
import androidx.annotation.DrawableRes
import com.walkerware.climate.weather.WeatherDetailSlot
import com.walkerware.climate.weather.WeatherIconSlot
import com.walkerware.climate.weather.model.WeatherCondition
import java.io.File

// tintable art is a single-colour glyph drawn in the surrounding colour; the rest keeps its own colours.
sealed interface WeatherIconArt {
    val tintable: Boolean
    val key: String

    data class Resource(@param:DrawableRes val res: Int, override val tintable: Boolean) : WeatherIconArt {
        override val key: String get() = res.toString()
    }

    data class Picture(val file: File, override val key: String, override val tintable: Boolean) : WeatherIconArt
}

// Either one of the built-in styles or a style from an imported pack.
interface WeatherIconSet {
    val id: String
    val tintable: Boolean

    fun label(context: Context): String

    fun art(slot: WeatherIconSlot): WeatherIconArt

    fun art(slot: WeatherDetailSlot): WeatherIconArt

    fun art(condition: WeatherCondition, isDay: Boolean): WeatherIconArt = art(WeatherIconSlot.of(condition, isDay))
}
