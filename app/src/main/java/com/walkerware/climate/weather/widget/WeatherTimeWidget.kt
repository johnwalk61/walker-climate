package com.walkerware.climate.weather.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.walkerware.climate.ui.theme.SystemFontState
import com.walkerware.climate.weather.scene.LocationScene
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// Skyline scene for the static (non-animated) render, resolved in
// provideGlance before composition (see WeatherTimeWidget.provideGlance).
internal val LocalWidgetSkylineScene = compositionLocalOf<LocationScene?> { null }

// A copy of the standard weather widget with the arrangement flipped:
// clock on the left, temperature on the right, forecast strip below when
// tall. Two variants differ only in their default strip (hourly / daily);
// the widget config screen can still change the strip per placed widget.
class WeatherTimeWidget(
    private val defaultForecast: WidgetForecast = WidgetForecast.HOURLY,
    private val skyline: Boolean = false,
) : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact
    override val previewSizeMode = SizeMode.Responsive(
        setOf(
            DpSize(320.dp, 140.dp),
            DpSize(220.dp, 180.dp),
        ),
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        if (!id.isHostedBy(context, WeatherTimeHourlyWidgetReceiver::class.java) &&
            !id.isHostedBy(context, WeatherTimeDailyForecastWidgetReceiver::class.java) &&
            !id.isHostedBy(context, WeatherTimeHourlySkylineWidgetReceiver::class.java) &&
            !id.isHostedBy(context, WeatherTimeDailySkylineWidgetReceiver::class.java)
        ) return
        WidgetHub.ensureLoaded(context, id)
        // Resolve the skyline scene up front, like the animated path does:
        // resolving it inside the composition (produceState) raced the
        // Glance snapshot, so static skyline widgets rendered without it.
        val resolvedSkyline = if (skyline) {
            val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
            val location = widgetLocation(context, id)
            val snapshot = WidgetHub.weather.value[location.key]?.snapshot
            resolveSkylineScene(context, snapshot)
        } else null
        provideContent {
            GlanceTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalWidgetSkylineScene provides resolvedSkyline,
                ) {
                    WeatherTimeWidgetRoot(defaultForecast, skyline)
                }
            }
        }
    }
}

