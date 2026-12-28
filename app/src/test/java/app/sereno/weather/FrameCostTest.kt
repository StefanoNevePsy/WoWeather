package app.sereno.weather

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.ui.geometry.Offset
import app.sereno.weather.design.DesignStyle
import app.sereno.weather.domain.mock.MockWeather
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

/** Counts what a frame asks of the graphics chip. Free-form shapes are what it is slowest at. */
class CountingCanvas(bitmap: Bitmap) : Canvas(bitmap) {
    var paths = 0
    override fun drawPath(path: Path, paint: Paint) { paths++; super.drawPath(path, paint) }
}

/**
 * Keeps every language affordable at the resolution of a real phone. Papercut
 * once drew hundreds of fresh outlines per frame and ran at five frames a second.
 */
@Config(sdk = [35], qualifiers = "w411dp-h914dp-xxhdpi")
class FrameCostTest : Shots() {
    @Test
    fun `no language draws too many shapes per frame`() {
        val report = StringBuilder()
        var worst = 0
        listOf(MockWeather.State.Rain, MockWeather.State.Snow, MockWeather.State.ClearNight).let { states ->
            measure(states.map { stateFor(it) }) { style, state, paths, millis ->
                report.appendLine("%-9s %-12s paths %4d  %5.1f ms".format(style, state.settings.mockState, paths, millis))
                worst = maxOf(worst, paths)
            }
        }
        println(report)
        java.io.File("build/frame-cost.txt").writeText(report.toString())
        if (System.getenv("COST_REPORT_ONLY") == null) assertTrue(report.toString(), worst <= 160)
    }
}
