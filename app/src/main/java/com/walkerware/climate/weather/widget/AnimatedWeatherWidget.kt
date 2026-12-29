@file:Suppress("RestrictedApi", "RestrictedApiAndroidX")

package com.walkerware.climate.weather.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.os.Build
import android.util.Log
import android.util.SizeF
import android.widget.RemoteViews
import androidx.compose.remote.core.operations.layout.managers.BoxLayout
import androidx.compose.remote.creation.CreationDisplayInfo
import androidx.compose.remote.creation.Rc
import androidx.compose.remote.creation.RemoteComposeWriter
import androidx.compose.remote.creation.actions.HostAction
import androidx.compose.remote.creation.modifiers.RecordingModifier
import androidx.compose.remote.creation.profile.RcPlatformProfiles
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.color.DynamicThemeColorProviders
import com.walkerware.climate.weather.effects.WeatherEffectLayer
import com.walkerware.climate.weather.effects.WeatherEffectSpec
import com.walkerware.climate.weather.effects.drawDrop
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

private const val TAG = "AnimatedWidget"
private const val CLICK_ID = 1
private const val MIN_DOCUMENT_VERSION = 6L
private const val DURATION_S = 0.6f
private const val AMBIENT_SCALE = 0.5f
private const val BODY_DURATION_S = 1.3f
private const val DROP_AREA_DP = 700f
private const val DROP_VARIANTS = 4
private const val DROP_STRENGTH = 1.7f * 1.6f
private const val DROP_SPEED_DP = 260f
private const val DROP_SLOW_FACTOR = 0.055f
private const val DROP_SLOWDOWN_S = 0.5f

internal enum class Entrance { RISE, POP, GROW }

private class Scenery(
    val sky: Bitmap,
    val glow: Bitmap?,
    val body: Bitmap?,
    val weather: Bitmap?,
    val bodyX: Float,
    val bodyY: Float,
)

internal class Sprite(val bitmap: Bitmap, val left: Float, val top: Float, val delay: Float, val entrance: Entrance)

private const val REFRESH_ID = 2

object AnimatedWeatherWidget {
    val isSupported: Boolean
        get() = Build.VERSION.SDK_INT >= 36 && RemoteViews.DrawInstructions.getSupportedVersion() >= MIN_DOCUMENT_VERSION

    fun supports(providerClass: String?): Boolean = AnimatedKind.of(providerClass) != null

    private fun kind(context: Context, appWidgetId: Int): AnimatedKind? =
        AnimatedKind.of(AppWidgetManager.getInstance(context)?.getAppWidgetInfo(appWidgetId)?.provider?.className)

    internal fun isEnabled(context: Context, appWidgetId: Int): Boolean {
        if (!isSupported) return false
        val kind = kind(context, appWidgetId) ?: return false
        val store = WidgetConfigStore(context)
        return store.animate(appWidgetId)
    }

    internal suspend fun publish(context: Context, id: GlanceId): Boolean =
        publish(context, GlanceAppWidgetManager(context).getAppWidgetId(id))

