package app.pokertrainer

import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt

enum class Play(val label: String, val color: Color) {
    RAISE("Raise", Color(0xFFF05323)),
    LIMP("Limp", Color(0xFFFBD13E)),
    CALL("Call", Color(0xFF91C956)),
    ALL_IN("All-in", Color(0xFFB79BE8)),
    FOLD("Fold", Color.White),
}

enum class SpotKind(val label: String) { FIRST_IN("First to act"), VS_RAISE("Facing a raise"), ALL_IN("All-in") }

/** One decision before the flop, with how often each of the 169 hands, in chart order, takes each play. */
class Spot(
    val kind: SpotKind,
    val key: String,
    /** The seat the score is kept for. */
    val seat: String,
    val situation: String,
    val options: List<Play>,
    val mixes: List<Map<Play, Double>>,
) {
    /** The most common play of each hand. */
    val plays: List<Play> = mixes.map { mix -> options.maxBy { mix[it] ?: 0.0 } }

    fun mix(hand: String) = mixes[Hands.index.getValue(hand)]

    fun play(hand: String) = plays[Hands.index.getValue(hand)]

    /** Whether [play] is right for [hand]. A play used a quarter of the time counts too. */
    fun accepts(hand: String, play: Play) = play == play(hand) || (mix(hand)[play] ?: 0.0) >= 0.25

    /** Such as "raise", or "raise 75%, fold 25%" when the hand is played both ways. */
    fun describe(hand: String): String {
        val used = mix(hand).filterValues { it > 0 }.entries.sortedByDescending { it.value }
        return used.singleOrNull()?.key?.label?.lowercase()
            ?: used.joinToString { "${it.key.label.lowercase()} ${(it.value * 100).roundToInt()}%" }
    }

    /** Share of all 1,326 card combinations played this way, in percent. */
    fun percent(play: Play) = Hands.all.indices.sumOf { Hands.combos(Hands.all[it]) * (mixes[it][play] ?: 0.0) } * 100 / 1326

    companion object {
        /** One play for every hand. */
        fun pure(plays: List<Play>) = plays.map { mapOf(it to 1.0) }
    }
}

object Hands {
    const val RANKS = "AKQJT98765432"
    val all: List<String> = HandChart.cells.flatten().map { it.hand }
    val index: Map<String, Int> = all.withIndex().associate { (i, hand) -> hand to i }

    fun combos(hand: String) = when {
        hand.length == 2 -> 6
        hand.endsWith("s") -> 4
        else -> 12
    }

    /** Reads lists such as "99+, A2s-A5s, KTs+, AJo+, 76s". A plus raises the pair, or the lower card. */
    fun parse(text: String): Set<String> = text.split(",").map { it.trim() }.filter { it.isNotEmpty() }.flatMap { part ->
        val ends = part.removeSuffix("+").split("-")
        val suffix = ends[0].drop(2)
        val pair = ends[0][0] == ends[0][1]
        val low = RANKS.indexOf(ends[0][1])
        val high = when {
            ends.size == 2 -> RANKS.indexOf(ends[1][1])
            !part.endsWith("+") -> low
            pair -> 0
            else -> RANKS.indexOf(ends[0][0]) + 1
        }
        (minOf(low, high)..maxOf(low, high)).map { rank ->
            val hand = if (pair) "${RANKS[rank]}${RANKS[rank]}" else "${ends[0][0]}${RANKS[rank]}$suffix"
            require(hand in index) { "$part is not a hand" }
            hand
        }
    }.toSet()
}

/** First to act: the hands on the first tab's chart. The small blind also chooses between a raise and a limp. */
object FirstIn {
    // A simplified split made for this app: strong hands and a few weak ones with a high card raise, the rest limp.
    private val SB_RAISES = Hands.parse("66+, A7s+, A2s-A5s, K9s+, Q9s+, J9s+, T9s, A9o+, KTo+, QJo, K5o, K6o, Q7o")

    val spots: List<Spot> = Position.entries.map { seat ->
        val plays = HandChart.cells.flatten().map { (hand, first) ->
            when {
                first == null || first > seat -> Play.FOLD
                seat == Position.SB && hand !in SB_RAISES -> Play.LIMP
                else -> Play.RAISE
            }
        }
        val options = if (seat == Position.SB) listOf(Play.RAISE, Play.LIMP, Play.FOLD) else listOf(Play.RAISE, Play.FOLD)
        Spot(
            SpotKind.FIRST_IN, "first:${seat.label}", seat.label,
            situation(seat.label, first = seat == Position.UTG),
            options, Spot.pure(plays),
        )
    }

