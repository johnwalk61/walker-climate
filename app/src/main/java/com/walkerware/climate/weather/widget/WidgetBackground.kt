package com.walkerware.climate.weather.widget

import android.content.Context
import androidx.annotation.StringRes
import com.walkerware.climate.R
import com.walkerware.climate.utils.DeviceUtils

enum class WidgetBackground(val id: String, @StringRes val labelRes: Int) {
    NONE("none", R.string.widget_bg_none),
    AMBIENT("ambient", R.string.widget_bg_ambient),
    TRANSLUCENT_AMBIENT("translucent_ambient", R.string.widget_bg_ambient_translucent),
    MATERIAL("material", R.string.widget_bg_material),
    BLUR("blur", R.string.widget_bg_blur),
    ;

    // Draws its own surface, so content takes the theme colours rather than white.
    val plated: Boolean get() = this == MATERIAL || this == BLUR

    // Wallpaper shows through (fully, or partly under the translucent ambient
    // artwork), so text needs a shadow to stay readable.
    val textShadow: Boolean get() = this == NONE || this == AMBIENT || this == TRANSLUCENT_AMBIENT

    companion object {
        val available: List<WidgetBackground> get() = entries.filter { it != TRANSLUCENT_AMBIENT && (it != BLUR || DeviceUtils.supportsWidgetBlur) }

        fun fromId(id: String?): WidgetBackground = entries.firstOrNull { it.id == id && (it != BLUR || DeviceUtils.supportsWidgetBlur) } ?: NONE
    }
}

enum class WidgetForecast(val id: String, @StringRes val labelRes: Int) {
    OFF("off", R.string.widget_forecast_off),
    HOURLY("hourly", R.string.widget_forecast_hourly),
    DAILY("daily", R.string.widget_forecast_daily),
    ;

    companion object {
        fun fromId(id: String?): WidgetForecast = entries.firstOrNull { it.id == id } ?: OFF
    }
}

enum class WidgetTheme(val id: String, @StringRes val labelRes: Int) {
    SYSTEM("system", R.string.widget_theme_system),
    LIGHT("light", R.string.widget_theme_light),
    DARK("dark", R.string.widget_theme_dark),
    ;

    companion object {
        fun fromId(id: String?): WidgetTheme = entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

// Each placed widget remembers its own location, background and forecast row.
class WidgetConfigStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("overcast_widget_prefs", Context.MODE_PRIVATE)

    fun background(appWidgetId: Int, default: WidgetBackground = WidgetBackground.NONE): WidgetBackground =
        prefs.getString(key(appWidgetId), null)?.let(WidgetBackground::fromId) ?: default

    fun theme(appWidgetId: Int): WidgetTheme = WidgetTheme.fromId(prefs.getString("theme_$appWidgetId", null))

    fun setTheme(appWidgetId: Int, theme: WidgetTheme) {
        prefs.edit().putString("theme_$appWidgetId", theme.id).apply()
    }

    fun setBackground(appWidgetId: Int, background: WidgetBackground) {
        prefs.edit().putString(key(appWidgetId), background.id).apply()
    }

    fun translucentAlpha(appWidgetId: Int): Float =
        prefs.getFloat("translucent_alpha_$appWidgetId", AMBIENT_TRANSLUCENT_ALPHA).coerceIn(0.3f, 0.9f)

    fun setTranslucentAlpha(appWidgetId: Int, alpha: Float) {
        prefs.edit().putFloat("translucent_alpha_$appWidgetId", alpha.coerceIn(0.3f, 0.9f)).apply()
    }

    fun translucentEnabled(appWidgetId: Int): Boolean =
        prefs.getBoolean("translucent_enabled_$appWidgetId", false)

    fun setTranslucentEnabled(appWidgetId: Int, enabled: Boolean) {
        prefs.edit().putBoolean("translucent_enabled_$appWidgetId", enabled).apply()
    }

    fun forecast(appWidgetId: Int): WidgetForecast = WidgetForecast.fromId(prefs.getString("forecast_$appWidgetId", null))

    fun setForecast(appWidgetId: Int, forecast: WidgetForecast) {
        prefs.edit().putString("forecast_$appWidgetId", forecast.id).apply()
    }

    fun animate(appWidgetId: Int): Boolean = prefs.getBoolean("animate_$appWidgetId", false)

    fun setAnimate(appWidgetId: Int, animate: Boolean) {
        prefs.edit().putBoolean("animate_$appWidgetId", animate).apply()
    }

    fun spacing(appWidgetId: Int): Float? = prefs.getFloat("spacing_$appWidgetId", Float.NaN).takeUnless { it.isNaN() }

    fun setSpacing(appWidgetId: Int, spacing: Float) {
        prefs.edit().putFloat("spacing_$appWidgetId", spacing).apply()
    }

    fun location(appWidgetId: Int): WidgetLocation = WidgetLocation.decode(prefs.getString("location_$appWidgetId", null))

    fun setLocation(appWidgetId: Int, location: WidgetLocation) {
        prefs.edit().putString("location_$appWidgetId", WidgetLocation.encode(location)).apply()
    }

    fun remove(appWidgetId: Int) {
        prefs.edit().remove(key(appWidgetId)).remove("forecast_$appWidgetId").remove("spacing_$appWidgetId").remove("theme_$appWidgetId")
            .remove("translucent_alpha_$appWidgetId").remove("translucent_enabled_$appWidgetId").remove("location_$appWidgetId").remove("animate_$appWidgetId").apply()
    }

    private fun key(appWidgetId: Int) = "background_$appWidgetId"
}
