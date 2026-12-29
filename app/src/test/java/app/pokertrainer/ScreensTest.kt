package app.pokertrainer

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Also saves a picture of each screen in app/build/screenshots. */
@RunWith(RobolectricTestRunner::class)
class ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun save(name: String) {
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        val image = compose.onRoot().captureToImage().asAndroidBitmap()
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun `shows the chart and legend`() {
        listOf("AA, UTG", "72o, not on chart", "22, CO").forEach {
            compose.onNodeWithContentDescription(it).assertIsDisplayed()
        }
        compose.onNodeWithText("BTN").assertIsDisplayed()
        save("chart")
    }

    @Test @Config(qualifiers = "w320dp-h480dp-xhdpi")
    fun `fits a small phone`() {
        listOf("AA, UTG", "22, CO").forEach { compose.onNodeWithContentDescription(it).assertIsDisplayed() }
        compose.onNodeWithText("SB").assertIsDisplayed()
        save("chart-small")
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun `fits landscape`() {
        listOf("AA, UTG", "22, CO").forEach { compose.onNodeWithContentDescription(it).assertIsDisplayed() }
        compose.onNodeWithText("SB").assertIsDisplayed()
        save("chart-landscape")
    }

    @Test fun `marks the debug button when an update is available`() {
        compose.activity.runOnUiThread {
            compose.activity.setContent { ChartScreen(Settings(), updateAvailable = true, onOpenDebug = {}) }
        }
        compose.onNodeWithContentDescription("Debug menu, update available").assertIsDisplayed()
        save("chart-update-available")
    }

    @Test fun `debug settings change the chart and can be reset`() {
        val app = compose.activity.application as PokerApplication
        compose.onNodeWithContentDescription("Debug menu", substring = true).performClick()
        save("debug-top")
        compose.onNodeWithText("Show position legend").performScrollTo().performClick().assertIsOff()
        assertEquals(false, DebugSettings(app).current.showLegend)
        compose.onNodeWithText("Dark").performScrollTo().performClick()
        compose.onNodeWithText("Crash the app").performScrollTo()
        save("debug-bottom")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("BTN").assertDoesNotExist()
        save("chart-dark-no-legend")
        compose.onNodeWithContentDescription("Debug menu", substring = true).performClick()
        compose.onNodeWithText("Reset all settings").performScrollTo().performClick()
        assertEquals(Settings(), DebugSettings(app).current)
    }

    private val app get() = compose.activity.application as PokerApplication

    private fun open(tab: String) = compose.onNode(hasText(tab) and isSelectable()
        and hasAnyAncestor(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))).performClick()

    private fun tapSeat(number: Int) =
        compose.onNodeWithContentDescription("Seat $number,", substring = true).performScrollTo().performClick()

    @Test fun `shows ranges for the seat at the table`() {
        open("Ranges")
        compose.onNodeWithText("You are BTN").assertIsDisplayed()
        save("ranges-table")
        tapSeat(4)
        compose.onNodeWithContentDescription("Seat 4, UTG, you").assertExists()
        compose.onNodeWithContentDescription("K9s, fold").assertExists()
        tapSeat(2)
        compose.onNodeWithContentDescription("54s, limp").assertExists()
        save("ranges-small-blind")
        compose.onNodeWithText("Dealer").performClick()
        tapSeat(6)
        compose.onNodeWithContentDescription("Seat 2, BB, you").assertExists()
        compose.onNodeWithText("Show facing a raise").performClick()
        compose.onNodeWithText("You are BB. BTN raises to 2.5 big blinds and everyone else folds.").assertExists()
        compose.onNodeWithContentDescription("Seat 6, BTN, dealer button, raised").assertExists()
        save("ranges-facing-raise")
        compose.onNodeWithText("All-in").performClick()
        compose.onNodeWithContentDescription("AA, call").assertExists()
        compose.onNodeWithText("My seat").performClick()
        tapSeat(6)
        compose.onNodeWithContentDescription("AA, all-in").assertExists()
        save("ranges-all-in")
    }

