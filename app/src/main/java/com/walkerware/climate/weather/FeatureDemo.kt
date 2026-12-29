package com.walkerware.climate.weather

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.weather.effects.WeatherSimulation
import com.walkerware.climate.weather.widget.WeatherWidgetUpdater
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Feature demo showcase: while enabled, a one-minute alarm advances the
 * simulated-weather preset through [WeatherSimulation.demoPresets] (sunny,
 * rain, heavy rain, snow, clear night) so the newer screensaver and widget
 * features can be previewed on demand. Turning it off simply stops applying
 * a preset; any developer simulate-weather choice is left untouched.
 */
object FeatureDemo {
    private const val ACTION = "com.walker.walkerclimate.FEATURE_DEMO_TICK"
    private const val REQUEST_CODE = 4711
    private const val STEP_MS = 60_000L

    /** Bumped on every step so an active dream recomposes with the new preset. */
    val revision = MutableStateFlow(0)

    fun setEnabled(context: Context, enabled: Boolean) {
        val app = context.applicationContext
        val settings = SettingsRepository(app)
        settings.setFeatureDemoEnabled(enabled)
        if (enabled) {
            settings.setFeatureDemoStep(0)
            revision.value++
            WeatherWidgetUpdater.updateAll(app)
            schedule(app)
        } else {
            revision.value++
            cancel(app)
            WeatherWidgetUpdater.updateAll(app)
        }
    }

    fun advance(context: Context) {
        val app = context.applicationContext
        val settings = SettingsRepository(app)
        if (!settings.isFeatureDemoEnabled()) return
        val next = (settings.getFeatureDemoStep() + 1) % WeatherSimulation.demoPresets.size
        settings.setFeatureDemoStep(next)
        revision.value++
        WeatherWidgetUpdater.updateAll(app)
        schedule(app)
    }

    private fun tickIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(ACTION).setPackage(context.packageName),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun schedule(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val at = System.currentTimeMillis() + STEP_MS
        val pi = tickIntent(context)
        // Inexact alarms get deferred minutes by the app standby bucket; use an
        // exact alarm when permitted (SCHEDULE_EXACT_ALARM is requested at setup).
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && alarm.canScheduleExactAlarms()) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            alarm.set(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun cancel(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(tickIntent(context))
    }
}

class FeatureDemoReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        FeatureDemo.advance(context)
    }
}
