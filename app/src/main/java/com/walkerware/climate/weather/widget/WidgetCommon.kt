package com.walkerware.climate.weather.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.ColorFilter
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalGlanceId
import androidx.glance.GlanceId
import androidx.glance.LocalSize
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.unit.ColorProvider
import com.walkerware.climate.R
import com.walkerware.climate.ui.activities.MainActivity
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.weather.effects.WeatherEffectLayer
import com.walkerware.climate.weather.effects.WeatherEffectSpec
import com.walkerware.climate.ui.features.weather.WeatherPalette
import com.walkerware.climate.weather.icons.WeatherIconArt
import com.walkerware.climate.weather.scene.LocationScene
import com.walkerware.climate.weather.icons.WeatherIconPacks

internal val WIDGET_CORNER: Dp = 28.dp

// Glance's Single preview uses the minimum resize bounds, even for a 4x2 picker tile.
// Render common picker sizes with the same layout as the exact-size live widget.
internal val squarePreview = SizeMode.Responsive(setOf(DpSize(110.dp, 110.dp), DpSize(170.dp, 170.dp)))
internal val widePreview = SizeMode.Responsive(
    setOf(DpSize(250.dp, 110.dp), DpSize(320.dp, 140.dp), DpSize(360.dp, 170.dp)),
)

const val WIDGET_SPACING_MAX = 32f

private const val TEXT_DENSITY = 0.9f
private const val MIN_SIZE_SCALE = 0.82f
private const val MAX_FONT_SCALE = 1.1f

fun defaultWidgetSpacing(mode: WidgetBackground): Float = if (mode == WidgetBackground.NONE) 10f else 18f

internal fun DpSize.textScale(reference: DpSize): Float =
    minOf(width / reference.width, height / reference.height).coerceIn(MIN_SIZE_SCALE, 1f) * TEXT_DENSITY

internal val Context.widgetFontScale: Float
    get() = resources.configuration.fontScale.coerceAtMost(MAX_FONT_SCALE)

// Keep enough room for content when a saved spacing is reused after a resize.
internal fun DpSize.fitSpacing(requested: Dp): Dp =
    minOf(requested, width / 4, height / 5).coerceAtLeast(0.dp)

internal fun sidePadding(padding: Dp): Dp = padding * 1.25f

internal fun widgetPadding(mode: WidgetBackground): Dp = defaultWidgetSpacing(mode).dp

internal fun resolveSpacing(context: android.content.Context, appWidgetId: Int, mode: WidgetBackground): Dp =
    (WidgetConfigStore(context).spacing(appWidgetId) ?: defaultWidgetSpacing(mode)).dp

@Composable
internal fun widgetTextColor(mode: WidgetBackground): ColorProvider =
    if (mode.plated) GlanceTheme.colors.onSurface else ColorProvider(Color.White)

// Text is baked into bitmaps in white; Material mode tints them at render time so the launcher picks the
// light or dark onSurface itself instead of whatever theme the app process happened to resolve.
internal const val WIDGET_TEXT_ARGB = android.graphics.Color.WHITE

// Skyline silhouette tint: the secondary glow darkened toward black, so the
// buildings read against the gradient's black bottom edge (palette.base
// alone was the same black the gradient ends at, i.e. invisible).
internal fun skylineSilhouetteTint(palette: WeatherPalette): Int {
    val c = palette.glowSecondary
    val r = (c.red * 0.55f * 255f).toInt().coerceIn(0, 255)
    val g = (c.green * 0.55f * 255f).toInt().coerceIn(0, 255)
    val b = (c.blue * 0.55f * 255f).toInt().coerceIn(0, 255)
    return android.graphics.Color.rgb(r, g, b)
}

@Composable
internal fun widgetTextTint(mode: WidgetBackground): ColorFilter? =
    if (mode.plated) ColorFilter.tint(GlanceTheme.colors.onSurface) else null

internal const val EXTRA_WIDGET_LOCATION = "com.walkerware.climate.extra.WIDGET_LOCATION"

