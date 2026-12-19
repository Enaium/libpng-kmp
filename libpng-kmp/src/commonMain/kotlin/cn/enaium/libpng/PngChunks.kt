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

private val PNG_SIGNATURE = byteArrayOf(
    0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
)

private fun readUInt32BE(bytes: ByteArray, offset: Int): Int =
    ((bytes[offset].toInt() and 0xFF) shl 24) or
        ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
        ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
        (bytes[offset + 3].toInt() and 0xFF)

internal fun parsePngChunks(bytes: ByteArray): List<PngChunk> {
    if (bytes.size < 8) throw PngException("not a PNG file")
    for (i in PNG_SIGNATURE.indices) {
        if (bytes[i] != PNG_SIGNATURE[i]) throw PngException("not a PNG file")
    }

    val chunks = ArrayList<PngChunk>()
    var offset = 8
    while (offset < bytes.size) {
        if (bytes.size - offset < 8) {
            throw PngException("truncated PNG chunk header at offset $offset")
        }
        val length = readUInt32BE(bytes, offset)
        if (length < 0) throw PngException("invalid PNG chunk length at offset $offset")
        val dataStart = offset + 8
        val dataEnd = dataStart.toLong() + length.toLong()
        if (dataEnd + 4 > bytes.size) {
            throw PngException("truncated PNG chunk at offset $offset")
        }
        val type = bytes.copyOfRange(offset + 4, offset + 8).decodeToString()
        val data = if (length == 0) {
            ByteArray(0)
        } else {
            bytes.copyOfRange(dataStart, dataEnd.toInt())
        }
        val crc = readUInt32BE(bytes, dataEnd.toInt())
        chunks.add(PngChunk(type = type, data = data, crc = crc, offset = offset))
        offset = dataEnd.toInt() + 4
        if (type == "IEND") break
    }
    return chunks
}
