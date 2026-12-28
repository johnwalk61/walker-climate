package com.walkerware.climate.ui.activities

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.walkerware.climate.R
import com.walkerware.climate.ui.components.SettingsScaffold
import com.walkerware.climate.ui.components.menus.SegmentedDropdownMenuItem
import com.walkerware.climate.ui.core.cards.ConfigPickerItem
import com.walkerware.climate.ui.core.cards.IconToggleItem
import com.walkerware.climate.ui.core.containers.RoundedCardContainer
import com.walkerware.climate.ui.core.pickers.SegmentedPicker
import com.walkerware.climate.ui.features.weather.LocationsBottomSheet
import com.walkerware.climate.ui.features.weather.rememberLocationPermissionRequest
import com.walkerware.climate.utils.HapticUtil
import com.walkerware.climate.weather.DemoMode
import com.walkerware.climate.weather.location.DeviceLocationSource
import com.walkerware.climate.weather.widget.AnimatedWeatherWidget
import com.walkerware.climate.weather.widget.WeatherWidgetUpdater
import com.walkerware.climate.weather.widget.defaultWidgetSpacing
import com.walkerware.climate.weather.widget.WIDGET_SPACING_MAX
import com.walkerware.climate.weather.widget.WidgetBackground
import com.walkerware.climate.weather.widget.WidgetConfigStore
import com.walkerware.climate.weather.widget.WidgetForecast
import com.walkerware.climate.weather.widget.WidgetLocation
import com.walkerware.climate.weather.widget.WidgetTheme
import com.walkerware.climate.weather.widget.CARD_DEFAULT_BACKGROUND
import com.walkerware.climate.weather.widget.CardWidgetReceiver
import com.walkerware.climate.weather.widget.PillWidgetReceiver
import com.walkerware.climate.weather.widget.WeatherWidgetReceiver
import kotlin.math.roundToInt

class WeatherWidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val appWidgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Backing out must cancel, otherwise the launcher would keep a half-configured widget.
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        // The hourly widget is already a forecast, so only the temperature widget gets the forecast row.
        val providerClass = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider?.className
        val supportsForecast = providerClass == WeatherWidgetReceiver::class.java.name
        val isPill = providerClass == PillWidgetReceiver::class.java.name
        val supportsAnimation = AnimatedWeatherWidget.isSupported && AnimatedWeatherWidget.supports(providerClass)
        val defaultBackground = if (providerClass == CardWidgetReceiver::class.java.name) CARD_DEFAULT_BACKGROUND else WidgetBackground.NONE
        setContent {
            val context = LocalContext.current
            val view = LocalView.current
            val store = remember { WidgetConfigStore(context) }
            var selected by remember { mutableStateOf(store.background(appWidgetId, defaultBackground).let { if (it == WidgetBackground.TRANSLUCENT_AMBIENT) WidgetBackground.AMBIENT else it }) }
            var theme by remember { mutableStateOf(store.theme(appWidgetId)) }
            var forecast by remember { mutableStateOf(store.forecast(appWidgetId)) }
            var spacing by remember { mutableStateOf(store.spacing(appWidgetId)) }
            var location by remember { mutableStateOf(store.location(appWidgetId)) }
            var animate by remember { mutableStateOf(store.animate(appWidgetId)) }
            var translucentAlpha by remember { mutableStateOf(store.translucentAlpha(appWidgetId)) }
            var translucentEnabled by remember { mutableStateOf(store.translucentEnabled(appWidgetId) || store.background(appWidgetId, defaultBackground) == WidgetBackground.TRANSLUCENT_AMBIENT) }
            var pickingPlace by remember { mutableStateOf(false) }
            val requestLocation = rememberLocationPermissionRequest()
            SettingsScaffold(
                title = R.string.widget_config_title,
                onBack = { finish() },
                actions = {
                    IconButton(
                        onClick = {
                            HapticUtil.performVirtualKeyHaptic(view)
                            if (isPill) store.setTheme(appWidgetId, theme) else store.setBackground(appWidgetId, selected)
                            store.setTranslucentAlpha(appWidgetId, translucentAlpha)
                            store.setTranslucentEnabled(appWidgetId, translucentEnabled)
                            if (supportsForecast) store.setForecast(appWidgetId, forecast)
                            spacing?.let { store.setSpacing(appWidgetId, it) }
                            store.setLocation(appWidgetId, location)
                            if (supportsAnimation) store.setAnimate(appWidgetId, animate)
                            WeatherWidgetUpdater.applyConfiguration(context, appWidgetId)
                            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId))
                            finish()
                        },
                        colors = IconButtonDefaults.iconButtonColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.rounded_check_24),
                            contentDescription = stringResource(R.string.action_save),
                        )
                    }
                },
            ) {
                if (pickingPlace) {
                    LocationsBottomSheet(
                        onDismissRequest = { pickingPlace = false },
                        onSelectCurrent = {
                            location = WidgetLocation.Device
                            if (!DeviceLocationSource.hasPermission(context)) requestLocation()
                        },
                        onSelectPlace = { location = WidgetLocation.Place(it) },
                        isSelected = { place ->
                            if (place == null) location == WidgetLocation.Device else (location as? WidgetLocation.Place)?.place?.id == place.id
                        },
                    )
                }
                Column(modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                        ConfigPickerItem(
                            title = stringResource(R.string.widget_config_location),
                            iconRes = R.drawable.rounded_location_on_24,
                            selectedValue = when (val chosen = location) {
                                WidgetLocation.App -> stringResource(R.string.widget_location_app)
                                WidgetLocation.Device -> stringResource(R.string.weather_location_device)
                                is WidgetLocation.Place -> DemoMode.name(chosen.place.name)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            SegmentedDropdownMenuItem(
                                text = { Text(stringResource(R.string.widget_location_app)) },
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    location = WidgetLocation.App
                                },
                            )
                            SegmentedDropdownMenuItem(
                                text = { Text(stringResource(R.string.weather_choose_location)) },
                                onClick = {
                                    HapticUtil.performVirtualKeyHaptic(view)
                                    pickingPlace = true
                                },
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (isPill) {
                        SectionTitle(R.string.widget_config_section_theme)
                        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                            SegmentedPicker(
                                items = WidgetTheme.entries.toList(),
                                selectedItem = theme,
                                onItemSelected = { theme = it },
                                labelProvider = { context.getString(it.labelRes) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (supportsAnimation) AnimateToggle(animate) { animate = it }
                    } else {
                        SectionTitle(R.string.widget_config_section_background)
                        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                            SegmentedPicker(
                                items = WidgetBackground.available,
                                selectedItem = selected,
                                onItemSelected = { selected = it },
                                labelProvider = { context.getString(it.labelRes) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (selected != WidgetBackground.NONE) {
                            Spacer(Modifier.height(16.dp))
                            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                                IconToggleItem(
                                    iconRes = R.drawable.rounded_blur_on_24,
                                    title = stringResource(R.string.widget_config_translucent),
                                    isChecked = translucentEnabled,
                                    onCheckedChange = { checked ->
                                        HapticUtil.performVirtualKeyHaptic(view)
                                        translucentEnabled = checked
                                    },
                                )
                            }
                            if (translucentEnabled) {
                            Spacer(Modifier.height(16.dp))
                            SectionTitle(R.string.widget_config_translucency)
                            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                                Slider(
                                    value = translucentAlpha,
                                    onValueChange = {
                                        val stepped = ((it / 0.05f).roundToInt() * 0.05f).coerceIn(0.3f, 0.9f)
                                        if (stepped != translucentAlpha) HapticUtil.performSliderHaptic(view)
                                        translucentAlpha = stepped
                                    },
                                    onValueChangeFinished = { HapticUtil.performLightHaptic(view) },
                                    valueRange = 0.3f..0.9f,
                                    steps = 11,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceBright)
                                        .padding(horizontal = 20.dp, vertical = 12.dp),
                                )
                            }
                        }
                        }
                        if (supportsForecast) {
                            Spacer(Modifier.height(16.dp))
                            SectionTitle(R.string.widget_config_section_forecast)
                            RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                                SegmentedPicker(
                                    items = WidgetForecast.entries.toList(),
                                    selectedItem = forecast,
                                    onItemSelected = { forecast = it },
                                    labelProvider = { context.getString(it.labelRes) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        if (supportsAnimation && selected != WidgetBackground.BLUR) AnimateToggle(animate) { animate = it }
                        Spacer(Modifier.height(16.dp))
                        SectionTitle(R.string.widget_config_section_spacing)
                        RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
                            Slider(
                                value = spacing ?: defaultWidgetSpacing(selected),
                                onValueChange = {
                                    val stepped = it.roundToInt().toFloat()
                                    if (stepped != (spacing ?: defaultWidgetSpacing(selected))) HapticUtil.performSliderHaptic(view)
                                    spacing = stepped
                                },
                                onValueChangeFinished = { HapticUtil.performLightHaptic(view) },
                                valueRange = 0f..WIDGET_SPACING_MAX,
                                steps = WIDGET_SPACING_MAX.toInt() - 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceBright)
                                    .padding(horizontal = 20.dp, vertical = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimateToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Spacer(Modifier.height(16.dp))
    RoundedCardContainer(spacing = 2.dp, cornerRadius = 24.dp) {
        IconToggleItem(
            iconRes = R.drawable.rounded_animation_24,
            title = stringResource(R.string.widget_config_animate),
            isChecked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun SectionTitle(res: Int) {
    Text(
        text = stringResource(res),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
    )
}
