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

@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package cn.enaium.libpng

import kotlinx.cinterop.*
import libpng_kmp.*

private const val ERR_LEN = 256

private fun CPointer<ByteVar>.errString(fallback: String): String =
    toKString().takeIf { it.isNotEmpty() } ?: fallback

internal actual fun platformVersion(): String =
    libpng_kmp_version()?.toKString() ?: ""

internal actual fun platformZlibVersion(): String =
    libpng_kmp_zlib_version()?.toKString() ?: ""

internal actual fun platformReadInfo(data: ByteArray): PngInfo {
    if (data.isEmpty()) throw PngException("not a PNG file")
    return memScoped {
        val out = alloc<libpng_kmp_info>()
        val err = allocArray<ByteVar>(ERR_LEN)
        val rc = data.usePinned { pinned ->
            libpng_kmp_read_info(
                pinned.addressOf(0).reinterpret(),
                data.size,
                out.ptr,
                err,
                ERR_LEN,
            )
        }
        if (rc != 0) throw PngException(err.errString("failed to read PNG info"))
        PngInfo(
            width = out.width,
            height = out.height,
            bitDepth = out.bit_depth,
            colorType = colorTypeFromValue(out.color_type),
            interlace = interlaceFromValue(out.interlace),
            compressionMethod = out.compression_type,
            filterMethod = out.filter_method,
            channels = out.channels,
        )
    }
}

internal actual fun platformDecode(data: ByteArray, format: PngFormat): PngImage {
    if (data.isEmpty()) throw PngException("not a PNG file")
    val decoded = memScoped {
        val width = alloc<IntVar>()
        val height = alloc<IntVar>()
        val stride = alloc<IntVar>()
        val size = alloc<IntVar>()
        val err = allocArray<ByteVar>(ERR_LEN)
        val ptr = data.usePinned { pinned ->
            libpng_kmp_decode(
                pinned.addressOf(0).reinterpret(),
                data.size,
                format.code,
                width.ptr,
                height.ptr,
                stride.ptr,
                size.ptr,
                err,
                ERR_LEN,
            )
        }
        if (ptr == null) throw PngException(err.errString("failed to decode PNG"))
        try {
            val bytes = ptr.reinterpret<ByteVar>().readBytes(size.value)
            Triple(width.value, height.value, bytes)
        } finally {
            libpng_kmp_free(ptr)
        }
    }
    return PngImage(decoded.first, decoded.second, format, decoded.third)
}

internal actual fun platformEncode(
    pixels: ByteArray,
    width: Int,
    height: Int,
    format: PngFormat,
    compressionLevel: Int,
    filterCode: Int,
): ByteArray {
    if (pixels.isEmpty()) throw PngException("invalid argument")
    return memScoped {
        val size = alloc<IntVar>()
        val err = allocArray<ByteVar>(ERR_LEN)
        val ptr = pixels.usePinned { pinned ->
            libpng_kmp_encode(
                pinned.addressOf(0).reinterpret(),
                width,
                height,
                format.code,
                compressionLevel,
                filterCode,
                size.ptr,
                err,
                ERR_LEN,
            )
        }
        if (ptr == null) throw PngException(err.errString("failed to encode PNG"))
        try {
            ptr.reinterpret<ByteVar>().readBytes(size.value)
        } finally {
            libpng_kmp_free(ptr)
        }
    }
}
