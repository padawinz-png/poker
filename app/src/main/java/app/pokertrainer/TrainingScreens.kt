package app.pokertrainer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/** The ranges for the player's position at a table they set up. Positions are numbers, see [PokerTable]. */
@Composable
fun RangesScreen(saved: DebugSettings) = TrainingPage("Ranges") {
    val settings = saved.current
    val table = settings.table
    val me = table.myPosition
    var kind by rememberSaveable { mutableStateOf(SpotKind.FIRST_IN) }
    var lastRaiser by rememberSaveable { mutableIntStateOf(2) }
    var stack by rememberSaveable { mutableIntStateOf(10) }

    val before = (table.seats - 1 downTo me + 1).toList()
    val answersBet = kind == SpotKind.VS_RAISE || kind == SpotKind.ALL_IN && me == 0
    val raiser = if (!answersBet) null else lastRaiser.takeIf { it in before } ?: before.lastOrNull()

    Chips(null, SpotKind.entries, kind, { it.label }) { kind = it }
    TableView(table, raiser) { new -> saved.update { copy(table = new) } }
    if (raiser != null) {
        Chips(if (kind == SpotKind.ALL_IN) "Who went all-in" else "Who raised", before, raiser, table::name) { lastRaiser = it }
    }
    if (kind == SpotKind.ALL_IN) {
        Text("Stack: $stack big blinds")
        Slider(
            stack.toFloat(), { stack = it.roundToInt() }, Modifier.semantics { contentDescription = "Stack in big blinds" },
            valueRange = PushFold.stacks.first.toFloat()..PushFold.stacks.last.toFloat(), steps = PushFold.stacks.count() - 2,
        )
    }

    val name = table.name(me)
    val first = me == table.seats - 1
    when {
        kind == SpotKind.FIRST_IN && me == 0 -> {
            Text("You are BB, so you act last. If everyone folds, you win the blinds.")
            OutlinedButton({ kind = SpotKind.VS_RAISE }) { Text("Show facing a raise") }
        }
        kind == SpotKind.FIRST_IN -> {
            Text(FirstIn.situation(name, first))
            SpotChart(FirstIn.spot(chartSeat(me)), settings)
            Note(
                if (me == 1) "Same hands as the Table tab. Limp means you only match the big blind. The split between raise and limp is simplified."
                else "Same hands as the Table tab.",
            )
            if (me > 5) Note("The chart is made for 6 players. This early at a bigger table, play fewer hands.")
        }
        kind == SpotKind.VS_RAISE && raiser == null -> {
            Text("You are $name and act first, so nobody can raise before you.")
            OutlinedButton({ kind = SpotKind.FIRST_IN }) { Text("Show first to act") }
        }
        kind == SpotKind.VS_RAISE -> {
            val from = chartSeat(raiser!!)
            // At a bigger table two early seats can share a chart seat, so the player moves up behind the raiser.
            val hero = if (me == 0) VsRaise.BIG_BLIND else chartSeat(minOf(me, 4)).label
            Text(VsRaise.situation(name, table.name(raiser), from.label))
            SpotChart(VsRaise.spot(hero, from), settings)
            Note(
                "Cash game with 6 players and 100 big blinds each. Raise here means raise again. Two colors in one square: play it both ways. " +
                    "Ranges: Leakproof 6max-100bb-norake 1.0.0, CC BY 4.0, changed to fit this app.",
            )
            if (raiser > 5) Note("The chart is made for 6 players. Against a raise this early at a bigger table, play fewer hands.")
        }
        else -> {
            if (me == 0) {
                Text(PushFold.callSituation(stack, table.name(raiser!!)))
                SpotChart(PushFold.call(stack, PushFold.seat(raiser)), settings)
            } else {
                Text("Tournament, $stack big blinds each. ${FirstIn.situation(name, first)}")
                SpotChart(PushFold.push(stack, PushFold.seat(me)), settings)
            }
            Note("Calculated for a tournament with a big blind ante. Near the prize money, call with fewer hands.")
        }
    }
}

/** The seat on the charts for 6 players with this many players behind it. */
private fun chartSeat(position: Int) = Position.entries[5 - position.coerceIn(1, 5)]

@Composable
fun QuizScreen(app: PokerApplication) = TrainingPage("Quiz") {
    val training = app.training
    val question = training.hand
    val pick = training.handPick
    Chips(null, SpotKind.entries, training.quizKind, { it.label }) { training.nextHand(it) }
    Text(question.spot.situation, style = MaterialTheme.typography.titleMedium)
    Cards(question.cards)
    Answers(question.spot.options, { it.label }, question.answer, pick, app.progress.showAnswers, training::answerHand)
    if (pick != null) {
        Result(question.accepts(pick), "${question.hand}: ${question.spot.describe(question.hand)}.")
        Button(onClick = { training.nextHand() }, modifier = Modifier.fillMaxWidth()) { Text("Next hand") }
        SpotChart(question.spot, app.settings.current, question.hand)
    }
    HorizontalDivider()
    Text("Your score by seat", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    val seats = when (training.quizKind) {
        SpotKind.FIRST_IN -> Position.entries.map { it.label }
        SpotKind.VS_RAISE -> VsRaise.heroes
        SpotKind.ALL_IN -> PushFold.seats + VsRaise.BIG_BLIND
    }
    seats.forEach { seat ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(seat)
            Text(app.progress.score(Training.handGroup(training.quizKind, seat)).toString())
        }
    }
    if (app.progress.missed.isNotEmpty()) Note("Hands you missed come back until you get them right.")
}