@Composable
private fun WeatherTimeWidgetRoot(defaultForecast: WidgetForecast, skyline: Boolean = false) {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
    val animated = AnimatedWeatherWidget.isEnabled(context, appWidgetId)
    val weather = if (animated) {
        // Animated widgets must not let the Glance session overwrite the animated
        // document on every flow emission; read the hub snapshot one-shot instead.
        remember(appWidgetId) { WidgetHub.weather.value[widgetLocation(context, glanceId).key] }
    } else {
        rememberWidgetWeather()
    }
    val revision = if (animated) 0 else WidgetHub.revision.collectAsState().value
    val mode = remember(revision) { WidgetConfigStore(context).background(appWidgetId) }
    val forecastSetting = remember(revision) { WidgetConfigStore(context).forecast(appWidgetId) }
    val forecast = if (forecastSetting == WidgetForecast.OFF) defaultForecast else forecastSetting
    val spacing = remember(revision, mode) { resolveSpacing(context, appWidgetId, mode) }
    val current = weather ?: return
    val skylineScene = if (skyline) LocalWidgetSkylineScene.current else null
    val data = remember(current, forecast) { weatherWidgetData(context, current, forecast) }

    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val padding = size.fitSpacing(spacing)
    val textColor = widgetTextColor(mode)
    val shadow = mode.textShadow
    val wide = size.width >= 300.dp

    // Strip gets a generous share, but the hero row always keeps enough
    // height for the big glyphs plus their date/subtitle lines, so nothing
    // overflows into the strip (the lines have real measured height, font
    // scaling included — reserve generously for them).
    val showAttribution = data.attribution.isNotBlank() && size.height >= 110.dp
    val attributionHeight = if (showAttribution) 14.dp else 0.dp
    val attributionGap = if (showAttribution) 6.dp else 0.dp
    val desiredStrip = (size.height * 0.46f).coerceIn(80.dp, 150.dp)
    val maxStrip = (size.height - padding * 2 - 78.dp - attributionHeight - attributionGap).coerceAtLeast(0.dp)
    val stripHeight = if (data.forecast.isNotEmpty()) desiredStrip.coerceAtMost(maxStrip) else 0.dp
    val showStrip = stripHeight >= 60.dp
    val effectiveStrip = if (showStrip) stripHeight else 0.dp
    val stripGap = if (showStrip) padding * 0.25f else 0.dp
    val heroHeight = size.height - padding * 2 - effectiveStrip - stripGap - attributionHeight - attributionGap
    val imageHeight = (heroHeight - if (wide) 40.dp else 48.dp).coerceAtLeast(24.dp)

    val zone = ZoneId.systemDefault()
    val nowInstant = Instant.ofEpochMilli(current.now).atZone(zone)
    val timePattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    val timeLabel = remember(current.now) {
        nowInstant.format(DateTimeFormatter.ofPattern(timePattern, Locale.getDefault()))
    }
    val dateLabel = remember(current.now) {
        nowInstant.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
    }

    val tempMaxW = (size.width.value * 0.40f * density).toInt().coerceAtLeast(1)
    val tempMaxH = (heroHeight.value * 0.70f * density).toInt().coerceAtLeast(1)
    val tempBitmap = remember(data.temperature, tempMaxW, tempMaxH, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.render(context, data.temperature, tempMaxW, tempMaxH, WIDGET_TEXT_ARGB, shadow = shadow, widthAxis = 52, weightAxis = 1)
    }
    val tempHeightDp = (tempBitmap.height / density).dp
    val timeMaxW = (size.width.value * 0.40f * density).toInt().coerceAtLeast(1)
    val timeBitmap = remember(timeLabel, timeMaxW, tempMaxH, shadow, SystemFontState.enabled) {
        WidgetTemperatureRenderer.render(context, timeLabel, timeMaxW, tempMaxH, WIDGET_TEXT_ARGB, shadow = shadow, widthAxis = 52, weightAxis = 1)
    }
    val timeHeightDp = (timeBitmap.height / density).dp
    val iconSize = (heroHeight * 0.60f).coerceIn(36.dp, 72.dp)
    WeatherWidgetUpdater.ConfirmResize()

    WidgetSurface(mode, current, skylineScene = skylineScene) {
        Box(GlanceModifier.fillMaxSize()) {
        Column(
            modifier = GlanceModifier.fillMaxSize().padding(padding),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = GlanceModifier.defaultWeight(),
                    horizontalAlignment = Alignment.Start,
                ) {
                    Image(
                        provider = ImageProvider(timeBitmap),
                        contentDescription = timeLabel,
                        contentScale = ContentScale.Fit,
                        colorFilter = widgetTextTint(mode),
                        modifier = GlanceModifier.size(
                            (timeBitmap.width / density).dp,
                            timeHeightDp,
                        ),
                    )
                    Text(
                        text = dateLabel,
                        style = TextStyle(color = textColor, fontSize = 11.sp),
                    )
                }
                Column(
                    modifier = GlanceModifier.defaultWeight(),
                    horizontalAlignment = Alignment.End,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            provider = data.icon.imageProvider(iconSize),
                            contentDescription = null,
                            colorFilter = if (data.icon.tintable) ColorFilter.tint(textColor) else null,
                            modifier = GlanceModifier.size(iconSize),
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        Image(
                            provider = ImageProvider(tempBitmap),
                            contentDescription = data.temperature,
                            contentScale = ContentScale.Fit,
                            colorFilter = widgetTextTint(mode),
                            modifier = GlanceModifier.size(
                                (tempBitmap.width / density).dp,
                                tempHeightDp,
                            ),
                        )
                    }
                    Text(
                        text = data.subtitle,
                        style = TextStyle(color = textColor, fontSize = 12.sp),
                    )
                }
            }
            if (showStrip) {
                Spacer(GlanceModifier.height(stripGap))
                ForecastRow(
                    items = data.forecast,
                    mode = mode,
                    width = size.width - padding * 2,
                    height = stripHeight,
                    gap = padding * 0.35f,
                    boost = 1.4f,
                    modifier = GlanceModifier.fillMaxWidth().height(stripHeight),
                )
            }
            }
            if (showAttribution) {
                val footerBitmap = remember(data.attribution, density) {
                    WidgetTemperatureRenderer.renderText(
                        context, data.attribution, 9.5f * density * context.widgetFontScale,
                        ((size.width - padding * 2).value * density).toInt().coerceAtLeast(1),
                        android.graphics.Color.argb(170, 255, 255, 255), shadow = false,
                    )
                }
                Box(
                    GlanceModifier.fillMaxSize().padding(bottom = padding * 0.35f),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Image(
                        provider = ImageProvider(footerBitmap),
                        contentDescription = data.attribution,
                        colorFilter = widgetTextTint(mode),
                        modifier = GlanceModifier.height(attributionHeight),
                    )
                }
            }
        }
    }
}

class WeatherTimeHourlyWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = WeatherTimeWidget(WidgetForecast.HOURLY)

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WeatherTimeScheduler.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WeatherTimeScheduler.cancelIfUnused(context)
    }
}

class WeatherTimeDailyForecastWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = WeatherTimeWidget(WidgetForecast.DAILY)

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WeatherTimeScheduler.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WeatherTimeScheduler.cancelIfUnused(context)
    }
}

// Skyline variants: identical to the time widgets above, plus the location
// skyline as a bottom layer in the ambient scenery.
class WeatherTimeHourlySkylineWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = WeatherTimeWidget(WidgetForecast.HOURLY, skyline = true)

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WeatherTimeScheduler.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WeatherTimeScheduler.cancelIfUnused(context)
    }
}

