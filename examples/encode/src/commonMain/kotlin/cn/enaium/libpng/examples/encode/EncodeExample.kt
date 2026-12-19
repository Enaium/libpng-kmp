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

package cn.enaium.libpng.examples.encode

import cn.enaium.libpng.Png
import cn.enaium.libpng.PngFilter
import cn.enaium.libpng.PngFormat
import cn.enaium.libpng.PngImage

/**
 * Encode workflow: exercise every 8/16-bit pixel format, each row filter and
 * several compression levels, verifying each result round-trips through
 * [Png.decode].
 */
object EncodeExample {
    fun run(): String = buildString {
        appendLine("libpng ${Png.version()} / zlib ${Png.zlibVersion()}")

        val width = 8
        val height = 8
        val rgba = ByteArray(width * height * 4)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val offset = (y * width + x) * 4
                rgba[offset] = (x * 32 + 16).toByte()
                rgba[offset + 1] = (y * 32 + 16).toByte()
                rgba[offset + 2] = ((x + y) * 16 + 8).toByte()
                rgba[offset + 3] = if ((x + y) % 3 == 0) 160.toByte() else 255.toByte()
            }
        }
        val image = PngImage(width, height, PngFormat.RGBA, rgba)

        appendLine("-- row filters (compression level 6) --")
        for (filter in PngFilter.entries) {
            val encoded = Png.encode(image, compressionLevel = 6, filter = filter)
            val decoded = Png.decode(encoded)
            check(decoded.data.contentEquals(rgba)) { "round-trip mismatch for filter $filter" }
            appendLine("filter=${filter.name.padEnd(7)} size=${encoded.size}")
        }

        appendLine("-- compression levels (PAETH filter) --")
        for (level in listOf(0, 1, 6, 9)) {
            val encoded = Png.encode(image, compressionLevel = level, filter = PngFilter.PAETH)
            val decoded = Png.decode(encoded)
            check(decoded.data.contentEquals(rgba)) { "round-trip mismatch for level $level" }
            appendLine("level=$level size=${encoded.size}")
        }

        appendLine("-- 8-bit pixel formats --")
        for (format in listOf(PngFormat.GRAY, PngFormat.GRAY_ALPHA, PngFormat.RGB, PngFormat.RGBA)) {
            val pixels = ByteArray(width * height * format.bytesPerPixel) { index ->
                ((index * 13 + 5) and 0xFF).toByte()
            }
            val encoded = Png.encode(PngImage(width, height, format, pixels), compressionLevel = 9)
            val decoded = Png.decode(encoded, format)
            check(decoded.data.contentEquals(pixels)) { "round-trip mismatch for $format" }
            appendLine("${format.name.padEnd(10)} bytes=${encoded.size}")
        }

        appendLine("-- 16-bit pixel formats --")
        for (format in listOf(
            PngFormat.GRAY_16,
            PngFormat.GRAY_ALPHA_16,
            PngFormat.RGB_16,
            PngFormat.RGBA_16,
        )) {
            val pixels = ByteArray(width * height * format.bytesPerPixel)
            for (index in 0 until pixels.size step 2) {
                val sample = (index * 257 + 4096) and 0xFFFF
                pixels[index] = (sample and 0xFF).toByte()
                pixels[index + 1] = (sample ushr 8).toByte()
            }
            val encoded = Png.encode(PngImage(width, height, format, pixels), compressionLevel = 9)
            val decoded = Png.decode(encoded, format)
            check(decoded.data.contentEquals(pixels)) { "round-trip mismatch for $format" }
            appendLine("${format.name.padEnd(15)} bytes=${encoded.size}")
        }

        appendLine("encode example complete")
    }
}
