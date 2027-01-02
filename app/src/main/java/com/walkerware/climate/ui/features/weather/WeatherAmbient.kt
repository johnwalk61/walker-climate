package com.walkerware.climate.ui.features.weather

import android.app.NotificationManager
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.Context
import android.content.SharedPreferences
import android.os.Bundle
import androidx.compose.runtime.DisposableEffect
import com.walkerware.climate.data.repository.SettingsRepository
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.walkerware.climate.R
import com.walkerware.climate.weather.ai.AiAdvisor
import com.walkerware.climate.weather.DemoMode
import com.walkerware.climate.weather.WeatherFormat
import com.walkerware.climate.weather.WeatherRepository
import com.walkerware.climate.weather.WeatherTime
import com.walkerware.climate.weather.location.WeatherPlace
import com.walkerware.climate.weather.scene.LocationScene
import com.walkerware.climate.weather.scene.PlaceScene
import com.walkerware.climate.weather.scene.SceneCatalog
import com.walkerware.climate.weather.scene.SceneRepository
import com.walkerware.climate.weather.scene.SceneType
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.Text
import android.text.format.DateFormat
import java.util.Date
import com.walkerware.climate.ui.components.LocalWeatherIconStyle
import com.walkerware.climate.utils.CompatibilityMode
import com.walkerware.climate.ui.modifiers.rainOnGlass
import com.walkerware.climate.weather.effects.WeatherEffectLayer
import com.walkerware.climate.weather.effects.WeatherEffectSpec
import com.walkerware.climate.weather.effects.WeatherEffects
import com.walkerware.climate.weather.model.WeatherSnapshot
import com.walkerware.climate.weather.model.WeatherCondition
import kotlinx.coroutines.delay
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
import com.walkerware.climate.utils.HapticUtil
import kotlin.math.roundToInt
import androidx.compose.runtime.setValue
import java.util.Calendar

internal val AMBIENT_EDGE_GAP = 16.dp
internal val AMBIENT_TEXT_GAP = 24.dp

// The share of the width the temperature takes when the clock and forecast sit beside it.
internal const val AMBIENT_SPLIT = 0.5f

// The share of the height it may fill there, and the empty share above the digits in its text box.
internal const val AMBIENT_SPLIT_FILL = 0.74f
internal const val AMBIENT_TOP_BLANK = 0.09f
private val AMBIENT_SPLIT_MAX_HEIGHT = 600.dp
private val AMBIENT_SPLIT_MIN_WIDTH = 560.dp

// A phone in landscape is too short to stack the clock, temperature and forecast.
internal fun ambientSideBySide(width: Dp, height: Dp): Boolean =
    height > 0.dp && width > height && height < AMBIENT_SPLIT_MAX_HEIGHT && width >= AMBIENT_SPLIT_MIN_WIDTH
internal const val AMBIENT_SURFACE_PREFIX = "ambient-hourly"

// The gradient and the sun or moon, shared by the main screen and the screensaver.
@Composable
internal fun BoxScope.WeatherSkyBackground(
    snapshot: WeatherSnapshot?,
    now: () -> Long,
    palette: WeatherPalette,
    collapse: () -> Float,
    rise: () -> Float = { 1f },
) {
    Box(
        Modifier
            .matchParentSize()
            .background(
                Brush.verticalGradient(
                    0f to palette.glow,
                    0.4f to palette.glowSecondary,
                    0.8f to palette.base,
                    1f to palette.base,
                ),
            ),
    )
    snapshot?.let { SkyBody(it, now, collapse, rise) }
    LocationScene(snapshot, palette, collapse)
}

@Composable
private fun LocationScene(snapshot: WeatherSnapshot?, palette: WeatherPalette, collapse: () -> Float) {
    val scene = rememberLocationScene(snapshot)
    Crossfade(scene, animationSpec = tween(1200), label = "locationScene") { shown ->
        if (shown == null) return@Crossfade
        Box(Modifier.fillMaxWidth().height(SKY_HEIGHT + SCENE_DROP)) {
            Image(
                painter = rememberScenePainter(shown),
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                colorFilter = ColorFilter.tint(sceneTint(palette)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer {
                        alpha = SCENE_ALPHA * (1f - collapse() * 1.4f).coerceIn(0f, 1f)
                        translationY = -collapse() * 30.dp.toPx()
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.verticalGradient(0.45f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                    },
            )
        }
    }
}

@Composable
private fun rememberSettingsVersion(settings: SettingsRepository): Int {
    var version by remember { mutableIntStateOf(0) }
    DisposableEffect(settings) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> version++ }
        settings.registerChangeListener(listener)
        onDispose { settings.unregisterChangeListener(listener) }
    }
    return version
}

// Scenes by place id, or null while location visualization is off.
@Composable
internal fun rememberKnownScenes(places: List<WeatherPlace>): Map<String, LocationScene>? {
    val context = LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val settingsVersion = rememberSettingsVersion(settings)
    val enabled = remember(settingsVersion) { settings.isLocationSceneEnabled() }
    val catalog by SceneCatalog.scenes.collectAsState()
    val scenes by produceState(emptyMap<String, LocationScene>(), places, enabled, catalog, DemoMode.enabled) {
        value = if (!enabled) {
            emptyMap()
        } else {
            places.mapNotNull { place -> SceneRepository.knownScene(context, place.latitude, place.longitude)?.let { place.id to it } }.toMap()
        }
    }
    return if (enabled) scenes else null
}

@Composable
internal fun BoxScope.PlaceCardBackground(palette: WeatherPalette, scene: LocationScene?) {
    Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(palette.glow, palette.glowSecondary)))) {
        if (scene != null) {
            Image(
                painter = rememberScenePainter(scene),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(sceneTint(palette)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .fillMaxHeight()
                    .aspectRatio(PlaceScene.SCENE_WIDTH / PlaceScene.SCENE_HEIGHT, matchHeightConstraintsFirst = true)
                    .graphicsLayer {
                        alpha = 0.8f
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.45f to Color.Black), blendMode = BlendMode.DstIn)
                    },
            )
        }
    }
}

@Composable
internal fun rememberLocationScene(snapshot: WeatherSnapshot?, contextOverride: android.content.Context? = null): LocationScene? {
    // contextOverride: Glance compositions provide their own LocalContext,
    // not Compose UI's, so widget callers pass theirs explicitly.
    val context = contextOverride ?: LocalContext.current
    val settings = remember { SettingsRepository(context) }
    val settingsVersion = rememberSettingsVersion(settings)
    val enabled = remember(settingsVersion) { settings.isLocationSceneEnabled() }
    val places by SceneCatalog.scenes.collectAsState()
    val simulatedId = remember(settingsVersion) { settings.getSimulatedScene() }
    val scene by produceState<LocationScene?>(null, snapshot?.locationName, enabled, simulatedId, places) {
        value = null
        if (!enabled) return@produceState
        val simulated = simulatedId?.let { LocationScene.simulated(it, SceneCatalog.load(context)) }
        if (simulated != null) {
            value = simulated
            return@produceState
        }
        if (snapshot == null) return@produceState
        val location = WeatherRepository.lastKnownLocation(context) ?: return@produceState
        value = SceneRepository.sceneFor(context, location.latitude, location.longitude, snapshot.locationName)
    }
    return scene
}

@Composable
internal fun rememberScenePainter(scene: LocationScene): Painter = when (scene) {
    is LocationScene.Generic -> painterResource(scene.type.drawableRes)
    is LocationScene.Place -> rememberVectorPainter(remember(scene.place) { scene.place.sceneVector() })
}

