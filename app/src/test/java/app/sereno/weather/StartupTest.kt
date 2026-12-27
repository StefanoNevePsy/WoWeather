package app.sereno.weather

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
        repeat(30) { compose.mainClock.advanceTimeBy(48); Thread.sleep(5) }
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
        compose.onAllNodes(hasContentDescription("Fosfori") or hasContentDescription("Phosphor"))[0].performSemanticsAction(SemanticsActions.OnClick)
        settle()
        compose.onAllNodes(hasText("Stile", substring = true, ignoreCase = true) or hasText("Style", substring = true, ignoreCase = true))[0].assertExists()
    }
}
