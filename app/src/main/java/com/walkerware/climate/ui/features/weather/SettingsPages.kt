/*
 * Copyright (c) 2026 WalkerWare
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: SettingsPages.kt
 * Description: The settings categories and the screen that shows one of them.
 */

package com.walkerware.climate.ui.features.weather

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.walkerware.climate.R
import com.walkerware.climate.ui.components.SettingsScaffold
import com.walkerware.climate.ui.core.cards.FeatureCard
import com.walkerware.climate.ui.core.containers.RoundedCardContainer

enum class SettingsPage(@StringRes val titleRes: Int, @DrawableRes val iconRes: Int) {
    LOCATION(R.string.settings_page_location, R.drawable.rounded_location_on_24),
    UNITS(R.string.weather_section_units, R.drawable.rounded_straighten_24),
    DISPLAY(R.string.settings_page_display, R.drawable.rounded_tune_24),
    SECTIONS(R.string.what_to_show_title, R.drawable.rounded_visibility_24),
    NOTIFICATIONS(R.string.settings_page_notifications, R.drawable.rounded_notifications_24),
    SCREENSAVER(R.string.weather_section_screensaver, R.drawable.rounded_tv_24),
    AI(R.string.settings_page_ai, R.drawable.rounded_auto_awesome_24),
    DEVELOPER(R.string.developer_options_title, R.drawable.rounded_code_24),
}

// Spreads the pages over the pastel palette so neighbours never look alike.
private const val COLOR_STEP = 7

@Composable
fun SettingsPageList(developerMode: Boolean, onOpenPage: (SettingsPage) -> Unit, modifier: Modifier = Modifier) {
    RoundedCardContainer(modifier = modifier) {
        SettingsPage.entries.filter { it != SettingsPage.DEVELOPER || developerMode }.forEach { page ->
            FeatureCard(
                title = stringResource(page.titleRes),
                iconRes = page.iconRes,
                onClick = { onOpenPage(page) },
                colorKey = page.ordinal * COLOR_STEP,
            )
        }
    }
}

@Composable
fun SettingsPageScreen(page: SettingsPage, onBack: () -> Unit) {
    SettingsScaffold(title = page.titleRes, onBack = onBack) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (page) {
                SettingsPage.LOCATION -> LocationSettingsUI()
                SettingsPage.UNITS -> UnitSettingsUI()
                SettingsPage.DISPLAY -> DisplaySettingsUI()
                SettingsPage.SECTIONS -> SectionSettingsUI()
                SettingsPage.NOTIFICATIONS -> NotificationSettingsUI()
                SettingsPage.SCREENSAVER -> ScreensaverSettingsUI()
                SettingsPage.AI -> AiSettingsUI()
                SettingsPage.DEVELOPER -> WeatherExperimentsUI()
            }
        }
    }
}

private data class SettingsSearchEntry(@StringRes val titleRes: Int, val page: SettingsPage, val keywords: String = "")