private fun PlaceScene.sceneVector(): ImageVector =
    ImageVector.Builder(id, PlaceScene.SCENE_WIDTH.dp, PlaceScene.SCENE_HEIGHT.dp, PlaceScene.SCENE_WIDTH, PlaceScene.SCENE_HEIGHT)
        .apply {
            scene.forEach { layer ->
                addPath(
                    pathData = layer.nodes,
                    pathFillType = if (layer.evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
                    fill = SolidColor(Color.Black),
                    fillAlpha = layer.alpha,
                )
            }
        }
        .build()

private const val SCENE_ALPHA = 0.85f
private val SCENE_DROP = 150.dp

internal fun sceneTint(palette: WeatherPalette): Color =
    if (palette.isLight) lerp(palette.glow, palette.accent, 0.35f) else if (palette.glow.luminance() < 0.03f) lerp(palette.glow, palette.accent, 0.2f) else palette.base

internal val SceneType.drawableRes: Int
    get() = when (this) {
        SceneType.CITY -> R.drawable.scene_city
        SceneType.COASTAL_CITY -> R.drawable.scene_coastal_city
        SceneType.COAST -> R.drawable.scene_coast
        SceneType.MOUNTAINS -> R.drawable.scene_mountains
        SceneType.SNOWY_MOUNTAINS -> R.drawable.scene_mountains_snow
        SceneType.HILLS -> R.drawable.scene_hills
        SceneType.FOREST -> R.drawable.scene_forest
        SceneType.FIELDS -> R.drawable.scene_fields
        SceneType.DESERT -> R.drawable.scene_desert
    }

// The rain-on-glass refraction, lit from wherever the sun or moon currently is.
@Composable
internal fun Modifier.weatherGlass(
    spec: WeatherEffectSpec,
    snapshot: WeatherSnapshot?,
    now: () -> Long,
    collapse: () -> Float,
    intensityScale: Float = 1f,
    enabled: Boolean = true,
    rise: () -> Float = { 1f },
): Modifier {
    val density = LocalDensity.current
    val rain = spec.layers.filterIsInstance<WeatherEffectLayer.Rain>().maxByOrNull { it.intensity }.takeIf { enabled }
    val skyHeightPx = with(density) { SKY_HEIGHT.toPx() }
    val collapseShiftPx = with(density) { 60.dp.toPx() }
    val fallbackYPx = with(density) { 150.dp.toPx() }
    return rainOnGlass((rain?.intensity ?: 0f) * intensityScale, rain?.slant ?: 0f) {
        val sky = snapshot?.let { skyState(it, now()) }
        if (sky == null) {
            Offset(0.5f, fallbackYPx - collapse() * collapseShiftPx)
        } else {
            val t = sky.first * rise()
            Offset(
                0.9f - 0.8f * t,
                skyHeightPx * (0.66f - 0.4f * kotlin.math.sin(Math.PI.toFloat() * t)) - collapse() * collapseShiftPx,
            )
        }
    }
}

@Composable
internal fun rememberMinuteClock(): State<Long> = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(60_000L - value % 60_000L)
    }
}

// The hourly forecast pinned to the bottom edge, with the same gap the clock leaves at the top.
@Composable
internal fun AmbientForecast(
    ambient: () -> Float,
    snapshot: WeatherSnapshot,
    unit: com.walkerware.climate.weather.TemperatureUnit,
    palette: WeatherPalette,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)
            .padding(bottom = AMBIENT_EDGE_GAP)
            .graphicsLayer {
                val reveal = ((ambient() - 0.4f) / 0.6f).coerceIn(0f, 1f)
                alpha = reveal
                translationY = (1f - reveal) * 16.dp.toPx()
            },
    ) {
        HourlySection(snapshot, unit, palette, AMBIENT_SURFACE_PREFIX)
    }
}

private fun Modifier.shrinkToFitHeight(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val height = placeable.height.coerceAtMost(constraints.maxHeight)
    val scale = if (placeable.height > height) height.toFloat() / placeable.height else 1f
    layout(placeable.width, height) {
        placeable.placeRelativeWithLayer(0, (height - placeable.height) / 2) {
            scaleX = scale
            scaleY = scale
        }
    }
}

// Places the clock and forecast above and below the temperature, or together in the other half of a short, wide screen.
@Composable
internal fun BoxScope.AmbientSurroundings(
    split: Boolean,
    clock: @Composable (Modifier) -> Unit,
    forecast: @Composable (Modifier) -> Unit,
) {
    if (split) {
        Column(
            Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(1f - AMBIENT_SPLIT)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                .shrinkToFitHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(AMBIENT_EDGE_GAP),
        ) {
            clock(Modifier)
            forecast(Modifier)
        }
    } else {
        clock(Modifier.align(Alignment.TopCenter))
        forecast(Modifier.align(Alignment.BottomCenter))
    }
}

