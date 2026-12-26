package com.walkerware.climate.weather.alerts

import androidx.annotation.StringRes
import com.walkerware.climate.R
import com.walkerware.climate.weather.model.AlertSeverity

object AlertText {
    @StringRes
    fun severity(severity: AlertSeverity): Int? = when (severity) {
        AlertSeverity.MINOR -> R.string.alert_severity_minor
        AlertSeverity.MODERATE -> R.string.aqi_moderate
        AlertSeverity.SEVERE -> R.string.alert_severity_severe
        AlertSeverity.EXTREME -> R.string.uv_level_extreme
        AlertSeverity.UNKNOWN -> null
    }
}