@Composable
fun MathScreen(app: PokerApplication) = TrainingPage("Math") {
    val training = app.training
    val question = training.math
    val pick = training.mathPick
    Chips(null, MathKind.entries, training.mathKind, { it.label }) { training.nextMath(it) }
    Text(question.prompt, style = MaterialTheme.typography.titleMedium)
    Answers(question.options, { "$it%" }, question.answer, pick, app.progress.showAnswers, training::answerMath)
    if (pick != null) {
        Result(pick == question.answer, "${question.answer}%. ${question.why}")
        Button(onClick = { training.nextMath() }, modifier = Modifier.fillMaxWidth()) { Text("Next question") }
    }
    HorizontalDivider()
    Text("${training.mathKind.label}: ${app.progress.score("math:${training.mathKind}")}")
}

@Composable
fun FlopScreen(app: PokerApplication) = TrainingPage("Flop") {
    val training = app.training
    val question = training.flop
    val pick = training.flopPick
    Text(
        "You raised on the button and only the big blind called. They check. What suits most of your hands on this flop?",
        style = MaterialTheme.typography.titleMedium,
    )
    Cards(question.cards)
    Answers(FlopPlay.entries, { it.label }, question.answer, pick, app.progress.showAnswers, training::answerFlop)
    if (pick != null) {
        Result(pick == question.answer, "${question.answer.label}. ${question.why}")
        Button(onClick = { training.nextFlop() }, modifier = Modifier.fillMaxWidth()) { Text("Next flop") }
    }
    HorizontalDivider()
    Text("Flops: ${app.progress.score("flop")}")
    Note("These are rules of thumb for all your hands together. Big is about two thirds of the pot, small about one third. The best play with one exact hand can differ.")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TrainingPage(title: String, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text(title) }) }) { insets ->
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(insets), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun <T> Chips(title: String?, options: List<T>, selected: T, name: (T) -> String, onSelect: (T) -> Unit) {
    Column {
        if (title != null) Text(title, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { FilterChip(it == selected, onClick = { onSelect(it) }, label = { Text(name(it)) }) }
        }
    }
}

/** The hands of [spot] in color, with how much of the time each play comes up. [marked] gets a thick border. */
@Composable
private fun SpotChart(spot: Spot, settings: Settings, marked: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            spot.options.filter { spot.percent(it) > 0 }.forEach { play ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(16.dp).background(play.color).border(1.dp, Color.Black))
                    Text("${play.label} ${"%.1f".format(spot.percent(play))}%")
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            HandGrid(min(maxWidth, 480.dp), settings, marked) { hand -> fill(spot, hand) to spot.describe(hand) }
        }
    }
}

/** One color, or one stripe for each play with a width that shows how often it is used. */
private fun fill(spot: Spot, hand: String): Brush {
    var end = 0f
    val stops = spot.options.flatMap { play ->
        val start = end
        end += (spot.mix(hand)[play] ?: 0.0).toFloat()
        if (end > start) listOf(start to play.color, end to play.color) else emptyList()
    }
    return if (stops.size == 2) SolidColor(stops[0].second) else Brush.horizontalGradient(*stops.toTypedArray())
}

@Composable
private fun Cards(cards: List<Card>) {
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = cards.joinToString { it.spoken } },
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
    ) {
        cards.forEach { card ->
            val shape = RoundedCornerShape(8.dp)
            Column(
                Modifier.size(72.dp, 100.dp).background(Color.White, shape).border(1.dp, Color(0xFF8A9296), shape),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                val color = if (card.isRed) Color(0xFFC62828) else Color(0xFF1A1A1A)
                Text(if (card.rank == 'T') "10" else "${card.rank}", color = color, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text("${card.suit}\uFE0E", color = color, fontSize = 28.sp)
            }
        }
    }
}

@Composable
private fun <T> Answers(options: List<T>, name: (T) -> String, right: T, pick: T?, showRight: Boolean, onPick: (T) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { option ->
            val label = if (option == right && (pick != null || showRight)) "✓ ${name(option)}" else name(option)
            val modifier = Modifier.weight(1f).heightIn(min = 56.dp)
            val padding = PaddingValues(horizontal = 4.dp)
            if (option == pick) {
                Button({ }, modifier, contentPadding = padding) { Text(label) }
            } else {
                OutlinedButton({ onPick(option) }, modifier, enabled = pick == null || option == right, contentPadding = padding) { Text(label) }
            }
        }
    }
}

@Composable
private fun Result(right: Boolean, text: String) {
    Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        Text(
            if (right) "Correct" else "Not quite",
            color = if (right) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(text)
    }
}

@Composable
private fun Note(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
