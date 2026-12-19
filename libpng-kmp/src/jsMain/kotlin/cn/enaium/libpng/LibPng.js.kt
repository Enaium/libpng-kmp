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

import kotlin.js.js

// Instantiate the embedded module lazily: compiling it is the only expensive
// step and should not run for a process that never calls libpng.
private val webInitialized: Unit by lazy {
    js(LIBPNG_WEB_INIT_JS)(LIBPNG_WASM_BASE64)
}

private external fun __libpngWebVersion(): String

private external fun __libpngWebZlibVersion(): String

private external fun __libpngWebLastError(): String

private external fun __libpngWebReadInfo(data: ByteArray): ByteArray

private external fun __libpngWebDecode(data: ByteArray, format: Int): ByteArray

private external fun __libpngWebEncode(
    data: ByteArray,
    width: Int,
    height: Int,
    format: Int,
    compressionLevel: Int,
    filterCode: Int,
): ByteArray

internal actual fun webRawVersion(): String {
    webInitialized
    return __libpngWebVersion()
}

internal actual fun webRawZlibVersion(): String {
    webInitialized
    return __libpngWebZlibVersion()
}

internal actual fun webLastError(): String {
    webInitialized
    return __libpngWebLastError()
}

internal actual fun webRawReadInfo(data: ByteArray): ByteArray {
    webInitialized
    return __libpngWebReadInfo(data)
}

internal actual fun webRawDecode(data: ByteArray, format: Int): ByteArray {
    webInitialized
    return __libpngWebDecode(data, format)
}

internal actual fun webRawEncode(
    data: ByteArray,
    width: Int,
    height: Int,
    format: Int,
    compressionLevel: Int,
    filterCode: Int,
): ByteArray {
    webInitialized
    return __libpngWebEncode(data, width, height, format, compressionLevel, filterCode)
}
