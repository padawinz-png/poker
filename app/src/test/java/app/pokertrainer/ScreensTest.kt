package app.pokertrainer

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.captureToImage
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
}
