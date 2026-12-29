package app.pokertrainer

import androidx.compose.ui.graphics.Color

/** Seats on the chart, in the order they act. Each colour marks the first seat that opens a hand. */
enum class Position(val label: String, val code: Char, val color: Color) {
    UTG("UTG", 'U', Color(0xFFF05323)),
    MP("MP", 'M', Color(0xFFFAA335)),
    CO("CO", 'C', Color(0xFFFBD13E)),
    BTN("BTN", 'B', Color(0xFF91C956)),
    SB("SB", 'S', Color(0xFF56C4C5)),
}

/** [position] is null for the hands the chart leaves white. */
data class HandCell(val hand: String, val position: Position?)

object HandChart {
    private const val RANKS = "AKQJT98765432"

    private val ROWS = listOf(
        "UUUUUUUUUUUUU",
        "UUUUUMMCCCBBB",
        "UUUUUMCBBBSSS",
        "UMMUUMCBSSSSS",
        "UCCCUUCBBSSSS",
        "BBBBBUMCBSS..",
        "BSSSSBUMCBS..",
        "BSSSSSSUMCSS.",
        "BS....SSUUBS.",
        "BS.....SSUMBS",
        "B.......SSMBS",
        "S..........CS",
        "S...........C",
    )

    /** Pairs run down the diagonal, suited hands are above it and offsuit hands below. */
    val cells: List<List<HandCell>> = ROWS.mapIndexed { row, codes ->
        codes.mapIndexed { column, code ->
            val high = RANKS[minOf(row, column)]
            val low = RANKS[maxOf(row, column)]
            val suffix = when {
                row == column -> ""
                column > row -> "s"
                else -> "o"
            }
            HandCell("$high$low$suffix", Position.entries.find { it.code == code })
        }
    }
}
