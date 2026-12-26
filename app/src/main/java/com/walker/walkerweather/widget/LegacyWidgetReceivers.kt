package com.walker.walkerweather.widget

import androidx.glance.appwidget.GlanceAppWidget
import com.walkerware.climate.weather.widget.AqiWidget
import com.walkerware.climate.weather.widget.CardWidget
import com.walkerware.climate.weather.widget.DailyWidget
import com.walkerware.climate.weather.widget.HourlyWidget
import com.walkerware.climate.weather.widget.NowcastWidget
import com.walkerware.climate.weather.widget.PillWidget
import com.walkerware.climate.weather.widget.WeatherWidget
import com.walkerware.climate.weather.widget.WeatherWidgetProvider

// Compatibility shims for home-screen widgets placed by legacy Climate v1.53.
// Android binds widgets by provider component name, so these receivers keep
// the exact old class names while delegating to the new widget code. Without
// them the old widgets would be orphaned by the in-place update.
class WalkerWeatherWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

class WalkerWeatherHourlyWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = HourlyWidget()
}

class WalkerWeatherDailyWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = DailyWidget()
}

class WalkerWeatherCardWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = CardWidget()
}

class WalkerWeatherPillWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = PillWidget()
}

class WalkerWeatherNowcastWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = NowcastWidget()
}

class WalkerWeatherAqiWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = AqiWidget()
}

// The legacy standalone animated/lockscreen widgets have no separate new
// equivalents; the standard weather widget (with optional animation via its
// config) takes their place so the placed tiles keep working.
class WalkerWeatherAnimatedWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

class WalkerWeatherLockscreenReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}