// The screensaver: the main screen's ambient mode, standing on its own.
@Composable
internal fun AmbientWeatherScene(
    presentation: WeatherPresentation,
    showForecast: Boolean,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    animateIntro: Boolean = false,
    autoAnimate: Boolean = false,
    clockScale: Float = 1f,
    nightBold: Boolean = false,
) {
    val snapshot = presentation.snapshot
    val spec = presentation.effectSpec
    val useAiBriefWarm = rememberUseAiBrief()
    val warmContext = LocalContext.current
    LaunchedEffect(snapshot?.updatedAt, useAiBriefWarm) {
        val snap = snapshot ?: return@LaunchedEffect
        if (useAiBriefWarm) {
            runCatching { AiAdvisor.advise(warmContext, snap, presentation.units) }
        }
    }
    val minute by rememberMinuteClock()
    val speechContext = LocalContext.current
    // A slow drift keeps static text from sitting on the same pixels for hours.
    val steps = Calendar.getInstance().apply { timeInMillis = minute }.get(Calendar.MINUTE) / 5
    val clockPx = remember { mutableIntStateOf(0) }
    val forecastPx = remember { mutableIntStateOf(0) }
    val rainSurfaces = remember { mutableStateMapOf<String, RainSurfaceSource>() }
    val cards = { rainSurfaces.entries.mapNotNull { (key, source) -> source.resolve(key) } }
    val timeline = presentation.timeline
    val scope = rememberCoroutineScope()
    val stepPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() } / TIMELINE_STEPS_PER_SCREEN
    val showReturn by remember(timeline) { derivedStateOf { (timeline?.value ?: 0f) > 0.05f } }
    SideEffect { timeline?.loop = autoAnimate }
    LaunchedEffect(timeline, autoAnimate) {
        if (timeline == null || !autoAnimate) return@LaunchedEffect
        while (true) {
            delay(TIMELINE_IDLE_MS)
            val end = timeline.maxPosition
            animate(0f, end, animationSpec = tween((end * TIMELINE_STEP_MS).toInt(), easing = LinearEasing)) { v, _ -> timeline.set(v) }
            timeline.set(0f)
        }
    }
    val animate = animateIntro && !CompatibilityMode.reducedMotion
    val intro = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate) {
        if (animate) intro.animateTo(1f, tween(AMBIENT_INTRO_MS, easing = LinearEasing))
    }
    val stage = { from: Float, to: Float -> FastOutSlowInEasing.transform(((intro.value - from) / (to - from)).coerceIn(0f, 1f)) }
    val riseStage = { stage(0f, 0.9f) }
    CompositionLocalProvider(LocalWeatherIconStyle provides presentation.iconStyle, LocalRainSurfaces provides rainSurfaces) {
        BoxWithConstraints(
            modifier.fillMaxSize()
                .weatherGlass(spec, snapshot, presentation.clock, { 0f }, rise = riseStage)
                .dismissOnTouch(onDismiss)
                .then(if (timeline != null && !autoAnimate) Modifier.timelineGestures(timeline, scope, stepPx, onVerticalDrag = {}, onVerticalEnd = {}) else Modifier),
        ) {
            WeatherSkyBackground(snapshot, presentation.clock, presentation.palette, { 0f }, riseStage)
            WeatherEffects(
                spec = spec,
                modifier = Modifier.matchParentSize(),
                strength = 1.7f * stage(0.1f, 0.6f),
                surfaces = cards,
                sunAnchor = {
                    snapshot?.let { skySunAnchor(it, presentation.clock(), Size(size.width, SKY_HEIGHT.toPx()), 1f, riseStage()) }
                },
            )
            if (rememberSeasonalOverlay()) {
                SeasonalOverlay()
            }
            if (snapshot != null) {
                val maxHeightPx = this@BoxWithConstraints.constraints.maxHeight
                val wantsForecast = showForecast && timeline == null
                val split = (wantsForecast || timeline != null) && ambientSideBySide(maxWidth, maxHeight)
                val forecastShown = wantsForecast && (split || ambientForecastFits(maxHeightPx, clockPx.intValue, forecastPx.intValue))
                val available = with(LocalDensity.current) {
                    if (split) {
                        (maxHeightPx * AMBIENT_SPLIT_FILL).roundToInt()
                    } else {
                        ambientAvailable(maxHeightPx, clockPx.intValue, if (forecastShown || timeline != null) forecastPx.intValue else 0, AMBIENT_TEXT_GAP.roundToPx())
                    }
                }
                val orbitX by animateDpAsState(
                    ((steps % 5) - 2).dp * 6, tween(2500, easing = FastOutSlowInEasing), label = "orbitX",
                )
                val orbitY by animateDpAsState(
                    (((steps / 5) % 3) - 1).dp * 6, tween(2500, easing = FastOutSlowInEasing), label = "orbitY",
                )
                Box(Modifier.fillMaxSize().offset(x = orbitX, y = orbitY)) {
                    Header(
                        snapshot,
                        presentation.units.temperature,
                        presentation.palette,
                        { 0f },
                        { 1f },
                        Modifier
                            .fillMaxWidth(if (split) AMBIENT_SPLIT else 1f)
                            .padding(horizontal = SIDE_PADDING)
                            .ambientCenter({ 1f }, maxHeightPx, if (split) AMBIENT_TOP_BLANK else 0f, rememberAnimatedAvailable(available))
                            .graphicsLayer {
                                val reveal = stage(0.15f, 0.65f)
                                alpha = reveal
                                translationY = (1f - reveal) * 48.dp.toPx()
                            },
                        nightBold = nightBold,
                    )
                    AmbientSurroundings(
                        split = split,
                        clock = { clockModifier ->
                            AmbientClock(
                                { 0.4f + 0.6f * stage(0.3f, 0.75f) },
                                presentation.palette,
                                clockModifier.onSizeChanged { clockPx.intValue = it.height },
                                clockScale = clockScale,
                                heavy = nightBold,
                                timeMillis = presentation.clockLabel.takeIf { timeline != null },
                                showReturn = showReturn && !autoAnimate,
                                atNow = presentation.timelineAtNow,
                                onReturn = { timeline?.animateTo(scope, 0f) },
                            )
                        },
                        forecast = { forecastModifier ->
                            val measured = forecastModifier.onSizeChanged { forecastPx.intValue = it.height }
                            val reveal = { 0.4f + 0.6f * stage(0.45f, 0.95f) }
                            if (timeline != null) {
                                TimelineRain(reveal, snapshot.chanceOfRain, presentation.palette, measured)
                            }
                            if (forecastShown) {
                                AmbientForecast(reveal, snapshot, presentation.units.temperature, presentation.palette, measured)
                            }
                        },
                    )
                    if (snapshot != null) {
                        Box(
                            Modifier.align(Alignment.TopCenter).padding(top = with(LocalDensity.current) { maxHeightPx.toDp() * 0.30f }),
                        ) {
                            WhatToWearIcon(snapshot.feelsLikeC, rainHat = rainHatWanted(snapshot), snowHat = snowHatWanted(snapshot), flatCap = flatCapWanted(minute), giantsCap = giantsCapWanted(minute), bonnet = bonnetWanted(minute), tilley = tilleyWanted(minute), glengarry = glengarryWanted(minute), ballCap = ballCapWanted(minute), toque = toqueWanted(minute), camoSun = camoSunWanted(minute), tweedCap = tweedCapWanted(minute))
                        }
                    }
                }
            }
            DndToggleButton(onSpeak = {
                ScreensaverSpeech.speak(
                    speechContext,
                    screensaverSpeechText(speechContext, snapshot, presentation.units, minute),
                )
            })
        }
    }
}

