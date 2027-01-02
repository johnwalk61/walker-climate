package com.walkerware.climate.weather.wallpaper

import android.app.KeyguardManager
import android.app.WallpaperColors
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp
import androidx.core.content.ContextCompat
import com.walkerware.climate.R
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.ui.features.weather.KelvinHat
import com.walkerware.climate.ui.features.weather.rainHatWanted
import com.walkerware.climate.ui.features.weather.snowHatWanted
import com.walkerware.climate.ui.features.weather.WeatherPalette
import com.walkerware.climate.ui.features.weather.atSkyTime
import com.walkerware.climate.ui.features.weather.drawSkyBody
import com.walkerware.climate.ui.features.weather.drawableRes
import com.walkerware.climate.ui.features.weather.sceneTint
import com.walkerware.climate.ui.features.weather.skySunAnchor
import com.walkerware.climate.utils.DeviceUtils
import com.walkerware.climate.weather.WeatherFormat
import com.walkerware.climate.weather.WeatherRepository
import com.walkerware.climate.weather.effects.SunAnchor
import com.walkerware.climate.weather.effects.WeatherEffectSpec
import com.walkerware.climate.weather.effects.WeatherEffectsRenderer
import com.walkerware.climate.weather.effects.WeatherSimulation
import com.walkerware.climate.weather.model.WeatherSnapshot
import com.walkerware.climate.weather.scene.LocationScene
import com.walkerware.climate.weather.scene.SceneCatalog
import com.walkerware.climate.weather.scene.SceneDrawable
import com.walkerware.climate.weather.scene.SceneRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.sqrt

class ClimateWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = WeatherEngine()

    private inner class WeatherEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        private val handler = Handler(Looper.getMainLooper())
        private val settings = SettingsRepository(applicationContext)
        private val renderer = WeatherEffectsRenderer()
        // Device tilt for precipitation physics (same smoothing/rotation
        // handling as the screensaver SeasonalOverlay).
        private var tiltRotation = Surface.ROTATION_0
        private var tiltSensor: Sensor? = null
        private val tiltListener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawX = event.values.getOrElse(0) { 0f }
                val rawY = event.values.getOrElse(1) { 0f }
                val (ax, ay) = when (tiltRotation) {
                    Surface.ROTATION_90 -> -rawY to rawX
                    Surface.ROTATION_180 -> -rawX to -rawY
                    Surface.ROTATION_270 -> rawY to -rawX
                    else -> rawX to rawY
                }
                var nx = (-ax * 0.102f).coerceIn(-1f, 1f)
                var ny = (ay * 0.102f).coerceIn(-1f, 1f)
                if (kotlin.math.abs(nx) < 0.06f) nx = 0f
                if (kotlin.math.abs(nx) < 0.15f && kotlin.math.abs(ny) < 0.25f) ny = 0.55f
                renderer.tiltX = renderer.tiltX * 0.82f + nx * 0.18f
                renderer.tiltY = renderer.tiltY * 0.82f + ny * 0.18f
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        private val drawScope = CanvasDrawScope()
        private val density = Density(resources.displayMetrics.density)
        private val skyPaint = Paint()
        private val bmpCache = mutableMapOf<Int, Bitmap>()
        // Hat transition: shrink out -> poof -> grow in (mirrors the app).
        private var displayedHat = KelvinHat.NONE
        private var hatAnimStart = -1L
        private var hatAnimFrom = KelvinHat.NONE
        private var hatAnimTo = KelvinHat.NONE
        // Wallpaper casual-hat rotation (wallpaper only; the app and
        // screensaver keep their 1-minute cycle): a new hat every
        // 5 minutes, and a fresh shuffle on every unlock. Slots use the
        // same 0..9 numbering as casualHatWanted().
        private var wallpaperHatSlot = -1
        private var wallpaperHatBlock = -1L
        private var wallpaperHatSalt = 0L
        private var lastUnlockHatRotateAt = 0L
        private val funkoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val scenePaint = Paint()
        private val fadePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
        private var realSnapshot: WeatherSnapshot? = null
        private var shown: Presentation? = null
        private var sceneDrawable: Drawable? = null
        private var sceneJob: Job? = null
        private var visible = false
        private var offsetX = 0.5f
        private val start = System.nanoTime()
        private var lastFrame = 0L
        private var zoom = 1f
        private var zoomVelocity = 0f
        private var systemZoom = 0f

        private val keyguard = getSystemService(KeyguardManager::class.java)
        private var locked = false
        private val power = getSystemService(PowerManager::class.java)
        private var lockCheckedAt = 0L
        private var smooth = settings.isWallpaperSmoothEnabled()
        private var skyKey: List<Any>? = null
        private var reportedColors: List<Int>? = null
        private var fadeTop = Float.NaN
        private var fadeBottom = Float.NaN

        private val frame = object : Runnable {
            override fun run() {
                drawFrame()
                scheduleNext()
            }
        }

        private val vsyncFrame = Choreographer.FrameCallback {
            drawFrame()
            scheduleNext()
        }

        private fun scheduleNext() {
            if (!visible) return
            if (smooth) Choreographer.getInstance().postFrameCallback(vsyncFrame) else handler.postDelayed(frame, FRAME_MS)
        }

        private fun stopFrames() {
            handler.removeCallbacks(frame)
            Choreographer.getInstance().removeFrameCallback(vsyncFrame)
        }

        private fun checkLock(nanos: Long) {
            if (nanos - lockCheckedAt < LOCK_CHECK_NS) return
            lockCheckedAt = nanos
            val nowLocked = keyguard?.isKeyguardLocked == true
            // Unlock transition -> Kelvin gets a fresh hat right away.
            if (locked && !nowLocked) rotateHatForUnlock()
            locked = nowLocked
        }

        private fun rotateHatForUnlock() {
            val now = System.currentTimeMillis()
            if (now - lastUnlockHatRotateAt < 1_500L) return
            lastUnlockHatRotateAt = now
            wallpaperHatSalt++
            wallpaperHatBlock = now / 300_000L
            wallpaperHatSlot = differentHatSlot(
                wallpaperHatSlot,
                now xor (wallpaperHatSalt * 2654435761L),
            )
        }

        private fun seededHatSlot(block: Long, salt: Long): Int {
            var s = block * 2654435761L + salt * 40503L + 1013904223L
            s = s * 1664525L + 1013904223L
            return ((s ushr 16) % 10L).toInt()
        }

        private fun differentHatSlot(prev: Int, seed: Long): Int {
            val s = seed * 1664525L + 1013904223L
            val offset = 1 + (((s ushr 16) % 9L).toInt())
            return Math.floorMod(prev + offset, 10)
        }

        private fun wallpaperCasualSlot(): Int {
            val now = System.currentTimeMillis()
            val block = now / 300_000L
            if (wallpaperHatSlot < 0) {
                wallpaperHatBlock = block
                wallpaperHatSlot = seededHatSlot(block, wallpaperHatSalt)
            } else if (block != wallpaperHatBlock) {
                wallpaperHatBlock = block
                wallpaperHatSlot = differentHatSlot(
                    wallpaperHatSlot,
                    block xor (wallpaperHatSalt shl 32),
                )
            }
            return wallpaperHatSlot
        }

        private fun advanceZoom(dt: Float) {
            val target = if (locked) LOCKED_ZOOM else 1f
            val force = ZOOM_STIFFNESS * (target - zoom) - 2f * sqrt(ZOOM_STIFFNESS) * zoomVelocity
            zoomVelocity += force * dt
            zoom += zoomVelocity * dt
        }

        private val settingsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            shown = null
            val nextSmooth = settings.isWallpaperSmoothEnabled()
            if (nextSmooth != smooth) {
                smooth = nextSmooth
                stopFrames()
                scheduleNext()
            }
            loadScene()
        }

        private val screenOffReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = reportColors()
        }

        private fun startTilt() {
            val manager = applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
            val sensor = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            tiltSensor = sensor
            tiltRotation = runCatching {
                @Suppress("DEPRECATION") applicationContext.getSystemService(android.view.WindowManager::class.java)?.defaultDisplay?.rotation
            }.getOrNull() ?: Surface.ROTATION_0
            manager.registerListener(tiltListener, sensor, SensorManager.SENSOR_DELAY_UI)
            renderer.tiltActive = true
        }

        private fun stopTilt() {
            val manager = applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            manager?.unregisterListener(tiltListener)
            tiltSensor = null
            renderer.tiltActive = false
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            ContextCompat.registerReceiver(applicationContext, screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
            settings.registerChangeListener(settingsListener)
            scope.launch { SceneCatalog.scenes.drop(1).collect { loadScene() } }
            scope.launch {
                WeatherRepository.ensureLoaded(applicationContext)
                if (WeatherRepository.isStale(applicationContext)) launch { WeatherRepository.refresh(applicationContext) }
                WeatherRepository.state.collect { state ->
                    val placeChanged = state.snapshot?.locationName != realSnapshot?.locationName
                    realSnapshot = state.snapshot
                    shown = null
                    if (placeChanged || sceneDrawable == null) loadScene()
                    reportColors()
                }
            }
        }

        private fun loadScene() {
            val current = realSnapshot ?: return
            sceneJob?.cancel()
            sceneJob = scope.launch {
                val scene = runCatching { SceneRepository.current(applicationContext, current.locationName) }.getOrNull()
                sceneDrawable = when (scene) {
                    is LocationScene.Generic -> ContextCompat.getDrawable(applicationContext, scene.type.drawableRes)?.mutate()
                    is LocationScene.Place -> SceneDrawable(scene.place.scene)
                    null -> null
                }
            }
        }

        @RequiresApi(Build.VERSION_CODES.O_MR1)
        override fun onComputeColors(): WallpaperColors? {
            val colors = reportedColors ?: currentColors()?.also { reportedColors = it } ?: return null
            val (primary, secondary, tertiary) = colors
            return WallpaperColors(Color.valueOf(primary), Color.valueOf(secondary), Color.valueOf(tertiary))
        }

        private fun currentColors(): List<Int>? {
            val presentation = present(System.currentTimeMillis())
            if (presentation.snapshot == null) return null
            return with(presentation.palette) { listOf(glow.toArgb(), glowSecondary.toArgb(), accent.toArgb()) }
        }

        private fun reportColors() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O_MR1) return
            if (reportedColors != null && power?.isInteractive != false) return
            val colors = currentColors() ?: return
            if (colors == reportedColors) return
            reportedColors = colors
            notifyColorsChanged()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            stopFrames()
            if (visible) {
                lastFrame = 0L
                lockCheckedAt = 0L
                startTilt()
                handler.post(frame)
            } else {
                stopTilt()
                if (power?.isInteractive == false) {
                    zoom = 0f
                    zoomVelocity = 0f
                }
            }
        }

        override fun onZoomChanged(zoom: Float) {
            systemZoom = zoom.coerceIn(0f, 1f)
            if (!visible) drawFrame()
        }

        override fun onOffsetsChanged(xOffset: Float, yOffset: Float, xOffsetStep: Float, yOffsetStep: Float, xPixelOffset: Int, yPixelOffset: Int) {
            offsetX = xOffset
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            stopFrames()
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            stopTilt()
            stopFrames()
            applicationContext.unregisterReceiver(screenOffReceiver)
            settings.unregisterChangeListener(settingsListener)
            scope.cancel()
            super.onDestroy()
        }

        private fun present(now: Long): Presentation {
            shown?.takeIf { now / 60_000L == it.minute }?.let { return it }
            val simulation = settings.getSimulatedWeather()
            val timeOverride = settings.getSimulatedTimeOfDay()
            val tempOverride = settings.getSimulatedTempC()
            val fetched = realSnapshot
                ?.let { real ->
                    simulation?.let { WeatherSimulation.apply(real, it) }
                        ?: real.atTime(WeatherSimulation.timeFor(real, timeOverride, now)) { WeatherFormat.conditionLabel(applicationContext, it) }
                }
                ?.let { WeatherSimulation.withTimeOfDay(it, timeOverride) }
                ?.let { s -> tempOverride?.let { s.copy(tempC = it) } ?: s }
            val clock = WeatherSimulation.timeFor(fetched, timeOverride, now)
            val snapshot = fetched?.atSkyTime(clock)
            val effects = snapshot != null && settings.isWallpaperEffectsEnabled() && settings.isWeatherEffectsEnabled() && !DeviceUtils.isPowerSaveMode(applicationContext)
            val spec = if (effects && snapshot != null) simulation?.spec ?: WeatherEffectSpec.from(snapshot) else WeatherEffectSpec.None
            return Presentation(snapshot, WeatherPalette.from(snapshot, clock, timeOverride), spec, clock, now / 60_000L).also { shown = it }
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: runCatching { holder.lockCanvas() }.getOrNull() ?: return
            try {
                draw(canvas)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        private fun draw(canvas: Canvas) {
            val width = canvas.width.toFloat()
            val height = canvas.height.toFloat()
            val now = System.currentTimeMillis()
            val nanos = System.nanoTime()
            checkLock(nanos)
            val dt = if (lastFrame == 0L) 0f else ((nanos - lastFrame) / 1_000_000_000f).coerceIn(0f, 0.1f)
            lastFrame = nanos
            advanceZoom(dt)
            val presentation = present(now)
            val palette = presentation.palette
            val intro = zoom * (1f - systemZoom * OVERLAY_DEPTH)

            val colors = intArrayOf(palette.glow.toArgb(), palette.glowSecondary.toArgb(), palette.base.toArgb(), palette.base.toArgb())
            val key = listOf(height, colors[0], colors[1], colors[2])
            if (key != skyKey) {
                skyPaint.shader = LinearGradient(0f, 0f, 0f, height, colors, floatArrayOf(0f, 0.4f, 0.8f, 1f), Shader.TileMode.CLAMP)
                skyKey = key
            }
            canvas.drawRect(0f, 0f, width, height, skyPaint)

            val composeCanvas = ComposeCanvas(canvas)
            presentation.snapshot?.let { snapshot ->
                val skyHeight = height * SKY_FRACTION
                canvas.save()
                lerp(SKY_START_SCALE, 1f, intro).let { canvas.scale(it, it, width / 2f, skyHeight * 0.66f) }
                drawScope.draw(density, LayoutDirection.Ltr, composeCanvas, Size(width, skyHeight)) { drawSkyBody(snapshot, presentation.clock) }
                canvas.restore()
            }

            sceneDrawable?.let { drawable ->
                val bottom = height * SCENE_BOTTOM
                canvas.save()
                lerp(SCENE_START_SCALE, 1f, intro).let { canvas.scale(it, it, width / 2f, bottom) }
                drawScene(canvas, drawable, palette, width, bottom)
                canvas.restore()
            }

            presentation.snapshot?.let { drawFunko(canvas, it, width, height) }

            val t = (nanos - start) / 1_000_000_000f
            renderer.update(presentation.spec)
            canvas.save()
            lerp(EFFECTS_START_SCALE, 1f, intro).let { canvas.scale(it, it, width / 2f, height / 2f) }
            drawScope.draw(density, LayoutDirection.Ltr, composeCanvas, Size(width, height)) {
                val anchor = presentation.snapshot?.let { sunInEffects(it, presentation.clock, width, height, intro) }
                renderer.draw(this, t, dt, EFFECT_STRENGTH, anchor)
            }
            canvas.restore()
        }

        // The sky and the effects zoom around different points, so the rays' origin is mapped from one to the other.
        private fun DrawScope.sunInEffects(snapshot: WeatherSnapshot, time: Long, width: Float, height: Float, intro: Float): SunAnchor? {
            val skyHeight = height * SKY_FRACTION
            val anchor = skySunAnchor(snapshot, time, Size(width, skyHeight)) ?: return null
            val skyPivot = Offset(width / 2f, skyHeight * 0.66f)
            val effectsPivot = Offset(width / 2f, height / 2f)
            val onScreen = skyPivot + (anchor.offset - skyPivot) * lerp(SKY_START_SCALE, 1f, intro)
            return SunAnchor(effectsPivot + (onScreen - effectsPivot) / lerp(EFFECTS_START_SCALE, 1f, intro), anchor.strength)
        }

        private fun bmp(resId: Int): Bitmap =
            bmpCache.getOrPut(resId) { BitmapFactory.decodeResource(resources, resId) }

        // Large Funko dressed for the current weather, drawn when the
        // "Funko on wallpaper" setting is on. Mirrors WhatToWearIcon:
        // kelvinbase -> Saltire tank (always) -> bottoms -> top -> hat,
        // all native-fit on the 890x1441 canvas.
        private fun drawFunko(canvas: Canvas, snapshot: WeatherSnapshot, width: Float, height: Float) {
            if (!settings.isFunkoWallpaperEnabled()) return
            val dressedFor = snapshot.feelsLikeC - settings.getOutfitTempOffsetC().toDouble()
            val bandIdx = when {
                dressedFor <= 4.0 -> 0
                dressedFor <= 10.0 -> 1
                dressedFor <= 16.0 -> 2
                dressedFor <= 22.0 -> 3
                dressedFor <= 26.0 -> 4
                else -> 5
            }
            val garments = listOf(
                R.drawable.clothing_parka, R.drawable.clothing_sweater, R.drawable.clothing_lightjacket,
                R.drawable.clothing_tee, 0, 0,
            )
            val garmentRes = garments[bandIdx]
            // Bottoms toggle mirrors WhatToWearIcon: single kelvinbase,
            // Saltire tank under bottoms/top except hottest band (5),
            // which wears no top at all.
            val trousersMode = settings.isFunkoTrousers()
            val baseRes = R.drawable.about_walker_plain
            val bottomsRes = if (!trousersMode) {
                R.drawable.clothing_kilt
            } else when (bandIdx) {
                0, 1, 2 -> R.drawable.clothing_pants
                else -> R.drawable.clothing_shorts
            }
            val figH = minOf(height * 0.60f, width * 0.66f * (1441f / 890f))
            val figW = figH * (890f / 1441f)
            val left = (width - figW) / 2f
            // Raised into the upper screen so the home-screen icon rows sit
            // below him instead of hiding him (was 0.92 = near the bottom).
            val bottom = height * 0.74f
            val top = bottom - figH
            val rect = RectF(left, top, left + figW, bottom)
            canvas.drawBitmap(bmp(baseRes), null, rect, funkoPaint)
            // Saltire tank under bottoms and top (skipped at band 5).
            if (bandIdx != 5) {
                canvas.drawBitmap(bmp(R.drawable.clothing_tank), null, rect, funkoPaint)
            }
            if (bottomsRes != 0) {
                canvas.drawBitmap(bmp(bottomsRes), null, rect, funkoPaint)
            }
            if (garmentRes > 0) {
                canvas.drawBitmap(bmp(garmentRes), null, rect, funkoPaint)
            }
            val showSnow = snowHatWanted(snapshot)
            val showRain = rainHatWanted(snapshot) && !showSnow
            // Wallpaper-only casual rotation: new hat every 5 minutes and
            // on unlock (see wallpaperCasualSlot/rotateHatForUnlock).
            val casualSlot = wallpaperCasualSlot()
            val targetHat = when {
                showSnow -> KelvinHat.SNOW
                showRain -> KelvinHat.RAIN
                casualSlot == 0 -> KelvinHat.FLAT_CAP
                casualSlot == 1 -> KelvinHat.GIANTS_CAP
                casualSlot == 2 -> KelvinHat.BONNET
                casualSlot == 3 -> KelvinHat.TILLEY
                casualSlot == 4 -> KelvinHat.GLENGARRY
                casualSlot == 5 -> KelvinHat.BALL_CAP
                casualSlot == 7 -> KelvinHat.CAMO_SUN
                casualSlot == 8 -> KelvinHat.TWEED_CAP
                // Toque is puffer-only: only while band 0 is worn.
                casualSlot == 6 && bandIdx == 0 -> KelvinHat.TOQUE
                else -> KelvinHat.NONE
            }
            drawHatTransition(canvas, rect, targetHat)
        }

        private fun hatResOf(hat: KelvinHat): Int = when (hat) {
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

        // Shrink out (220ms) -> poof -> grow in (280ms), pivot at the
        // crown centre-top so hats grow out of / shrink into his head.
        private fun drawHatTransition(canvas: Canvas, rect: RectF, targetHat: KelvinHat) {
            val now = System.currentTimeMillis()
            if (hatAnimStart < 0L) {
                displayedHat = targetHat
                hatAnimStart = now
                hatAnimFrom = targetHat
                hatAnimTo = targetHat
            }
            // A new target mid-flight restarts from the current phase end.
            if (targetHat != hatAnimTo) {
                hatAnimFrom = displayedHat
                hatAnimTo = targetHat
                hatAnimStart = now
            }
            val elapsed = now - hatAnimStart
            val shrinkMs = 220L
            val poofMs = 180L
            val growMs = 280L
            val total = shrinkMs + poofMs + growMs
            val activeHat: KelvinHat
            val scaleNow: Float
            val poofProgress: Float
            when {
                elapsed < shrinkMs -> {
                    activeHat = hatAnimFrom
                    scaleNow = 1f - (elapsed.toFloat() / shrinkMs)
                    poofProgress = 0f
                }
                elapsed < shrinkMs + poofMs -> {
                    activeHat = hatAnimTo
                    scaleNow = 0f
                    poofProgress = (elapsed - shrinkMs).toFloat() / poofMs
                }
                elapsed < total -> {
                    activeHat = hatAnimTo
                    val g = (elapsed - shrinkMs - poofMs).toFloat() / growMs
                    scaleNow = g
                    poofProgress = if (g < 0.35f) g / 0.35f else 1f
                }
                else -> {
                    activeHat = hatAnimTo
                    scaleNow = 1f
                    poofProgress = 1f
                    displayedHat = hatAnimTo
                }
            }
            val res = hatResOf(activeHat)
            if (res != 0 && scaleNow > 0.01f) {
                drawHat(canvas, bmp(res), rect, 0.5f, 0.08f, scaleNow.coerceIn(0f, 1f), 0f, alpha = scaleNow.coerceIn(0f, 1f))
            }
            if (poofProgress in 0.01f..0.99f) {
                drawPoof(canvas, rect, poofProgress)
            }
        }

        private fun drawPoof(canvas: Canvas, rect: RectF, progress: Float) {
            val alpha = (1f - progress).coerceIn(0f, 1f)
            if (alpha <= 0.01f) return
            val cx = rect.left + rect.width() * 0.5f
            val cy = rect.top + rect.height() * 0.10f
            val grow = 0.55f + 0.65f * progress
            val density = density.density
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val puffs = listOf(
                -0.34f to 0.30f, -0.18f to 0.48f, 0f to 0.55f, 0.18f to 0.48f, 0.34f to 0.30f,
                -0.08f to 0.22f, 0.10f to 0.24f,
            )
            puffs.forEachIndexed { i, (dx, r) ->
                val fade = alpha * (0.85f - 0.08f * i)
                paint.alpha = (fade.coerceIn(0f, 1f) * 255).toInt()
                canvas.drawCircle(
                    cx + dx * rect.width(),
                    cy - (progress * 10f + i * 1.5f) * density * (rect.height() / 221f),
                    r * rect.width() * 0.5f * grow,
                    paint,
                )
            }
        }

        private fun drawHat(canvas: Canvas, bitmap: Bitmap, rect: RectF, pivotX: Float, pivotY: Float, scale: Float, dy: Float, alpha: Float = 1f) {
            val px = rect.left + rect.width() * pivotX
            val py = rect.top + rect.height() * pivotY
            canvas.save()
            canvas.translate(0f, dy)
            canvas.scale(scale, scale, px, py)
            val savedAlpha = funkoPaint.alpha
            funkoPaint.alpha = (savedAlpha * alpha.coerceIn(0f, 1f)).toInt()
            canvas.drawBitmap(bitmap, null, rect, funkoPaint)
            funkoPaint.alpha = savedAlpha
            canvas.restore()
        }

        private fun drawScene(canvas: Canvas, drawable: Drawable, palette: WeatherPalette, width: Float, bottom: Float) {
            val top = bottom - width * SCENE_ASPECT
            val shift = (offsetX - 0.5f) * -width * PARALLAX
            val bleed = width * PARALLAX
            drawable.setTint(sceneTint(palette).toArgb())
            drawable.setBounds((-bleed + shift).toInt(), top.toInt(), (width + bleed + shift).toInt(), bottom.toInt())
            scenePaint.alpha = (SCENE_ALPHA * 255).toInt()
            val layer = canvas.saveLayer(-bleed, top, width + bleed, bottom, scenePaint)
            drawable.draw(canvas)
            if (top != fadeTop || bottom != fadeBottom) {
                fadePaint.shader = LinearGradient(
                    0f, top, 0f, bottom,
                    intArrayOf(Color.BLACK, Color.BLACK, Color.TRANSPARENT),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP,
                )
                fadeTop = top
                fadeBottom = bottom
            }
            canvas.drawRect(-bleed, top, width + bleed, bottom, fadePaint)
            canvas.restoreToCount(layer)
        }
    }

    private class Presentation(
        val snapshot: WeatherSnapshot?,
        val palette: WeatherPalette,
        val spec: WeatherEffectSpec,
        val clock: Long,
        val minute: Long,
    )

    private companion object {
        const val FRAME_MS = 33L
        const val LOCK_CHECK_NS = 150_000_000L
        const val EFFECT_STRENGTH = 1.7f
        const val SKY_FRACTION = 0.42f
        const val SCENE_ASPECT = 140f / 360f
        const val SCENE_BOTTOM = 0.62f
        const val SCENE_ALPHA = 0.85f
        const val PARALLAX = 0.06f
        const val LOCKED_ZOOM = 0.55f
        const val OVERLAY_DEPTH = 0.6f
        const val ZOOM_STIFFNESS = 22f
        const val SKY_START_SCALE = 1.35f
        const val SCENE_START_SCALE = 0.9f
        const val EFFECTS_START_SCALE = 1.12f
    }
}