    fun situation(seat: String, first: Boolean) =
        if (first) "You are $seat and act first." else "You are $seat. Everyone before you folds."

    fun spot(seat: Position) = spots[seat.ordinal]
}

/**
 * One player raised and everyone between folded. Six players, 100 big blinds each. The data is Leakproof's, under
 * CC BY 4.0: see facing_raise.txt, which tools/convert_ranges.py makes.
 */
object VsRaise {
    const val BIG_BLIND = "BB"
    val heroes = Position.entries.drop(1).map { it.label } + BIG_BLIND

    val spots: List<Spot> by lazy {
        VsRaise::class.java.getResourceAsStream("/facing_raise.txt")!!.bufferedReader().readLines()
            .filterNot { it.startsWith("#") }
            .map { line ->
                val (hero, raiser, _, raises, calls) = line.split(" ")
                val mixes = raises.indices.map { i ->
                    val raise = raises[i].digitToInt(13) / 12.0
                    val call = calls[i].digitToInt(13) / 12.0
                    mapOf(Play.RAISE to raise, Play.CALL to call, Play.FOLD to 1 - raise - call)
                }
                Spot(
                    SpotKind.VS_RAISE, key(hero, raiser), hero,
                    situation(hero, raiser, raiser),
                    listOf(Play.RAISE, Play.CALL, Play.FOLD), mixes,
                )
            }
    }

    /** [chartSeat] is the raiser's seat on the chart, which can differ from its [raiser] name at a big table. */
    fun situation(hero: String, raiser: String, chartSeat: String) =
        "You are $hero. $raiser raises to ${RAISE_SIZES[chartSeat]} big blinds and everyone else folds."

    // As in facing_raise.txt.
    private val RAISE_SIZES = mapOf("UTG" to "2", "MP" to "2", "CO" to "2.5", "BTN" to "2.5", "SB" to "3")

    private fun key(hero: String, raiser: String) = "raise:$hero:$raiser"

    /** Everyone who acts before [hero]. */
    fun raisers(hero: String) = Position.entries.take(heroes.indexOf(hero) + 1)

    fun spot(hero: String, raiser: Position) = spots.first { it.key == key(hero, raiser.label) }
}

/** Tournament play with a short stack: all-in or fold, and calling an all-in. Made by tools/push_fold.cpp. */
object PushFold {
    val stacks = 3..15
    val seats = listOf("UTG", "UTG1", "UTG2", "LJ", "HJ", "CO", "BTN", "SB")

    /** The seat with this many players behind it. Only they matter, so this holds for smaller tables too. */
    fun seat(playersBehind: Int) = seats[seats.size - playersBehind]

    private val lines: Map<Pair<Int, String>, List<String>> by lazy {
        PushFold::class.java.getResourceAsStream("/push_fold.txt")!!.bufferedReader().readLines()
            .filterNot { it.startsWith("#") }
            .map { it.split(" ") }
            .associate { (it[0].toInt() to it[1]) to it.drop(2) }
    }

    fun push(stack: Int, seat: String) = Spot(
        SpotKind.ALL_IN, "push:$stack:$seat", seat,
        "Tournament, $stack big blinds each. ${FirstIn.situation(seat, first = seat == "UTG")}",
        listOf(Play.ALL_IN, Play.FOLD), plays(stack, seat, 0, Play.ALL_IN),
    )

    fun call(stack: Int, pusher: String) = Spot(
        SpotKind.ALL_IN, "call:$stack:$pusher", VsRaise.BIG_BLIND,
        callSituation(stack, pusher),
        listOf(Play.CALL, Play.FOLD), plays(stack, pusher, 1, Play.CALL),
    )

    fun callSituation(stack: Int, pusher: String) =
        "Tournament, $stack big blinds each. You are BB. $pusher goes all-in and everyone else folds."

    private fun plays(stack: Int, seat: String, column: Int, play: Play) =
        Spot.pure(lines.getValue(stack to seat)[column].map { if (it == '1') play else Play.FOLD })
}
