// ESM loader for the standalone libpng WebAssembly module published as
// @enaium/libpng-kmp. The module is the same one embedded in the Kotlin/JS
// and Kotlin/Wasm artifacts; this file is for plain JavaScript consumers.

const defaultWasmUrl = new URL("./libpng_wasm.wasm", import.meta.url);

export const FORMAT = Object.freeze({
  GRAY: 0,
  GRAY_ALPHA: 1,
  RGB: 2,
  RGBA: 3,
  GRAY_16: 4,
  GRAY_ALPHA_16: 5,
  RGB_16: 6,
  RGBA_16: 7,
});

export const FILTER = Object.freeze({
  DEFAULT: -1,
  NONE: 8,
  SUB: 16,
  UP: 32,
  AVG: 64,
  PAETH: 128,
  ALL: 248,
});

function createApi(exports) {
  const decoder = new TextDecoder();
  const heap = () => new Uint8Array(exports.memory.buffer);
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
  const lastError = () => readCString(scratchErr) || "libpng error";
  const toBytes = (input) => {
    if (input instanceof Uint8Array) return input;
    if (ArrayBuffer.isView(input)) {
      return new Uint8Array(input.buffer, input.byteOffset, input.byteLength);
    }
    if (input instanceof ArrayBuffer) return new Uint8Array(input);
    if (Array.isArray(input)) return Uint8Array.from(input);
    throw new TypeError("expected a byte array");
  };
  const copyIn = (data) => {
    if (data.length === 0) return 0;
    const ptr = exports.libpng_kmp_alloc(data.length);
    if (!ptr) throw new Error("out of memory");
    heap().set(data, ptr);
    return ptr;
  };

  return {
    exports,
    version: () => readCString(exports.libpng_kmp_version()),
    zlibVersion: () => readCString(exports.libpng_kmp_zlib_version()),
    readInfo(input) {
      const data = toBytes(input);
      const inPtr = copyIn(data);
      try {
        const ok = exports.libpng_kmp_read_info(inPtr, data.length, scratchInfo, scratchErr, 256);
        if (ok !== 0) throw new Error(lastError());
        const fields = new Int32Array(exports.memory.buffer, scratchInfo, 8).slice();
        return {
          width: fields[0],
          height: fields[1],
          bitDepth: fields[2],
          colorType: fields[3],
          interlace: fields[4],
          compressionMethod: fields[5],
          filterMethod: fields[6],
          channels: fields[7],
        };
      } finally {
        if (inPtr) exports.libpng_kmp_free(inPtr);
      }
    },
    decode(input, format = FORMAT.RGBA) {
      const data = toBytes(input);
      const inPtr = copyIn(data);
      try {
        const outPtr = exports.libpng_kmp_decode(
          inPtr, data.length, format,
          scratchMeta, scratchMeta + 4, scratchMeta + 8, scratchMeta + 12,
          scratchErr, 256,
        );
        if (!outPtr) throw new Error(lastError());
        try {
          const meta = new Int32Array(exports.memory.buffer, scratchMeta, 4).slice();
          const out = new Uint8Array(meta[3]);
          out.set(new Uint8Array(exports.memory.buffer, outPtr, meta[3]));
          return { width: meta[0], height: meta[1], stride: meta[2], format, data: out };
        } finally {
          exports.libpng_kmp_free(outPtr);
        }
      } finally {
        if (inPtr) exports.libpng_kmp_free(inPtr);
      }
    },
    encode(input, width, height, format = FORMAT.RGBA, compressionLevel = 6, filter = FILTER.DEFAULT) {
      const data = toBytes(input);
      const inPtr = copyIn(data);
      try {
        const outPtr = exports.libpng_kmp_encode(
          inPtr, width, height, format, compressionLevel, filter,
          scratchMeta, scratchErr, 256,
        );
        if (!outPtr) throw new Error(lastError());
        try {
          const size = new Int32Array(exports.memory.buffer, scratchMeta, 1)[0];
          const out = new Uint8Array(size);
          out.set(new Uint8Array(exports.memory.buffer, outPtr, size));
          return out;
        } finally {
          exports.libpng_kmp_free(outPtr);
        }
      } finally {
        if (inPtr) exports.libpng_kmp_free(inPtr);
      }
    },
  };
}

/**
 * Instantiates the libpng WebAssembly module.
 *
 * @param {ArrayBuffer|ArrayBufferView|URL|string|Response} [source]
 * @returns {Promise<ReturnType<typeof createApi>>}
 */
export async function initLibpngKmp(source = defaultWasmUrl) {
  if (source instanceof ArrayBuffer) {
    return instantiateLibpngKmp(source);
  }
  if (ArrayBuffer.isView(source)) {
    const bytes = source.buffer.slice(
      source.byteOffset,
      source.byteOffset + source.byteLength,
    );
    return instantiateLibpngKmp(bytes);
  }
  if (source && typeof source.arrayBuffer === "function") {
    return instantiateLibpngKmp(await source.arrayBuffer());
  }
  if (typeof source === "string" || source instanceof URL) {
    const response = await fetch(source);
    if (!response.ok) {
      throw new Error(`failed to fetch ${source}: ${response.status} ${response.statusText}`);
    }
    return instantiateLibpngKmp(await response.arrayBuffer());
  }
  throw new TypeError("initLibpngKmp expects a URL, Response, ArrayBuffer or typed array");
}

/**
 * Synchronously instantiates the module from its bytes.
 *
 * @param {ArrayBuffer|ArrayBufferView} bytes
 * @returns {ReturnType<typeof createApi>}
 */
export function instantiateLibpngKmp(bytes) {
  const module = new WebAssembly.Module(bytes);
  const instance = new WebAssembly.Instance(module, {
    env: { emscripten_notify_memory_growth() {} },
    wasi_snapshot_preview1: {
      proc_exit(code) { throw new Error(`libpng wasm exited with code ${code}`); },
      fd_write() { return 0; },
      fd_close() { return 0; },
      fd_seek() { return 0; },
      environ_get() { return 0; },
      environ_sizes_get() { return 0; },
      clock_time_get() { return 0; },
      random_get() { return 0; },
    },
  });
  const exports = instance.exports;
  if (typeof exports._initialize === "function") exports._initialize();
  return createApi(exports);
}

export default initLibpngKmp;