class WeatherTimeDailySkylineWidgetReceiver : WeatherWidgetProvider() {
    override val glanceAppWidget: GlanceAppWidget = WeatherTimeWidget(WidgetForecast.DAILY, skyline = true)

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WeatherTimeScheduler.schedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WeatherTimeScheduler.cancelIfUnused(context)
    }
}

/**
 * Keeps the clock current: Glance widgets only repaint when told to, so a
 * per-minute alarm chain (re-anchored to each minute boundary) updates just
 * these widgets. Exact alarms are preferred (inexact ones can batch minutes
 * late); without the exact-alarm grant we fall back to inexact. A runtime
 * ACTION_TIME_TICK receiver (see WeatherTimeTickReceiver) keeps the clock
 * minute-accurate whenever the app process is alive. In deep Doze the
 * system may still defer ticks — that one is out of our hands.
 */
object WeatherTimeScheduler {
    const val ACTION_TICK = "com.walkerware.climate.WIDGET_TIME_TICK"
    private const val REQUEST_CODE = 9102

    private val receiverClasses = listOf(
        WeatherTimeHourlyWidgetReceiver::class.java,
        WeatherTimeDailyForecastWidgetReceiver::class.java,
        WeatherTimeHourlySkylineWidgetReceiver::class.java,
        WeatherTimeDailySkylineWidgetReceiver::class.java,
    )

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, WeatherTimeReceiver::class.java).setAction(ACTION_TICK)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun hasPlaced(context: Context): Boolean {
        val awm = AppWidgetManager.getInstance(context)
        return receiverClasses.any { awm.getAppWidgetIds(ComponentName(context, it)).isNotEmpty() }
    }

    fun schedule(context: Context) {
        val appContext = context.applicationContext
        if (!hasPlaced(appContext)) {
            cancel(appContext)
            return
        }
        scheduleNext(appContext)
    }

    fun cancelIfUnused(context: Context) {
        if (!hasPlaced(context)) cancel(context)
    }

    fun scheduleNext(context: Context) {
        val appContext = context.applicationContext
        val am = appContext.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val trigger = now - (now % 60_000L) + 60_000L + 250L
        val pi = pendingIntent(appContext)
        // USE_EXACT_ALARM is auto-granted on API 33+; SCHEDULE_EXACT_ALARM needs
        // a manual user grant on Android 14+. canScheduleExactAlarms() covers both.
        val canExact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (canExact) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
            } catch (e: SecurityException) {
                am.set(AlarmManager.RTC_WAKEUP, trigger, pi)
            }
        } else {
            am.set(AlarmManager.RTC_WAKEUP, trigger, pi)
        }
    }

    /** Repaints every placed time widget with its own variant's defaults. */
    suspend fun updateAllPlaced(context: Context) {
        val appContext = context.applicationContext
        val awm = AppWidgetManager.getInstance(appContext)
        val manager = GlanceAppWidgetManager(appContext)
        receiverClasses.forEach { receiver ->
            val widget = widgetFor(receiver)
            awm.getAppWidgetIds(ComponentName(appContext, receiver)).forEach { widgetId ->
                runCatching {
                    if (!AnimatedWeatherWidget.publish(appContext, widgetId)) {
                        widget.update(appContext, manager.getGlanceIdBy(widgetId))
                    }
                }
            }
        }
    }

    fun cancel(context: Context) {
        val am = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(pendingIntent(context.applicationContext))
    }

    /** Widget instance matching each receiver, so a tick repaint keeps the
     *  placed variant's default strip instead of swapping it. */
    fun widgetFor(receiver: Class<*>): WeatherTimeWidget = when (receiver) {
        WeatherTimeDailyForecastWidgetReceiver::class.java -> WeatherTimeWidget(WidgetForecast.DAILY)
        WeatherTimeDailySkylineWidgetReceiver::class.java -> WeatherTimeWidget(WidgetForecast.DAILY, skyline = true)
        WeatherTimeHourlySkylineWidgetReceiver::class.java -> WeatherTimeWidget(WidgetForecast.HOURLY, skyline = true)
        else -> WeatherTimeWidget(WidgetForecast.HOURLY)
    }

    val receivers: List<Class<*>> get() = receiverClasses
}

/** Runtime-registered ACTION_TIME_TICK receiver: the system fires this
 *  every minute while the app process is alive, which is far more punctual
 *  than inexact alarms. The manifest alarm chain covers process death. */
class WeatherTimeTickReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_TIME_TICK) return
        android.util.Log.d("WeatherTimeWidget", "TIME_TICK received")
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WeatherTimeScheduler.updateAllPlaced(context.applicationContext)
            } finally {
                pending.finish()
            }
        }
    }
}

class WeatherTimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            WeatherTimeScheduler.schedule(appContext)
            return
        }
        if (!WeatherTimeScheduler.hasPlaced(appContext)) {
            WeatherTimeScheduler.cancel(appContext)
            return
        }
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                WeatherTimeScheduler.updateAllPlaced(appContext)
            } finally {
                WeatherTimeScheduler.schedule(appContext)
                pending.finish()
            }
        }
    }
}
