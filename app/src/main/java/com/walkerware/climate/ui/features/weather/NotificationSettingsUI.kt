/*
 * Copyright (c) 2026 WalkerWare
 * License: MIT License
 *
 * Feature Module: UI Feature - Weather
 * File: NotificationSettingsUI.kt
 * Description: Settings page for summaries and weather alerts.
 */

package com.walkerware.climate.ui.features.weather

import android.Manifest
import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.walkerware.climate.R
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.ui.components.menus.SegmentedDropdownMenuItem
import com.walkerware.climate.ui.core.cards.ConfigPickerItem
import com.walkerware.climate.ui.core.cards.IconToggleItem
import com.walkerware.climate.ui.core.cards.TogglePickerItem
import com.walkerware.climate.ui.core.containers.RoundedCardContainer
import com.walkerware.climate.utils.HapticUtil
import com.walkerware.climate.utils.ShizukuGrants
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.walkerware.climate.weather.WeatherUnits
import com.walkerware.climate.weather.alerts.ConditionKind
import com.walkerware.climate.weather.alerts.ConditionText
import com.walkerware.climate.weather.aqi.AqiProviders
import com.walkerware.climate.weather.aqi.AqiRepository
import com.walkerware.climate.weather.notify.AlertHaptic
import com.walkerware.climate.weather.notify.WeatherNotifications
import java.util.Calendar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NotificationSettingsUI() {
    val context = LocalContext.current
    val view = LocalView.current
    val settings = remember { SettingsRepository(context) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var shizukuInstalled by remember { mutableStateOf(ShizukuGrants.isInstalled(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                shizukuInstalled = ShizukuGrants.isInstalled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (shizukuInstalled) {
            var shizukuBusy by remember { mutableStateOf(false) }
            val shizukuScope = rememberCoroutineScope()
            fun toast(res: Int) {
                Toast.makeText(context, res, Toast.LENGTH_SHORT).show()
            }
            fun shizukuReady(): Boolean = when {
                !ShizukuGrants.isInstalled(context) -> { toast(R.string.shizuku_not_installed); false }
                !ShizukuGrants.isRunning() -> { toast(R.string.shizuku_not_running); false }
                !ShizukuGrants.hasPermission() -> {
                    ShizukuGrants.onAutoSetupDone = {
                        refreshTick++
                        WeatherNotifications.scheduleSummaries(context)
                        toast(R.string.shizuku_setup_done)
                    }
                    ShizukuGrants.requestPermission(context)
                    false
                }
                else -> true
            }
            RoundedCardContainer {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.shizuku_setup_title), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        stringResource(R.string.shizuku_setup_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = {
                            HapticUtil.performUIHaptic(view)
                            if (shizukuReady()) {
                                shizukuScope.launch {
                                    shizukuBusy = true
                                    val result = ShizukuGrants.autoGrantSetup(context)
                                    shizukuBusy = false
                                    toast(if (result.isSuccess) R.string.shizuku_setup_done else R.string.shizuku_setup_failed)
                                    if (result.isSuccess) {
                                        refreshTick++
                                        WeatherNotifications.scheduleSummaries(context)
                                    }
                                }
                            }
                        },
                        enabled = !shizukuBusy,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.shizuku_grant_all)) }
                }
            }
        }
        key(refreshTick) {
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        var summary by remember { mutableStateOf(settings.isMorningSummaryEnabled() && WeatherNotifications.canPost(context)) }
        var summaryHour by remember { mutableIntStateOf(settings.getMorningSummaryHour()) }
        var evening by remember { mutableStateOf(settings.isEveningSummaryEnabled() && WeatherNotifications.canPost(context)) }
        var eveningHour by remember { mutableIntStateOf(settings.getEveningSummaryHour()) }
        var severeAlerts by remember { mutableStateOf(settings.isSevereAlertEnabled() && WeatherNotifications.canPost(context)) }
        var otherAlerts by remember { mutableStateOf(settings.isOtherAlertEnabled() && WeatherNotifications.canPost(context)) }
        var alertHaptics by remember { mutableStateOf(settings.isAlertHapticsEnabled()) }
        var rainAlerts by remember { mutableStateOf(settings.isRainAlertEnabled() && WeatherNotifications.canPost(context)) }
        var skyAlerts by remember { mutableStateOf(settings.isSkyAlertEnabled() && WeatherNotifications.canPost(context)) }
        var pendingToggle by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
        val notificationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                summary = settings.isMorningSummaryEnabled()
                evening = settings.isEveningSummaryEnabled()
                severeAlerts = settings.isSevereAlertEnabled()
                otherAlerts = settings.isOtherAlertEnabled()
                rainAlerts = settings.isRainAlertEnabled()
                skyAlerts = settings.isSkyAlertEnabled()
            }
            pendingToggle?.invoke(granted)
            pendingToggle = null
        }
        fun withPermission(apply: (Boolean) -> Unit) {
            if (WeatherNotifications.canPost(context) || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                apply(true)
            } else {
                pendingToggle = apply
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        TogglePickerItem(
            title = stringResource(R.string.notify_morning_summary),
            iconRes = R.drawable.rounded_notifications_24,
            isChecked = summary,
            onCheckedChange = { checked ->
                val apply: (Boolean) -> Unit = { allowed ->
                    summary = checked && allowed
                    settings.setMorningSummaryEnabled(summary)
                    WeatherNotifications.scheduleSummaries(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
            pickerTitle = stringResource(R.string.notify_summary_time),
            selectedValue = hourLabel(context, summaryHour),
        ) {
            (5..11).forEach { hour ->
                SegmentedDropdownMenuItem(
                    text = { Text(hourLabel(context, hour)) },
                    onClick = {
                        summaryHour = hour
                        settings.setMorningSummaryHour(hour)
                        WeatherNotifications.scheduleSummaries(context)
                    },
                )
            }
        }
        TogglePickerItem(
            title = stringResource(R.string.notify_evening_summary),
            iconRes = R.drawable.rounded_bedtime_24,
            isChecked = evening,
            onCheckedChange = { checked ->
                val apply: (Boolean) -> Unit = { allowed ->
                    evening = checked && allowed
                    settings.setEveningSummaryEnabled(evening)
                    WeatherNotifications.scheduleSummaries(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
            pickerTitle = stringResource(R.string.notify_summary_time),
            selectedValue = hourLabel(context, eveningHour),
        ) {
            (17..22).forEach { hour ->
                SegmentedDropdownMenuItem(
                    text = { Text(hourLabel(context, hour)) },
                    onClick = {
                        eveningHour = hour
                        settings.setEveningSummaryHour(hour)
                        WeatherNotifications.scheduleSummaries(context)
                    },
                )
            }
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_warning_24,
            title = stringResource(R.string.notify_severe_alert),
            isChecked = severeAlerts,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                val apply: (Boolean) -> Unit = { allowed ->
                    severeAlerts = checked && allowed
                    settings.setSevereAlertEnabled(severeAlerts)
                    otherAlerts = settings.isOtherAlertEnabled() && allowed
                    WeatherNotifications.enqueueAlertCheck(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
        )
        if (severeAlerts) {
            IconToggleItem(
                iconRes = R.drawable.rounded_vibration_24,
                title = stringResource(R.string.notify_alert_haptics),
                isChecked = alertHaptics,
                onCheckedChange = { checked ->
                    alertHaptics = checked
                    settings.setAlertHapticsEnabled(checked)
                    if (checked) HapticUtil.vibrate(context, AlertHaptic.SEVERE.effect()) else HapticUtil.performVirtualKeyHaptic(view)
                },
            )
        }
        IconToggleItem(
            iconRes = R.drawable.rounded_info_24,
            title = stringResource(R.string.notify_other_alert),
            isChecked = otherAlerts,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                val apply: (Boolean) -> Unit = { allowed ->
                    otherAlerts = checked && allowed
                    settings.setOtherAlertEnabled(otherAlerts)
                    WeatherNotifications.enqueueAlertCheck(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_rainy_24,
            title = stringResource(R.string.notify_rain_alert),
            isChecked = rainAlerts,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                val apply: (Boolean) -> Unit = { allowed ->
                    rainAlerts = checked && allowed
                    settings.setRainAlertEnabled(rainAlerts)
                    WeatherNotifications.enqueueAlertCheck(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
        )
        IconToggleItem(
            iconRes = R.drawable.rounded_auto_awesome_24,
            title = stringResource(R.string.notify_sky_alert),
            isChecked = skyAlerts,
            onCheckedChange = { checked ->
                HapticUtil.performVirtualKeyHaptic(view)
                val apply: (Boolean) -> Unit = { allowed ->
                    skyAlerts = checked && allowed
                    settings.setSkyAlertEnabled(skyAlerts)
                    WeatherNotifications.enqueueAlertCheck(context)
                }
                if (checked) withPermission(apply) else apply(true)
            },
        )
        val conditionLevels = remember {
            mutableStateMapOf<ConditionKind, Int>().apply {
                if (WeatherNotifications.canPost(context)) ConditionKind.entries.forEach { kind -> settings.getConditionLevel(kind)?.let { put(kind, it) } }
            }
        }
        val alertUnits = WeatherUnits.from(settings)
        val shownKinds = ConditionKind.entries.filter { kind ->
            when (kind) {
                ConditionKind.AIR -> settings.getAqiProvider() != AqiProviders.OFF_ID
                // Pollen is only forecast in Europe.
                ConditionKind.POLLEN -> settings.getAqiProvider() != AqiProviders.OFF_ID &&
                    (kind in conditionLevels || AqiRepository.cached()?.pollen?.isEmpty() != true)
                else -> true
            }
        }
        shownKinds.forEach { kind ->
            ConfigPickerItem(
                title = stringResource(kind.titleRes),
                iconRes = kind.iconRes,
                selectedValue = conditionLevels[kind]?.let { ConditionText.level(context, kind, it, alertUnits) } ?: stringResource(R.string.widget_forecast_off),
                modifier = Modifier.fillMaxWidth(),
            ) {
                (listOf<Int?>(null) + kind.levels).forEach { level ->
                    SegmentedDropdownMenuItem(
                        text = { Text(level?.let { ConditionText.level(context, kind, it, alertUnits) } ?: stringResource(R.string.widget_forecast_off)) },
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            val apply: (Boolean) -> Unit = { allowed ->
                                val chosen = level.takeIf { allowed }
                                if (chosen == null) conditionLevels.remove(kind) else conditionLevels[kind] = chosen
                                settings.setConditionLevel(kind, chosen)
                                WeatherNotifications.enqueueAlertCheck(context)
                            }
                            if (level != null) withPermission(apply) else apply(true)
                        },
                    )
                }
            }
        }
        }
        }
    }
}

private fun hourLabel(context: Context, hour: Int): String {
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
    }
    return DateFormat.getTimeFormat(context).format(time.time)
}
