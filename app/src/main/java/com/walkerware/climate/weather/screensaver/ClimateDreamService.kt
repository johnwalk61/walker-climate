package com.walkerware.climate.weather.screensaver

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.service.dreams.DreamService
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.ComposeView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.ui.features.weather.AmbientBigScene
import com.walkerware.climate.ui.features.weather.AmbientWeatherScene
import com.walkerware.climate.ui.features.weather.WeatherTimeline
import com.walkerware.climate.ui.features.weather.rememberWeatherPresentation
import com.walkerware.climate.ui.theme.OvercastTheme
import com.walkerware.climate.weather.FeatureDemo
import com.walkerware.climate.weather.WeatherRepository
import com.walkerware.climate.weather.effects.WeatherSimulation
import kotlin.math.abs
import kotlin.math.log10

class ClimateDreamService : DreamService(), LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val store = ViewModelStore()

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry
    override val viewModelStore: ViewModelStore get() = store

    override fun onCreate() {
        super.onCreate()
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = true
        isFullscreen = true
        isScreenBright = true
        val decor = window.decorView
        decor.setViewTreeLifecycleOwner(this)
        decor.setViewTreeSavedStateRegistryOwner(this)
        decor.setViewTreeViewModelStoreOwner(this)
        setContentView(ComposeView(this).apply { setContent { OvercastTheme(darkTheme = true) { DreamContent(onDismiss = { this@ClimateDreamService.finish() }) } } })
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
    }

    override fun onDreamingStarted() {
        super.onDreamingStarted()
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
    }

    override fun onDreamingStopped() {
        lifecycleRegistry.currentState = Lifecycle.State.STARTED
        super.onDreamingStopped()
    }

    override fun onDetachedFromWindow() {
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        store.clear()
        super.onDetachedFromWindow()
    }
}

/**
 * The dream's content, shared by the dream service and the in-app
 * screensaver preview (Settings → Screensaver → Preview), which hosts
 * it in a plain activity so the scene can be seen on demand.
 */
@Composable
internal fun DreamContent(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state by WeatherRepository.state.collectAsState()
    val settings = remember { SettingsRepository(context) }
    LaunchedEffect(Unit) {
        WeatherRepository.ensureLoaded(context)
        if (WeatherRepository.isStale(context)) WeatherRepository.refresh(context)
    }
    val timeline = remember { WeatherTimeline() }
    val dimEnabled = settings.isScreensaverDimEnabled()
    val autoBrightness = dimEnabled && settings.isScreensaverAutoBrightnessEnabled()
    var autoBrightnessLevel by remember { mutableFloatStateOf(settings.getScreensaverBrightness()) }
    var lowLight by remember { mutableStateOf(false) }
    if (autoBrightness) {
        DisposableEffect(context) {
            val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)
            var smoothedLux = -1f
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val lux = event.values.firstOrNull() ?: return
                    smoothedLux = if (smoothedLux < 0f) lux else smoothedLux + 0.15f * (lux - smoothedLux)
                    lowLight = smoothedLux < 60f
                    val level = brightnessForLux(smoothedLux)
                    if (abs(level - autoBrightnessLevel) >= 0.01f) autoBrightnessLevel = level
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
            if (sensorManager != null && lightSensor != null) {
                sensorManager.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
            }
            onDispose { sensorManager?.unregisterListener(listener) }
        }
    }
    val effectiveBrightness = if (autoBrightness) autoBrightnessLevel else settings.getScreensaverBrightness()
    // Developer simulate-weather and the Feature demo showcase overlay the real snapshot.
    val demoRevision by FeatureDemo.revision.collectAsState()
    val preset = settings.getFeatureDemoPreset() ?: settings.getSimulatedWeather()
    val shownSnapshot = remember(state.snapshot, preset?.id, demoRevision) {
        state.snapshot?.let { s -> preset?.let { WeatherSimulation.apply(s, it, context) } ?: s }
    }
    // At night or in low light the skinny ambient type vanishes, so the dream
    // swaps the clock and temperature digits to a heavy weight (see AmbientClock/Header).
    val nightBold = lowLight || shownSnapshot?.isDay == false
    Box(Modifier.fillMaxSize()) {
        if (settings.getScreensaverStyle() == 1) {
            AmbientBigScene(
                rememberWeatherPresentation(shownSnapshot, timeline),
                onDismiss = onDismiss,
                animateIntro = true,
                clockScale = settings.getScreensaverClockScale(),
                nightBold = nightBold,
            )
        } else {
            AmbientWeatherScene(rememberWeatherPresentation(shownSnapshot, timeline), settings.isAmbientForecastEnabled(), onDismiss = onDismiss, animateIntro = true, autoAnimate = settings.isScreensaverAutoAnimateEnabled(), clockScale = settings.getScreensaverClockScale(), nightBold = nightBold)
        }
        if (dimEnabled) {
            // Dim by content (a black overlay scaled by the brightness setting):
            // window-brightness attributes get overridden by the dream host.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = (1f - effectiveBrightness).coerceIn(0f, 0.95f))),
            )
        }
    }
}

private val LUX_POINTS = floatArrayOf(0f, 10f, 50f, 200f, 1000f, 5000f, 20000f)
private val BRIGHTNESS_POINTS = floatArrayOf(0.18f, 0.22f, 0.30f, 0.42f, 0.58f, 0.76f, 0.90f)

/** Maps ambient light (lux) to a screensaver brightness (18% in darkness up to the slider's
 *  90% cap in full daylight), interpolating in log space so dark rooms stay dim but readable and daylight runs bright. */
internal fun brightnessForLux(lux: Float): Float {
    val x = log10((lux.coerceAtLeast(0f) + 1f).toDouble())
    if (x <= 0.0) return BRIGHTNESS_POINTS.first()
    for (i in 0 until LUX_POINTS.lastIndex) {
        val x1 = log10((LUX_POINTS[i + 1] + 1f).toDouble())
        if (x <= x1) {
            val x0 = log10((LUX_POINTS[i] + 1f).toDouble())
            val t = ((x - x0) / (x1 - x0)).toFloat()
            return BRIGHTNESS_POINTS[i] + t * (BRIGHTNESS_POINTS[i + 1] - BRIGHTNESS_POINTS[i])
        }
    }
    return BRIGHTNESS_POINTS.last()
}
