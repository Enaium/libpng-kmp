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

private const val WEB_DECODE_HEADER_SIZE = 16
private const val WEB_INFO_SIZE = 32

private fun readIntLE(bytes: ByteArray, offset: Int): Int =
    (bytes[offset].toInt() and 0xFF) or
        ((bytes[offset + 1].toInt() and 0xFF) shl 8) or
        ((bytes[offset + 2].toInt() and 0xFF) shl 16) or
        ((bytes[offset + 3].toInt() and 0xFF) shl 24)

internal actual fun platformVersion(): String = webRawVersion()

internal actual fun platformZlibVersion(): String = webRawZlibVersion()

internal actual fun platformReadInfo(data: ByteArray): PngInfo {
    val result = webRawReadInfo(data)
    if (result.size < WEB_INFO_SIZE) {
        throw PngException(webLastError().ifEmpty { "failed to read PNG info" })
    }
    return PngInfo(
        width = readIntLE(result, 0),
        height = readIntLE(result, 4),
        bitDepth = readIntLE(result, 8),
        colorType = colorTypeFromValue(readIntLE(result, 12)),
        interlace = interlaceFromValue(readIntLE(result, 16)),
        compressionMethod = readIntLE(result, 20),
        filterMethod = readIntLE(result, 24),
        channels = readIntLE(result, 28),
    )
}

internal actual fun platformDecode(data: ByteArray, format: PngFormat): PngImage {
    val result = webRawDecode(data, format.code)
    if (result.size < WEB_DECODE_HEADER_SIZE) {
        throw PngException(webLastError().ifEmpty { "failed to decode PNG" })
    }
    val width = readIntLE(result, 0)
    val height = readIntLE(result, 4)
    val stride = readIntLE(result, 8)
    val size = readIntLE(result, 12)
    if (width <= 0 || height <= 0 || size != result.size - WEB_DECODE_HEADER_SIZE) {
        throw PngException("invalid decoded PNG payload")
    }
    val expectedStride = width * format.bytesPerPixel
    if (stride != expectedStride || size != stride * height) {
        throw PngException("unexpected decoded PNG stride")
    }
    return PngImage(
        width = width,
        height = height,
        format = format,
        data = result.copyOfRange(WEB_DECODE_HEADER_SIZE, result.size),
    )
}

internal actual fun platformEncode(
    pixels: ByteArray,
    width: Int,
    height: Int,
    format: PngFormat,
    compressionLevel: Int,
    filterCode: Int,
): ByteArray {
    val result = webRawEncode(pixels, width, height, format.code, compressionLevel, filterCode)
    if (result.isEmpty()) {
        throw PngException(webLastError().ifEmpty { "failed to encode PNG" })
    }
    return result
}

internal expect fun webRawVersion(): String

internal expect fun webRawZlibVersion(): String

internal expect fun webRawReadInfo(data: ByteArray): ByteArray

internal expect fun webRawDecode(data: ByteArray, format: Int): ByteArray

internal expect fun webRawEncode(
    data: ByteArray,
    width: Int,
    height: Int,
    format: Int,
    compressionLevel: Int,
    filterCode: Int,
): ByteArray

internal expect fun webLastError(): String

/**
 * JavaScript glue shared by the Kotlin/JS and Kotlin/Wasm targets.
 *
 * It instantiates the embedded standalone WebAssembly module synchronously and
 * exposes `__libpngWeb*` functions on `globalThis`. Payloads are copied into
 * the module's linear memory, the facade runs, and outputs are copied back to
 * `Int8Array` values (which Kotlin/JS maps to ByteArray directly and Kotlin/Wasm
 * converts through the org.khronos.webgl interop types).
 */
