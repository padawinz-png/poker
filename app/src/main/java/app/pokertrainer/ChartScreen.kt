package app.pokertrainer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min

private val CellText = Color(0xFF1A1A1A)
private const val HANDS_PER_SIDE = 13

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartScreen(settings: Settings, updateAvailable: Boolean, onOpenDebug: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Starting hands") },
                actions = {
                    OverlayButton()
                    IconButton(onClick = onOpenDebug) {
                        BadgedBox(badge = { if (updateAvailable) Badge() }) {
                            Icon(
                                painterResource(R.drawable.ic_bug),
                                if (updateAvailable) "Debug menu, update available" else "Debug menu",
                            )
                        }
                    }
                },
            )
        },
    ) { insets ->
        BoxWithConstraints(
            Modifier.padding(insets).fillMaxSize().padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val gap = 16.dp
            if (maxHeight >= maxWidth) {
                val legendSpace = if (settings.showLegend) LegendHeight + gap else 0.dp
                val side = min(maxWidth, maxHeight - legendSpace) * settings.chartScale
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    Chart(side, settings)
                    if (settings.showLegend) Row { Legend(settings.gridWidth.dp, LegendWidth, LegendHeight) }
                }
            } else {
                val legendSpace = if (settings.showLegend) LegendWidth + gap else 0.dp
                val side = min(maxHeight, maxWidth - legendSpace) * settings.chartScale
                Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.Bottom) {
                    Chart(side, settings)
                    if (settings.showLegend) Column { Legend(settings.gridWidth.dp, LegendWidth, LegendHeight) }
                }
            }
        }
    }
}

/** The chart with its legend right below it, as large as fits in [maxWidth] by [maxHeight]. */
@Composable
fun FloatingChart(settings: Settings, maxWidth: Dp, maxHeight: Dp) {
    val rows = if (settings.showLegend) HANDS_PER_SIDE + 1 else HANDS_PER_SIDE
    val side = min(maxWidth, maxHeight * HANDS_PER_SIDE / rows) * settings.overlayScale
    Column(Modifier.alpha(settings.overlayOpacity)) {
        Chart(side, settings)
        if (settings.showLegend) {
            Row { Legend(settings.gridWidth.dp, side / Position.entries.size, side / HANDS_PER_SIDE) }
        }
    }
}

@Composable
private fun Chart(side: Dp, settings: Settings) {
    val positions = HandChart.cells.flatten().associate { it.hand to it.position }
    HandGrid(side, settings) { hand ->
        positions[hand].let { SolidColor(it?.color ?: Color.White) to (it?.label ?: "not on chart") }
    }
}

/** All 169 starting hands. [look] gives a hand's fill and its spoken meaning. [marked] gets a thick border. */
@Composable
fun HandGrid(side: Dp, settings: Settings, marked: String? = null, look: (hand: String) -> Pair<Brush, String>) {
    val cellSize = side / HANDS_PER_SIDE
    // Sized from the cell, not the system font size, so that labels always fit.
    val fontSize = with(LocalDensity.current) { (cellSize * 0.37f * settings.labelScale).toSp() }
    val style = TextStyle(color = CellText, fontSize = fontSize)
    Column(Modifier.testTag("chart").border(settings.gridWidth.dp, Color.Black)) {
        HandChart.cells.forEach { row ->
            Row {
                row.forEach { (hand) ->
                    val (fill, meaning) = look(hand)
                    val border = if (hand == marked) 3.dp else settings.gridWidth.dp / 2
                    Box(
                        Modifier
                            .size(cellSize)
                            .background(fill)
                            .border(border, Color.Black)
                            .clearAndSetSemantics { contentDescription = "$hand, $meaning" },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (settings.showLabels) Text(hand, style = style, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

private val LegendWidth = 60.dp
private val LegendHeight = 44.dp

@Composable
private fun Legend(gridWidth: Dp, width: Dp, height: Dp) {
    val fontSize = with(LocalDensity.current) { (height * 0.34f).toSp() }
    Position.entries.forEach { position ->
        Box(
            Modifier
                .width(width)
                .height(height)
                .background(position.color)
                .border(gridWidth, Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            Text(position.label, style = TextStyle(color = CellText, fontSize = fontSize))
        }
    }
}
