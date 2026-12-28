package app.sereno.weather

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.performSemanticsAction
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Starts the real application, container, database and all, and walks through it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-hdpi")
class StartupTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun settle() {
        repeat(30) { compose.mainClock.advanceTimeBy(48); Thread.sleep(5); }
        val view = compose.activity.window.decorView
        view.draw(android.graphics.Canvas(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)))
    }

    @Test
    fun `the first launch asks where you are and every tab opens`() {
        compose.mainClock.autoAdvance = false
        settle()
        compose.onNode(hasText("Dove ti trovi?") or hasText("Where are you?")).assertExists()
        for (tab in listOf("Giorni|Days", "Modelli|Models", "Mappa|Map", "Oggi|Today")) {
            val (it, en) = tab.split('|')
            compose.onAllNodes(hasContentDescription(it) or hasContentDescription(en))[0].performSemanticsAction(SemanticsActions.OnClick)
            settle()
        }
        compose.onAllNodes(hasContentDescription("Impostazioni") or hasContentDescription("Settings"))[0].performSemanticsAction(SemanticsActions.OnClick)
        settle()
        // Only the previews in sight exist, so each style is scrolled to and then put on.
        for (style in listOf("Carta|Papercut", "Manifesto|Poster", "Strumenti|Dials", "Fosfori|Phosphor", "Acquerello|Watercolour", "Neon|Neon", "Pixel|Pixel", "Cielo|Sky")) {
            val (it, en) = style.split('|')
            val preview = hasContentDescription(it) or hasContentDescription(en)
            val index = app.sereno.weather.design.DesignStyle.valueOf(en).ordinal
            compose.onNode(hasScrollToNodeAction()).performSemanticsAction(SemanticsActions.ScrollToIndex) { it(index) }
            settle()
            compose.onAllNodes(preview)[0].performSemanticsAction(SemanticsActions.OnClick)
            // The choice is written to disk before it is put on.
            for (attempt in 0 until 8) {
                settle()
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                if (compose.onAllNodes(preview and isSelected()).fetchSemanticsNodes().isNotEmpty()) break
            }
            compose.onAllNodes(preview and isSelected())[0].assertExists()
        }
        compose.onAllNodes(hasText("Stile", substring = true, ignoreCase = true) or hasText("Style", substring = true, ignoreCase = true))[0].assertExists()
    }
}
