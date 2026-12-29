package app.pokertrainer

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color as ComposeColor

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as PokerApplication
        setContent {
            val settings = app.settings.current
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            LaunchedEffect(settings.keepScreenOn) {
                val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                if (settings.keepScreenOn) window.addFlags(flag) else window.clearFlags(flag)
            }
            LaunchedEffect(settings.rotation) {
                requestedOrientation = when (settings.rotation) {
                    Rotation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    Rotation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    Rotation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
            }
            PokerTheme(dark) { PokerTrainer(app) }
        }
    }
}

@Composable
fun PokerTrainer(app: PokerApplication) {
    var showDebug by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = showDebug) { showDebug = false }
    if (showDebug) {
        DebugScreen(app, onBack = { showDebug = false })
    } else {
        ChartScreen(
            settings = app.settings.current,
            updateAvailable = (app.updater.state as? UpdateState.Ready)?.isNewer == true,
            onOpenDebug = { showDebug = true },
        )
    }
}

@Composable
fun PokerTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) {
        darkColorScheme(
            primary = ComposeColor(0xFF7FD6D7), onPrimary = ComposeColor(0xFF00373A),
            background = ComposeColor(0xFF14191C), surface = ComposeColor(0xFF14191C),
        )
    } else {
        lightColorScheme(
            primary = ComposeColor(0xFF00696C), onPrimary = ComposeColor.White,
            background = ComposeColor.White, surface = ComposeColor.White,
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}