// Second screensaver version: a clone of AmbientWeatherScene's sky, effects,
// intro and drift, but no forecast — just temperature (left) and time
// (right) at equal, large sizes, both on the nightBold weight rule.
@Composable
internal fun AmbientBigScene(
    presentation: WeatherPresentation,
    modifier: Modifier = Modifier,
    onDismiss: (() -> Unit)? = null,
    animateIntro: Boolean = false,
    clockScale: Float = 1f,
    nightBold: Boolean = false,
) {
    val snapshot = presentation.snapshot
    val spec = presentation.effectSpec
    val useAiBriefWarm = rememberUseAiBrief()
    val warmContext = LocalContext.current
    LaunchedEffect(snapshot?.updatedAt, useAiBriefWarm) {
        val snap = snapshot ?: return@LaunchedEffect
        if (useAiBriefWarm) {
            runCatching { AiAdvisor.advise(warmContext, snap, presentation.units) }
        }
    }
    val minute by rememberMinuteClock()
    val speechContext = LocalContext.current
    val steps = Calendar.getInstance().apply { timeInMillis = minute }.get(Calendar.MINUTE) / 5
    val rainSurfaces = remember { mutableStateMapOf<String, RainSurfaceSource>() }
    val cards = { rainSurfaces.entries.mapNotNull { (key, source) -> source.resolve(key) } }
    val animate = animateIntro && !CompatibilityMode.reducedMotion
    val intro = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(animate) {
        if (animate) intro.animateTo(1f, tween(AMBIENT_INTRO_MS, easing = LinearEasing))
    }
    val stage = { from: Float, to: Float -> FastOutSlowInEasing.transform(((intro.value - from) / (to - from)).coerceIn(0f, 1f)) }
    val riseStage = { stage(0f, 0.9f) }
    CompositionLocalProvider(LocalWeatherIconStyle provides presentation.iconStyle, LocalRainSurfaces provides rainSurfaces) {
        BoxWithConstraints(
            modifier.fillMaxSize()
                .weatherGlass(spec, snapshot, presentation.clock, { 0f }, rise = riseStage)
                .dismissOnTouch(onDismiss),
        ) {
            WeatherSkyBackground(snapshot, presentation.clock, presentation.palette, { 0f }, riseStage)
            WeatherEffects(
                spec = spec,
                modifier = Modifier.matchParentSize(),
                strength = 1.7f * stage(0.1f, 0.6f),
                surfaces = cards,
                sunAnchor = {
                    snapshot?.let { skySunAnchor(it, presentation.clock(), Size(size.width, SKY_HEIGHT.toPx()), 1f, riseStage()) }
                },
            )
            if (rememberSeasonalOverlay()) {
                SeasonalOverlay()
            }
            // At night the skyline tint is near-black on a near-black sky and
            // vanishes under the dim overlay. Big variant only: redraw the
            // scene with a lifted palette so it stays readable as a silhouette.
            if (nightBold) {
                val lifted = WeatherPalette(
                    glow = lerp(presentation.palette.glow, Color.White, 0.30f),
                    glowSecondary = lerp(presentation.palette.glowSecondary, Color.White, 0.22f),
                    accent = presentation.palette.accent,
                    isLight = false,
                    base = lerp(presentation.palette.glow, Color.White, 0.20f),
                )
                LocationScene(snapshot, lifted) { 0f }
            }
            if (snapshot != null) {
                val context = LocalContext.current
                val is24Hour = DateFormat.is24HourFormat(context)
                val clockText = remember(minute, is24Hour) {
                    WeatherTime.formatter(if (is24Hour) "HH:mm" else "h:mm").format(Date(minute))
                }
                val tempText = WeatherFormat.temperature(snapshot.tempC, presentation.units.temperature)
                val density = LocalDensity.current
                val portrait = maxHeight > maxWidth
                val provisional = with(density) {
                    if (portrait) {
                        // Stacked: full width available, two lines tall.
                        minOf(maxWidth.toPx() / 4.6f, maxHeight.toPx() / 3.4f).toSp()
                    } else {
                        minOf(maxWidth.toPx() * 0.5f / 4.6f, maxHeight.toPx() / 2.4f).toSp()
                    }
                } * clockScale
                val fontFamily = temperatureFont(70, if (nightBold) 600 else 200)
                // Shrink both texts together until each fits its share
                // (full width stacked in portrait, halves side by side in
                // landscape — also covers heavy nightBold glyphs there).
                val measurer = rememberTextMeasurer()
                val probeStyle = TextStyle(fontFamily = fontFamily, fontSize = provisional)
                val tempW = measurer.measure(tempText, probeStyle, maxLines = 1, softWrap = false).size.width
                val clockW = measurer.measure(clockText, probeStyle, maxLines = 1, softWrap = false).size.width
                val availPx = with(density) { (maxWidth - SIDE_PADDING * 2).toPx() } / if (portrait) 1f else 2f
                val fitScale = minOf(
                    availPx / tempW.coerceAtLeast(1).toFloat(),
                    availPx / clockW.coerceAtLeast(1).toFloat(),
                    1f,
                )
                val fontSize = provisional * fitScale
                val style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = fontSize,
                    lineHeight = fontSize * 0.86f,
                )
                val orbitX by animateDpAsState(
                    ((steps % 5) - 2).dp * 6, tween(2500, easing = FastOutSlowInEasing), label = "orbitX",
                )
                val orbitY by animateDpAsState(
                    (((steps / 5) % 3) - 1).dp * 6, tween(2500, easing = FastOutSlowInEasing), label = "orbitY",
                )
                // Landscape only: temp and time swap sides every 10 minutes
                // (glide, not jump) so no glyph sits in one spot all night.
                val swapped = !portrait && ((minute / 300_000L) % 2L) == 1L
                val halfInner = (maxWidth - SIDE_PADDING * 2) / 2
                // Edge-hugging swap: texts wrap their glyphs, glide to the
                // opposite edges (measured widths scaled by the fit), and
                // flip alignment at the crossing midpoint so they hug the
                // outer edge on whichever side they settle. One progress
                // value drives shifts + flips + the outfit cycle window.
                // Shifts derive from ACTUAL laid-out widths (captured via
                // onSizeChanged below): measurer estimates drifted from the
                // rendered glyphs and clipped the clock after a swap.
                var rowWPx by remember { mutableIntStateOf(0) }
                var tempWPxActual by remember { mutableIntStateOf(1) }
                var clockWPxActual by remember { mutableIntStateOf(1) }
                val swapT by androidx.compose.animation.core.animateFloatAsState(
                    if (swapped) 1f else 0f, tween(5000, easing = FastOutSlowInEasing), label = "swapT",
                )
                val tempShiftPx = (rowWPx - tempWPxActual) * swapT
                val clockShiftPx = -(rowWPx - clockWPxActual) * swapT
                val tempAlign = if (swapT > 0.5f) TextAlign.End else TextAlign.Start
                val clockAlign = if (swapT > 0.5f) TextAlign.Start else TextAlign.End
                val cyclingOutfit = swapT in 0.02f..0.98f
                Box(
                    Modifier
                        .fillMaxSize()
                        .offset(x = orbitX, y = orbitY),
                    contentAlignment = Alignment.Center,
                ) {
                    if (snapshot != null) {
                        Box(Modifier.align(Alignment.Center)) {
                            WhatToWearIcon(snapshot.feelsLikeC, cycleIndex = if (cyclingOutfit) (minute / 300_000L).toInt() else null, rainHat = rainHatWanted(snapshot), snowHat = snowHatWanted(snapshot), flatCap = flatCapWanted(minute), giantsCap = giantsCapWanted(minute), bonnet = bonnetWanted(minute), tilley = tilleyWanted(minute), glengarry = glengarryWanted(minute), ballCap = ballCapWanted(minute), toque = toqueWanted(minute), camoSun = camoSunWanted(minute), tweedCap = tweedCapWanted(minute))
                        }
                    }
                    if (portrait) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SIDE_PADDING)
                                .graphicsLayer {
                                    val reveal = stage(0.15f, 0.65f)
                                    alpha = reveal
                                    translationY = (1f - reveal) * 48.dp.toPx()
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                tempText,
                                style = style,
                                color = presentation.palette.onBase,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.Center,
                            )
                            Text(
                                clockText,
                                style = style,
                                color = presentation.palette.onBase,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = TextAlign.Center,
                            )
                        }
                    } else {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = SIDE_PADDING)
                                .onSizeChanged { rowWPx = it.width }
                                .graphicsLayer {
                                    val reveal = stage(0.15f, 0.65f)
                                    alpha = reveal
                                    translationY = (1f - reveal) * 48.dp.toPx()
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                tempText,
                                style = style,
                                color = presentation.palette.onBase,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = tempAlign,
                                modifier = Modifier.onSizeChanged { tempWPxActual = it.width }.graphicsLayer { translationX = tempShiftPx },
                            )
                            Spacer(Modifier.weight(1f))
                            Text(
                                clockText,
                                style = style,
                                color = presentation.palette.onBase,
                                maxLines = 1,
                                softWrap = false,
                                textAlign = clockAlign,
                                modifier = Modifier.onSizeChanged { clockWPxActual = it.width }.graphicsLayer { translationX = clockShiftPx },
                            )
                        }
                    }
                }
            }
            DndToggleButton(onSpeak = {
                ScreensaverSpeech.speak(
                    speechContext,
                    screensaverSpeechText(speechContext, snapshot, presentation.units, minute),
                )
            })
        }
    }
}

private const val AMBIENT_INTRO_MS = 2600
private const val TIMELINE_STEPS_PER_SCREEN = 4f
private const val TIMELINE_IDLE_MS = 14_000L
private const val TIMELINE_STEP_MS = 900