    @Test fun `next round moves the button and seats can be changed`() {
        open("Ranges")
        listOf("CO", "MP", "UTG", "BB", "SB", "BTN").forEach {
            compose.onNodeWithText("Next round").performClick()
            compose.onNodeWithText("You are $it").assertIsDisplayed()
        }
        repeat(3) { compose.onNodeWithContentDescription("More seats").performClick() }
        compose.onNodeWithText("9 seats").assertExists()
        compose.onNodeWithContentDescription("More seats").assertIsNotEnabled()
        tapSeat(5)
        compose.onNodeWithText("The chart is made for 6 players.", substring = true).assertExists()
        save("ranges-table-9")
        assertEquals(PokerTable(9, 4, 0), DebugSettings(app).current.table)
        repeat(7) { compose.onNodeWithContentDescription("Fewer seats").performClick() }
        assertEquals(PokerTable(2, 1, 0), DebugSettings(app).current.table)
        compose.onNodeWithText("You are BB").assertExists()
        save("ranges-table-2")
    }

    @Test @Config(qualifiers = "w320dp-h480dp-xhdpi")
    fun `table fits a small phone`() {
        app.settings.update { copy(table = PokerTable(9, 0, 5)) }
        open("Ranges")
        save("ranges-table-small")
        (1..9).forEach { compose.onNodeWithContentDescription("Seat $it,", substring = true).performScrollTo().assertIsDisplayed() }
    }

    @Test fun `quiz marks answers and keeps score`() {
        open("Quiz")
        save("quiz-question")
        val question = app.training.hand
        compose.onNodeWithText(question.spot.options.first { !question.accepts(it) }.label).performClick()
        compose.onNodeWithText("Not quite").assertExists()
        assertEquals(setOf(question.key), Progress(app).missed)
        assertEquals(Score(0, 1), Progress(app).score("FIRST_IN:${question.spot.seat}"))
        save("quiz-answer")
        open("Table")
        open("Quiz")
        compose.onNodeWithText("Not quite").assertExists()
        compose.onNodeWithText("Next hand").performScrollTo().performClick()
        compose.onNodeWithText("Not quite").assertDoesNotExist()
        compose.onNodeWithText("Facing a raise").performScrollTo().performClick()
        compose.onNodeWithText(app.training.hand.answer.label).performClick()
        compose.onNodeWithText("Correct").assertExists()
    }

    @Test fun `math and flop drills explain the answer`() {
        open("Math")
        MathKind.entries.forEach { kind ->
            compose.onNodeWithText(kind.label).performClick()
            compose.onNodeWithText("${app.training.math.answer}%").performClick()
            compose.onNodeWithText("Correct").assertExists()
        }
        save("math")
        open("Flop")
        compose.onNodeWithText(app.training.flop.answer.label).performClick()
        compose.onNodeWithText("Correct").assertExists()
        save("flop")
        compose.onNodeWithText("Next flop").performClick()
        compose.onNodeWithText("Correct").assertDoesNotExist()
    }

    @Test @Config(qualifiers = "w320dp-h480dp-xhdpi")
    fun `training fits a small phone`() {
        open("Quiz")
        compose.onNodeWithText("Facing a raise").performClick()
        listOf("Raise", "Call", "Fold").forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        save("quiz-small")
        open("Flop")
        FlopPlay.entries.forEach { compose.onNodeWithText(it.label).performScrollTo().assertIsDisplayed() }
        save("flop-small")
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun `training fits landscape`() {
        open("Ranges")
        save("ranges-landscape")
    }

    @Test fun `debug menu shows answers and resets training`() {
        app.progress.record("flop", true)
        compose.onNodeWithContentDescription("Debug menu", substring = true).performClick()
        compose.onNodeWithText("Mark the right answer in advance").performScrollTo().performClick()
        save("debug-training")
        compose.onNodeWithContentDescription("Back").performClick()
        open("Flop")
        compose.onNodeWithText("✓ ${app.training.flop.answer.label}").assertIsDisplayed()
        open("Table")
        compose.onNodeWithContentDescription("Debug menu", substring = true).performClick()
        compose.onNodeWithText("Reset training progress").performScrollTo().performClick()
        assertEquals(Score(), Progress(app).score("flop"))
        assertEquals(false, Progress(app).showAnswers)
    }
}
