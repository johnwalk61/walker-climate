/*
 * Copyright (c) 2026 WalkerWare
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: ScreensaverSettingsUI.kt
 * Description: Settings page for the live wallpaper and the screensaver.
 */

package com.walkerware.climate.ui.features.weather

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.walkerware.climate.R
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.ui.core.cards.IconToggleItem
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import com.walkerware.climate.ui.core.containers.RoundedCardContainer
import kotlin.math.roundToInt
import com.walkerware.climate.utils.HapticUtil
import com.walkerware.climate.weather.FeatureDemo
import com.walkerware.climate.weather.wallpaper.ClimateWallpaperService
import com.walkerware.climate.ui.activities.ScreensaverPreviewActivity
import com.walkerware.climate.weather.TemperatureUnit
import com.walkerware.climate.weather.WeatherUnits

@Composable
internal fun ScreensaverSettingsUI() {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }
    var ambientForecast by remember { mutableStateOf(settings.isAmbientForecastEnabled()) }
    var ambientTimeline by remember { mutableStateOf(settings.isAmbientTimelineEnabled()) }
    var screensaverAutoAnimate by remember { mutableStateOf(settings.isScreensaverAutoAnimateEnabled()) }
    var screensaverDim by remember { mutableStateOf(settings.isScreensaverDimEnabled()) }
    var screensaverAutoBrightness by remember { mutableStateOf(settings.isScreensaverAutoBrightnessEnabled()) }
    var featureDemo by remember { mutableStateOf(settings.isFeatureDemoEnabled()) }
    var screensaverBrightness by remember { mutableStateOf(settings.getScreensaverBrightness()) }
    var screensaverClockScale by remember { mutableStateOf(settings.getScreensaverClockScale()) }
    var screensaverStyle by remember { mutableIntStateOf(settings.getScreensaverStyle()) }
    var seasonalOverlay by remember { mutableStateOf(settings.isSeasonalOverlayEnabled()) }
    var outfitOffset by remember { mutableIntStateOf(settings.getOutfitTempOffsetC()) }
    var funkoTrousers by remember { mutableStateOf(settings.isFunkoTrousers()) }
    val tempUnit = remember(settings) { WeatherUnits.from(settings).temperature }

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        IconToggleItem(
            iconRes = R.drawable.rounded_landscape_24,
            title = stringResource(R.string.wallpaper_set),
            showToggle = false,
            onClick = {
                HapticUtil.performVirtualKeyHaptic(view)
                val preview = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
                    .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, ClimateWallpaperService::class.java))
                runCatching { context.startActivity(preview) }
                    .onFailure { runCatching { context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } }
            },
        )
        var wallpaperEffects by remember { mutableStateOf(settings.isWallpaperEffectsEnabled()) }
        IconToggleItem(
            iconRes = R.drawable.rounded_rainy_24,
            title = stringResource(R.string.wallpaper_effects),
            isChecked = wallpaperEffects,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                wallpaperEffects = it
                settings.setWallpaperEffectsEnabled(it)
            },
        )
        var funkoWallpaper by remember { mutableStateOf(settings.isFunkoWallpaperEnabled()) }
        IconToggleItem(
            iconRes = R.drawable.rounded_heart_smile_24,
            title = stringResource(R.string.funko_wallpaper),
            description = stringResource(R.string.funko_wallpaper_desc),
            isChecked = funkoWallpaper,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                funkoWallpaper = it
                settings.setFunkoWallpaperEnabled(it)
            },
        )
        var wallpaperSmooth by remember { mutableStateOf(settings.isWallpaperSmoothEnabled()) }
        IconToggleItem(
            iconRes = R.drawable.rounded_speed_24,
            title = stringResource(R.string.wallpaper_smooth),
            isChecked = wallpaperSmooth,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                wallpaperSmooth = it
                settings.setWallpaperSmoothEnabled(it)
            },
        )
    }

    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        Text(
            stringResource(R.string.screensaver_style),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp),
        )
        Text(
            stringResource(R.string.screensaver_style_desc),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 16.dp, top = 2.dp, end = 16.dp),
        )
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = screensaverStyle == 0,
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    screensaverStyle = 0
                    settings.setScreensaverStyle(0)
                },
                label = { Text(stringResource(R.string.screensaver_style_classic)) },
            )
            FilterChip(
                selected = screensaverStyle == 1,
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    screensaverStyle = 1
                    settings.setScreensaverStyle(1)
                },
                label = { Text(stringResource(R.string.screensaver_style_big)) },
            )
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_play_arrow_24,
            title = stringResource(R.string.screensaver_preview),
            description = stringResource(R.string.screensaver_preview_desc),
            showToggle = false,
            onClick = {
                HapticUtil.performVirtualKeyHaptic(view)
                runCatching { context.startActivity(Intent(context, ScreensaverPreviewActivity::class.java)) }
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_dashboard_24,
            title = stringResource(R.string.screensaver_show_forecast),
            isChecked = ambientForecast,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                ambientForecast = it
                settings.setAmbientForecastEnabled(it)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_schedule_24,
            title = stringResource(R.string.timeline_mode),
            isChecked = ambientTimeline,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                ambientTimeline = it
                settings.setAmbientTimelineEnabled(it)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_ac_unit_24,
            title = stringResource(R.string.screensaver_seasonal_overlay),
            isChecked = seasonalOverlay,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                seasonalOverlay = it
                settings.setSeasonalOverlayEnabled(it)
            },
        )
        val outfitDelta = if (tempUnit == TemperatureUnit.FAHRENHEIT) {
            (outfitOffset * 9.0 / 5.0).roundToInt()
        } else {
            outfitOffset
        }
        val outfitLabel = when {
            outfitOffset == 0 -> "Normal"
            outfitOffset > 0 -> "Warmer +$outfitDelta\u00b0"
            else -> "Lighter $outfitDelta\u00b0"
        }
        Text(
            stringResource(R.string.outfit_warmth) + " \u00b7 " + outfitLabel,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp),
        )
        Text(
            stringResource(R.string.outfit_warmth_desc),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 16.dp, top = 2.dp, end = 16.dp),
        )
        Slider(
            value = outfitOffset.toFloat(),
            onValueChange = {
                val stepped = it.roundToInt().coerceIn(-5, 5)
                if (stepped != outfitOffset) HapticUtil.performSliderHaptic(view)
                outfitOffset = stepped
                settings.setOutfitTempOffsetC(stepped)
            },
            onValueChangeFinished = { HapticUtil.performLightHaptic(view) },
            valueRange = -5f..5f,
            steps = 9,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceBright)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                stringResource(R.string.outfit_warmth_lighter),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(R.string.outfit_warmth_warmer),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            stringResource(R.string.funko_bottoms),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp),
        )
        Text(
            stringResource(R.string.funko_bottoms_desc),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 16.dp, top = 2.dp, end = 16.dp),
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = !funkoTrousers,
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    funkoTrousers = false
                    settings.setFunkoTrousers(false)
                },
                label = { Text(stringResource(R.string.funko_bottoms_kilt)) },
            )
            FilterChip(
                selected = funkoTrousers,
                onClick = {
                    HapticUtil.performVirtualKeyHaptic(view)
                    funkoTrousers = true
                    settings.setFunkoTrousers(true)
                },
                label = { Text(stringResource(R.string.funko_bottoms_trousers)) },
            )
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_schedule_24,
            title = stringResource(R.string.screensaver_auto_animate),
            isChecked = screensaverAutoAnimate,
            onCheckedChange = {
                HapticUtil.performVirtualKeyHaptic(view)
                screensaverAutoAnimate = it
                settings.setScreensaverAutoAnimateEnabled(it)
            },
        )
        Text(
            stringResource(R.string.screensaver_clock_size) + " · " + (screensaverClockScale * 100).toInt() + "%",
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 16.dp, top = 8.dp),
        )
        Text(
            stringResource(R.string.screensaver_clock_size_desc),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 16.dp, top = 2.dp, end = 16.dp),
        )
        Slider(
            value = screensaverClockScale,
            onValueChange = {
                val stepped = ((it / 0.25f).roundToInt() * 0.25f).coerceIn(1f, 3f)
                if (stepped != screensaverClockScale) HapticUtil.performSliderHaptic(view)
                screensaverClockScale = stepped
                settings.setScreensaverClockScale(stepped)
            },
            onValueChangeFinished = { HapticUtil.performLightHaptic(view) },
            valueRange = 1f..3f,
            steps = 7,
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceBright)
                .padding(horizontal = 20.dp, vertical = 12.dp),
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_bedtime_24,
            title = stringResource(R.string.screensaver_dim_screen),
            isChecked = screensaverDim,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                screensaverDim = checked
                settings.setScreensaverDimEnabled(checked)
            },
        )
        if (screensaverDim) {
            IconToggleItem(
                iconRes = R.drawable.rounded_wb_sunny_24,
                title = stringResource(R.string.screensaver_auto_brightness),
                description = stringResource(R.string.screensaver_auto_brightness_desc),
                isChecked = screensaverAutoBrightness,
                onCheckedChange = { checked ->
                    HapticUtil.performVirtualKeyHaptic(view)
                    screensaverAutoBrightness = checked
                    settings.setScreensaverAutoBrightnessEnabled(checked)
                },
            )
            if (!screensaverAutoBrightness) {
            Text(
                stringResource(R.string.screensaver_brightness) + " · " + (screensaverBrightness * 100).toInt() + "%",
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp),
            )
            Text(
                stringResource(R.string.screensaver_brightness_desc),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 16.dp, top = 2.dp, end = 16.dp),
            )
            Slider(
                value = screensaverBrightness,
                onValueChange = {
                    val stepped = ((it / 0.05f).roundToInt() * 0.05f).coerceIn(0.05f, 0.9f)
                    if (stepped != screensaverBrightness) HapticUtil.performSliderHaptic(view)
                    screensaverBrightness = stepped
                    settings.setScreensaverBrightness(stepped)
                },
                onValueChangeFinished = { HapticUtil.performLightHaptic(view) },
                valueRange = 0.05f..0.9f,
                steps = 16,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceBright)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
            }
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_auto_awesome_24,
            title = stringResource(R.string.screensaver_feature_demo),
            description = stringResource(R.string.screensaver_feature_demo_desc),
            isChecked = featureDemo,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                featureDemo = checked
                FeatureDemo.setEnabled(context, checked)
            },
        )
    }
}
