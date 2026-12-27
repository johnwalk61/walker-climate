package com.walkerware.climate

import com.walkerware.climate.weather.notify.QuietTime
import com.walkerware.climate.weather.notify.WeatherNotifications
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.supporter.Supporter
import com.walkerware.climate.ui.theme.SystemFontState
import com.walkerware.climate.utils.CompatibilityMode
import com.walkerware.climate.utils.HapticUtil
import com.walkerware.climate.weather.WeatherRepository
import com.walkerware.climate.weather.share.WeatherSharing
import com.walkerware.climate.weather.widget.WeatherTimeTickReceiver
import com.walkerware.climate.weather.widget.WeatherWidgetUpdater
import com.walkerware.climate.weather.widget.WidgetRedraw
import com.walkerware.climate.weather.work.WeatherScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ClimateApp : Application() {
    companion object {
        lateinit var context: Context
            private set
    }

    // Other apps can reach the content provider before onCreate runs.
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        context = this
    }

    override fun onCreate() {
        super.onCreate()
        // Minute-accurate clock-widget updates while the process lives
        // (system TIME_TICK); the alarm chain covers process death.
        runCatching {
            ContextCompat.registerReceiver(
                this,
                WeatherTimeTickReceiver(),
                IntentFilter(Intent.ACTION_TIME_TICK),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }
        // Self-heal the alarm chain on every process start: if it ever broke
        // (process killed mid-tick, alarm dropped), the next launch/widget
        // update re-anchors it instead of staying dead until reboot/replace.
        runCatching { com.walkerware.climate.weather.widget.WeatherTimeScheduler.schedule(this) }
        SettingsRepository.keepOldDefaults(this)
        SettingsRepository.moveApiKeys(this)
        HapticUtil.initialize(this)
        CompatibilityMode.initialize(this)
        SystemFontState.initialize(this)
        Supporter.initialize(this)
        // Warm the cached snapshot and set up background work off the main thread so the first frames aren't competing with it.
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            WeatherRepository.ensureLoaded(applicationContext)
            WeatherWidgetUpdater.refreshPreview(applicationContext)
            WeatherScheduler.schedule(applicationContext, WeatherRepository.config(applicationContext).refreshIntervalMinutes)
            WeatherNotifications.scheduleSummaries(applicationContext)
            WidgetRedraw.start(applicationContext)
            QuietTime.watch(applicationContext)
            WeatherSharing.watch(applicationContext)
        }
    }
}
