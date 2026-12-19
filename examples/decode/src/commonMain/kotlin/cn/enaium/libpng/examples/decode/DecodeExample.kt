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

package cn.enaium.libpng.examples.decode

import cn.enaium.libpng.Png
import cn.enaium.libpng.PngException
import cn.enaium.libpng.PngFormat
import cn.enaium.libpng.PngImage

/**
 * Decode workflow shared by every platform target: encode a synthetic RGBA
 * image, decode it back into several pixel formats, and show error handling
 * for malformed input.
 */
object DecodeExample {
    fun run(): String = buildString {
        appendLine("libpng ${Png.version()} / zlib ${Png.zlibVersion()}")

        val width = 4
        val height = 3
        val rgba = ByteArray(width * height * 4)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val offset = (y * width + x) * 4
                rgba[offset] = (x * 64 + 32).toByte()
                rgba[offset + 1] = (y * 80 + 40).toByte()
                rgba[offset + 2] = ((x + y) * 40 + 16).toByte()
                rgba[offset + 3] = if (x == 0 && y == 0) 128.toByte() else 255.toByte()
            }
        }

        val png = Png.encode(PngImage(width, height, PngFormat.RGBA, rgba))
        appendLine("encoded ${png.size} bytes")

        val decoded = Png.decode(png)
        check(decoded.width == width && decoded.height == height)
        check(decoded.format == PngFormat.RGBA)
        check(decoded.data.contentEquals(rgba)) { "RGBA round-trip mismatch" }
        appendLine("RGBA decode OK: ${decoded.width}x${decoded.height}, ${decoded.data.size} bytes, stride=${decoded.stride}")

        val rgb = Png.decode(png, PngFormat.RGB)
        appendLine("RGB decode OK: ${rgb.data.size} bytes")

        val gray = Png.decode(png, PngFormat.GRAY)
        appendLine("GRAY decode OK: ${gray.data.size} bytes, first pixel=${gray.data[0].toInt() and 0xFF}")

        val grayAlpha = Png.decode(png, PngFormat.GRAY_ALPHA)
        appendLine("GRAY_ALPHA decode OK: ${grayAlpha.data.size} bytes")

        val rgba16 = Png.decode(png, PngFormat.RGBA_16)
        appendLine("RGBA_16 decode OK: ${rgba16.data.size} bytes")

        try {
            Png.decode(byteArrayOf(1, 2, 3, 4))
            appendLine("unexpected success on invalid input")
        } catch (e: PngException) {
            appendLine("invalid input rejected: ${e.message}")
        }

        appendLine("decode example complete")
    }
}