private fun Modifier.dismissOnTouch(
    onDismiss: (() -> Unit)?,
): Modifier =
    if (onDismiss == null) {
        this
    } else {
        // Single tap dismisses. The weather brief is spoken from the
        // dedicated Speak pill in the top row instead: double-tap used
        // to do it, but errant second taps dismissed the dream.
        this.pointerInput(onDismiss) {
            detectTapGestures(
                onTap = { onDismiss() },
            )
        }
    }

/** Sotto voce: quiet utterance volume for the bedroom. */
private fun voiceParams(): Bundle = Bundle().apply {
    putFloat(android.speech.tts.TextToSpeech.Engine.KEY_PARAM_VOLUME, 0.35f)
}

/** Singleton TTS for the screensaver Speak pill: speaks the time (and
 *  temperature when known) without holding a heavy engine per press. */
private object ScreensaverSpeech {
    private var tts: android.speech.tts.TextToSpeech? = null
    private var pendingText: String? = null

    @Synchronized
    fun speak(context: Context, text: String) {
        val engine = tts
        if (engine == null) {
            pendingText = text
            tts = android.speech.tts.TextToSpeech(context.applicationContext) { status ->
                if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                    val ready = tts ?: return@TextToSpeech
                    ready.setLanguage(java.util.Locale.getDefault())
                    pendingText?.let {
                        ready.speak(it, android.speech.tts.TextToSpeech.QUEUE_FLUSH, voiceParams(), "frig-time")
                    }
                    pendingText = null
                }
            }
        } else {
            engine.setLanguage(java.util.Locale.getDefault())
            engine.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, voiceParams(), "frig-time")
        }
    }
}

/**
 * Bright pill at the top of the screensaver toggling Do Not Disturb.
 * White bell + label on a dark scrim (solid accent when on) so it reads
 * against any mood of sky; first tap without policy access opens the
 * system DND-access settings.
 */
/**
 * Small what-to-wear picture for the screensaver centre, chosen by
 * feels-like temperature: parka when cold, sweater when cool, light
 * jacket, t-shirt, tank top when hot. White on a soft dark disc so it
 * reads against any mood of sky.
 */
/** Umbrella weather: precipitating now, or due within the next 3 hours. */
internal fun rainHatWanted(snapshot: WeatherSnapshot): Boolean {
    val wet = setOf(
        WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN,
        WeatherCondition.SLEET, WeatherCondition.HAIL, WeatherCondition.THUNDERSTORM,
    )
    if (snapshot.condition in wet) return true
    val now = System.currentTimeMillis()
    return snapshot.hourly
        .filter { it.timeMillis > now - 3_600_000L && it.timeMillis <= now + 3 * 3_600_000L }
        .any { it.condition in wet || it.chanceOfRain >= 60 }
}

internal fun snowHatWanted(snapshot: WeatherSnapshot): Boolean {
    if (snapshot.condition == WeatherCondition.SNOW) return true
    val now = System.currentTimeMillis()
    return snapshot.hourly
        .filter { it.timeMillis > now - 3_600_000L && it.timeMillis <= now + 3 * 3_600_000L }
        .any { it.condition == WeatherCondition.SNOW }
}

/**
 * Casual hat for the current 1-minute window, in RANDOM order: each
 * 10-minute block shuffles all 10 slots (0 = flat cap, 1 = Giants cap,
 * 2 = bonnet, 3 = Tilley, 4 = Glengarry, 5 = ball cap, 6 = toque
 * (puffer-only, gated by the caller), 7 = camo sun hat, 8 = tweed flat
 * cap, 9 = bald) with a seed derived from the block, so every look
 * appears once per block in an unpredictable order — and the app,
 * screensaver and wallpaper stay in step.
 */
internal fun casualHatWanted(nowMillis: Long = System.currentTimeMillis()): Int {
    val minute = nowMillis / 60_000L
    val block = Math.floorDiv(minute, 10L)
    val slot = Math.floorMod(minute, 10L).toInt()
    val order = (0..9).toMutableList()
    var seed = block * 2654435761L + 1013904223L
    for (i in order.lastIndex downTo 1) {
        seed = seed * 1664525L + 1013904223L
        val j = ((seed ushr 16) % (i + 1)).toInt()
        val tmp = order[i]; order[i] = order[j]; order[j] = tmp
    }
    return order[slot]
}

internal fun flatCapWanted(nowMillis: Long = System.currentTimeMillis()): Boolean = casualHatWanted(nowMillis) == 0

internal fun giantsCapWanted(nowMillis: Long = System.currentTimeMillis()): Boolean = casualHatWanted(nowMillis) == 1

internal fun bonnetWanted(nowMillis: Long = System.currentTimeMillis()): Boolean = casualHatWanted(nowMillis) == 2

internal fun tilleyWanted(nowMillis: Long = System.currentTimeMillis()): Boolean = casualHatWanted(nowMillis) == 3

internal fun glengarryWanted(nowMillis: Long = System.currentTimeMillis()): Boolean = casualHatWanted(nowMillis) == 4

internal fun ballCapWanted(nowMillis: Long = System.currentTimeMillis()): Boolean = casualHatWanted(nowMillis) == 5

internal fun toqueWanted(nowMillis: Long = System.currentTimeMillis()): Boolean = casualHatWanted(nowMillis) == 6

internal fun camoSunWanted(nowMillis: Long = System.currentTimeMillis()): Boolean = casualHatWanted(nowMillis) == 7

internal fun tweedCapWanted(nowMillis: Long = System.currentTimeMillis()): Boolean = casualHatWanted(nowMillis) == 8

/** The single hat Kelvin is wearing right now (0 = none/bald). */
internal enum class KelvinHat { NONE, FLAT_CAP, GIANTS_CAP, BONNET, TILLEY, GLENGARRY, BALL_CAP, TOQUE, CAMO_SUN, TWEED_CAP, RAIN, SNOW }

