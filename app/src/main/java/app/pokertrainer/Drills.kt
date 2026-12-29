package app.pokertrainer

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

data class Card(val rank: Char, val suit: Char) {
    val isRed get() = suit == '♥' || suit == '♦'
    val spoken get() = "$rank${mapOf('♠' to " of spades", '♥' to " of hearts", '♦' to " of diamonds", '♣' to " of clubs")[suit]}"

    companion object {
        const val SUITS = "♠♥♦♣"

        /** Two cards that make up a hand such as "AKs". */
        fun deal(hand: String, random: Random): List<Card> {
            val suits = SUITS.toList().shuffled(random)
            return listOf(Card(hand[0], suits[0]), Card(hand[1], if (hand.endsWith("s")) suits[0] else suits[1]))
        }
    }
}

class HandQuestion(val spot: Spot, val hand: String, val cards: List<Card>) {
    val answer get() = spot.play(hand)

    fun accepts(play: Play) = spot.accepts(hand, play)

    val key get() = "${spot.key}:$hand"
}

object HandQuiz {
    /** Every spot a question can come from, by its key. */
    private val spots: Map<SpotKind, Map<String, Spot>> by lazy {
        val allIn = PushFold.stacks.flatMap { stack ->
            PushFold.seats.flatMap { listOf(PushFold.push(stack, it), PushFold.call(stack, it)) }
        }
        (FirstIn.spots + VsRaise.spots + allIn).groupBy { it.kind }.mapValues { (_, list) -> list.associateBy { it.key } }
    }

    /** One question in three repeats a hand from [missed], which holds question keys. */
    fun next(kind: SpotKind, missed: Set<String>, last: String?, random: Random = Random): HandQuestion {
        val bySpot = spots.getValue(kind)
        val repeats = missed.filter { it != last && it.substringBeforeLast(":") in bySpot }
        if (repeats.isNotEmpty() && random.nextInt(3) == 0) {
            val key = repeats.random(random)
            return question(bySpot.getValue(key.substringBeforeLast(":")), key.substringAfterLast(":"), random)
        }
        // A seat first, so that the big blind's many all-in charts do not crowd out the other seats.
        val seat = bySpot.values.map { it.seat }.distinct().random(random)
        val spot = bySpot.values.filter { it.seat == seat }.random(random)
        while (true) {
            val hand = weighted(spot, random)
            if ("${spot.key}:$hand" != last) return question(spot, hand, random)
        }
    }

    private fun question(spot: Spot, hand: String, random: Random) = HandQuestion(spot, hand, Card.deal(hand, random))

    /** Hands next to a different play on the chart are the hard ones, so they come up four times as often. */
    private fun weighted(spot: Spot, random: Random): String {
        val weights = spot.plays.indices.map { i ->
            val row = i / 13
            val column = i % 13
            val neighbours = listOf(row - 1 to column, row + 1 to column, row to column - 1, row to column + 1)
            if (neighbours.any { (r, c) -> r in 0..12 && c in 0..12 && spot.plays[r * 13 + c] != spot.plays[i] }) 4 else 1
        }
        var pick = random.nextInt(weights.sum())
        return Hands.all[weights.indexOfFirst { pick -= it; pick < 0 }]
    }
}

enum class MathKind(val label: String) { POT_ODDS("Pot odds"), DRAWS("Draws"), BLUFFS("Bluffs") }

class MathQuestion(val kind: MathKind, val prompt: String, val options: List<Int>, val answer: Int, val why: String)

object MathDrill {
    private class Bet(val parts: Int, val of: Int) {
        val size get() = parts.toDouble() / of
    }

    private val BETS = listOf(Bet(1, 4), Bet(1, 3), Bet(1, 2), Bet(2, 3), Bet(3, 4), Bet(1, 1), Bet(3, 2), Bet(2, 1))

    private val DRAWS = listOf(
        "a gutshot (one card fills your straight)" to 4,
        "two cards higher than the board, and a pair would win" to 6,
        "an open-ended straight draw" to 8,
        "a flush draw" to 9,
        "a flush draw and a gutshot" to 12,
        "a flush draw and an open-ended straight draw" to 15,
    )

    /** How often a call must win. */
    fun potOdds(bet: Double) = percent(bet / (1 + 2 * bet))

    /** How often a bluff must make them fold. */
    fun bluff(bet: Double) = percent(bet / (1 + bet))

    fun draw(outs: Int, cardsToCome: Int) =
        percent(if (cardsToCome == 1) outs / 46.0 else 1 - (47.0 - outs) / 47 * (46 - outs) / 46)

