package com.walkerware.climate.ui.components

import androidx.compose.foundation.Image
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import com.walkerware.climate.R
import com.walkerware.climate.weather.WeatherDetailSlot
import com.walkerware.climate.weather.WeatherIconSlot
import com.walkerware.climate.weather.WeatherIconStyle
import com.walkerware.climate.weather.icons.WeatherIconArt
import com.walkerware.climate.weather.icons.WeatherIconPacks
import com.walkerware.climate.weather.icons.WeatherIconSet
import com.walkerware.climate.weather.model.WeatherCondition

val LocalWeatherIconStyle = staticCompositionLocalOf<WeatherIconSet> { WeatherIconStyle.Default }

@Composable
fun WeatherIcon(
    condition: WeatherCondition,
    isDay: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    style: WeatherIconSet = LocalWeatherIconStyle.current,
    contentDescription: String? = null,
) = WeatherArt(style.art(WeatherIconSlot.of(condition, isDay)), tint, modifier, contentDescription)

@Composable
fun WeatherIcon(
    slot: WeatherIconSlot,
    tint: Color,
    modifier: Modifier = Modifier,
    style: WeatherIconSet = LocalWeatherIconStyle.current,
) = WeatherArt(style.art(slot), tint, modifier)

@Composable
fun WeatherDetailIcon(
    slot: WeatherDetailSlot,
    tint: Color,
    modifier: Modifier = Modifier,
    style: WeatherIconSet = LocalWeatherIconStyle.current,
) = WeatherArt(style.art(slot), tint, modifier)

@Composable
private fun WeatherArt(art: WeatherIconArt, tint: Color, modifier: Modifier, contentDescription: String? = null) {
    val painter = artPainter(art)
    if (art.tintable) {
        Icon(painter, contentDescription, tint = tint, modifier = modifier)
    } else {
        Image(painter, contentDescription, modifier = modifier)
    }
}

@Composable
private fun artPainter(art: WeatherIconArt): Painter = when (art) {
    is WeatherIconArt.Resource -> painterResource(art.res)
    is WeatherIconArt.Picture ->
        remember(art) { WeatherIconPacks.bitmap(art)?.let { BitmapPainter(it.asImageBitmap(), filterQuality = FilterQuality.High) } }
            ?: painterResource(R.drawable.rounded_cloud_24)
}
