package com.walkerware.climate.weather.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.weather.WeatherRepository
import com.walkerware.climate.weather.notify.WeatherNotifications
import com.walkerware.climate.weather.provider.WeatherProviders
import com.walkerware.climate.weather.widget.WeatherWidgetUpdater
import com.walkerware.climate.weather.widget.WidgetRedraw
import java.util.concurrent.TimeUnit

class WeatherRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // A successful refresh redraws the widgets itself.
        if (!WeatherRepository.refresh(applicationContext)) WidgetRedraw.redraw(applicationContext)
        WeatherRepository.state.value.snapshot?.let { WeatherNotifications.checkAll(applicationContext, it) }
        WeatherWidgetUpdater.refreshPlaces(applicationContext, PLACE_MAX_AGE_MS)
        return Result.success()
    }

    private companion object {
        const val PLACE_MAX_AGE_MS = 5 * 60_000L
    }
}

object WeatherScheduler {
    private const val WORK_NAME = "weather_refresh"

    fun schedule(context: Context, intervalMinutes: Int) {
        // Yandex allows 30 requests a day, so its provider sets a longer minimum.
        val provider = WeatherProviders.byId(SettingsRepository(context).getWeatherProvider())
        val minutes = maxOf(intervalMinutes, 15, provider.minRefreshMinutes)
        val request = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(minutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
