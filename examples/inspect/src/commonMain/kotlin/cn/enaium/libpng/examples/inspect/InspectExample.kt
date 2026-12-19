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

package cn.enaium.libpng.examples.inspect

import cn.enaium.libpng.Png
import cn.enaium.libpng.PngException
import cn.enaium.libpng.PngFilter
import cn.enaium.libpng.PngFormat
import cn.enaium.libpng.PngImage

/**
 * Metadata inspection workflow: read IHDR fields through [Png.info], walk the
 * chunk stream with [Png.chunks], and show how malformed streams are rejected.
 */
object InspectExample {
    private fun readUInt32BE(bytes: ByteArray, offset: Int): Long =
        ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)

    private fun readUInt16BE(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 0xFF) shl 8) or (bytes[offset + 1].toInt() and 0xFF)

    fun run(): String = buildString {
        appendLine("libpng ${Png.version()} / zlib ${Png.zlibVersion()}")

        val width = 5
        val height = 4
        val rgba = ByteArray(width * height * 4) { index -> ((index * 37 + 11) and 0xFF).toByte() }
        val png = Png.encode(
            PngImage(width, height, PngFormat.RGBA, rgba),
            compressionLevel = 6,
            filter = PngFilter.PAETH,
        )

        val info = Png.info(png)
        appendLine(
            "IHDR: ${info.width}x${info.height}, ${info.bitDepth}-bit ${info.colorType}, " +
                "channels=${info.channels}, interlace=${info.interlace}, " +
                "compression=${info.compressionMethod}, filter=${info.filterMethod}",
        )

        val chunks = Png.chunks(png)
        appendLine("chunks: ${chunks.size}")
        for (chunk in chunks) {
            appendLine(
                "  ${chunk.type.padEnd(4)} offset=${chunk.offset} length=${chunk.data.size} " +
                    "crc=0x${chunk.crc.toUInt().toString(16).padStart(8, '0')}",
            )
        }

        val ihdr = chunks.first { it.type == "IHDR" }.data
        appendLine(
            "IHDR payload: width=${readUInt32BE(ihdr, 0)} height=${readUInt32BE(ihdr, 4)} " +
                "bitDepth=${ihdr[8].toInt() and 0xFF} colorType=${ihdr[9].toInt() and 0xFF} " +
                "compression=${ihdr[10].toInt() and 0xFF} filter=${ihdr[11].toInt() and 0xFF} " +
                "interlace=${ihdr[12].toInt() and 0xFF}",
        )

        val gray16 = Png.encode(
            PngImage(2, 1, PngFormat.GRAY_16, byteArrayOf(0, 0, 0xFF.toByte(), 0xFF.toByte())),
        )
        val grayInfo = Png.info(gray16)
        appendLine(
            "GRAY_16 IHDR: ${grayInfo.width}x${grayInfo.height}, " +
                "${grayInfo.bitDepth}-bit ${grayInfo.colorType}, channels=${grayInfo.channels}",
        )
        val gray16Ihdr = Png.chunks(gray16).first { it.type == "IHDR" }.data
        appendLine(
            "GRAY_16 encoded width=${readUInt32BE(gray16Ihdr, 0)} height=${readUInt32BE(gray16Ihdr, 4)}",
        )

        try {
            Png.chunks(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47))
            appendLine("unexpected success on invalid chunk stream")
        } catch (e: PngException) {
            appendLine("invalid chunk stream rejected: ${e.message}")
        }

        try {
            Png.info("not a png".encodeToByteArray())
            appendLine("unexpected success on invalid header")
        } catch (e: PngException) {
            appendLine("invalid header rejected: ${e.message}")
        }

        appendLine("inspect example complete")
    }
}
