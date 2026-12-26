package com.walkerware.climate.weather

import androidx.compose.runtime.mutableIntStateOf
import com.walkerware.climate.ClimateApp
import com.walkerware.climate.R
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.weather.localized

// Masks names only where they're shown; lookups and caches keep using the real ones.
object DemoMode {
    private val changes = mutableIntStateOf(0)
    private val numbers = mutableMapOf<String, Int>()

    val enabled: Boolean
        get() {
            changes.intValue
            return SettingsRepository(ClimateApp.context).isDemoModeEnabled()
        }

    fun changed() {
        changes.intValue++
    }

    fun name(real: String): String {
        if (!enabled || real.isBlank()) return real
        val number = synchronized(numbers) { numbers.getOrPut(real.trim().lowercase()) { numbers.size + 1 } }
        return ClimateApp.context.getString(R.string.demo_location_name, number).localized()
    }

    fun region(real: String): String = if (enabled) "" else real
}
