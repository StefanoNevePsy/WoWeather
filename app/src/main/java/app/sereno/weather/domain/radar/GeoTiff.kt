package app.sereno.weather.domain.radar

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A reader for exactly the GeoTIFF the DPC publishes: single band, 32-bit float,
 * striped, LZW or uncompressed. Anything else is refused rather than guessed at.
 */
object GeoTiff {

    class Unsupported(message: String) : Exception(message)

    fun decode(bytes: ByteArray, epochSeconds: Long): RadarGrid {
        if (bytes.size < 8) throw Unsupported("file too short")
        val buffer = ByteBuffer.wrap(bytes)
        buffer.order(
            when (bytes[0].toInt().toChar()) {
                'I' -> ByteOrder.LITTLE_ENDIAN
                'M' -> ByteOrder.BIG_ENDIAN
                else -> throw Unsupported("not a TIFF")
            },
        )
        val tags = HashMap<Int, DoubleArray>()
        val directory = buffer.getInt(4)
        val entries = buffer.getShort(directory).toInt() and 0xFFFF
        for (i in 0 until entries) {
            val at = directory + 2 + i * 12
            val tag = buffer.getShort(at).toInt() and 0xFFFF
            val type = buffer.getShort(at + 2).toInt()
            val count = buffer.getInt(at + 4)
            val size = when (type) { 1, 2 -> 1; 3 -> 2; 4 -> 4; 12 -> 8; else -> 0 }
            if (size == 0 || type == 2 || count <= 0) continue
            val from = if (size * count <= 4) at + 8 else buffer.getInt(at + 8)
            if (from < 0 || from + size.toLong() * count > bytes.size) throw Unsupported("corrupt directory")
            tags[tag] = DoubleArray(count) { k ->
                when (type) {
                    1 -> (buffer.get(from + k).toInt() and 0xFF).toDouble()
                    3 -> (buffer.getShort(from + k * 2).toInt() and 0xFFFF).toDouble()
                    4 -> (buffer.getInt(from + k * 4).toLong() and 0xFFFFFFFFL).toDouble()
                    else -> buffer.getDouble(from + k * 8)
                }
            }
        }
        fun int(tag: Int, default: Int? = null): Int =
            tags[tag]?.firstOrNull()?.toInt() ?: default ?: throw Unsupported("missing tag $tag")

        val width = int(256)
        val height = int(257)
        if (int(258) != 32 || int(339, 1) != 3) throw Unsupported("expected 32-bit float samples")
        if (int(317, 1) != 1) throw Unsupported("predictor not supported")
        if (width !in 1..5000 || height !in 1..5000) throw Unsupported("implausible size")
        val compression = int(259, 1)
        val rows = int(278, height)
        val offsets = tags[273] ?: throw Unsupported("no strips")
        val counts = tags[279] ?: throw Unsupported("no strip sizes")
        val scale = tags[33550] ?: throw Unsupported("not georeferenced")
        val tie = tags[33922] ?: throw Unsupported("not georeferenced")

        val cells = ShortArray(width * height)
        val strip = ByteArray(rows * width * 4)
        val values = ByteBuffer.wrap(strip).order(buffer.order())
        var row = 0
        for (s in offsets.indices) {
            val rowsHere = minOf(rows, height - row)
            val expected = rowsHere * width * 4
            val from = offsets[s].toInt()
            val length = counts[s].toInt()
            if (from + length > bytes.size) throw Unsupported("truncated strip")
            when (compression) {
                1 -> System.arraycopy(bytes, from, strip, 0, minOf(length, expected))
                5 -> lzw(bytes, from, length, strip, expected)
                else -> throw Unsupported("compression $compression")
            }
            for (i in 0 until rowsHere * width) {
                cells[row * width + i] = RadarGrid.quantise(values.getFloat(i * 4))
            }
            row += rowsHere
        }
        return RadarGrid(
            epochSeconds = epochSeconds,
            width = width,
            height = height,
            originX = tie[3] - tie[0] * scale[0],
            originY = tie[4] + tie[1] * scale[1],
            cellSize = scale[0],
            cells = cells,
        )
    }

    /** TIFF-flavoured LZW: MSB-first codes with the one-early width change. */
    private fun lzw(source: ByteArray, from: Int, length: Int, out: ByteArray, expected: Int) {
        val prefix = IntArray(4097)
        val suffix = ByteArray(4097)
        val lengths = IntArray(4097)
        for (i in 0..255) { suffix[i] = i.toByte(); lengths[i] = 1; prefix[i] = -1 }
        var next = 258
        var bits = 9
        var hold = 0
        var held = 0
        var position = from
        val end = from + length
        var previous = -1
        var written = 0

        fun first(code: Int): Byte { var c = code; while (prefix[c] >= 0) c = prefix[c]; return suffix[c] }
        fun emit(code: Int) {
            var c = code
            var at = written + lengths[code] - 1
            written += lengths[code]
            while (c >= 0) { if (at < expected) out[at] = suffix[c]; at--; c = prefix[c] }
        }

        while (written < expected) {
            while (held < bits) {
                if (position >= end) throw Unsupported("LZW stream ended early")
                hold = (hold shl 8) or (source[position++].toInt() and 0xFF)
                held += 8
            }
            val code = (hold ushr (held - bits)) and ((1 shl bits) - 1)
            held -= bits
            hold = hold and ((1 shl held) - 1)
            when {
                code == 257 -> return
                code == 256 -> { next = 258; bits = 9; previous = -1 }
                previous < 0 -> { emit(code); previous = code }
                else -> {
                    if (code > next || next > 4096) throw Unsupported("invalid LZW code")
                    prefix[next] = previous
                    lengths[next] = lengths[previous] + 1
                    suffix[next] = if (code < next) first(code) else first(previous)
                    next++
                    emit(code)
                    previous = code
                }
            }
            bits = when { next >= 2047 -> 12; next >= 1023 -> 11; next >= 511 -> 10; else -> 9 }
        }
    }
}
