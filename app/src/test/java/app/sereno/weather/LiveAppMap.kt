package app.sereno.weather

import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import app.sereno.weather.domain.mock.MockWeather
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The whole application on its map tab with live services, filmed. Needs FILM=1 and the network. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xxhdpi")
class LiveAppMap {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun film() {
        assumeTrue(System.getenv("FILM") != null)
        compose.mainClock.autoAdvance = false
        runBlocking { SerenoApplication.instance.container.places.run { add(MockWeather.correggio); select(MockWeather.correggio.id) } }
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        fun run(name: String, frames: Int, every: Int) {
            repeat(frames) { n ->
                val t = System.nanoTime()
                shadowOf(Looper.getMainLooper()).idle()
                compose.mainClock.advanceTimeBy(48)
                view.draw(android.graphics.Canvas(bitmap))
                Thread.sleep((48 - (System.nanoTime() - t) / 1_000_000).coerceAtLeast(1))
                if (n % every == 0) File("build/screenshots/app-$name-${n / every}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        run("start", 20, 20)
        compose.onAllNodes(hasContentDescription("Mappa") or hasContentDescription("Map"))[0].performSemanticsAction(SemanticsActions.OnClick)
        run("map", 100, 10)
        // Spread two fingers a little: more tiles are needed than at rest.
        compose.onAllNodes(hasContentDescription("Radar. Correggio"))[0].performTouchInput {
            pinch(center - Offset(400f, 0f), center - Offset(464f, 0f), center + Offset(400f, 0f), center + Offset(464f, 0f), 400)
        }
        run("zoom", 160, 10)
        compose.onAllNodes(hasContentDescription("Riproduci") or hasContentDescription("Play"))[0].performSemanticsAction(SemanticsActions.OnClick)
        run("play", 100, 10)
    }
}
