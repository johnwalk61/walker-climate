package com.walkerware.climate.weather.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.glance.color.DynamicThemeColorProviders
import com.walkerware.climate.R
import com.walkerware.climate.weather.icons.WeatherIconArt
import com.walkerware.climate.weather.icons.WeatherIconPacks
import com.walkerware.climate.weather.aqi.AqiCategory
import kotlin.math.ceil
import kotlin.math.min
import java.util.Locale
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.Instant
import android.text.format.DateFormat

internal enum class AnimatedKind(private val receiver: Class<*>, val defaultBackground: WidgetBackground = WidgetBackground.NONE) {
    WEATHER(WeatherWidgetReceiver::class.java),
    HOURLY(HourlyWidgetReceiver::class.java),
    DAILY(DailyWidgetReceiver::class.java),
    CARD(CardWidgetReceiver::class.java, CARD_DEFAULT_BACKGROUND),
    PILL(PillWidgetReceiver::class.java),
    NOWCAST(NowcastWidgetReceiver::class.java),
    AQI(AqiWidgetReceiver::class.java),
    TIME(WeatherTimeHourlyWidgetReceiver::class.java),
    TIME_DAILY(WeatherTimeDailyForecastWidgetReceiver::class.java),
    TIME_SKYLINE(WeatherTimeHourlySkylineWidgetReceiver::class.java),
    TIME_DAILY_SKYLINE(WeatherTimeDailySkylineWidgetReceiver::class.java),
    ;

    companion object {
        fun of(providerClass: String?): AnimatedKind? =
            entries.firstOrNull { it.receiver.name == providerClass } ?: when (providerClass) {
                // Legacy Climate v1.53 widget providers kept alive by shims.
                "com.walker.walkerweather.widget.WalkerWeatherWidgetReceiver",
                "com.walker.walkerweather.widget.WalkerWeatherAnimatedWidgetReceiver",
                "com.walker.walkerweather.widget.WalkerWeatherLockscreenReceiver",
                -> WEATHER
                "com.walker.walkerweather.widget.WalkerWeatherHourlyWidgetReceiver" -> HOURLY
                "com.walker.walkerweather.widget.WalkerWeatherDailyWidgetReceiver" -> DAILY
                "com.walker.walkerweather.widget.WalkerWeatherCardWidgetReceiver" -> CARD
                "com.walker.walkerweather.widget.WalkerWeatherPillWidgetReceiver" -> PILL
                "com.walker.walkerweather.widget.WalkerWeatherNowcastWidgetReceiver" -> NOWCAST
                "com.walker.walkerweather.widget.WalkerWeatherAqiWidgetReceiver" -> AQI
                else -> null
            }
    }
}

internal class TapTarget(val right: Float, val top: Float, val size: Float)

internal class AnimatedScene(
    val mode: WidgetBackground,
    val sprites: List<Sprite>,
    val effects: Boolean = true,
    val refresh: TapTarget? = null,
    // Skyline kinds: ground accumulation must draw in front of the
    // skyline sprite (which is opaque along the bottom edge), or the
    // snow is only visible until the sprite's entrance animation lands.
    val accumulationFront: Boolean = false,
)

