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

// =========================================================================
// JVM (and Android JVM) implementations backed by the JNI bridge.
// =========================================================================

internal actual fun platformVersion(): String = Jni.nativeVersion()

internal actual fun platformZlibVersion(): String = Jni.nativeZlibVersion()

internal actual fun platformReadInfo(data: ByteArray): PngInfo {
    val out = IntArray(8)
    Jni.nativeReadInfo(data, out)
    return PngInfo(
        width = out[0],
        height = out[1],
        bitDepth = out[2],
        colorType = colorTypeFromValue(out[3]),
        interlace = interlaceFromValue(out[4]),
        compressionMethod = out[5],
        filterMethod = out[6],
        channels = out[7],
    )
}

internal actual fun platformDecode(data: ByteArray, format: PngFormat): PngImage {
    val dims = IntArray(2)
    val pixels = Jni.nativeDecode(data, format.code, dims)
    return PngImage(dims[0], dims[1], format, pixels)
}

internal actual fun platformEncode(
    pixels: ByteArray,
    width: Int,
    height: Int,
    format: PngFormat,
    compressionLevel: Int,
    filterCode: Int,
): ByteArray = Jni.nativeEncode(pixels, width, height, format.code, compressionLevel, filterCode)