    internal suspend fun publish(context: Context, appWidgetId: Int): Boolean {
        if (Build.VERSION.SDK_INT < 36 || !isEnabled(context, appWidgetId)) return false
        return try {
            WidgetHub.ensureLoaded(context, GlanceAppWidgetManager(context).getGlanceIdBy(appWidgetId))
            val location = WidgetConfigStore(context).location(appWidgetId)
            val weather = WidgetHub.weather.value[location.key] ?: return false
            val manager = AppWidgetManager.getInstance(context)
            val kind = kind(context, appWidgetId) ?: return false
            val sizes = sizes(manager, appWidgetId)
            val click = PendingIntent.getActivity(
                context,
                appWidgetId,
                openAppIntent(context, weather.location),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val views = sizes.associateWith { size ->
                val dpSize = DpSize(size.width.dp, size.height.dp)
                val scene = animatedScene(context, appWidgetId, kind, weather, dpSize)
                val document = document(context, appWidgetId, weather, dpSize, scene)
                RemoteViews(RemoteViews.DrawInstructions.Builder(listOf(document)).build()).apply {
                    setOnClickPendingIntent(CLICK_ID, click)
                    if (scene.refresh != null) setOnClickPendingIntent(REFRESH_ID, WidgetRedraw.refreshIntent(context, appWidgetId))
                }
            }
            manager.updateAppWidget(appWidgetId, views.values.singleOrNull() ?: RemoteViews(views))
            Log.d(TAG, "Sent animated widget $appWidgetId, player version ${RemoteViews.DrawInstructions.getSupportedVersion()}")
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Falling back to the static widget", e)
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun sizes(manager: AppWidgetManager, appWidgetId: Int): List<SizeF> {
        val options = manager.getAppWidgetOptions(appWidgetId)
        val exact = if (Build.VERSION.SDK_INT >= 31) {
            options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        } else null
        return exact?.takeIf { it.isNotEmpty() }?.distinct() ?: listOf(
            SizeF(
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).coerceAtLeast(110).toFloat(),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).coerceAtLeast(70).toFloat(),
            ),
        )
    }

    private fun document(context: Context, appWidgetId: Int, weather: WidgetWeather, size: DpSize, scene: AnimatedScene): ByteArray {
        val metrics = context.resources.displayMetrics
        val density = metrics.density
        val mode = scene.mode
        val width = (size.width.value * density).roundToInt().coerceAtLeast(1)
        val height = (size.height.value * density).roundToInt().coerceAtLeast(1)
        val rain = weather.effectSpec.layers.filterIsInstance<WeatherEffectLayer.Rain>().firstOrNull().takeIf { scene.effects }
        val snowLayer = weather.effectSpec.layers.filterIsInstance<WeatherEffectLayer.Snow>().firstOrNull().takeIf { scene.effects }
        val accumulation = snowLayer?.let { accumulationBitmap(width, height, density, snow = true, it.intensity, appWidgetId * 31 + daySeed()) }
            ?: rain?.let { accumulationBitmap(width, height, density, snow = false, it.intensity, appWidgetId * 17 + daySeed()) }
        val dropColor = if (mode.plated) DynamicThemeColorProviders.onSurface.getColor(context).toArgb() else WIDGET_TEXT_ARGB
        val fadeAlpha = if (mode == WidgetBackground.TRANSLUCENT_AMBIENT || WidgetConfigStore(context).translucentEnabled(appWidgetId)) {
            WidgetConfigStore(context).translucentAlpha(appWidgetId)
        } else {
            1f
        }
        val scenery = if (mode == WidgetBackground.AMBIENT || mode == WidgetBackground.TRANSLUCENT_AMBIENT) {
            scenery(context, weather, width, height, fadeAlpha)
        } else {
            null
        }
        val writer = RcPlatformProfiles.WIDGETS_V6.create(CreationDisplayInfo(width, height, metrics.densityDpi), null)
        writer.root {
            writer.startBox(RecordingModifier().fillMaxSize())
            writer.startCanvas(RecordingModifier().fillMaxSize().onClick(HostAction(CLICK_ID)))
            if (mode == WidgetBackground.MATERIAL || mode == WidgetBackground.BLUR) {
                val corner = WIDGET_CORNER.value * density
                val base = DynamicThemeColorProviders.widgetBackground.getColor(context).toArgb()
                val alpha = if (mode == WidgetBackground.BLUR && fadeAlpha >= 1f) 0.55f else fadeAlpha
                val plateColor = if (alpha < 1f) {
                    android.graphics.Color.argb((alpha * 255).roundToInt(), android.graphics.Color.red(base), android.graphics.Color.green(base), android.graphics.Color.blue(base))
                } else {
                    base
                }
                writer.rcPaint.setColor(plateColor).commit()
                writer.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), corner, corner)
            }
            writer.rcPaint.setColor(android.graphics.Color.WHITE).commit()
            scenery?.let { writer.drawScenery(it, width.toFloat(), height.toFloat()) }
            rain?.let { writer.drawRain(it, width.toFloat(), height.toFloat(), density, dropColor, appWidgetId) }
            accumulation?.let {
                writer.rcPaint.setColor(android.graphics.Color.WHITE).setAlpha(1f).commit()
                writer.drawBitmap(it, 0f, 0f, width.toFloat(), height.toFloat(), "")
            }
            scene.sprites.forEach { writer.draw(it, density) }
            writer.endCanvas()
            scene.refresh?.let { writer.tapTarget(it, REFRESH_ID) }
            writer.endBox()
        }
        return writer.encodeToByteArray()
    }

    private fun RemoteComposeWriter.tapTarget(target: TapTarget, id: Int) {
        startBox(RecordingModifier().fillMaxSize().padding(0f, target.top, target.right, 0f), BoxLayout.END, BoxLayout.TOP)
        startBox(RecordingModifier().size(target.size).onClick(HostAction(id)))
        endBox()
        endBox()
    }

    private fun scenery(context: Context, weather: WidgetWeather, width: Int, height: Int, alpha: Float = 1f): Scenery {
        val density = context.resources.displayMetrics.density
        val layers = weather.effectSpec.layers.filterNot { it is WeatherEffectLayer.Rain }
        val (glow, others) = layers.partition { it is WeatherEffectLayer.SunGlow }
        val scaledWidth = (width * AMBIENT_SCALE).toInt().coerceAtLeast(1)
        val scaledHeight = (height * AMBIENT_SCALE).toInt().coerceAtLeast(1)
        fun render(effects: List<WeatherEffectLayer>, sky: Boolean) = WidgetAmbientRenderer.render(
            weather.snapshot,
            weather.now,
            weather.timeOverride,
            WeatherEffectSpec(effects),
            scaledWidth,
            scaledHeight,
            if (sky) WIDGET_CORNER.value * density * AMBIENT_SCALE else 0f,
            density * AMBIENT_SCALE,
            drawSky = sky,
            drawBody = false,
        )
        val body = WidgetAmbientRenderer.body(weather.snapshot, weather.now, scaledWidth, scaledHeight, density * AMBIENT_SCALE)
        return Scenery(
            sky = render(emptyList(), sky = true).faded(alpha),
            glow = glow.takeIf { it.isNotEmpty() }?.let { render(it, sky = false).faded(alpha) },
            body = body?.first?.faded(alpha),
            weather = others.takeIf { it.isNotEmpty() }?.let { render(it, sky = false).faded(alpha) },
            bodyX = (body?.second?.x ?: 0f) / AMBIENT_SCALE,
            bodyY = (body?.second?.y ?: 0f) / AMBIENT_SCALE,
        )
    }

    private fun RemoteComposeWriter.drawScenery(scenery: Scenery, width: Float, height: Float) {
        drawBitmap(scenery.sky, 0f, 0f, width, height, "")
        val progress = progress(0f, BODY_DURATION_S)
        val remaining = floatExpression(1f, progress, Rc.FloatExpression.SUB)
        scenery.glow?.let {
            rcPaint.setAlpha(progress).commit()
            drawBitmap(it, 0f, 0f, width, height, "")
        }
        scenery.body?.let {
            val radius = it.width / 2f / AMBIENT_SCALE
            save()
            translate(
                floatExpression(remaining, width * 0.3f, Rc.FloatExpression.MUL),
                floatExpression(remaining, remaining, Rc.FloatExpression.MUL, height * 0.7f, Rc.FloatExpression.MUL),
            )
            rcPaint.setAlpha(progress).commit()
            drawBitmap(
                it,
                scenery.bodyX - radius,
                scenery.bodyY - radius,
                scenery.bodyX + radius,
                scenery.bodyY + radius,
                "",
            )
            restore()
        }
        rcPaint.setAlpha(1f).commit()
        scenery.weather?.let { drawBitmap(it, 0f, 0f, width, height, "") }
    }

    private fun RemoteComposeWriter.progress(delay: Float, duration: Float = DURATION_S): Float = floatExpression(
        1f,
        1f, Rc.Time.ANIMATION_TIME, delay, Rc.FloatExpression.SUB, duration, Rc.FloatExpression.DIV,
        0f, Rc.FloatExpression.MAX, 1f, Rc.FloatExpression.MIN,
        Rc.FloatExpression.SUB, 3f, Rc.FloatExpression.POW,
        Rc.FloatExpression.SUB,
        Rc.Time.CONTINUOUS_SEC, 0f, Rc.FloatExpression.MUL, Rc.FloatExpression.ADD,
    )

    private fun RemoteComposeWriter.drawRain(
        rain: WeatherEffectLayer.Rain,
        width: Float,
        height: Float,
        density: Float,
        color: Int,
        seed: Int,
    ) {
        val count = (width * height / (density * density) / DROP_AREA_DP * rain.intensity).toInt().coerceIn(8, 60)
        val drops = List(DROP_VARIANTS) { dropBitmap(rain, it / (DROP_VARIANTS - 1f), density, color) }
        val span = height + drops.maxOf { it.height }
        val drift = rain.slant * span
        val random = Random(seed)
        rcPaint.setColor(android.graphics.Color.WHITE).setAlpha(1f).commit()
        val travel = floatExpression(
            Rc.Time.ANIMATION_TIME, DROP_SLOW_FACTOR, Rc.FloatExpression.MUL,
            (1f - DROP_SLOW_FACTOR) * DROP_SLOWDOWN_S,
            1f, 0f, Rc.Time.ANIMATION_TIME, Rc.FloatExpression.SUB, DROP_SLOWDOWN_S, Rc.FloatExpression.DIV,
            Rc.FloatExpression.EXP, Rc.FloatExpression.SUB,
            Rc.FloatExpression.MUL, Rc.FloatExpression.ADD,
        )
        repeat(count) {
            val drop = drops.random(random)
            val x = random.nextFloat() * (width + drift) - drift
            val phase = random.nextFloat() * span
            val speed = DROP_SPEED_DP * density * (0.85f + random.nextFloat() * 0.3f)
            val fall = floatExpression(
                travel, speed, Rc.FloatExpression.MUL, phase, Rc.FloatExpression.ADD,
                span, Rc.FloatExpression.MOD,
            )
            save()
            translate(floatExpression(fall, rain.slant, Rc.FloatExpression.MUL), fall)
            drawBitmap(drop, x, -drop.height.toFloat(), x + drop.width, 0f, "")
            restore()
        }
    }

    private fun dropBitmap(rain: WeatherEffectLayer.Rain, size: Float, density: Float, color: Int): Bitmap {
        val length = (8f + 10f * rain.intensity) * (0.6f + 0.4f * size) * density
        val radius = 1.5f * (0.75f + 0.5f * size) * density
        val lean = rain.slant * length
        val width = ceil(lean + radius * 2).toInt() + 2
        val height = ceil(length + radius).toInt() + 2
        val alpha = ((0.12f + 0.2f * rain.intensity) * (0.6f + 0.4f * size) * DROP_STRENGTH).coerceAtMost(1f)
        val bitmap = createBitmap(width, height)
        CanvasDrawScope().draw(
            Density(density),
            LayoutDirection.Ltr,
            ComposeCanvas(Canvas(bitmap)),
            Size(width.toFloat(), height.toFloat()),
        ) {
            val tail = radius + 1f
            drawDrop(Path(), tail, 1f, tail + lean, 1f + length, radius, alpha)
        }
        val tinted = createBitmap(width, height)
        val paint = Paint().apply { colorFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN) }
        Canvas(tinted).drawBitmap(bitmap, 0f, 0f, paint)
        return tinted
    }

    private fun daySeed(): Int = (System.currentTimeMillis() / 86_400_000L).toInt()

    /** Static ground accumulation along the widget's bottom edge: a bumpy snow mound or a
     *  shallow rain puddle, scaled by the precipitation layer's intensity. Regenerated when
     *  the widget document is rebuilt (and reshaped daily via [daySeed]). */
    private fun accumulationBitmap(width: Int, height: Int, density: Float, snow: Boolean, intensity: Float, seed: Int): Bitmap {
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        val random = Random(seed)
        val base = (if (snow) 5f + 9f * intensity else 3f + 6f * intensity) * density
        val amp = (if (snow) 2.8f else 1.2f) * density
        val step = 22f * density
        val top = android.graphics.Path()
        var x = 0f
        var prevX = 0f
        var prevY = height - base + (random.nextFloat() * 2f - 1f) * amp
        top.moveTo(0f, prevY)
        while (x < width) {
            val nextX = minOf(x + step, width.toFloat())
            val nextY = height - base + (random.nextFloat() * 2f - 1f) * amp
            val midX = (prevX + nextX) / 2f
            val midY = (prevY + nextY) / 2f
            top.quadTo(prevX, prevY, midX, midY)
            prevX = midX
            prevY = midY
            x = nextX
        }
        top.lineTo(width.toFloat(), prevY)
        val mound = android.graphics.Path(top)
        mound.lineTo(width.toFloat(), height.toFloat())
        mound.lineTo(0f, height.toFloat())
        mound.close()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (snow) android.graphics.Color.argb(235, 240, 246, 255) else android.graphics.Color.argb(150, 58, 90, 120)
        }
        canvas.drawPath(mound, fill)
        canvas.save()
        canvas.clipPath(mound)
        if (snow) {
            val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(
                    0f, height - base * 2f, 0f, height.toFloat(),
                    android.graphics.Color.argb(0, 150, 175, 220),
                    android.graphics.Color.argb(70, 150, 175, 220),
                    android.graphics.Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(0f, height - base * 2f, width.toFloat(), height.toFloat(), shade)
        } else {
            val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.argb(55, 18, 32, 52) }
            repeat(5) {
                val cx = random.nextFloat() * width
                val cy = height - random.nextFloat() * base * 0.7f
                val rx = (14f + random.nextFloat() * 26f) * density
                val ry = rx * 0.16f
                canvas.drawOval(cx - rx, cy - ry, cx + rx, cy + ry, dark)
            }
        }
        canvas.restore()
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (if (snow) 1.2f else 1.5f) * density
            color = if (snow) android.graphics.Color.argb(255, 255, 255, 255) else android.graphics.Color.argb(190, 170, 205, 240)
        }
        canvas.drawPath(top, edge)
        return bitmap
    }

    private fun RemoteComposeWriter.draw(sprite: Sprite, density: Float) {
        val progress = progress(sprite.delay)
        val right = sprite.left + sprite.bitmap.width
        val bottom = sprite.top + sprite.bitmap.height
        save()
        when (sprite.entrance) {
            Entrance.RISE -> translate(0f, floatExpression(1f, progress, Rc.FloatExpression.SUB, 16f * density, Rc.FloatExpression.MUL))
            Entrance.POP -> {
                val zoom = floatExpression(progress, 0.4f, Rc.FloatExpression.MUL, 0.6f, Rc.FloatExpression.ADD)
                scale(zoom, zoom, (sprite.left + right) / 2, (sprite.top + bottom) / 2)
            }
            Entrance.GROW -> scale(1f, progress, (sprite.left + right) / 2, bottom)
        }
        rcPaint.setAlpha(progress).commit()
        drawBitmap(sprite.bitmap, sprite.left, sprite.top, right, bottom, "")
        restore()
    }
}
