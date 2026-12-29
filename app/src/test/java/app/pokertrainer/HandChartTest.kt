package app.pokertrainer

import org.junit.Assert.assertEquals
import org.junit.Test

class HandChartTest {
    private val hands = HandChart.cells.flatten().associate { it.hand to it.position }

    @Test fun `has every starting hand once`() = assertEquals(169, hands.size)

    @Test fun `matches the hands per position in the source image`() {
        val counts = hands.values.groupingBy { it }.eachCount()
        assertEquals(
            mapOf(Position.UTG to 35, Position.MP to 11, Position.CO to 14, Position.BTN to 25, Position.SB to 41, null to 43),
            counts,
        )
    }

    @Test fun `places suited above and offsuit below the diagonal`() {
        assertEquals("AKs", HandChart.cells[0][1].hand)
        assertEquals("AKo", HandChart.cells[1][0].hand)
        assertEquals(Position.MP, hands["KJo"])
        assertEquals(Position.UTG, hands["65s"])
        assertEquals(Position.CO, hands["22"])
        assertEquals(null, hands["72o"])
    }
}
