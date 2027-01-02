package com.walkerware.climate.ui.activities

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.walkerware.climate.ui.theme.OvercastTheme
import com.walkerware.climate.weather.screensaver.DreamContent

/**
 * Hosts the dream scene in a plain activity so the screensaver can be
 * previewed on demand (Settings → Screensaver → Preview) instead of
 * waiting for idle/dock conditions. Back or tap dismisses, like the dream.
 */
class ScreensaverPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            OvercastTheme(darkTheme = true) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    DreamContent(onDismiss = { finish() })
                }
            }
        }
    }
}