/** Poof burst shown between a hat shrinking away and the next growing in. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.HatPoof(scale: Float, progress: Float) {
    // progress 0..1 across the poof window: puffs expand and fade.
    val alpha = (1f - progress).coerceIn(0f, 1f)
    if (alpha <= 0.01f) return
    Canvas(
        Modifier
            .align(Alignment.TopCenter)
            .offset(y = (6f * scale).dp)
            .size(width = (86f * scale).dp, height = (58f * scale).dp),
    ) {
        val cx = size.width / 2f
        val cy = size.height * 0.62f
        val grow = 0.55f + 0.65f * progress
        val puffs = listOf(
            -0.34f to 0.30f, -0.18f to 0.48f, 0f to 0.55f, 0.18f to 0.48f, 0.34f to 0.30f,
            -0.08f to 0.22f, 0.10f to 0.24f,
        )
        puffs.forEachIndexed { i, (dx, r) ->
            val fade = alpha * (0.85f - 0.08f * i)
            drawCircle(
                Color.White.copy(alpha = fade.coerceIn(0f, 1f)),
                radius = r * size.width * 0.5f * grow,
                center = androidx.compose.ui.geometry.Offset(cx + dx * size.width, cy - (progress * 10f + i * 1.5f) * scale),
            )
        }
    }
}

@Composable
internal fun WhatToWearIcon(feelsLikeC: Double, modifier: Modifier = Modifier, cycleIndex: Int? = null, scale: Float = 1f, tapToCycle: Boolean = false, captionTemp: String? = null, rainHat: Boolean = false, snowHat: Boolean = false, flatCap: Boolean = false, giantsCap: Boolean = false, bonnet: Boolean = false, tilley: Boolean = false, glengarry: Boolean = false, ballCap: Boolean = false, toque: Boolean = false, camoSun: Boolean = false, tweedCap: Boolean = false, showName: Boolean = false) {
    // Garment overlays are full-canvas cutouts matched to the plain
    // portrait's framing, so they layer pixel-aligned with no offsets.
    // On the screensaver, [cycleIndex] (advanced on every temp/time swap)
    // rotates through the outfits instead of following the temperature.
    // On the main page, [tapToCycle] rotates one outfit per second from a
    // single tap, then returns to the temperature-correct one; while
    // cycling he "says" the temperature ([captionTemp]) in a comic
    // speaking bubble floating right of his head, tail pointing in.
    // Kelvin's stack (bottom to top): kelvinbase, Saltire tank (always),
    // bottoms (kilt/pants/shorts), upper garment, hat. Band 5 (hottest)
    // is tank-only — no upper garment over it. The new set is native-fit
    // on the 890x1441 canvas, so no fitted transforms are needed.
    val garments = listOf(
        R.drawable.clothing_parka, R.drawable.clothing_sweater, R.drawable.clothing_lightjacket,
        R.drawable.clothing_tee, 0, 0,
    )
    // Outfit warmth slider (Settings): + shifts every band warmer
    // (heavier outfits at the same feels-like), - lighter. Read on each
    // composition so slider changes take effect without an app restart.
    val funkoSettings = com.walkerware.climate.data.repository.SettingsRepository(LocalContext.current)
    val outfitOffset = funkoSettings.getOutfitTempOffsetC().toDouble()
    val trousersMode = funkoSettings.isFunkoTrousers()
    val dressedFor = feelsLikeC - outfitOffset
    val bandIdx = when {
        dressedFor <= 4.0 -> 0
        dressedFor <= 10.0 -> 1
        dressedFor <= 16.0 -> 2
        dressedFor <= 22.0 -> 3
        dressedFor <= 26.0 -> 4
        else -> 5
    }
    var tapOverride by remember(bandIdx) { mutableStateOf<Int?>(null) }
    // Main-page tap demo: one fixed 20-step sequence, advancing every
    // second and returning to the temperature-correct outfit at the end.
    //   0..5  the six upper garments (tank-only at 4/5, with the
    //         setting's bottoms for each)
    //   6     long pants look (temperature upper garment)
    //   7     shorts look (temperature upper garment)
    //   8     kilt look (temperature upper garment)
    //   9     flat-cap look (temperature upper garment)
    //   10    Giants-cap look (temperature upper garment)
    //   11    bonnet look (temperature upper garment)
    //   12    Tilley look (temperature upper garment)
    //   13    Glengarry look (temperature upper garment)
    //   14    ball-cap look (temperature upper garment)
    //   15    camo sun-hat look (temperature upper garment)
    //   16    tweed flat-cap look (temperature upper garment)
    //   17    toque look (puffer — its only outfit, demo forces it so
    //         the look is always demonstrated)
    //   18    sou'wester look (temperature upper garment)
    //   19    trapper look (parka)
    // The old modulo cycle could reach the temperature outfit before one
    // of the final hat looks, so a hat was never demonstrated in some
    // starting bands. This fixed sequence always reaches every look.
    val lookCount = if (tapToCycle) garments.size + 14 else garments.size
    val demoSteps = (0 until lookCount).toList()
    LaunchedEffect(tapOverride) {
        val cur = tapOverride ?: return@LaunchedEffect
        kotlinx.coroutines.delay(1000)
        // Run the whole sequence once, then settle back on the
        // temperature-correct outfit (previously this stopped as soon
        // as it reached bandIdx, which could be before the hat looks).
        val pos = demoSteps.indexOf(cur) + 1
        tapOverride = if (pos >= demoSteps.size) null else demoSteps[pos]
    }
    val lookIdx = cycleIndex?.mod(garments.size) ?: tapOverride ?: bandIdx
    val demoRain = tapToCycle && lookIdx == garments.size + 12
    val demoSnow = tapToCycle && lookIdx == garments.size + 13
    val demoFlatCap = tapToCycle && lookIdx == garments.size + 3
    val demoGiantsCap = tapToCycle && lookIdx == garments.size + 4
    val demoBonnet = tapToCycle && lookIdx == garments.size + 5
    val demoTilley = tapToCycle && lookIdx == garments.size + 6
    val demoGlengarry = tapToCycle && lookIdx == garments.size + 7
    val demoBallCap = tapToCycle && lookIdx == garments.size + 8
    val demoCamoSun = tapToCycle && lookIdx == garments.size + 9
    val demoTweedCap = tapToCycle && lookIdx == garments.size + 10
    val demoToque = tapToCycle && lookIdx == garments.size + 11
    val shownIdx = when (lookIdx) {
        garments.size + 13 -> 0
        garments.size + 11 -> 0
        garments.size, garments.size + 1, garments.size + 2, garments.size + 3, garments.size + 4, garments.size + 5, garments.size + 6, garments.size + 7, garments.size + 8, garments.size + 9, garments.size + 10, garments.size + 12 -> bandIdx
        else -> lookIdx
    }
    val garment = garments[shownIdx]
    // Demo hats override weather hats so each is always shown. Outside
    // the demo, snow takes precedence over rain, and both override the
    // casual hats (1-minute rotation). The toque is puffer-only: in the
    // rotation it appears only while the puffer is worn (shownIdx 0),
    // otherwise that minute is bald; the demo forces puffer+toque.
    val anyDemoCasual = demoFlatCap || demoGiantsCap || demoBonnet || demoTilley || demoGlengarry || demoBallCap || demoCamoSun || demoTweedCap || demoToque
    val showSnowHat = demoSnow || (!demoRain && !anyDemoCasual && snowHat)
    val showRainHat = demoRain || (!demoSnow && !anyDemoCasual && rainHat && !snowHat)
    val showFlatCap = demoFlatCap || (!demoRain && !demoSnow && !demoGiantsCap && !demoBonnet && !demoTilley && !demoGlengarry && !demoBallCap && !demoCamoSun && !demoTweedCap && !demoToque && !rainHat && !snowHat && flatCap)
    val showGiantsCap = demoGiantsCap || (!demoRain && !demoSnow && !demoFlatCap && !demoBonnet && !demoTilley && !demoGlengarry && !demoBallCap && !demoCamoSun && !demoTweedCap && !demoToque && !rainHat && !snowHat && giantsCap)
    val showBonnet = demoBonnet || (!demoRain && !demoSnow && !demoFlatCap && !demoGiantsCap && !demoTilley && !demoGlengarry && !demoBallCap && !demoCamoSun && !demoTweedCap && !demoToque && !rainHat && !snowHat && bonnet)
    val showTilley = demoTilley || (!demoRain && !demoSnow && !demoFlatCap && !demoGiantsCap && !demoBonnet && !demoGlengarry && !demoBallCap && !demoCamoSun && !demoTweedCap && !demoToque && !rainHat && !snowHat && tilley)
    val showGlengarry = demoGlengarry || (!demoRain && !demoSnow && !demoFlatCap && !demoGiantsCap && !demoBonnet && !demoTilley && !demoBallCap && !demoCamoSun && !demoTweedCap && !demoToque && !rainHat && !snowHat && glengarry)
    val showBallCap = demoBallCap || (!demoRain && !demoSnow && !demoFlatCap && !demoGiantsCap && !demoBonnet && !demoTilley && !demoGlengarry && !demoCamoSun && !demoTweedCap && !demoToque && !rainHat && !snowHat && ballCap)
    val showCamoSun = demoCamoSun || (!demoRain && !demoSnow && !demoFlatCap && !demoGiantsCap && !demoBonnet && !demoTilley && !demoGlengarry && !demoBallCap && !demoTweedCap && !demoToque && !rainHat && !snowHat && camoSun)
    val showTweedCap = demoTweedCap || (!demoRain && !demoSnow && !demoFlatCap && !demoGiantsCap && !demoBonnet && !demoTilley && !demoGlengarry && !demoBallCap && !demoCamoSun && !demoToque && !rainHat && !snowHat && tweedCap)
    val showToque = demoToque || (!demoRain && !demoSnow && !demoFlatCap && !demoGiantsCap && !demoBonnet && !demoTilley && !demoGlengarry && !demoBallCap && !demoCamoSun && !demoTweedCap && !rainHat && !snowHat && toque && shownIdx == 0)
    // Hat identity drives the shrink -> poof -> grow transition: whenever
    // it changes, the old hat shrinks away, a poof bursts on his head,
    // then the new hat grows in (bald just poofs and stays bald).
    val currentHat = when {
        showSnowHat -> KelvinHat.SNOW
        showRainHat -> KelvinHat.RAIN
        showFlatCap -> KelvinHat.FLAT_CAP
        showGiantsCap -> KelvinHat.GIANTS_CAP
        showBonnet -> KelvinHat.BONNET
        showTilley -> KelvinHat.TILLEY
        showGlengarry -> KelvinHat.GLENGARRY
        showBallCap -> KelvinHat.BALL_CAP
        showCamoSun -> KelvinHat.CAMO_SUN
        showTweedCap -> KelvinHat.TWEED_CAP
        showToque -> KelvinHat.TOQUE
        else -> KelvinHat.NONE
    }
    var displayedHat by remember { mutableStateOf(currentHat) }
    val hatAnim = remember { Animatable(1f) }
    LaunchedEffect(currentHat) {
        if (currentHat == displayedHat) return@LaunchedEffect
        // Shrink out (0.22s), poof (0.18s), grow in (0.28s).
        hatAnim.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
        displayedHat = currentHat
        hatAnim.animateTo(1f, tween(460, easing = FastOutSlowInEasing))
    }
    val hatScaleNow = hatAnim.value.coerceIn(0f, 1f)
    val poofProgress = if (hatScaleNow < 0.05f) 0f else if (hatScaleNow > 0.4f) 1f else (hatScaleNow - 0.05f) / 0.35f
    // Kelvin's stack: single kelvinbase, then the Saltire tank under
    // everything except the hottest band (band 5 has NO top at all —
    // just base + bottoms; band 4 is tank-only). Bottoms sit over the
    // tank and under the upper garment. Bottoms setting: kilt
    // everywhere, or trousers by outfit band (long pants on cold
    // outfits, shorts on warm ones). Demo bottoms looks override it.
    val baseRes = R.drawable.about_walker_plain
    val bottomsRes = when {
        tapToCycle && lookIdx == garments.size -> R.drawable.clothing_pants
        tapToCycle && lookIdx == garments.size + 1 -> R.drawable.clothing_shorts
        tapToCycle && lookIdx == garments.size + 2 -> R.drawable.clothing_kilt
        !trousersMode -> R.drawable.clothing_kilt
        shownIdx in 0..2 -> R.drawable.clothing_pants
        else -> R.drawable.clothing_shorts
    }
    val bubbleText = if (captionTemp != null && tapOverride != null) {
        when (lookIdx) {
            0 -> "Brrr! $captionTemp"
            1 -> "Cosy $captionTemp"
            2 -> "Light jacket $captionTemp"
            3 -> "T-shirt weather $captionTemp"
            4 -> "Saltire tank $captionTemp!"
            5 -> "Bare $captionTemp!"
            6 -> "Pants $captionTemp"
            7 -> "Shorts $captionTemp"
            8 -> "Kilt $captionTemp!"
            9 -> "Flat cap $captionTemp"
            10 -> "Giants cap $captionTemp"
            11 -> "Bonnet $captionTemp"
            12 -> "Tilley $captionTemp"
            13 -> "Glengarry $captionTemp"
            14 -> "Ball cap $captionTemp"
            15 -> "Camo sun hat $captionTemp"
            16 -> "Tweed cap $captionTemp"
            17 -> "Toque $captionTemp"
            18 -> "Sou'wester! $captionTemp"
            else -> "Trapper hat! $captionTemp"
        }
    } else null
    Box(
        modifier
            .size(
                width = if (bubbleText != null) (272f * scale).dp else (125f * scale).dp,
                height = (221f * scale).dp + if (showName) (24f * scale).dp else 0.dp,
            )
            .then(
                if (tapToCycle) {
                    Modifier.clickable {
                        if (tapOverride == null) tapOverride = (bandIdx + 1) % lookCount
                    }
                } else Modifier,
            ),
    ) {
        Box(Modifier.align(Alignment.Center).size(width = (125f * scale).dp, height = (221f * scale).dp)) {
            androidx.compose.foundation.Image(
                painterResource(baseRes),
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
            )
            // Saltire tank: over the base and under bottoms/tops — except
            // the hottest band (5), which wears no top at all.
            if (shownIdx != 5) {
                androidx.compose.foundation.Image(
                    painterResource(R.drawable.clothing_tank),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                )
            }
            if (bottomsRes != 0) {
                // Bottoms layer: drawn between base and upper garment,
                // full-size like the other garment overlays.
                androidx.compose.foundation.Image(
                    painterResource(bottomsRes),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                )
            }
            if (garment > 0) {
                // Upper garment, native-fit on the new canvas (no oversize).
                androidx.compose.foundation.Image(
                    painterResource(garment),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                )
            }
            // Current hat with shrink/poof/grow transition (pivot at the
            // crown centre-top, so it grows out of his head).
            val hatRes = when (displayedHat) {
                KelvinHat.FLAT_CAP -> R.drawable.hat_flatcap
                KelvinHat.GIANTS_CAP -> R.drawable.hat_giants
                KelvinHat.BONNET -> R.drawable.hat_bonnet
                KelvinHat.TILLEY -> R.drawable.hat_tilley
                KelvinHat.GLENGARRY -> R.drawable.hat_glengarry
                KelvinHat.BALL_CAP -> R.drawable.hat_ballcap
                KelvinHat.CAMO_SUN -> R.drawable.hat_camo
                KelvinHat.TWEED_CAP -> R.drawable.hat_tweed
                KelvinHat.TOQUE -> R.drawable.hat_toque
                KelvinHat.RAIN -> R.drawable.hat_rain
                KelvinHat.SNOW -> R.drawable.hat_trapper
                KelvinHat.NONE -> 0
            }
            if (hatRes != 0 && hatScaleNow > 0.01f) {
                androidx.compose.foundation.Image(
                    painterResource(hatRes),
                    contentDescription = null,
                    modifier = Modifier.matchParentSize()
                        .graphicsLayer(
                            transformOrigin = TransformOrigin(0.5f, 0.08f),
                            scaleX = hatScaleNow,
                            scaleY = hatScaleNow,
                            alpha = hatScaleNow,
                        ),
                    contentScale = androidx.compose.ui.layout.ContentScale.FillBounds,
                )
            }
            if (poofProgress in 0.01f..0.99f) {
                HatPoof(scale, poofProgress)
            }
            if (showName) {
                // Nameplate under the base disc (main page only).
                Text(
                    "Kelvin",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = (6f * scale).dp),
                )
            }
        }
        if (bubbleText != null) {
            val ink = Color(0xFF1A1A1A)
            Row(
                Modifier
                    .align(Alignment.TopEnd)
                    .offset(y = (14f * scale).dp)
                    .widthIn(max = (152f * scale).dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Pointy tail aimed left at his head, tucked under the
                // bubble's left edge so it reads as coming from him.
                Canvas(
                    Modifier
                        .size(width = (12f * scale).dp, height = (20f * scale).dp)
                        .offset(x = (6f * scale).dp),
                ) {
                    val tail = Path().apply {
                        moveTo(size.width, 0f)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height * 0.62f)
                        close()
                    }
                    drawPath(tail, Color.White)
                    drawPath(tail, ink, style = Stroke(width = 1.5.dp.toPx()))
                }
                Box(
                    Modifier
                        .background(Color.White, RoundedCornerShape(12.dp))
                        .border(1.5.dp, ink, RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Text(
                        bubbleText,
                        color = ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                    )
                }
            }
        }
    }
}

/**
 * Speak pill in the screensaver's top row: same utterance as the
 * double-tap, but a dedicated tap target — the double-tap sometimes
 * lands as two single taps and dismisses the dream instead.
 * [onSpeak] is re-evaluated per press (via rememberUpdatedState).
 */