    fun next(kind: MathKind, random: Random = Random): MathQuestion {
        val bet = BETS.random(random)
        val pot = 12 * random.nextInt(2, 21)
        val amount = pot * bet.parts / bet.of
        return when (kind) {
            MathKind.POT_ODDS -> question(
                kind, "The pot is $$pot. They bet $$amount. How often must you win for a call to break even?",
                potOdds(bet.size), BETS.map { potOdds(it.size) }, random,
                "You pay $$amount to win a final pot of $${pot + 2 * amount}: $amount ÷ ${pot + 2 * amount}.",
            )
            MathKind.BLUFFS -> question(
                kind, "The pot is $$pot. You bluff $$amount with a hand that can't win. How often must they fold for you to break even?",
                bluff(bet.size), BETS.map { bluff(it.size) }, random,
                "You risk $$amount to win $$pot: $amount ÷ ${pot + amount}.",
            )
            MathKind.DRAWS -> {
                val (name, outs) = DRAWS.random(random)
                val cards = random.nextInt(1, 3)
                val right = draw(outs, cards)
                val rule = if (cards == 1) 2 else 4
                question(
                    kind,
                    if (cards == 1) "On the turn you have $name. How often does the river complete it?"
                    else "On the flop you have $name. How often do you complete it by the river?",
                    right, DRAWS.flatMap { listOf(draw(it.second, 1), draw(it.second, 2)) }, random,
                    "$outs cards help you. Quick estimate: $outs × $rule = ${outs * rule}%.",
                )
            }
        }
    }

    /** Offers three wrong answers that are at least 4 points from the right one and from each other. */
    private fun question(kind: MathKind, prompt: String, right: Int, others: List<Int>, random: Random, why: String): MathQuestion {
        val options = mutableListOf(right)
        for (option in others.shuffled(random)) {
            if (options.size < 4 && options.all { abs(it - option) >= 4 }) options += option
        }
        return MathQuestion(kind, prompt, options.sorted(), right, why)
    }

    private fun percent(share: Double) = (share * 100).roundToInt()
}

enum class FlopPlay(val label: String) { BIG("Bet big"), SMALL("Bet small"), CHECK("Check often") }

class FlopQuestion(val cards: List<Card>, val answer: FlopPlay, val why: String)

/**
 * Rules of thumb for a player who raised on the button and was called by the big blind. They describe how the whole
 * range likes to play a flop, from how well each player's hands hit it. They are not solver output for one hand.
 */
object FlopDrill {
    fun next(random: Random = Random): FlopQuestion {
        val wanted = FlopPlay.entries.random(random)
        while (true) {
            val deck = Hands.RANKS.flatMap { rank -> Card.SUITS.map { Card(rank, it) } }
            val cards = deck.shuffled(random).take(3).sortedBy { Hands.RANKS.indexOf(it.rank) }
            val (play, why) = judge(cards)
            if (play == wanted) return FlopQuestion(cards, play, why)
        }
    }

    fun judge(cards: List<Card>): Pair<FlopPlay, String> {
        val ranks = cards.map { 14 - Hands.RANKS.indexOf(it.rank) }.sortedDescending()
        val different = ranks.toSet()
        val straights = straights(different)
        return when {
            different.size == 1 -> FlopPlay.SMALL to
                "Three of a kind on the board. Almost nobody has the fourth card, so a small bet wins often and risks little."
            cards.map { it.suit }.toSet().size == 1 -> FlopPlay.SMALL to
                "All one suit. A big bet only gets called by flushes and strong draws. A small one still folds out the weak hands."
            different.size == 2 && ranks[0] <= 7 && ranks[0] - ranks[2] <= 2 -> FlopPlay.CHECK to
                "A low, close pair. The big blind has more of these cards than you do, so your edge is gone."
            different.size == 2 -> FlopPlay.SMALL to
                "A paired board. The big blind either has three of a kind or very little, so a small bet does the job."
            ranks[0] <= 8 -> FlopPlay.CHECK to
                "All low cards. They fit the big blind's hands better than yours, so check often and take a free card."
            straights >= 2 && ranks[0] <= 11 -> FlopPlay.CHECK to
                "Closely connected cards. The big blind has many straights and draws here, so big pots are risky."
            ranks[0] >= 13 -> FlopPlay.BIG to
                "A high card that fits a raiser. You have more strong pairs than the big blind, so make them pay."
            else -> FlopPlay.BIG to
                "You still have the bigger pairs, and later cards can hurt them. Bet big while you are ahead."
        }
    }

    /** How many pairs of ranks make a straight with these three. Aces count high and low. */
    fun straights(ranks: Set<Int>): Int {
        if (ranks.size < 3) return 0
        return (5..14).count { top ->
            val straight = (top - 4..top).map { if (it == 1) 14 else it }
            straight.containsAll(ranks)
        }
    }
}
