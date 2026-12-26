package com.walkerware.climate.ui.activities

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import com.walkerware.climate.data.repository.SettingsRepository
import com.walkerware.climate.ui.features.globe.SceneGlobeScreen
import com.walkerware.climate.ui.features.onboarding.OnboardingScreen
import com.walkerware.climate.ui.features.weather.SettingsPageScreen
import com.walkerware.climate.ui.features.weather.WeatherScreen
import com.walkerware.climate.ui.navigation.AppNavDisplay
import com.walkerware.climate.ui.navigation.AppNavTransitions
import com.walkerware.climate.ui.navigation.LocalPaneNavigation
import com.walkerware.climate.ui.navigation.OvercastNavigationViewModel
import com.walkerware.climate.ui.navigation.OvercastRoute
import com.walkerware.climate.ui.navigation.PaneNavigation
import com.walkerware.climate.ui.navigation.ROUTE_METADATA_KEY
import com.walkerware.climate.ui.navigation.TwoPaneScene
import com.walkerware.climate.ui.navigation.TwoPaneSceneStrategy
import com.walkerware.climate.ui.navigation.UnderlayBlur
import com.walkerware.climate.ui.navigation.rememberPaneLayout
import com.walkerware.climate.ui.theme.OvercastTheme
import com.walkerware.climate.weather.WeatherRepository
import com.walkerware.climate.weather.notify.WeatherNotifications
import com.walkerware.climate.weather.widget.EXTRA_WIDGET_LOCATION
import com.walkerware.climate.weather.widget.WeatherWidgetUpdater

class MainActivity : ComponentActivity() {
    private val navViewModel: OvercastNavigationViewModel by viewModels()

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openTarget(intent)
    }

    private fun openTarget(intent: Intent) {
        // Reopening from recents delivers the old widget or notification tap again.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val alert = intent.getStringExtra(WeatherNotifications.EXTRA_ALERT)
        val location = intent.getStringExtra(EXTRA_WIDGET_LOCATION)
        if (alert == null && location == null) return
        if (navViewModel.backStack.firstOrNull() != OvercastRoute.Weather) return
        navViewModel.navigate(OvercastRoute.Weather)
        alert?.let { navViewModel.alertToOpen = it }
        location?.let { WeatherWidgetUpdater.openInApp(this, it) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        val startedAt = SystemClock.uptimeMillis()
        // Hold the splash until the cached weather is ready so the UI doesn't pop from empty to full, with a cap so it can't hang.
        val settings = SettingsRepository(this)
        val onboarding = !settings.isOnboardingCompleted()
        splash.setKeepOnScreenCondition { !onboarding && !WeatherRepository.isLoaded && SystemClock.uptimeMillis() - startedAt < SPLASH_MAX_MS }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        navViewModel.ensureInitialized(onboarding)
        if (savedInstanceState == null) openTarget(intent)

        setContent {
            val backStack = navViewModel.backStack
            val paneLayout = rememberPaneLayout()
            navViewModel.isTwoPane = paneLayout != null
            val paneStrategy = remember(paneLayout) { TwoPaneSceneStrategy(paneLayout) }
            val paneNavigation = remember(navViewModel) {
                PaneNavigation(
                    pop = { navViewModel.pop() },
                    lastNavWasPop = { navViewModel.lastNavWasPop },
                )
            }

            CompositionLocalProvider(
                LocalPaneNavigation provides paneNavigation,
            ) {
                AppNavTransitions.TrackPredictiveBackRelease()
                AppNavDisplay(
                    backStack = backStack,
                    modifier = Modifier.fillMaxSize(),
                    onBack = { navViewModel.pop() },
                    sceneStrategies = listOf(paneStrategy),
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                        remember { AppNavTransitions.predictiveBackDecorator<OvercastRoute>() },
                    ),
                    transitionSpec = {
                        if (initialState is TwoPaneScene || targetState is TwoPaneScene) AppNavTransitions.paneFade() else AppNavTransitions.push()
                    },
                    popTransitionSpec = {
                        if (initialState is TwoPaneScene || targetState is TwoPaneScene) AppNavTransitions.paneFade() else AppNavTransitions.pop()
                    },
                    predictivePopTransitionSpec = { swipeEdge ->
                        if (initialState is TwoPaneScene || targetState is TwoPaneScene) AppNavTransitions.paneFade() else AppNavTransitions.predictivePop(swipeEdge)
                    },
                    entryProvider = entryProvider<OvercastRoute> {
                        entry<OvercastRoute.Onboarding>(metadata = mapOf(ROUTE_METADATA_KEY to OvercastRoute.Onboarding)) {
                            OvercastTheme {
                                OnboardingScreen(
                                    onFinished = {
                                        settings.setOnboardingCompleted(true)
                                        navViewModel.finishOnboarding()
                                    },
                                )
                            }
                        }
                        entry<OvercastRoute.Weather>(metadata = mapOf(ROUTE_METADATA_KEY to OvercastRoute.Weather)) {
                            UnderlayBlur(
                                route = OvercastRoute.Weather,
                                backStack = backStack,
                                lastNavWasPop = navViewModel.lastNavWasPop,
                            ) {
                                CompositionLocalProvider(LocalViewModelStoreOwner provides this@MainActivity) {
                                    WeatherScreen(
                                        onOpenSettings = { navViewModel.navigate(OvercastRoute.Settings) },
                                        openAlert = navViewModel.alertToOpen,
                                        onAlertOpened = { navViewModel.alertToOpen = null },
                                    )
                                }
                            }
                        }
                        entry<OvercastRoute.Settings>(metadata = mapOf(ROUTE_METADATA_KEY to OvercastRoute.Settings)) {
                            UnderlayBlur(
                                route = OvercastRoute.Settings,
                                backStack = backStack,
                                lastNavWasPop = navViewModel.lastNavWasPop,
                            ) {
                                SettingsScreen(
                                    onBack = { navViewModel.pop() },
                                    onOpenPage = { navViewModel.push(OvercastRoute.SettingsDetail(it)) },
                                    onOpenSceneGlobe = { navViewModel.push(OvercastRoute.SceneGlobe) },
                                )
                            }
                        }
                        entry<OvercastRoute.SettingsDetail>(metadata = { mapOf(ROUTE_METADATA_KEY to it) }) { route ->
                            UnderlayBlur(
                                route = route,
                                backStack = backStack,
                                lastNavWasPop = navViewModel.lastNavWasPop,
                            ) {
                                SettingsPageScreen(
                                    page = route.page,
                                    onBack = { navViewModel.pop() },
                                )
                            }
                        }
                        entry<OvercastRoute.SceneGlobe>(metadata = mapOf(ROUTE_METADATA_KEY to OvercastRoute.SceneGlobe)) {
                            UnderlayBlur(
                                route = OvercastRoute.SceneGlobe,
                                backStack = backStack,
                                lastNavWasPop = navViewModel.lastNavWasPop,
                            ) {
                                SceneGlobeScreen(onBack = { navViewModel.pop() })
                            }
                        }
                    },
                )
            }
        }
    }
}

private const val SPLASH_MAX_MS = 1200L
