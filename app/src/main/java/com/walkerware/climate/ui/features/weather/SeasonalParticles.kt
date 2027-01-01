package com.walkerware.climate.ui.features.weather

import com.walkerware.climate.utils.CompatibilityMode

import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.PowerManager
import android.view.Surface
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas as GraphicsCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Seasonal background effects, mirroring Capsule's snow overlay and
 *  extending it across the year: snow in winter, petals in spring,
 *  leaves in autumn. Purely decorative and non-interactive. */
enum class SeasonEffect { Snow, Petals, Leaves, Sun }

fun currentSeasonEffect(calendar: Calendar = Calendar.getInstance()): SeasonEffect? =
    when (calendar.get(Calendar.MONTH)) {
        Calendar.DECEMBER, Calendar.JANUARY, Calendar.FEBRUARY -> SeasonEffect.Snow
        Calendar.MARCH, Calendar.APRIL, Calendar.MAY -> SeasonEffect.Petals
        Calendar.SEPTEMBER, Calendar.OCTOBER, Calendar.NOVEMBER -> SeasonEffect.Leaves
        Calendar.JUNE, Calendar.JULY, Calendar.AUGUST -> SeasonEffect.Sun
        else -> null
    }

@Composable
fun SeasonalOverlay() {
    if (CompatibilityMode.reducedMotion) return
    val context = LocalContext.current
    val effect = remember { currentSeasonEffect() } ?: return
    val powerSave = rememberPowerSave(context)
    if (powerSave) return

    val dark = androidx.compose.material3.MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val field = remember(effect) { ParticleField(effect) }
    val tilt = remember { Tilt() }
    val sensorManager = remember(context) { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    val sensor = remember(sensorManager) {
        sensorManager?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    }
    val lifecycle = remember(context) {
        var ctx: Context? = context
        var found: ComponentActivity? = null
        while (ctx is ContextWrapper) {
            if (ctx is ComponentActivity) {
                found = ctx
                break
            }
            ctx = ctx.baseContext
        }
        found?.lifecycle
    }
    var resumed by remember(lifecycle) {
        mutableStateOf(lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) ?: true)
    }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            resumed = event.targetState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }
    DisposableEffect(sensorManager, sensor, resumed) {
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) = tilt.update(event.values[0], event.values[1])
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        val registered = resumed && sensor != null &&
            sensorManager?.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI) == true
        tilt.active = registered
        onDispose {
            sensorManager?.unregisterListener(listener)
            tilt.active = false
        }
    }

    val configuration = LocalConfiguration.current
    LaunchedEffect(configuration) { tilt.rotation = displayRotation(context) }
    val clock = remember { mutableLongStateOf(0L) }
    LaunchedEffect(resumed) {
        if (!resumed) return@LaunchedEffect
        field.lastNanos = 0L
        while (true) withFrameNanos { clock.longValue = it }
    }

    val sprite = remember(effect) { softSprite(effect, alt = false) }
    val spriteAlt = remember(effect) { softSprite(effect, alt = true) }
    val tint = remember(effect, dark) {
        when (effect) {
            SeasonEffect.Snow -> ColorFilter.tint(if (dark) Color.White else Color(0xFF90A4AE))
            else -> null
        }
    }

    Canvas(Modifier.fillMaxSize()) {
        val now = clock.longValue
        if (now == 0L || size.width <= 0f || size.height <= 0f) return@Canvas
        field.step(now, size.width, size.height, density, tilt)
        val fadeTop = size.height * 0.06f
        val fadeBottom = size.height * 0.88f
        for (i in 0 until field.count) {
            val y = field.y[i]
            val edge = when {
                y < fadeTop -> (y / fadeTop).coerceAtLeast(0f)
                y > fadeBottom -> (1f - (y - fadeBottom) / (size.height - fadeBottom)).coerceAtLeast(0f)
                else -> 1f
            }
            val alpha = field.alpha[i] * edge * (if (dark || effect != SeasonEffect.Snow) 1f else 0.55f)
            if (alpha < 0.02f) continue
            val img = if (i % 2 == 0) sprite else spriteAlt
            val halfW = (field.radius[i] * density * SOFT_SCALE).roundToInt().coerceAtLeast(1)
            val halfH = (halfW * field.aspect[i]).roundToInt().coerceAtLeast(1)
            val cx = field.x[i].roundToInt()
            val cy = y.roundToInt()
            if (effect == SeasonEffect.Snow || effect == SeasonEffect.Sun) {
                drawImage(
                    image = img,
                    dstOffset = IntOffset(cx - halfW, cy - halfW),
                    dstSize = IntSize(halfW * 2, halfW * 2),
                    alpha = alpha.coerceAtMost(1f),
                    colorFilter = tint,
                )
            } else {
                val rotation = (field.elapsed * field.rotSpeed[i] + field.phase[i]) % 360f
                withTransform({
                    translate(cx.toFloat(), cy.toFloat())
                    rotate(rotation)
                }) {
                    drawImage(
                        image = img,
                        dstOffset = IntOffset(-halfW, -halfH),
                        dstSize = IntSize(halfW * 2, halfH * 2),
                        alpha = alpha.coerceAtMost(1f),
                    )
                }
            }
        }
    }
}