@Composable
private fun SpeakButton(onSpeak: () -> Unit) {
    val speak = androidx.compose.runtime.rememberUpdatedState(onSpeak)
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.Black.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
        modifier = Modifier.clickable { speak.value() },
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painterResource(R.drawable.rounded_volume_up_24),
                contentDescription = "Speak weather",
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
            Text(
                "Speak",
                color = Color.White,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun DndToggleButton(onSpeak: (() -> Unit)? = null) {
    val context = LocalContext.current
    val nm = remember(context) { context.getSystemService(NotificationManager::class.java) }
    var filter by remember(context) {
        mutableIntStateOf(
            runCatching { nm?.currentInterruptionFilter }.getOrNull()
                ?: NotificationManager.INTERRUPTION_FILTER_ALL
        )
    }
    val dndOn = filter != NotificationManager.INTERRUPTION_FILTER_ALL
    val speechPrefs = remember(context) {
        context.getSharedPreferences("screensaver_speech", android.content.Context.MODE_PRIVATE)
    }
    var useAiBrief by remember(context) { mutableStateOf(speechPrefs.getBoolean("brief_ai", true)) }
    Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = Alignment.TopCenter) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (onSpeak != null) SpeakButton(onSpeak)
            Surface(
                shape = RoundedCornerShape(50),
                color = if (dndOn) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = if (dndOn) 0f else 0.7f)),
                modifier = Modifier.clickable {
                    val manager = nm ?: return@clickable
                    if (!manager.isNotificationPolicyAccessGranted) {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    } else {
                        // Priority (not total silence): the user's system
                        // DND priority rules for callers/apps still apply.
                        val target = if (dndOn) {
                            NotificationManager.INTERRUPTION_FILTER_ALL
                        } else {
                            NotificationManager.INTERRUPTION_FILTER_PRIORITY
                        }
                        runCatching { manager.setInterruptionFilter(target) }
                        filter = runCatching { manager.currentInterruptionFilter }.getOrDefault(target)
                    }
                },
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        painterResource(R.drawable.rounded_notifications_24),
                        contentDescription = if (dndOn) "Do not disturb on" else "Do not disturb off",
                        tint = if (dndOn) MaterialTheme.colorScheme.onPrimary else Color.White,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        "DND",
                        color = if (dndOn) MaterialTheme.colorScheme.onPrimary else Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = if (useAiBrief) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = if (useAiBrief) 0f else 0.7f)),
                modifier = Modifier.clickable {
                    useAiBrief = !useAiBrief
                    speechPrefs.edit().putBoolean("brief_ai", useAiBrief).apply()
                },
            ) {
                Text(
                    if (useAiBrief) "AI brief" else "Full brief",
                    color = if (useAiBrief) MaterialTheme.colorScheme.onPrimary else Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun rememberUseAiBrief(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        context.getSharedPreferences("screensaver_speech", android.content.Context.MODE_PRIVATE)
            .getBoolean("brief_ai", true)
    }
}

@Composable
private fun rememberSeasonalOverlay(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        com.walkerware.climate.data.repository.SettingsRepository(context).isSeasonalOverlayEnabled()
    }
}

