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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailDefaults
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource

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

private enum class Tab(val label: String, val icon: Int) {
    TABLE("Table", R.drawable.ic_table),
    RANGES("Ranges", R.drawable.ic_ranges),
    QUIZ("Quiz", R.drawable.ic_quiz),
    MATH("Math", R.drawable.ic_math),
    FLOP("Flop", R.drawable.ic_flop),
}

@Composable
fun PokerTrainer(app: PokerApplication) {
    var showDebug by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(Tab.TABLE) }
    BackHandler(enabled = showDebug || tab != Tab.TABLE) { if (showDebug) showDebug = false else tab = Tab.TABLE }
    if (showDebug) {
        DebugScreen(app, onBack = { showDebug = false })
        return
    }
    val saved = rememberSaveableStateHolder()
    Tabs(tab, { tab = it }) {
        saved.SaveableStateProvider(tab) {
            when (tab) {
                Tab.TABLE -> ChartScreen(
                    settings = app.settings.current,
                    updateAvailable = (app.updater.state as? UpdateState.Ready)?.isNewer == true,
                    onOpenDebug = { showDebug = true },
                )
                Tab.RANGES -> RangesScreen(app.settings.current)
                Tab.QUIZ -> QuizScreen(app)
                Tab.MATH -> MathScreen(app)
                Tab.FLOP -> FlopScreen(app)
            }
        }
    }
}

/** Puts the tabs below the screen, or beside it when the phone is on its side and height is short. */
@Composable
private fun Tabs(selected: Tab, onSelect: (Tab) -> Unit, content: @Composable () -> Unit) {
    val window = LocalConfiguration.current
    if (window.screenWidthDp > window.screenHeightDp) {
        Row {
            NavigationRail {
                Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
                    Tab.entries.forEach {
                        NavigationRailItem(it == selected, { onSelect(it) }, { Icon(painterResource(it.icon), null) }, label = { Text(it.label) })
                    }
                }
            }
            Box(Modifier.weight(1f).consumeWindowInsets(NavigationRailDefaults.windowInsets.only(WindowInsetsSides.Start))) { content() }
        }
    } else {
        Column {
            Box(Modifier.weight(1f).consumeWindowInsets(NavigationBarDefaults.windowInsets.only(WindowInsetsSides.Bottom))) { content() }
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(it == selected, { onSelect(it) }, { Icon(painterResource(it.icon), null) }, label = { Text(it.label) })
                }
            }
        }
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
