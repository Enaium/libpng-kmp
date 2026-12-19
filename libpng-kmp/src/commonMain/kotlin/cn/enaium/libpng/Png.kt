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

/**
 * Entry point for the libpng bindings.
 *
 * All functions work on in-memory PNG streams (`ByteArray`), so the same code
 * runs on JVM, Android, Kotlin/Native and JS/Wasm.
 */
object Png {

    /** Bundled libpng version, e.g. `"1.6.59"`. */
    fun version(): String = platformVersion()

    /** Bundled zlib version, e.g. `"1.4"`. */
    fun zlibVersion(): String = platformZlibVersion()

    /**
     * Reads the PNG signature and IHDR metadata without decoding pixel data.
     * Throws [PngException] if the input is not a valid PNG header.
     */
    fun info(bytes: ByteArray): PngInfo = platformReadInfo(bytes)

    /**
     * Decodes [bytes] into [format]. Palettes, tRNS, sub-8-bit depths, 16-bit
     * samples and Adam7 interlacing are converted by libpng's simplified API.
     * Throws [PngException] on invalid or unsupported PNG data.
     */
    fun decode(bytes: ByteArray, format: PngFormat = PngFormat.RGBA): PngImage =
        platformDecode(bytes, format)

    /**
     * Encodes [image] as a PNG stream.
     *
     * @param compressionLevel zlib level `0` (store) to `9` (best).
     * @param filter row filter strategy; [PngFilter.DEFAULT] uses libpng's
     *   heuristic.
     */
    fun encode(
        image: PngImage,
        compressionLevel: Int = 6,
        filter: PngFilter = PngFilter.DEFAULT,
    ): ByteArray {
        require(compressionLevel in 0..9) {
            "compressionLevel must be in 0..9, was $compressionLevel"
        }
        return platformEncode(
            image.data,
            image.width,
            image.height,
            image.format,
            compressionLevel,
            filter.code,
        )
    }

    /**
     * Walks the chunk stream of [bytes], returning every chunk up to and
     * including IEND. Throws [PngException] when the stream is truncated or
     * does not start with the PNG signature.
     */
    fun chunks(bytes: ByteArray): List<PngChunk> = parsePngChunks(bytes)
}

internal expect fun platformVersion(): String

internal expect fun platformZlibVersion(): String

internal expect fun platformReadInfo(data: ByteArray): PngInfo

internal expect fun platformDecode(data: ByteArray, format: PngFormat): PngImage

internal expect fun platformEncode(
    pixels: ByteArray,
    width: Int,
    height: Int,
    format: PngFormat,
    compressionLevel: Int,
    filterCode: Int,
): ByteArray
