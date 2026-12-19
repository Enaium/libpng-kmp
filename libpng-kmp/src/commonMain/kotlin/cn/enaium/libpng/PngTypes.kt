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

package cn.enaium.libpng

/** Raised when libpng rejects or fails to process a PNG stream. */
class PngException(message: String) : Exception(message)

/**
 * Pixel layout of a [PngImage].
 *
 * The 8-bit formats are sRGB-encoded; the `_16` formats hold 16-bit linear
 * samples in host byte order (all supported targets are little-endian).
 * [code] is the value passed across the C ABI.
 */
enum class PngFormat(val code: Int, val channels: Int, val bytesPerSample: Int) {
    GRAY(0, 1, 1),
    GRAY_ALPHA(1, 2, 1),
    RGB(2, 3, 1),
    RGBA(3, 4, 1),
    GRAY_16(4, 1, 2),
    GRAY_ALPHA_16(5, 2, 2),
    RGB_16(6, 3, 2),
    RGBA_16(7, 4, 2);

    val bytesPerPixel: Int get() = channels * bytesPerSample

    /** Whether samples are 16-bit linear values rather than 8-bit sRGB. */
    val isLinear: Boolean get() = bytesPerSample == 2
}

/** Row filter selection passed to [Png.encode]. */
enum class PngFilter(val code: Int) {
    /** libpng's default filter heuristic (all filters). */
    DEFAULT(-1),
    NONE(0x08),
    SUB(0x10),
    UP(0x20),
    AVG(0x40),
    PAETH(0x80),
    ALL(0xF8),
}

/** PNG color type stored in the IHDR chunk. */
enum class PngColorType(val value: Int) {
    GRAY(0),
    RGB(2),
    PALETTE(3),
    GRAY_ALPHA(4),
    RGBA(6),
}

/** PNG interlace method stored in the IHDR chunk. */
enum class PngInterlace(val value: Int) {
    NONE(0),
    ADAM7(1),
}

/**
 * An uncompressed image buffer in [format].
 *
 * [data] is tightly packed, row-major, starting with the top-left pixel.
 */
class PngImage(
    val width: Int,
    val height: Int,
    val format: PngFormat,
    val data: ByteArray,
) {
    init {
        require(width > 0 && height > 0) {
            "image dimensions must be positive: ${width}x$height"
        }
        val expected = width.toLong() * height.toLong() * format.bytesPerPixel
        require(data.size.toLong() == expected) {
            "expected $expected bytes for ${width}x$height ${format.name}, got ${data.size}"
        }
    }

    /** Bytes per row in [data]. */
    val stride: Int get() = width * format.bytesPerPixel
}

/** Header metadata read from the PNG signature and IHDR chunk. */
data class PngInfo(
    val width: Int,
    val height: Int,
    val bitDepth: Int,
    val colorType: PngColorType,
    val interlace: PngInterlace,
    val compressionMethod: Int,
    val filterMethod: Int,
    val channels: Int,
)

/** One PNG chunk (length, type, payload and stored CRC). */
data class PngChunk(
    val type: String,
    val data: ByteArray,
    val crc: Int,
    val offset: Int,
)

internal fun colorTypeFromValue(value: Int): PngColorType =
    PngColorType.entries.firstOrNull { it.value == value }
        ?: throw PngException("unsupported PNG color type $value")

internal fun interlaceFromValue(value: Int): PngInterlace =
    PngInterlace.entries.firstOrNull { it.value == value }
        ?: throw PngException("unsupported PNG interlace method $value")
