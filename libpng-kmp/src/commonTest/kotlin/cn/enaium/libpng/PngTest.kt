/*
 * Copyright (c) 2026 Enaium
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

@file:OptIn(kotlin.io.encoding.ExperimentalEncodingApi::class)

package cn.enaium.libpng

import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class PngTest {

    private fun sampleRgba(width: Int, height: Int): ByteArray {
        val out = ByteArray(width * height * 4)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val offset = (y * width + x) * 4
                out[offset] = (x * 53 + 17).toByte()
                out[offset + 1] = (y * 71 + 29).toByte()
                out[offset + 2] = ((x + y) * 37 + 3).toByte()
                out[offset + 3] = if ((x + y) % 2 == 0) 255.toByte() else 128.toByte()
            }
        }
        return out
    }

    @Test
    fun versionIsReported() {
        assertTrue(Png.version().startsWith("1.6."), "unexpected libpng version ${Png.version()}")
        assertTrue(Png.zlibVersion().isNotBlank(), "empty zlib version")
    }

    @Test
    fun encodeDecodeRgbaRoundTrip() {
        val width = 4
        val height = 3
        val pixels = sampleRgba(width, height)
        val encoded = Png.encode(PngImage(width, height, PngFormat.RGBA, pixels))
        assertTrue(encoded.size > 8)
        assertEquals(listOf(0x89, 0x50, 0x4E, 0x47), encoded.take(4).map { it.toInt() and 0xFF })

        val decoded = Png.decode(encoded)
        assertEquals(width, decoded.width)
        assertEquals(height, decoded.height)
        assertEquals(PngFormat.RGBA, decoded.format)
        assertContentEquals(pixels, decoded.data)

        val info = Png.info(encoded)
        assertEquals(width, info.width)
        assertEquals(height, info.height)
        assertEquals(8, info.bitDepth)
        assertEquals(PngColorType.RGBA, info.colorType)
        assertEquals(PngInterlace.NONE, info.interlace)
        assertEquals(0, info.compressionMethod)
        assertEquals(0, info.filterMethod)
        assertEquals(4, info.channels)
    }

    @Test
    fun eightBitFormatsRoundTrip() {
        val formats = listOf(PngFormat.GRAY, PngFormat.GRAY_ALPHA, PngFormat.RGB, PngFormat.RGBA)
        for (format in formats) {
            val width = 3
            val height = 2
            val data = ByteArray(width * height * format.bytesPerPixel) { index ->
                ((index * 29 + 11) and 0xFF).toByte()
            }
            val encoded = Png.encode(PngImage(width, height, format, data))
            val info = Png.info(encoded)
            assertEquals(format.channels, info.channels, "channels for $format")
            assertEquals(8, info.bitDepth, "bit depth for $format")
            val decoded = Png.decode(encoded, format)
            assertEquals(width, decoded.width)
            assertEquals(height, decoded.height)
            assertContentEquals(data, decoded.data, "round trip for $format")
        }
    }

    @Test
    fun sixteenBitFormatsRoundTrip() {
        val formats = listOf(
            PngFormat.GRAY_16,
            PngFormat.GRAY_ALPHA_16,
            PngFormat.RGB_16,
            PngFormat.RGBA_16,
        )
        for (format in formats) {
            val width = 2
            val height = 2
            val data = ByteArray(width * height * format.bytesPerPixel) { index ->
                val sample = ((index * 7919 + 1000) and 0xFFFF)
                if (index % 2 == 0) (sample and 0xFF).toByte() else (sample ushr 8).toByte()
            }
            val encoded = Png.encode(PngImage(width, height, format, data))
            val info = Png.info(encoded)
            assertEquals(16, info.bitDepth, "bit depth for $format")
            assertEquals(format.channels, info.channels, "channels for $format")
            val decoded = Png.decode(encoded, format)
            assertContentEquals(data, decoded.data, "round trip for $format")
        }
    }

    @Test
    fun filtersAndCompressionLevels() {
        val width = 5
        val height = 4
        val pixels = sampleRgba(width, height)
        val image = PngImage(width, height, PngFormat.RGBA, pixels)
        for (level in listOf(0, 1, 6, 9)) {
            for (filter in PngFilter.entries) {
                val encoded = Png.encode(image, compressionLevel = level, filter = filter)
                val decoded = Png.decode(encoded)
                assertContentEquals(pixels, decoded.data, "level $level filter $filter")
            }
        }
    }

    @Test
    fun decodeConversions() {
        // Opaque RGBA is losslessly convertible to RGB.
        val width = 2
        val height = 1
        val rgba = byteArrayOf(
            10, 20, 30, 255.toByte(),
            200.toByte(), 100, 50, 255.toByte(),
        )
        val encoded = Png.encode(PngImage(width, height, PngFormat.RGBA, rgba))
        val rgb = Png.decode(encoded, PngFormat.RGB)
        assertEquals(PngFormat.RGB, rgb.format)
        assertContentEquals(byteArrayOf(10, 20, 30, 200.toByte(), 100, 50), rgb.data)

        // Grayscale input expands to opaque RGBA with replicated channels.
        val gray = Png.encode(PngImage(3, 1, PngFormat.GRAY, byteArrayOf(0, 77, 255.toByte())))
        val expanded = Png.decode(gray, PngFormat.RGBA)
        assertContentEquals(
            byteArrayOf(
                0, 0, 0, 255.toByte(),
                77, 77, 77, 255.toByte(),
                255.toByte(), 255.toByte(), 255.toByte(), 255.toByte(),
            ),
            expanded.data,
        )
    }

    @Test
    fun convertEightAndSixteenBitOutputs() {
        // 8-bit RGB expanded to 16-bit RGBA gets an opaque 16-bit alpha filler.
        val rgb = byteArrayOf(0x12, 0x34, 0x56, 0x78, 0x9A.toByte(), 0xBC.toByte())
        val encoded = Png.encode(PngImage(2, 1, PngFormat.RGB, rgb))
        val rgba16 = Png.decode(encoded, PngFormat.RGBA_16)
        assertEquals(2, rgba16.width)
        assertEquals(1, rgba16.height)
        assertEquals(16, rgba16.data.size)
        assertEquals(0xFFFF, (rgba16.data[6].toInt() and 0xFF) or ((rgba16.data[7].toInt() and 0xFF) shl 8))
        assertEquals(0xFFFF, (rgba16.data[14].toInt() and 0xFF) or ((rgba16.data[15].toInt() and 0xFF) shl 8))

        // 16-bit RGB (no alpha channel) also gets an opaque 16-bit filler.
        val rgb16 = ByteArray(12) { index -> if (index % 2 == 0) 0x34 else 0x12 }
        val encoded16 = Png.encode(PngImage(2, 1, PngFormat.RGB_16, rgb16))
        val rgba16From16 = Png.decode(encoded16, PngFormat.RGBA_16)
        assertEquals(0xFFFF, (rgba16From16.data[6].toInt() and 0xFF) or ((rgba16From16.data[7].toInt() and 0xFF) shl 8))
        assertEquals(0xFFFF, (rgba16From16.data[14].toInt() and 0xFF) or ((rgba16From16.data[15].toInt() and 0xFF) shl 8))

        // 8-bit RGBA alpha expands to 16-bit alpha too.
        val rgba8 = byteArrayOf(0x10, 0x20, 0x30, 0x80.toByte())
        val rgba16From8 = Png.decode(Png.encode(PngImage(1, 1, PngFormat.RGBA, rgba8)), PngFormat.RGBA_16)
        assertEquals(0x8080, (rgba16From8.data[6].toInt() and 0xFF) or ((rgba16From8.data[7].toInt() and 0xFF) shl 8))

        // 16-bit RGBA scales down to 8-bit RGBA.
        val rgba16Pixels = byteArrayOf(
            0xFF.toByte(), 0xFF.toByte(), 0, 0, 0, 0, 0xFF.toByte(), 0xFF.toByte(),
        )
        val rgba8From16 = Png.decode(Png.encode(PngImage(1, 1, PngFormat.RGBA_16, rgba16Pixels)), PngFormat.RGBA)
        assertContentEquals(byteArrayOf(0xFF.toByte(), 0, 0, 0xFF.toByte()), rgba8From16.data)
    }

    @Test
    fun indexedWithTransparency() {
        val png = Base64.decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAIAAAACCAMAAABFaP0WAAAABlBMVEX/AAAAAP9sof2OAAAAAnRSTlP/gAgPs2oAAAAMSURBVHicY2BgBEIAAAwAAytjy1AAAAAASUVORK5CYII=",
        )
        val info = Png.info(png)
        assertEquals(2, info.width)
        assertEquals(2, info.height)
        assertEquals(8, info.bitDepth)
        assertEquals(PngColorType.PALETTE, info.colorType)
        assertEquals(1, info.channels)

        val rgba = Png.decode(png, PngFormat.RGBA)
        assertContentEquals(
            byteArrayOf(
                255.toByte(), 0, 0, 255.toByte(),
                0, 0, 255.toByte(), 128.toByte(),
                0, 0, 255.toByte(), 128.toByte(),
                255.toByte(), 0, 0, 255.toByte(),
            ),
            rgba.data,
        )

        val rgb = Png.decode(png, PngFormat.RGB)
        assertContentEquals(
            byteArrayOf(
                255.toByte(), 0, 0,
                0, 0, 255.toByte(),
                0, 0, 255.toByte(),
                255.toByte(), 0, 0,
            ),
            rgb.data,
        )
    }

    @Test
    fun chunksAreParsed() {
        val encoded = Png.encode(PngImage(2, 2, PngFormat.RGB, ByteArray(12) { 0x40 }))
        val chunks = Png.chunks(encoded)
        assertTrue(chunks.size >= 3, "expected IHDR, IDAT and IEND, got $chunks")
        assertEquals("IHDR", chunks.first().type)
        assertEquals(13, chunks.first().data.size)
        assertEquals("IEND", chunks.last().type)
        assertEquals(0, chunks.last().data.size)
        assertTrue(chunks.any { it.type == "IDAT" })
        assertNotNull(chunks.firstOrNull { it.type == "sRGB" })
        // IHDR dimensions are big-endian.
        val ihdr = chunks.first().data
        assertEquals(2, (ihdr[3].toInt() and 0xFF) or ((ihdr[2].toInt() and 0xFF) shl 8))
        assertEquals(2, (ihdr[7].toInt() and 0xFF) or ((ihdr[6].toInt() and 0xFF) shl 8))
    }

    @Test
    fun invalidPngDataThrows() {
        assertFailsWith<PngException> { Png.decode(ByteArray(0)) }
        assertFailsWith<PngException> { Png.decode(byteArrayOf(1, 2, 3)) }
        assertFailsWith<PngException> { Png.info("not a png".encodeToByteArray()) }
        val encoded = Png.encode(PngImage(2, 2, PngFormat.RGBA, sampleRgba(2, 2)))
        assertFailsWith<PngException> { Png.decode(encoded.copyOf(encoded.size / 2)) }
        val corrupted = encoded.copyOf()
        corrupted[0] = 0
        assertFailsWith<PngException> { Png.decode(corrupted) }
    }

    @Test
    fun invalidArgumentsThrow() {
        assertFailsWith<IllegalArgumentException> {
            PngImage(2, 2, PngFormat.RGBA, ByteArray(15))
        }
        assertFailsWith<IllegalArgumentException> {
            PngImage(0, 2, PngFormat.RGBA, ByteArray(0))
        }
        val image = PngImage(2, 2, PngFormat.RGBA, sampleRgba(2, 2))
        assertFailsWith<IllegalArgumentException> { Png.encode(image, compressionLevel = 10) }
        assertFailsWith<IllegalArgumentException> { Png.encode(image, compressionLevel = -1) }
    }

    @Test
    fun truncatedChunkStreamThrows() {
        val valid = Png.encode(PngImage(1, 1, PngFormat.GRAY, byteArrayOf(42)))
        val truncated = valid.copyOf(valid.size - 3)
        assertFailsWith<PngException> { Png.chunks(truncated) }
        assertFailsWith<PngException> { Png.chunks(ByteArray(4)) }
        // Signature followed by a chunk header claiming more data than present.
        val header = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0, 0, 0, 10, 0x49, 0x48, 0x44, 0x52,
        )
        assertFailsWith<PngException> { Png.chunks(header) }
    }
}
