package app.pokertrainer

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingTest {
    private fun cards(text: String) = text.split(" ").map { Card(it[0], it[1]) }
    private fun Spot.played() = 100 - percent(Play.FOLD)

    @Test fun `reads hand lists`() {
        assertEquals(setOf("QQ", "KK", "AA"), Hands.parse("QQ+"))
        assertEquals(setOf("KTs", "KJs", "KQs"), Hands.parse("KTs+"))
        assertEquals(setOf("A2s", "A3s", "A4s", "76o"), Hands.parse("A2s-A4s, 76o"))
        assertEquals(setOf("77", "88", "99"), Hands.parse("77-99"))
    }

    @Test fun `first to act plays the hands on the chart`() {
        val chart = HandChart.cells.flatten()
        Position.entries.forEach { seat ->
            val played = Hands.all.filter { FirstIn.spot(seat).play(it) != Play.FOLD }
            assertEquals(chart.filter { it.position != null && it.position <= seat }.map { it.hand }, played)
        }
        assertEquals(Play.RAISE, FirstIn.spot(Position.SB).play("AA"))
        assertEquals(Play.LIMP, FirstIn.spot(Position.SB).play("54s"))
    }

    @Test fun `facing a raise matches the published numbers`() {
        assertEquals(15, VsRaise.spots.size)
        VsRaise.heroes.forEach { hero ->
            VsRaise.raisers(hero).forEach { raiser ->
                val spot = VsRaise.spot(hero, raiser)
                assertEquals(169, spot.mixes.size)
                assertEquals(Play.RAISE, spot.play("AA"))
                assertEquals(Play.FOLD, spot.play("72o"))
            }
        }
        // From the table in Leakproof's README.
        val button = VsRaise.spot("BB", Position.BTN)
        assertEquals(37.6, button.percent(Play.CALL), 0.05)
        assertEquals(12.1, button.percent(Play.RAISE), 0.05)
        assertEquals(47.4, VsRaise.spot("BB", Position.UTG).percent(Play.CALL), 0.05)
        assertEquals(15.8, VsRaise.spot("SB", Position.BTN).percent(Play.RAISE), 0.05)
        assertEquals(5.6, VsRaise.spot("BTN", Position.CO).percent(Play.CALL), 0.05)
    }

    @Test fun `positions follow the dealer button`() {
        fun names(seats: Int, dealer: Int) = PokerTable(seats, 0, dealer).let { t -> List(seats) { t.name(t.position(it)) } }
        assertEquals(listOf("BTN", "SB", "BB", "UTG", "MP", "CO"), names(6, 0))
        assertEquals(listOf("BB", "UTG", "MP", "CO", "BTN", "SB"), names(6, 4))
        assertEquals(listOf("BTN", "SB", "BB", "UTG", "UTG1", "UTG2", "LJ", "HJ", "CO"), names(9, 0))
        assertEquals(listOf("BTN", "SB", "BB"), names(3, 0))
        assertEquals(listOf("BB", "SB"), names(2, 1))
        PokerTable.SEATS.forEach { seats ->
            assertEquals((0 until seats).toSet(), List(seats) { PokerTable(seats, 0, 1).position(it) }.toSet())
        }
        assertEquals("UTG", PushFold.seat(8))
        assertEquals("SB", PushFold.seat(1))
        assertEquals("You are BB. SB raises to 3 big blinds and everyone else folds.", VsRaise.spot("BB", Position.SB).situation)
    }

    @Test fun `accepts every play a hand often takes`() {
        val mix = mapOf(Play.RAISE to 0.75, Play.CALL to 0.25)
        val spot = Spot(SpotKind.VS_RAISE, "test", "BB", "", listOf(Play.RAISE, Play.CALL, Play.FOLD), List(169) { mix })
        assertEquals(Play.RAISE, spot.play("AA"))
        assertEquals("raise 75%, call 25%", spot.describe("AA"))
        assertEquals(listOf(true, true, false), spot.options.map { spot.accepts("AA", it) })
    }

    @Test fun `all-in charts cover every stack and seat and tighten with deeper stacks`() {
        PushFold.seats.forEach { seat ->
            val shares = PushFold.stacks.map { PushFold.push(it, seat).also { spot -> assertEquals(169, spot.plays.size) }.played() }
            assertTrue("$seat $shares", shares.first() > shares.last())
            PushFold.stacks.forEach {
                assertEquals(Play.ALL_IN, PushFold.push(it, seat).play("AA"))
                assertEquals(Play.CALL, PushFold.call(it, seat).play("AA"))
            }
        }
        assertEquals(43.5, PushFold.push(10, "BTN").played(), 1.0)
    }

    @Test fun `quiz deals every kind, repeats missed hands and never the same hand twice`() {
        val random = Random(1)
        SpotKind.entries.forEach { kind ->
            val questions = List(400) { HandQuiz.next(kind, emptySet(), null, random) }
            assertEquals(kind.name, questions.flatMap { it.spot.options }.toSet(), questions.map { it.answer }.toSet())
            questions.forEach { assertEquals(it.hand.endsWith("s"), it.cards[0].suit == it.cards[1].suit) }
        }
        val missed = "first:BTN:K2s"
        val repeats = List(300) { HandQuiz.next(SpotKind.FIRST_IN, setOf(missed), null, random) }.count { it.key == missed }
        assertTrue("$repeats", repeats in 70..140)
        repeat(300) { assertNotEquals(missed, HandQuiz.next(SpotKind.FIRST_IN, setOf(missed), missed, random).key) }
    }

    @Test fun `math answers are right`() {
        assertEquals(33, MathDrill.potOdds(1.0))
        assertEquals(25, MathDrill.potOdds(0.5))
        assertEquals(50, MathDrill.bluff(1.0))
        assertEquals(33, MathDrill.bluff(0.5))
        assertEquals(20, MathDrill.draw(9, 1))
        assertEquals(35, MathDrill.draw(9, 2))
        MathKind.entries.forEach { kind ->
            repeat(500) {
                val question = MathDrill.next(kind, Random(it))
                assertEquals(question.prompt, 4, question.options.toSet().size)
                assertTrue(question.answer in question.options)
            }
        }
    }

    @Test fun `judges flops by what they look like`() {
        mapOf(
            "A♠ 7♥ 2♦" to FlopPlay.BIG, "K♠ Q♥ 4♠" to FlopPlay.BIG, "9♥ 8♥ 4♦" to FlopPlay.BIG,
            "J♠ 6♥ 6♦" to FlopPlay.SMALL, "Q♥ J♥ T♥" to FlopPlay.SMALL, "7♠ 7♥ 7♦" to FlopPlay.SMALL,
            "6♠ 5♥ 4♦" to FlopPlay.CHECK, "J♠ T♥ 9♦" to FlopPlay.CHECK, "5♥ 5♦ 4♥" to FlopPlay.CHECK, "8♥ 6♦ 2♠" to FlopPlay.CHECK,
        ).forEach { (flop, play) -> assertEquals(flop, play, FlopDrill.judge(cards(flop)).first) }
        assertEquals(3, FlopDrill.straights(setOf(11, 10, 9)))
        assertEquals(1, FlopDrill.straights(setOf(14, 3, 2)))
        assertEquals(0, FlopDrill.straights(setOf(14, 12, 7)))
        assertEquals(FlopPlay.entries.toSet(), List(60) { FlopDrill.next(Random(it)).answer }.toSet())
    }
}