internal fun openAppIntent(context: Context, location: WidgetLocation?): Intent =
    Intent(context, MainActivity::class.java).apply {
        if (location != null && location != WidgetLocation.App) putExtra(EXTRA_WIDGET_LOCATION, location.key)
    }

@Composable
internal fun rememberWidgetWeather(): WidgetWeather? {
    val context = LocalContext.current
    val glanceId = LocalGlanceId.current
    val weather by WidgetHub.weather.collectAsState()
    val revision by WidgetHub.revision.collectAsState()
    val location = remember(revision) { widgetLocation(context, glanceId) }
    return weather[location.key]
}

@Composable
internal fun WidgetSurface(
    mode: WidgetBackground,
    weather: WidgetWeather?,
    skylineScene: LocationScene? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val size = LocalSize.current
    val density = context.resources.displayMetrics.density
    val glanceId = LocalGlanceId.current
    val appWidgetId = remember(glanceId) {
        runCatching { GlanceAppWidgetManager(context).getAppWidgetId(glanceId) }.getOrDefault(-1)
    }
    val translucent = mode == WidgetBackground.TRANSLUCENT_AMBIENT || WidgetConfigStore(context).translucentEnabled(appWidgetId)
    val fadeAlpha = if (translucent) WidgetConfigStore(context).translucentAlpha(appWidgetId) else 1f
    val ambient = if (mode == WidgetBackground.AMBIENT || mode == WidgetBackground.TRANSLUCENT_AMBIENT) {
        remember(weather?.snapshot, weather?.now, weather?.timeOverride, weather?.effectSpec, size, mode, appWidgetId, fadeAlpha, skylineScene) {
            val skylineBmp = skylineScene?.let { scene ->
                // Lifted toward the secondary glow so the silhouette reads
                // against the gradient's black bottom (was palette.base =
                // the same black, so the skyline was invisible).
                val palette = WeatherPalette.from(weather?.snapshot, weather?.now ?: System.currentTimeMillis(), weather?.timeOverride)
                val baseArgb = androidx.core.graphics.ColorUtils.setAlphaComponent(
                    skylineSilhouetteTint(palette),
                    225,
                )
                skylineBitmap(context, scene, (size.width.value * density).toInt().coerceAtLeast(1), baseArgb)
            }
            val rendered = WidgetAmbientRenderer.render(
                weather?.snapshot,
                weather?.now ?: System.currentTimeMillis(),
                weather?.timeOverride,
                weather?.effectSpec ?: WeatherEffectSpec.None,
                (size.width.value * density).toInt(),
                (size.height.value * density).toInt(),
                WIDGET_CORNER.value * density,
                density,
                skyline = skylineBmp,
            ).let { it.faded(fadeAlpha) }
            // Same stamps as the animated path, so accumulation and the demo
            // watermark show whether or not this widget has Animate on.
            val target = if (rendered.isMutable) rendered else rendered.copy(Bitmap.Config.ARGB_8888, true)!!
            val stampCanvas = Canvas(target)
            val stampW = (size.width.value * density).toInt().coerceAtLeast(1)
            val stampH = (size.height.value * density).toInt().coerceAtLeast(1)
            val stampSnow = weather?.effectSpec?.layers?.filterIsInstance<WeatherEffectLayer.Snow>()?.firstOrNull()
            val stampRain = weather?.effectSpec?.layers?.filterIsInstance<WeatherEffectLayer.Rain>()?.firstOrNull()
            val daySeed = (System.currentTimeMillis() / 86_400_000L).toInt()
            if (stampSnow != null) {
                AnimatedWeatherWidget.drawAccumulation(stampCanvas, stampW, stampH, density, snow = true, stampSnow.intensity, appWidgetId * 31 + daySeed)
            } else if (stampRain != null) {
                AnimatedWeatherWidget.drawAccumulation(stampCanvas, stampW, stampH, density, snow = false, stampRain.intensity, appWidgetId * 17 + daySeed)
            }
            if (SettingsRepository(context).isFeatureDemoEnabled()) {
                AnimatedWeatherWidget.drawWatermark(stampCanvas, stampW, stampH, WIDGET_TEXT_ARGB)
            }
            target
        }
    } else {
        null
    }
    val plate = when (mode) {
        WidgetBackground.MATERIAL -> GlanceModifier.background(
            if (translucent) {
                val argb = androidx.core.graphics.ColorUtils.setAlphaComponent(
                    androidx.glance.color.DynamicThemeColorProviders.widgetBackground.getColor(context).toArgb(),
                    (fadeAlpha * 255).toInt(),
                )
                ColorProvider(Color(argb))
            } else {
                GlanceTheme.colors.widgetBackground
            },
        ).cornerRadius(WIDGET_CORNER)
        else -> GlanceModifier
    }
    Box(modifier = plate.fillMaxSize().clickable(actionStartActivity(openAppIntent(context, weather?.location)))) {
        if (mode == WidgetBackground.BLUR) {
            // One UI Home reads the drawable tint on android.R.id.background.
            // Keep it separate from the clickable content and remove it with the blur style.
            val blurViews = RemoteViews(context.packageName, R.layout.widget_blur_surface).apply {
                if (translucent) setFloat(android.R.id.background, "setAlpha", fadeAlpha)
            }
            AndroidRemoteViews(
                remoteViews = blurViews,
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
        if (ambient != null) {
            Image(
                provider = ImageProvider(ambient),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxSize(),
            )
        }
        content()
    }
}

internal fun GlanceId.isHostedBy(context: Context, receiver: Class<*>): Boolean = runCatching {
    val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(this)
    val providerClass = AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId)?.provider?.className
    providerClass == receiver.name || providerClass in LEGACY_HOSTS[receiver.name].orEmpty()
}.getOrDefault(false)

// Legacy Climate v1.53 providers kept alive by shim receivers (same widgets,
// old class names), so placed widgets pass the host check above.
private val LEGACY_HOSTS = mapOf(
    WeatherWidgetReceiver::class.java.name to setOf(
        "com.walker.walkerweather.widget.WalkerWeatherWidgetReceiver",
        "com.walker.walkerweather.widget.WalkerWeatherAnimatedWidgetReceiver",
        "com.walker.walkerweather.widget.WalkerWeatherLockscreenReceiver",
    ),
    HourlyWidgetReceiver::class.java.name to setOf(
        "com.walker.walkerweather.widget.WalkerWeatherHourlyWidgetReceiver",
    ),
    DailyWidgetReceiver::class.java.name to setOf(
        "com.walker.walkerweather.widget.WalkerWeatherDailyWidgetReceiver",
    ),
    CardWidgetReceiver::class.java.name to setOf(
        "com.walker.walkerweather.widget.WalkerWeatherCardWidgetReceiver",
    ),
    PillWidgetReceiver::class.java.name to setOf(
        "com.walker.walkerweather.widget.WalkerWeatherPillWidgetReceiver",
    ),
    NowcastWidgetReceiver::class.java.name to setOf(
        "com.walker.walkerweather.widget.WalkerWeatherNowcastWidgetReceiver",
    ),
    AqiWidgetReceiver::class.java.name to setOf(
        "com.walker.walkerweather.widget.WalkerWeatherAqiWidgetReceiver",
    ),
)

// Sizes are rounded up so that near-identical slots share one bitmap in the RemoteViews.
@Composable
internal fun WeatherIconArt.imageProvider(size: Dp): ImageProvider = when (this) {
    is WeatherIconArt.Resource -> ImageProvider(res)
    is WeatherIconArt.Picture -> {
        val px = size.value * LocalContext.current.resources.displayMetrics.density
        val bucket = ICON_BUCKETS_PX.firstOrNull { it >= px } ?: ICON_BUCKETS_PX.last()
        remember(this, bucket) { WeatherIconPacks.bitmap(this, bucket) }?.let { ImageProvider(it) } ?: ImageProvider(R.drawable.rounded_cloud_24)
    }
}

private val ICON_BUCKETS_PX = listOf(64, 96, 128, 192, WeatherIconPacks.ICON_PX)
