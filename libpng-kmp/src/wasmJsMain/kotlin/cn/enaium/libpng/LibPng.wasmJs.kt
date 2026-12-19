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

@file:OptIn(kotlin.js.ExperimentalWasmJsInterop::class)

package cn.enaium.libpng

import kotlin.JsFun
import org.khronos.webgl.Int8Array
import org.khronos.webgl.toByteArray
import org.khronos.webgl.toInt8Array

private val webInitialized: Unit by lazy {
    initLibpngWeb(LIBPNG_WASM_BASE64)
}

@JsFun(LIBPNG_WEB_INIT_JS)
private external fun initLibpngWeb(wasmBase64: String)

@JsFun("() => globalThis.__libpngWebVersion()")
private external fun jsVersion(): String

@JsFun("() => globalThis.__libpngWebZlibVersion()")
private external fun jsZlibVersion(): String

@JsFun("() => globalThis.__libpngWebLastError()")
private external fun jsLastError(): String

@JsFun("(data) => globalThis.__libpngWebReadInfo(data)")
private external fun jsReadInfo(data: Int8Array): Int8Array

@JsFun("(data, format) => globalThis.__libpngWebDecode(data, format)")
private external fun jsDecode(data: Int8Array, format: Int): Int8Array

@JsFun("(data, width, height, format, level, filter) => globalThis.__libpngWebEncode(data, width, height, format, level, filter)")
private external fun jsEncode(
    data: Int8Array,
    width: Int,
    height: Int,
    format: Int,
    level: Int,
    filter: Int,
): Int8Array

internal actual fun webRawVersion(): String {
    webInitialized
    return jsVersion()
}

internal actual fun webRawZlibVersion(): String {
    webInitialized
    return jsZlibVersion()
}

internal actual fun webLastError(): String {
    webInitialized
    return jsLastError()
}

internal actual fun webRawReadInfo(data: ByteArray): ByteArray {
    webInitialized
    return jsReadInfo(data.toInt8Array()).toByteArray()
}

internal actual fun webRawDecode(data: ByteArray, format: Int): ByteArray {
    webInitialized
    return jsDecode(data.toInt8Array(), format).toByteArray()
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
    return jsEncode(data.toInt8Array(), width, height, format, compressionLevel, filterCode).toByteArray()
}
