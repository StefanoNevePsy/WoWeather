package app.sereno.weather

import androidx.compose.ui.graphics.ImageBitmap
import app.sereno.weather.domain.model.Coordinates
import app.sereno.weather.ui.map.MapCamera
import app.sereno.weather.ui.map.TileKey
import app.sereno.weather.ui.map.TileSource
import app.sereno.weather.ui.map.sharpLevel
import app.sereno.weather.ui.map.visibleTiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The map once evicted the tiles it was showing, on every phone taller than its cache. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapCacheTest {
    private val pixel = ImageBitmap(1, 1)
    private var now = 0L

    @Test
    fun `a settled map asks for nothing more, at any zoom, on any screen`() {
        for ((width, height) in listOf(1080f to 2400f, 1440f to 3200f, 1600f to 2560f)) {
            var requests = 0
            val source = TileSource(CoroutineScope(Dispatchers.Unconfined), Semaphore(6), { now }) { requests++; pixel }
            var zoom = 4.0
            while (zoom <= 14.0) {
                val camera = MapCamera(Coordinates(44.8, 10.8), zoom)
                val keys = visibleTiles(camera, width, height, sharpLevel(camera)).map { it.first }
                source.visible = keys.toSet()
                keys.forEach { source.tile(it) }
                val before = requests
                repeat(3) { keys.forEach { assertNotNull("$it at $zoom on $width x $height", source.tile(it)) } }
                assertEquals("zoom $zoom", before, requests)
                zoom += 0.17
            }
            assertTrue("memory stays bounded: ${source.size}", source.size <= 600)
        }
    }

    @Test
    fun `a tile that failed is asked for again later`() {
        var fail = true
        val source = TileSource(CoroutineScope(Dispatchers.Unconfined), Semaphore(6), { now }) { if (fail) null else pixel }
        val key = TileKey(8, 1, 1)
        source.visible = setOf(key)
        source.tile(key)
        fail = false
        assertNull(source.tile(key))
        now += 10_000
        source.tile(key)
        assertNotNull(source.tile(key))
    }

    @Test
    fun `dense screens download fewer tiles`() {
        val camera = MapCamera(Coordinates(44.8, 10.8), 8.54)
        val dense = visibleTiles(camera, 1080f, 2400f, sharpLevel(camera, density = 3f)).size
        assertTrue("$dense", dense <= 50)
    }
}