/** Physics field ported from Capsule's SnowField: per-particle speed,
 *  sway, layer depth, random spawn/respawn and tilt pull, with speeds
 *  scaled per effect (petals drift slowest). */
private class ParticleField(val effect: SeasonEffect) {
    val count = PARTICLES
    val x = FloatArray(count)
    val y = FloatArray(count)
    val speed = FloatArray(count)
    val swayAmp = FloatArray(count)
    val swayFreq = FloatArray(count)
    val phase = FloatArray(count)
    val radius = FloatArray(count)
    val alpha = FloatArray(count)
    val layer = IntArray(count)
    val aspect = FloatArray(count)
    val rotSpeed = FloatArray(count)
    var lastNanos = 0L
    var elapsed = 0f
        private set
    private var width = 0f
    private var height = 0f

    fun step(now: Long, w: Float, h: Float, dp: Float, tilt: Tilt) {
        if (abs(w - width) > 80f || abs(h - height) > 80f) {
            width = w
            height = h
            for (i in 0 until count) spawn(i, w, h, dp, Random.nextFloat() * h)
        }
        val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1e9f).coerceIn(0f, 0.05f)
        lastNanos = now
        elapsed += dt
        val pull = if (tilt.active) tilt.x * TILT_STRENGTH * 115f * dp else 0f
        val fall = if (tilt.active) (1f - TILT_FALL) + tilt.y * TILT_FALL else 1f
        val margin = 26f * dp
        for (i in 0 until count) {
            val depth = 0.5f + 0.28f * layer[i]
            val sway = sin(elapsed * swayFreq[i] + phase[i]) * swayAmp[i]
            var fy = y[i] + speed[i] * fall * dt
            var fx = x[i] + (pull * depth + sway * 0.45f) * dt
            if (fy > h + margin) {
                fy = -14f * dp
                fx = Random.nextFloat() * (w + 2 * margin) - margin
            } else if (fy < -margin) {
                fy = h + 14f * dp
                fx = Random.nextFloat() * (w + 2 * margin) - margin
            }
            if (fx > w + margin) fx = -margin else if (fx < -margin) fx = w + margin
            x[i] = fx
            y[i] = fy
        }
    }

    private fun spawn(i: Int, w: Float, h: Float, dp: Float, startY: Float) {
        val roll = Random.nextFloat()
        val l = when {
            roll < 0.48f -> 0
            roll < 0.84f -> 1
            else -> 2
        }
        layer[i] = l
        val ranges = when (effect) {
            SeasonEffect.Snow -> listOf(
                floatArrayOf(22f, 38f), floatArrayOf(42f, 68f), floatArrayOf(68f, 102f),
            )
            SeasonEffect.Petals -> listOf(
                floatArrayOf(14f, 24f), floatArrayOf(26f, 40f), floatArrayOf(42f, 58f),
            )
            SeasonEffect.Leaves -> listOf(
                floatArrayOf(26f, 44f), floatArrayOf(48f, 74f), floatArrayOf(78f, 112f),
            )
            SeasonEffect.Sun -> listOf(
                floatArrayOf(8f, 16f), floatArrayOf(14f, 26f), floatArrayOf(24f, 40f),
            )
        }
        speed[i] = rand(ranges[l][0], ranges[l][1]) * dp
        val swayRanges = when (effect) {
            SeasonEffect.Snow -> listOf(
                floatArrayOf(5f, 11f), floatArrayOf(10f, 18f), floatArrayOf(14f, 25f),
            )
            SeasonEffect.Sun -> listOf(
                floatArrayOf(18f, 30f), floatArrayOf(26f, 42f), floatArrayOf(34f, 52f),
            )
            else -> listOf(
                floatArrayOf(12f, 20f), floatArrayOf(18f, 30f), floatArrayOf(24f, 38f),
            )
        }
        swayAmp[i] = rand(swayRanges[l][0], swayRanges[l][1]) * dp
        swayFreq[i] = rand(0.6f, 1.2f) + l * 0.25f
        alpha[i] = when (effect) {
            SeasonEffect.Sun -> rand(0.18f, 0.38f)
            SeasonEffect.Snow -> rand(0.55f, 0.75f) + l * 0.15f
            else -> rand(0.7f, 1f)
        }
        radius[i] = when (effect) {
            SeasonEffect.Snow -> rand(1.6f, 2.2f) + l * 1.1f
            SeasonEffect.Sun -> rand(5f, 8f) + l * 2.5f
            else -> rand(3.2f, 4.2f) + l * 1.1f
        }
        aspect[i] = if (effect == SeasonEffect.Snow || effect == SeasonEffect.Sun) 1f else rand(0.5f, 0.65f)
        rotSpeed[i] = rand(25f, 80f) * (if (Random.nextFloat() < 0.5f) -1f else 1f)
        phase[i] = Random.nextFloat() * TWO_PI
        x[i] = Random.nextFloat() * (w + 40f * dp) - 20f * dp
        y[i] = startY
    }

    private fun rand(from: Float, to: Float) = from + Random.nextFloat() * (to - from)
}