internal const val LIBPNG_WEB_INIT_JS: String = """
(b64) => {
  const binary = atob(b64);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  const imports = {
    env: { emscripten_notify_memory_growth() {} },
    wasi_snapshot_preview1: {
      proc_exit(code) { throw new Error("libpng wasm exited with code " + code); },
      fd_write() { return 0; },
      fd_close() { return 0; },
      fd_seek() { return 0; },
      environ_get() { return 0; },
      environ_sizes_get() { return 0; },
      clock_time_get() { return 0; },
      random_get() { return 0; }
    }
  };
  const module = new WebAssembly.Module(bytes);
  const instance = new WebAssembly.Instance(module, imports);
  const exports = instance.exports;
  if (typeof exports._initialize === "function") exports._initialize();
  const decoder = new TextDecoder();
  const heap = () => new Uint8Array(exports.memory.buffer);
  const bytesAt = (ptr, length) => new Uint8Array(exports.memory.buffer, ptr, length);
  const readCString = (ptr) => {
    if (!ptr) return "";
    const mem = heap();
    let end = ptr;
    while (end < mem.length && mem[end] !== 0) end++;
    return decoder.decode(mem.subarray(ptr, end));
  };
  const scratchMeta = exports.libpng_kmp_alloc(16);
  const scratchInfo = exports.libpng_kmp_alloc(32);
  const scratchErr = exports.libpng_kmp_alloc(256);
  if (!scratchMeta || !scratchInfo || !scratchErr) {
    throw new Error("libpng wasm scratch allocation failed");
  }
  let lastError = "";
  const setError = (message) => {
    lastError = message || "unknown error";
    return new Int8Array(0);
  };
  const clearError = () => { lastError = ""; };
  const toU8 = (input) => {
    if (input instanceof Uint8Array) return input;
    if (ArrayBuffer.isView(input)) {
      return new Uint8Array(input.buffer, input.byteOffset, input.byteLength);
    }
    if (input instanceof ArrayBuffer) return new Uint8Array(input);
    throw new TypeError("expected a byte array");
  };
  const copyIn = (data) => {
    if (data.length === 0) return 0;
    const ptr = exports.libpng_kmp_alloc(data.length);
    if (!ptr) return 0;
    heap().set(data, ptr);
    return ptr;
  };
  globalThis.__libpngWebVersion = () => readCString(exports.libpng_kmp_version());
  globalThis.__libpngWebZlibVersion = () => readCString(exports.libpng_kmp_zlib_version());
  globalThis.__libpngWebLastError = () => lastError;
  globalThis.__libpngWebReadInfo = (input) => {
    clearError();
    const data = toU8(input);
    const inPtr = copyIn(data);
    if (data.length > 0 && !inPtr) return setError("out of memory");
    try {
      const ok = exports.libpng_kmp_read_info(inPtr, data.length, scratchInfo, scratchErr, 256);
      if (ok !== 0) return setError(readCString(scratchErr));
      const out = new Int8Array(32);
      out.set(bytesAt(scratchInfo, 32));
      return out;
    } finally {
      if (inPtr) exports.libpng_kmp_free(inPtr);
    }
  };
  globalThis.__libpngWebDecode = (input, format) => {
    clearError();
    const data = toU8(input);
    const inPtr = copyIn(data);
    if (data.length > 0 && !inPtr) return setError("out of memory");
    try {
      const outPtr = exports.libpng_kmp_decode(
        inPtr, data.length, format,
        scratchMeta, scratchMeta + 4, scratchMeta + 8, scratchMeta + 12,
        scratchErr, 256
      );
      if (!outPtr) return setError(readCString(scratchErr));
      try {
        const meta = new Int32Array(exports.memory.buffer, scratchMeta, 4).slice();
        const size = meta[3];
        const out = new Int8Array(16 + size);
        out.set(bytesAt(scratchMeta, 16), 0);
        out.set(bytesAt(outPtr, size), 16);
        return out;
      } finally {
        exports.libpng_kmp_free(outPtr);
      }
    } finally {
      if (inPtr) exports.libpng_kmp_free(inPtr);
    }
  };
  globalThis.__libpngWebEncode = (input, width, height, format, level, filter) => {
    clearError();
    const data = toU8(input);
    const inPtr = copyIn(data);
    if (data.length > 0 && !inPtr) return setError("out of memory");
    try {
      const outPtr = exports.libpng_kmp_encode(
        inPtr, width, height, format, level, filter,
        scratchMeta, scratchErr, 256
      );
      if (!outPtr) return setError(readCString(scratchErr));
      try {
        const size = new Int32Array(exports.memory.buffer, scratchMeta, 1)[0];
        const out = new Int8Array(size);
        out.set(bytesAt(outPtr, size));
        return out;
      } finally {
        exports.libpng_kmp_free(outPtr);
      }
    } finally {
      if (inPtr) exports.libpng_kmp_free(inPtr);
    }
  };
}
"""