internal suspend fun animatedScene(
    context: Context,
    appWidgetId: Int,
    kind: AnimatedKind,
    weather: WidgetWeather,
    size: DpSize,
): AnimatedScene {
    val mode = if (kind == AnimatedKind.PILL) WidgetBackground.NONE else WidgetConfigStore(context).background(appWidgetId, kind.defaultBackground)
    val spacing = if (kind == AnimatedKind.PILL) 0.dp else size.fitSpacing(resolveSpacing(context, appWidgetId, mode))
    val canvas = SpriteBuilder(context, size, mode, spacing)
    when (kind) {
        AnimatedKind.WEATHER -> canvas.weather(weatherWidgetData(context, weather, WidgetConfigStore(context).forecast(appWidgetId)))
        AnimatedKind.HOURLY -> canvas.forecastOnly(hourlyItems(context, weather))
        AnimatedKind.DAILY -> canvas.forecastOnly(dailyItems(context, weather))
        AnimatedKind.CARD -> return AnimatedScene(mode, canvas.sprites, refresh = canvas.card(cardData(context, weather)))
        AnimatedKind.NOWCAST -> canvas.nowcast(nowcastData(context, weather))
        AnimatedKind.AQI -> {
            val aqi = loadAqi(context, WidgetConfigStore(context).location(appWidgetId))
            val category = aqi?.category ?: AqiCategory.UNKNOWN
            val label = context.getString(if (aqi == null) R.string.aqi_error else aqiLabelRes(category))
            canvas.aqi(aqi?.aqi?.toString() ?: "—", label, aqiArgb(category))
        }
        AnimatedKind.PILL -> {
            canvas.pill(weatherWidgetData(context, weather, WidgetForecast.OFF), WidgetConfigStore(context).theme(appWidgetId))
            return AnimatedScene(mode, canvas.sprites, effects = false)
        }
        AnimatedKind.TIME -> {
            val fc = WidgetConfigStore(context).forecast(appWidgetId).takeUnless { it == WidgetForecast.OFF } ?: WidgetForecast.HOURLY
            canvas.time(weatherWidgetData(context, weather, fc), weather.now)
        }
        AnimatedKind.TIME_DAILY -> {
            val fc = WidgetConfigStore(context).forecast(appWidgetId).takeUnless { it == WidgetForecast.OFF } ?: WidgetForecast.DAILY
            canvas.time(weatherWidgetData(context, weather, fc), weather.now)
        }
        AnimatedKind.TIME_SKYLINE -> {
            val fc = WidgetConfigStore(context).forecast(appWidgetId).takeUnless { it == WidgetForecast.OFF } ?: WidgetForecast.HOURLY
            canvas.time(
                weatherWidgetData(context, weather, fc), weather.now,
                skylineScene = resolveSkylineScene(context, weather.snapshot),
                skylineTint = skylineTintOf(context, weather, appWidgetId, mode),
            )
        }
        AnimatedKind.TIME_DAILY_SKYLINE -> {
            val fc = WidgetConfigStore(context).forecast(appWidgetId).takeUnless { it == WidgetForecast.OFF } ?: WidgetForecast.DAILY
            canvas.time(
                weatherWidgetData(context, weather, fc), weather.now,
                skylineScene = resolveSkylineScene(context, weather.snapshot),
                skylineTint = skylineTintOf(context, weather, appWidgetId, mode),
            )
        }
    }
    return AnimatedScene(mode, canvas.sprites, accumulationFront = kind == AnimatedKind.TIME_SKYLINE || kind == AnimatedKind.TIME_DAILY_SKYLINE)
}

private fun skylineTintOf(context: Context, weather: WidgetWeather, appWidgetId: Int, mode: WidgetBackground): Int {
    val palette = com.walkerware.climate.ui.features.weather.WeatherPalette
        .from(weather.snapshot, weather.now)
    // The old tint was palette.base, which equals the gradient's bottom
    // colour, so the silhouette drew black-on-black and vanished. Lift it
    // toward the secondary glow so the skyline reads against the sky.
    val base = skylineSilhouetteTint(palette)
    // Bake the translucency fade into the sprite alpha: the static path
    // fades the whole ambient bitmap, but this sprite is drawn over the
    // scenery and skipped fadeAlpha, so the slider seemed to do nothing.
    val store = WidgetConfigStore(context)
    val fadeAlpha = if (mode == WidgetBackground.TRANSLUCENT_AMBIENT || store.translucentEnabled(appWidgetId)) {
        store.translucentAlpha(appWidgetId)
    } else {
        1f
    }
    val alpha = (225f * fadeAlpha).toInt().coerceIn(0, 255)
    return ColorUtils.setAlphaComponent(base, alpha)
}