// Individual settings that jump straight to their page when tapped in search.
private val SETTINGS_SEARCH_ITEMS = listOf(
    SettingsSearchEntry(R.string.aqi_provider_title, SettingsPage.LOCATION),
    SettingsSearchEntry(R.string.precise_location_title, SettingsPage.LOCATION),
    SettingsSearchEntry(R.string.radar_provider_title, SettingsPage.LOCATION),
    SettingsSearchEntry(R.string.weather_choose_location, SettingsPage.LOCATION),
    SettingsSearchEntry(R.string.weather_fill_gaps_title, SettingsPage.LOCATION),
    SettingsSearchEntry(R.string.weather_model_title, SettingsPage.LOCATION),
    SettingsSearchEntry(R.string.weather_provider_title, SettingsPage.LOCATION),
    SettingsSearchEntry(R.string.weather_refresh_interval_title, SettingsPage.LOCATION),
    SettingsSearchEntry(R.string.notify_morning_summary, SettingsPage.NOTIFICATIONS),
    SettingsSearchEntry(R.string.notify_evening_summary, SettingsPage.NOTIFICATIONS),
    SettingsSearchEntry(R.string.notify_severe_alert, SettingsPage.NOTIFICATIONS),
    SettingsSearchEntry(R.string.notify_alert_haptics, SettingsPage.NOTIFICATIONS),
    SettingsSearchEntry(R.string.notify_other_alert, SettingsPage.NOTIFICATIONS),
    SettingsSearchEntry(R.string.notify_rain_alert, SettingsPage.NOTIFICATIONS),
    SettingsSearchEntry(R.string.notify_sky_alert, SettingsPage.NOTIFICATIONS),
    SettingsSearchEntry(R.string.shizuku_setup_title, SettingsPage.NOTIFICATIONS, "shizuku permissions grant exact alarm battery install optimisation optimization exempt"),
    SettingsSearchEntry(R.string.weather_section_units, SettingsPage.UNITS, "celsius fahrenheit temperature wind rain pressure measurement"),
    SettingsSearchEntry(R.string.settings_page_notifications, SettingsPage.NOTIFICATIONS, "alerts alarm exact permission permissions grant battery exempt"),
    SettingsSearchEntry(R.string.settings_page_location, SettingsPage.LOCATION, "gps place weather source provider model api data"),
    SettingsSearchEntry(R.string.notify_morning_summary, SettingsPage.NOTIFICATIONS, "morning wake alarm schedule breakfast summary"),
    SettingsSearchEntry(R.string.notify_evening_summary, SettingsPage.NOTIFICATIONS, "evening night bedtime alarm schedule summary"),
    SettingsSearchEntry(R.string.compatibility_mode_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.full_light_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.immersive_mode_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.location_at_top_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.locations_expanded_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.location_visualization_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.reorder_tabs_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.search_engine_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.shaped_details_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.system_font_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.weather_effects_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.weather_haptics_title, SettingsPage.DISPLAY),
    SettingsSearchEntry(R.string.screensaver_auto_animate, SettingsPage.SCREENSAVER),
    SettingsSearchEntry(R.string.screensaver_dim_screen, SettingsPage.SCREENSAVER, "dim brightness dark night"),
    SettingsSearchEntry(R.string.screensaver_auto_brightness, SettingsPage.SCREENSAVER, "light sensor lux ambient room bright dark automatic"),
    SettingsSearchEntry(R.string.screensaver_feature_demo, SettingsPage.SCREENSAVER, "demo showcase cycle sunny rain snow night preview test"),
    SettingsSearchEntry(R.string.screensaver_brightness, SettingsPage.SCREENSAVER, "dim slider percent"),
    SettingsSearchEntry(R.string.screensaver_clock_size, SettingsPage.SCREENSAVER, "time font big bigger clock text size"),
    SettingsSearchEntry(R.string.screensaver_show_forecast, SettingsPage.SCREENSAVER),
    SettingsSearchEntry(R.string.timeline_mode, SettingsPage.SCREENSAVER),
    SettingsSearchEntry(R.string.wallpaper_effects, SettingsPage.SCREENSAVER),
    SettingsSearchEntry(R.string.wallpaper_set, SettingsPage.SCREENSAVER),
    SettingsSearchEntry(R.string.wallpaper_smooth, SettingsPage.SCREENSAVER),
    SettingsSearchEntry(R.string.ai_advanced_title, SettingsPage.AI),
    SettingsSearchEntry(R.string.ai_provider_title, SettingsPage.AI),
    SettingsSearchEntry(R.string.dev_demo_mode_title, SettingsPage.DEVELOPER),
    SettingsSearchEntry(R.string.dev_fetch_scenes_title, SettingsPage.DEVELOPER),
    SettingsSearchEntry(R.string.dev_freeze_api_title, SettingsPage.DEVELOPER),
    SettingsSearchEntry(R.string.dev_reset_welcome_title, SettingsPage.DEVELOPER),
    SettingsSearchEntry(R.string.dev_send_alert_title, SettingsPage.DEVELOPER),
    SettingsSearchEntry(R.string.dev_send_notification, SettingsPage.DEVELOPER),
    SettingsSearchEntry(R.string.dev_simulate_alerts_title, SettingsPage.DEVELOPER),
    SettingsSearchEntry(R.string.dev_simulate_location_title, SettingsPage.DEVELOPER),
    SettingsSearchEntry(R.string.dev_simulate_rain_title, SettingsPage.DEVELOPER),
    SettingsSearchEntry(R.string.dev_simulate_weather_title, SettingsPage.DEVELOPER),
)

@Composable
fun SettingsSearchField(onOpenPage: (SettingsPage) -> Unit, modifier: Modifier = Modifier) {
    var query by remember { mutableStateOf("") }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.settings_search_hint)) },
            leadingIcon = { Icon(painterResource(R.drawable.rounded_search_24), contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (query.isNotBlank()) {
            val matches = (SettingsPage.entries.map { SettingsSearchEntry(it.titleRes, it) } + SETTINGS_SEARCH_ITEMS)
                .filter { entry -> stringResource(entry.titleRes).contains(query, ignoreCase = true) || entry.keywords.contains(query, ignoreCase = true) }
                .distinctBy { it.titleRes to it.page }
                .take(15)
            RoundedCardContainer {
                if (matches.isEmpty()) {
                    Text(
                        stringResource(R.string.settings_search_no_results),
                        modifier = Modifier.padding(16.dp),
                    )
                } else {
                    matches.forEach { entry ->
                        FeatureCard(
                            title = stringResource(entry.titleRes),
                            iconRes = entry.page.iconRes,
                            onClick = {
                                query = ""
                                onOpenPage(entry.page)
                            },
                            colorKey = entry.page.ordinal * COLOR_STEP,
                        )
                    }
                }
            }
        }
    }
}