private class Tilt {
    @Volatile var rotation = Surface.ROTATION_0
    @Volatile var x = 0f
    @Volatile var y = 0.55f
    @Volatile var active = false

    fun update(rawX: Float, rawY: Float) {
        val (ax, ay) = when (rotation) {
            Surface.ROTATION_90 -> -rawY to rawX
            Surface.ROTATION_180 -> -rawX to -rawY
            Surface.ROTATION_270 -> rawY to -rawX
            else -> rawX to rawY
        }
        var nx = (-ax * 0.102f).coerceIn(-1f, 1f)
        var ny = (ay * 0.102f).coerceIn(-1f, 1f)
        if (abs(nx) < 0.06f) nx = 0f
        if (abs(nx) < 0.15f && abs(ny) < 0.25f) ny = 0.55f
        x = x * 0.82f + nx * 0.18f
        y = y * 0.82f + ny * 0.18f
    }
}

private fun softSprite(effect: SeasonEffect, alt: Boolean): ImageBitmap {
    val w = 64
    val h = if (effect == SeasonEffect.Snow || effect == SeasonEffect.Sun) 64 else 40
    val bitmap = ImageBitmap(w, h)
    val canvas = GraphicsCanvas(bitmap)
    val cx = w / 2f
    val cy = h / 2f
    val paint = Paint().apply {
        isAntiAlias = true
        shader = RadialGradientShader(
            center = Offset(cx, cy),
            radius = cx,
            colors = when (effect) {
                SeasonEffect.Snow -> listOf(
                    Color.White, Color.White.copy(alpha = 0.85f),
                    Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.08f), Color.Transparent,
                )
                SeasonEffect.Petals -> listOf(
                    Color(0xFFF48FB1), Color(0xFFF48FB1).copy(alpha = 0.8f),
                    Color(0xFFF48FB1).copy(alpha = 0.35f), Color.Transparent,
                )
                SeasonEffect.Leaves -> {
                    val c = if (alt) Color(0xFFA1887F) else Color(0xFFFB8C00)
                    listOf(c, c.copy(alpha = 0.85f), c.copy(alpha = 0.4f), Color.Transparent)
                }
                SeasonEffect.Sun -> listOf(
                    Color(0xFFFFD54F), Color(0xFFFFD54F).copy(alpha = 0.55f),
                    Color(0xFFFFD54F).copy(alpha = 0.18f), Color.Transparent,
                )
            },
            colorStops = when (effect) {
                SeasonEffect.Snow -> listOf(0f, 0.22f, 0.5f, 0.78f, 1f)
                else -> listOf(0f, 0.35f, 0.7f, 1f)
            },
        )
    }
    canvas.drawOval(
        androidx.compose.ui.geometry.Rect(0f, 0f, w.toFloat(), h.toFloat()),
        paint,
    )
    return bitmap
}

@Suppress("DEPRECATION")
private fun displayRotation(context: Context): Int =
    // The dream composition's context may not be display-associated
    // (context.display throws there — measured crash, 2027-01-01). Tilt is
    // a nicety; fall back to portrait rotation instead of dying.
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.display.rotation
        } else {
            (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay?.rotation
                ?: Surface.ROTATION_0
        }
    }.getOrNull() ?: Surface.ROTATION_0

@Composable
private fun rememberPowerSave(context: Context): Boolean {
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var powerSave by remember { mutableStateOf(power?.isPowerSaveMode == true) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                powerSave = power?.isPowerSaveMode == true
            }
        }
        ContextCompat.registerReceiver(
            context, receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    return powerSave
}

private const val PARTICLES = 90
private const val SOFT_SCALE = 2.4f
private const val TILT_STRENGTH = 1f
private const val TILT_FALL = 0.55f
private const val TWO_PI = (Math.PI * 2).toFloat()