private class SpriteBuilder(
    private val context: Context,
    private val size: DpSize,
    private val mode: WidgetBackground,
    private val padding: Dp,
) {
    val sprites = mutableListOf<Sprite>()

    private val density = context.resources.displayMetrics.density
    private val fontScale = context.widgetFontScale
    private val shadow = mode.textShadow
    private val color = if (mode.plated) DynamicThemeColorProviders.onSurface.getColor(context).toArgb() else WIDGET_TEXT_ARGB
    private val muted = ColorUtils.setAlphaComponent(color, 170)
    private val innerWidth = size.width - padding * 2
    private val innerHeight = size.height - padding * 2
    private val left = px(padding)
    private val top = px(padding)
    private val innerPx = px(innerWidth)

    private fun px(dp: Dp): Float = dp.value * density

    private fun add(bitmap: Bitmap, x: Float, y: Float, delay: Float, entrance: Entrance = Entrance.RISE) {
        sprites += Sprite(bitmap, x, y, delay, entrance)
    }

    private fun text(value: String, sizeDp: Float, maxWidth: Float, argb: Int = color) = WidgetTemperatureRenderer.renderText(
        context, value, sizeDp * density, maxWidth.toInt().coerceAtLeast(1), argb, shadow = shadow,
    )

    private fun digits(
        value: String,
        maxWidth: Float,
        maxHeight: Float,
        argb: Int = color,
        widthAxis: Int = 52,
        weightAxis: Int = 1,
        balanceDegree: Boolean = true,
    ) = WidgetTemperatureRenderer.render(
        context, value, maxWidth.toInt().coerceAtLeast(1), maxHeight.toInt().coerceAtLeast(1), argb,
        widthAxis = widthAxis, weightAxis = weightAxis, shadow = shadow, balanceDegree = balanceDegree,
    )

    private fun tinted(source: Bitmap, argb: Int): Bitmap {
        val result = createBitmap(source.width, source.height)
        val paint = Paint().apply { colorFilter = PorterDuffColorFilter(argb, PorterDuff.Mode.SRC_IN) }
        Canvas(result).drawBitmap(source, 0f, 0f, paint)
        return result
    }

    private fun icon(art: WeatherIconArt, sizePx: Int, argb: Int = color): Bitmap {
        val side = sizePx.coerceAtLeast(1)
        val source = when (art) {
            is WeatherIconArt.Resource -> ContextCompat.getDrawable(context, art.res)?.toBitmap(side, side)
            is WeatherIconArt.Picture -> WeatherIconPacks.bitmap(art, WeatherIconPacks.ICON_PX)
        } ?: ContextCompat.getDrawable(context, R.drawable.rounded_cloud_24)!!.toBitmap(side, side)
        val result = createBitmap(side, side)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (art.tintable) paint.colorFilter = PorterDuffColorFilter(argb, PorterDuff.Mode.SRC_IN)
        Canvas(result).drawBitmap(source, null, Rect(0, 0, side, side), paint)
        return result
    }

    private fun column(stack: List<Bitmap>, centreX: Float, areaTop: Float, areaHeight: Float, spacing: Float, delay: Float) {
        val needed = stack.sumOf { it.height }.toFloat().coerceAtLeast(1f)
        val gaps = spacing * (stack.size - 1)
        val shrink = ((areaHeight - gaps) / needed).coerceIn(0.01f, 1f)
        var y = areaTop + (areaHeight - needed * shrink - gaps) / 2
        stack.forEach { original ->
            val bitmap = if (shrink < 1f) {
                Bitmap.createScaledBitmap(
                    original,
                    (original.width * shrink).toInt().coerceAtLeast(1),
                    (original.height * shrink).toInt().coerceAtLeast(1),
                    true,
                )
            } else original
            add(bitmap, centreX - bitmap.width / 2f, y, delay)
            y += bitmap.height + spacing
        }
    }

    private fun message(value: String, sizeDp: Float) {
        val bitmap = text(value, sizeDp, innerPx)
        add(bitmap, left + (innerPx - bitmap.width) / 2, top + (px(innerHeight) - bitmap.height) / 2, 0f)
    }

    private fun forecast(items: List<ForecastItem>, areaTop: Float, height: Dp, startDelay: Float) {
        val hasSecondary = items.any { it.secondary != null }
        val scale = DpSize(innerWidth, height).textScale(DpSize(320.dp, 120.dp))
        val count = (innerWidth.value / 56f).toInt().coerceAtLeast(2).coerceAtMost(items.size)
        val columnPx = innerPx / count
        val iconPx = (px((height * if (hasSecondary) 0.28f else 0.32f).coerceIn(18.dp, 40.dp)) * scale).toInt()
        val tempPx = px((height * 0.2f).coerceIn(16.dp, 34.dp)) * scale
        val labelSize = ((height.value * 0.13f).coerceIn(10f, 14f) * scale).coerceAtLeast(9f) * fontScale
        items.take(count).forEachIndexed { index, item ->
            val stack = listOfNotNull(
                text(item.label, labelSize, columnPx),
                icon(item.icon, iconPx),
                digits(item.primary, columnPx * 0.8f, tempPx, widthAxis = 60, weightAxis = 300),
                item.secondary?.let { digits(it, columnPx * 0.8f, tempPx * 0.8f, muted, widthAxis = 60, weightAxis = 300) },
            )
            column(stack, left + columnPx * (index + 0.5f), areaTop, px(height), 3f * density, startDelay + index * 0.07f)
        }
    }

    fun forecastOnly(items: List<ForecastItem>) {
        if (items.isEmpty()) {
            message(context.getString(R.string.widget_weather_empty), 14f * size.textScale(DpSize(250.dp, 110.dp)) * fontScale)
        } else {
            forecast(items, top, innerHeight, 0f)
        }
    }

    fun weather(data: WeatherWidgetData) {
        val sectionGap = padding * 0.5f
        val showForecast = data.forecast.isNotEmpty() && innerHeight - sectionGap >= 88.dp
        val forecastHeight = if (showForecast) (size.height * 0.36f).coerceIn(56.dp, 120.dp) else 0.dp
        val showAttribution = data.attribution.isNotBlank() && innerHeight >= 110.dp
        val attributionHeight = if (showAttribution) 14.dp else 0.dp
        val attributionGap = if (showAttribution) 6.dp else 0.dp
        val topHeight = innerHeight - forecastHeight - if (showForecast) sectionGap else 0.dp - attributionHeight - attributionGap
        val textScale = size.textScale(DpSize(220.dp, 180.dp))
        val topPx = px(topHeight)
        val gapPx = 8f * density
        if (useInlineWeather(innerWidth, topHeight)) {
            val temperature = digits(
                data.temperature, innerPx * 0.36f * textScale,
                px(minOf(topHeight * 0.86f, innerWidth * 0.26f)) * textScale,
            )
            val iconPx = if (innerWidth >= 190.dp) (px((topHeight * 0.4f).coerceIn(18.dp, 40.dp)) * textScale).toInt() else 0
            val labelSize = minOf((innerWidth.value * 0.085f).coerceIn(12f, 22f) * textScale * fontScale, topHeight.value * 0.45f)
            val label = text(data.subtitle, labelSize, innerPx - temperature.width - iconPx - gapPx * 3)
            val total = temperature.width + gapPx + (if (iconPx > 0) iconPx + gapPx else 0f) + label.width
            var x = left + (innerPx - total) / 2
            fun centred(bitmap: Bitmap) = top + (topPx - bitmap.height) / 2
            add(temperature, x, centred(temperature), 0f)
            x += temperature.width + gapPx
            if (iconPx > 0) {
                val art = icon(data.icon, iconPx)
                add(art, x, centred(art), 0.15f, Entrance.POP)
                x += iconPx + gapPx
            }
            add(label, x, centred(label), 0.25f)
        } else {
            val showSubtitle = topHeight >= 72.dp
            val subtitleHeight = if (showSubtitle) (topHeight * 0.2f).coerceIn(24.dp, 34.dp) * textScale else 0.dp
            val subtitlePx = px(subtitleHeight)
            val areaPx = topPx - subtitlePx - if (showSubtitle) px(sectionGap) else 0f
            val temperature = digits(data.temperature, innerPx * 0.9f, areaPx * 0.92f)
            add(temperature, left + (innerPx - temperature.width) / 2, top + (areaPx - temperature.height) / 2, 0f)
            if (showSubtitle) {
                val iconPx = (subtitlePx * 0.7f).toInt().coerceAtLeast(1)
                val art = icon(data.icon, iconPx)
                val label = text(data.subtitle, (subtitleHeight.value * 0.5f).coerceIn(10f, 15f) * fontScale, innerPx - iconPx - gapPx)
                val x = left + (innerPx - iconPx - gapPx - label.width) / 2
                val rowTop = top + topPx - subtitlePx
                add(art, x, rowTop + (subtitlePx - iconPx) / 2, 0.15f, Entrance.POP)
                add(label, x + iconPx + gapPx, rowTop + (subtitlePx - label.height) / 2, 0.25f)
            }
        }
        if (showForecast) forecast(data.forecast, top + topPx + px(sectionGap), forecastHeight, 0.35f)
        if (showAttribution) {
            val footer = text(data.attribution, 9.5f * fontScale, innerPx, muted)
            add(footer, left + (innerPx - footer.width) / 2, top + px(innerHeight) - footer.height, 0.45f)
        }
    }

    fun card(data: CardData): TapTarget {
        val textScale = size.textScale(DpSize(360.dp, 210.dp))
        val secondary = if (mode.plated) {
            DynamicThemeColorProviders.onSurfaceVariant.getColor(context).toArgb()
        } else {
            ColorUtils.setAlphaComponent(color, 190)
        }
        val showHourly = innerHeight.value >= 120f && data.hours.isNotEmpty()
        val side = sidePadding(padding)
        val left = px(side)
        val innerWidth = size.width - side * 2
        val innerPx = px(innerWidth)
        val showSideArt = innerWidth.value >= 210f
        val headerHeight = (innerHeight * 0.15f).coerceIn(18.dp, 28.dp)
        val hourlyHeight = if (showHourly) (innerHeight * 0.38f).coerceIn(44.dp, 100.dp) else 0.dp
        val gap = (innerHeight * 0.03f).coerceIn(2.dp, 8.dp)
        val hourlyGap = if (showHourly) gap + 6.dp else 0.dp
        val midHeight = (innerHeight - headerHeight - hourlyHeight - gap - hourlyGap).coerceAtLeast(24.dp)
        val headerPx = px(headerHeight)

        val locationSize = (headerHeight.value * 0.66f * textScale).coerceIn(11f, 16f) * fontScale
        val location = text(data.location, locationSize, innerPx - headerPx - 8f * density, secondary)
        add(location, left, top + (headerPx - location.height) / 2, 0f)
        val inset = 2f * density
        val refresh = ContextCompat.getDrawable(context, R.drawable.rounded_refresh_24)!!
            .toBitmap((headerPx - inset * 2).toInt().coerceAtLeast(1), (headerPx - inset * 2).toInt().coerceAtLeast(1))
        add(tinted(refresh, if (mode.plated) secondary else color), left + innerPx - headerPx + inset, top + inset, 0.1f, Entrance.POP)

        val midTop = top + headerPx + px(gap)
        val midPx = px(midHeight)
        val tempHeight = (midHeight * (if (data.highLow.isNotEmpty()) 0.64f else 0.9f) * textScale).coerceAtLeast(20.dp)
        val tempWidth = innerPx * if (showSideArt) 0.52f else 0.9f
        val temperature = digits(data.temperature, tempWidth, px(tempHeight), widthAxis = 100, weightAxis = 400, balanceDegree = false)
        val subSize = (midHeight.value * 0.2f * textScale).coerceIn(10f, 14f)
        val highLow = data.highLow.takeIf { it.isNotEmpty() }?.let { text(it, subSize * fontScale, tempWidth, secondary) }
        var y = midTop + (midPx - temperature.height - (highLow?.let { it.height + 2f * density } ?: 0f)) / 2
        add(temperature, left, y, 0.1f)
        y += temperature.height + 2f * density
        highLow?.let { add(it, left, y, 0.2f) }

        if (showSideArt) {
            val artPx = px(((midHeight - (subSize + 6).dp) * textScale).coerceIn(24.dp, 64.dp)).toInt()
            val art = icon(data.icon, artPx)
            val condition = data.condition.takeIf { it.isNotEmpty() }?.let { text(it, subSize * fontScale, innerPx * 0.4f, secondary) }
            val columnWidth = maxOf(artPx, condition?.width ?: 0)
            val centre = left + innerPx - columnWidth / 2f
            var artTop = midTop + (midPx - artPx - (condition?.let { it.height + 2f * density } ?: 0f)) / 2
            add(art, centre - artPx / 2f, artTop, 0.2f, Entrance.POP)
            artTop += artPx + 2f * density
            condition?.let { add(it, centre - it.width / 2f, artTop, 0.3f) }
        }

        if (showHourly) {
            val count = (innerWidth.value / 50f).toInt().coerceIn(1, data.hours.size)
            val columnPx = innerPx / count
            val tempPx = px((hourlyHeight * 0.22f * textScale).coerceIn(9.dp, 16.dp))
            val iconPx = px((hourlyHeight * 0.34f * textScale).coerceIn(14.dp, 30.dp)).toInt()
            val labelSize = (hourlyHeight.value * 0.2f * textScale).coerceIn(9f, 12f) * fontScale
            val stripTop = midTop + midPx + px(hourlyGap)
            val stacks = data.hours.take(count).map { item ->
                listOf(
                    digits(item.primary, columnPx * 0.9f, tempPx, widthAxis = 100, weightAxis = 400),
                    icon(item.icon, iconPx),
                    text(item.label, labelSize, columnPx, secondary),
                )
            }
            val content = stacks.maxOf { stack -> stack.maxOf { it.width } }.toFloat()
            val step = if (count > 1) (innerPx - content) / (count - 1) else 0f
            stacks.forEachIndexed { index, stack ->
                val centre = if (count > 1) left + content / 2 + step * index else left + innerPx / 2
                column(stack, centre, stripTop, px(hourlyHeight), 4f * density, 0.35f + index * 0.07f)
            }
        }
        return TapTarget(left, top, headerPx)
    }

    fun nowcast(data: NowcastData) {
        val side = sidePadding(padding)
        val left = px(side)
        val innerPx = px(size.width - side * 2)
        val textSize = 15f * size.textScale(DpSize(300.dp, 150.dp)) * fontScale
        val label = text(data.message, textSize, innerPx)
        if (data.slots.isEmpty()) {
            add(label, left, top + (px(innerHeight) - label.height) / 2, 0f)
            return
        }
        add(label, left, top, 0f)
        val barsTop = top + label.height + 10f * density
        val barsHeight = (top + px(innerHeight) - barsTop).toInt()
        if (barsHeight < 1) return
        val width = innerPx.toInt().coerceAtLeast(1)
        val barColor = if (mode.plated) DynamicThemeColorProviders.primary.getColor(context).toArgb() else color
        val bars = tinted(rainBars(data.slots, width, barsHeight), barColor)
        val gap = width * 0.03f
        val barWidth = (width - gap * (data.slots.size - 1)) / data.slots.size
        repeat(data.slots.size) { index ->
            val x = (index * (barWidth + gap)).toInt().coerceIn(0, width - 1)
            val slice = ceil(barWidth).toInt().coerceIn(1, width - x)
            add(Bitmap.createBitmap(bars, x, 0, slice, barsHeight), left + x, barsTop, 0.2f + index * 0.04f, Entrance.GROW)
        }
    }

    fun aqi(number: String, label: String, numberColor: Int) {
        val labelSize = 13f * size.textScale(DpSize(170.dp, 170.dp)) * fontScale
        val caption = text(label, labelSize, innerPx)
        val areaHeight = px(innerHeight) - caption.height - 6f * density
        val value = digits(number, innerPx * 0.84f, areaHeight, numberColor)
        add(value, left + (innerPx - value.width) / 2, top + (areaHeight - value.height) / 2, 0f, Entrance.POP)
        add(caption, left + (innerPx - caption.width) / 2, top + areaHeight + 6f * density, 0.2f)
    }

    fun time(
        data: WeatherWidgetData,
        nowMillis: Long,
        skylineScene: com.walkerware.climate.weather.scene.LocationScene? = null,
        skylineTint: Int = 0,
    ) {
        // Skyline variants: location silhouette along the bottom, under the
        // content sprites (drawn over the animated gradient, muted by tint).
        if (skylineScene != null) {
            val bmp = skylineBitmap(context, skylineScene, px(size.width).toInt().coerceAtLeast(1), skylineTint)
            if (bmp != null) {
                add(bmp, 0f, px(size.height) - bmp.height, 0f)
            }
        }
        // Forecast-column style hero (mirrors forecastOnly, whose documents animate on
        // hosts that render the previous hero-digit layout as stills): time + date on
        // the left, temperature/condition on the right, forecast strip below.
        val wide = size.width >= 300.dp
        val showAttribution = data.attribution.isNotBlank() && innerHeight >= 110.dp
        val attributionHeight = if (showAttribution) 14.dp else 0.dp
        val attributionGap = if (showAttribution) 6.dp else 0.dp
        val desiredStrip = (size.height * 0.46f).coerceIn(80.dp, 150.dp)
        val maxStrip = (size.height - padding * 2 - 78.dp - attributionHeight - attributionGap).coerceAtLeast(0.dp)
        val stripHeight = if (data.forecast.isNotEmpty()) desiredStrip.coerceAtMost(maxStrip) else 0.dp
        val showStrip = stripHeight >= 60.dp
        val effectiveStrip = if (showStrip) stripHeight else 0.dp
        val stripGap = if (showStrip) padding * 0.25f else 0.dp
        val heroHeight = size.height - padding * 2 - effectiveStrip - stripGap - attributionHeight - attributionGap
        val zone = ZoneId.systemDefault()
        val nowInstant = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val timePattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
        val timeLabel = nowInstant.format(DateTimeFormatter.ofPattern(timePattern, Locale.getDefault()))
        val dateLabel = nowInstant.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
        val heroPx = px(heroHeight)
        val leftColW = innerPx * 0.44f
        val rightColW = innerPx * 0.44f
        val timeText = digits(timeLabel, leftColW, px(heroHeight * 0.70f), widthAxis = 52, weightAxis = 1)
        val date = text(dateLabel, 11f * fontScale, leftColW)
        val leftEdge = left + px(8.dp)
        var leftY = top + (heroPx - timeText.height - date.height - 4f * density) * 0.06f
        add(timeText, leftEdge, leftY, 0f)
        leftY += timeText.height + 4f * density
        add(date, leftEdge, leftY, 0.05f)
        val temp = digits(data.temperature, rightColW, px(heroHeight * 0.70f), widthAxis = 52, weightAxis = 1)
        val iconBmp = icon(data.icon, px((heroHeight * 0.60f).coerceIn(36.dp, 72.dp)).toInt().coerceAtLeast(1))
        val subtitle = text(data.subtitle, 12f * fontScale, rightColW)
        val rightEdge = left + innerPx - px(8.dp)
        val gap = 6f * density
        val rowW = iconBmp.width + gap + temp.width
        val rowH = maxOf(iconBmp.height, temp.height)
        var rightY = top + (heroPx - rowH - subtitle.height - 5f * density) * 0.06f
        val iconX = rightEdge - rowW
        add(iconBmp, iconX, rightY + (rowH - iconBmp.height) / 2f, 0.15f, Entrance.POP)
        add(temp, iconX + iconBmp.width + gap, rightY + (rowH - temp.height) / 2f, 0.1f)
        rightY += rowH + 5f * density
        add(subtitle, rightEdge - subtitle.width, rightY, 0.25f)
        if (showStrip) forecast(data.forecast, top + heroPx + px(stripGap), stripHeight, 0.35f)
        if (showAttribution) {
            val footer = text(data.attribution, 9.5f * fontScale, innerPx, muted)
            add(footer, left + (innerPx - footer.width) / 2, top + px(innerHeight) - footer.height, 0.45f)
        }
    }

    fun pill(data: WeatherWidgetData, theme: WidgetTheme) {
        val side = min(size.width.value, size.height.value).dp
        val sidePx = px(side)
        val boxLeft = (px(size.width) - sidePx) / 2
        val boxTop = (px(size.height) - sidePx) / 2
        val (container, content) = if (theme == WidgetTheme.SYSTEM) {
            DynamicThemeColorProviders.primaryContainer.getColor(context).toArgb() to
                DynamicThemeColorProviders.onPrimaryContainer.getColor(context).toArgb()
        } else {
            val scheme = forcedScheme(context, theme == WidgetTheme.DARK)
            scheme.primaryContainer.toArgb() to scheme.onPrimaryContainer.toArgb()
        }
        add(tinted(capsule(sidePx.toInt()), container), boxLeft, boxTop, 0f, Entrance.POP)
        val temperature = WidgetTemperatureRenderer.render(
            context, data.temperature, (sidePx * 0.44f).toInt(), (sidePx * 0.24f).toInt(),
            content, widthAxis = 100, weightAxis = 300, shadow = false,
        )
        add(temperature, boxLeft + sidePx * 0.6f - temperature.width / 2f, boxTop + sidePx * 0.424f - temperature.height / 2f, 0.15f)
        add(icon(data.icon, (sidePx * 0.34f).toInt(), content), boxLeft + sidePx * 0.14f, boxTop + sidePx * 0.52f, 0.25f, Entrance.POP)
    }
}
