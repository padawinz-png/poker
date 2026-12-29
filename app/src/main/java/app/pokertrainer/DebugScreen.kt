package app.pokertrainer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugScreen(app: PokerApplication, onBack: () -> Unit) {
    val settings = app.settings.current
    val change = app.settings::update
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Debug menu") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), "Back") }
                },
            )
        },
    ) { insets ->
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(insets).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Heading("App update")
            UpdateSection(app)
            Toggle("Check for updates on start", settings.checkOnStart) { change { copy(checkOnStart = it) } }

            HorizontalDivider()
            Heading("Chart")
            Toggle("Show hand labels", settings.showLabels) { change { copy(showLabels = it) } }
            Toggle("Show position legend", settings.showLegend) { change { copy(showLegend = it) } }
            Scale("Label size", "${(settings.labelScale * 100).roundToInt()}%", settings.labelScale, 0.5f..1.5f, 9) {
                change { copy(labelScale = it) }
            }
            Scale("Chart size", "${(settings.chartScale * 100).roundToInt()}%", settings.chartScale, 0.5f..1f, 9) {
                change { copy(chartScale = it) }
            }
            Scale("Grid line width", "${settings.gridWidth} dp", settings.gridWidth, 0f..3f, 5) {
                change { copy(gridWidth = it) }
            }

            HorizontalDivider()
            Heading("Floating chart")
            Scale("Floating chart size", "${(settings.overlayScale * 100).roundToInt()}%", settings.overlayScale, 0.4f..1f, 5) {
                change { copy(overlayScale = it) }
            }
            Scale("Opacity", "${(settings.overlayOpacity * 100).roundToInt()}%", settings.overlayOpacity, 0.3f..1f, 6) {
                change { copy(overlayOpacity = it) }
            }

            HorizontalDivider()
            Heading("Poker table")
            val seats = PokerTable.SEATS
            Scale(
                "Seats at the table", "${settings.table.seats}", settings.table.seats.toFloat(),
                seats.first.toFloat()..seats.last.toFloat(), seats.count() - 2,
            ) { change { copy(table = table.resize(it.roundToInt())) } }

            HorizontalDivider()
            Heading("Display")
            Choice("Theme", ThemeMode.entries, settings.theme, { it.label }) { change { copy(theme = it) } }
            Choice("Rotation", Rotation.entries, settings.rotation, { it.label }) { change { copy(rotation = it) } }
            Toggle("Keep screen on", settings.keepScreenOn) { change { copy(keepScreenOn = it) } }
            OutlinedButton(onClick = app.settings::reset) { Text("Reset all settings") }

            HorizontalDivider()
            Heading("Training")
            Toggle("Mark the right answer in advance", app.progress.showAnswers, app.progress::showAnswers)
            Text("Answers: ${app.progress.scores.values.sumOf { it.total }}, missed hands to repeat: ${app.progress.missed.size}")
            OutlinedButton(onClick = app.progress::reset) { Text("Reset training progress") }

            HorizontalDivider()
            Heading("Diagnostics")
            Diagnostics(app)
        }
    }
}

@Composable
private fun UpdateSection(app: PokerApplication) {
    val updater = app.updater
    val state = updater.state
    Text("Installed: ${BuildConfig.VERSION_NAME}")
    val status = when (state) {
        UpdateState.Idle -> "Not checked yet"
        UpdateState.Checking -> "Checking…"
        is UpdateState.Ready ->
            if (state.isNewer) "Update available: ${state.release.versionName}" else "You have the latest version"
        is UpdateState.Downloading -> "Downloading ${state.release.versionName}: ${(state.progress * 100).roundToInt()}%"
        is UpdateState.Failed -> state.message
    }
    Text(status, color = if (state is UpdateState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
    if (state is UpdateState.Ready && state.isNewer && state.release.notes.isNotBlank()) {
        Text(state.release.notes, style = MaterialTheme.typography.bodySmall)
    }
    if (state is UpdateState.Downloading) {
        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
    }
    val busy = state is UpdateState.Checking || state is UpdateState.Downloading
    if (state is UpdateState.Ready) {
        val install = { app.scope.launch { updater.downloadAndInstall(state.release) }; Unit }
        if (state.isNewer) {
            Button(onClick = install, modifier = Modifier.fillMaxWidth()) { Text("Update now") }
        } else {
            // Runs the whole update flow even when there is nothing newer to install.
            OutlinedButton(onClick = install, modifier = Modifier.fillMaxWidth()) { Text("Reinstall latest version") }
        }
    }
    OutlinedButton(
        onClick = { app.scope.launch { updater.check() } },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth(),
    ) { Text("Check for updates") }
}

@Composable
private fun Diagnostics(app: PokerApplication) {
    val context = LocalContext.current
    val screen = LocalConfiguration.current
    var crash by remember { mutableStateOf(app.crashFile.takeIf { it.exists() }?.readText()) }
    val info = """
        Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}, commit ${BuildConfig.COMMIT})
        Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})
        ${Build.MANUFACTURER} ${Build.MODEL}
        Screen ${screen.screenWidthDp} × ${screen.screenHeightDp} dp, ${screen.densityDpi} dpi, font scale ${screen.fontScale}
    """.trimIndent()
    SelectionContainer { Text(info, style = MaterialTheme.typography.bodyMedium) }
    Text("Last crash", style = MaterialTheme.typography.titleSmall)
    SelectionContainer {
        Text(crash?.lines()?.take(12)?.joinToString("\n") ?: "None recorded", style = MaterialTheme.typography.bodySmall)
    }
    OutlinedButton(onClick = {
        val report = "$info\nFloating chart on: ${OverlayService.isOn}\n${app.settings.current}\n\nLast crash: ${crash ?: "none"}"
        context.getSystemService(Context.CLIPBOARD_SERVICE).let { it as ClipboardManager }
            .setPrimaryClip(ClipData.newPlainText("PokerTrainer debug info", report))
    }) { Text("Copy debug info") }
    if (crash != null) {
        OutlinedButton(onClick = { app.crashFile.delete(); crash = null }) { Text("Clear last crash") }
    }
    OutlinedButton(onClick = { error("Test crash from the debug menu") }) { Text("Crash the app") }
}

@Composable
private fun Heading(text: String) =
    Text(text, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun Scale(
    label: String,
    shown: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(shown)
        }
        Slider(value, onChange, Modifier.semantics { contentDescription = label }, valueRange = range, steps = steps)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Choice(label: String, options: List<T>, selected: T, name: (T) -> String, onSelect: (T) -> Unit) {
    Text(label)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelect(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) { Text(name(option), maxLines = 1) }
        }
    }
}