private fun screensaverSpeechText(
    context: Context,
    snapshot: WeatherSnapshot?,
    units: com.walkerware.climate.weather.WeatherUnits,
    nowMillis: Long,
): String {
    val time = DateFormat.getTimeFormat(context).format(Date(nowMillis))
    val parts = mutableListOf("It's $time.")
    if (snapshot == null) return parts.joinToString(" ")
    // An urgent alert comes first: it is the one thing the brief must not bury.
    snapshot.activeAlerts(nowMillis).firstOrNull { it.isUrgent }?.let { alert ->
        parts += "Weather alert: " + alert.headline.trim().trimEnd('.') + "."
    }
    fun degrees(celsius: Double): String =
        WeatherFormat.temperature(celsius, units.temperature).replace("°", " degrees")
    val tempSentence = StringBuilder("Temperature ").append(degrees(snapshot.tempC))
    if (kotlin.math.abs(snapshot.feelsLikeC - snapshot.tempC) >= 2.0) {
        tempSentence.append(", feels like ").append(degrees(snapshot.feelsLikeC))
    }
    parts += "$tempSentence."
    // Same verbiage as the in-app brief when the advisor has one cached
    // (and the screensaver brief toggle is on AI); otherwise the composed
    // longer brief below.
    val useAiBrief = context.getSharedPreferences("screensaver_speech", android.content.Context.MODE_PRIVATE)
        .getBoolean("brief_ai", true)
    val brief = if (useAiBrief) {
        AiAdvisor.cached(context, snapshot, units)?.trim()?.trimEnd('.')
    } else null
    if (!brief.isNullOrBlank()) {
        parts += "$brief."
        return parts.joinToString(" ")
    }
    snapshot.conditionText.trim().takeIf { it.isNotBlank() }?.let { condition ->
        parts += condition.replaceFirstChar { it.uppercase() }.trimEnd('.') + "."
    }
    if (snapshot.windKph > 1.0) {
        val wind = StringBuilder("Wind ")
        snapshot.extras?.windDirectionDeg?.let { degrees ->
            wind.append(spokenCompass(degrees)).append(' ')
        }
        wind.append(WeatherFormat.wind(snapshot.windKph, units.wind, context))
        val gust = snapshot.extras?.windGustKph
        if (gust != null && gust >= snapshot.windKph + 10.0) {
            wind.append(" gusting ").append(WeatherFormat.wind(gust, units.wind, context))
        }
        parts += "$wind."
    }
    parts += "High ${degrees(snapshot.todayHighC(nowMillis))}, low ${degrees(snapshot.todayLowC(nowMillis))}."
    return parts.joinToString(" ")
}

/** Full compass names for speech (the display helper returns abbreviations). */
private fun spokenCompass(degrees: Double): String {
    val names = listOf(
        "north", "north-northeast", "northeast", "east-northeast",
        "east", "east-southeast", "southeast", "south-southeast",
        "south", "south-southwest", "southwest", "west-southwest",
        "west", "west-northwest", "northwest", "north-northwest",
    )
    val normalized = ((degrees % 360.0) + 360.0) % 360.0
    return names[((normalized + 11.25) / 22.5).toInt() % 16]
}
