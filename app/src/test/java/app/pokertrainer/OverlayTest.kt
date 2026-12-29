package app.pokertrainer

import android.app.Application
import android.content.Intent
import android.provider.Settings
import android.view.View
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
class OverlayTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test fun `asks for permission before it starts`() {
        ShadowSettings.setCanDrawOverlays(false)
        compose.onNodeWithText("Overlay").performClick()
        assertNull(shadowOf(app).nextStartedService)
        compose.onNodeWithText("Open settings").assertIsDisplayed().performClick()
        val opened = shadowOf(app).nextStartedActivity
        assertEquals(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, opened.action)
        assertEquals("package:app.pokertrainer", opened.dataString)
    }

    @Test fun `button starts the overlay, which shows and hides the chart`() {
        ShadowSettings.setCanDrawOverlays(true)
        compose.onNodeWithText("Overlay").performClick()
        val intent = shadowOf(app).nextStartedService
        assertEquals(OverlayService::class.java.name, intent.component?.className)

        val service = Robolectric.buildService(OverlayService::class.java, intent).create().startCommand(0, 1)
        compose.waitForIdle()
        compose.onNodeWithText("Overlay").assertIsSelected()
        val (chart, button) = overlays()
        assertEquals("Show hand chart", button.contentDescription)
        assertEquals(View.GONE, chart.visibility)

        button.performClick()
        compose.waitForIdle()
        assertEquals("Hide hand chart", button.contentDescription)
        assertEquals(View.VISIBLE, chart.visibility)
        val screenWidth = app.resources.displayMetrics.widthPixels
        assertEquals("The whole chart fits in its window", screenWidth * 0.9f, chart.width.toFloat(), 20f)
        assertEquals("Chart and legend", chart.width * 14f / 13, chart.height.toFloat(), 20f)

        button.performClick()
        assertEquals(View.GONE, chart.visibility)

        service.destroy()
        assertFalse(OverlayService.isOn)
        assertTrue(overlays().isEmpty())
    }

    @Test fun `does nothing without permission`() {
        ShadowSettings.setCanDrawOverlays(false)
        val service = Robolectric.buildService(OverlayService::class.java, Intent()).create().startCommand(0, 1)
        assertFalse(OverlayService.isOn)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
        service.destroy()
    }

    private fun overlays(): List<View> = android.view.inspector.WindowInspector.getGlobalWindowViews()
        .filter { (it.layoutParams as? android.view.WindowManager.LayoutParams)?.type ==
            android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY }
}
