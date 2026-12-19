# libpng-kmp

[![License](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![libpng](https://img.shields.io/badge/libpng-1.6.59-0B6E4F)](https://github.com/pnggroup/libpng)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Platforms](https://img.shields.io/badge/platform-JVM%20%7C%20Native%20%7C%20JS%20%7C%20Wasm%20%7C%20Android-6A4C93)]()

Kotlin Multiplatform bindings for [libpng](https://github.com/pnggroup/libpng):
decode, encode, inspect and chunk-scan PNG images from one common API
(`cn.enaium.libpng`) on JVM, Android, Kotlin/Native, Kotlin/JS and
Kotlin/Wasm.

- **Self-contained** — libpng 1.6.59 and zlib 1.4 are built from the pinned
  submodules and shipped inside the published artifacts. No system libpng,
  zlib, or native library-path setup is required.
- **One API** — `Png.decode`, `Png.encode`, `Png.info`, `Png.chunks` and the
  `PngImage` / `PngInfo` / `PngChunk` types work identically on every target.
- **Native** — the libpng + zlib static archive is embedded in each published
  cinterop klib, so a consumer binary has no dynamic libpng or zlib dependency.
- **JVM / Android** — a small JNI library (`png_jni`) is built per OS/arch and
  loaded automatically. Android AARs ship per-ABI `.so` files for `arm64-v8a`,
  `armeabi-v7a`, `x86_64` and `x86`.
- **Web** — libpng and the C bridge are compiled to one standalone WebAssembly
  module embedded into the `js` and `wasmJs` klibs; no async initialization or
  asset lookup is needed at runtime.
- **Version scheme** — `<binding version>-fixed.<pinned libpng release>`, e.g.
  `1.0.0-fixed.1.6.59`.

## Supported platforms

| Platform | Kotlin target | Native runtime |
|---|---|---|
| JVM | `jvm` | `libpng-kmp-jni-jvm-{linux,darwin}-{x86_64,aarch64}`, `libpng-kmp-jni-jvm-windows-x86_64` |
| Android | `android` | `libpng-kmp` AAR with `libpng_jni.so` for every ABI |
| Android Native | `androidNativeArm64`, `androidNativeArm32`, `androidNativeX64`, `androidNativeX86` | static archive embedded in the cinterop klib |
| Linux | `linuxX64`, `linuxArm64` | static archive embedded in the cinterop klib |
| Windows | `mingwX64` | static archive embedded in the cinterop klib |
| macOS | `macosX64`, `macosArm64` | static archive embedded in the cinterop klib |
| iOS | `iosX64`, `iosArm64`, `iosSimulatorArm64` | static archive embedded in the cinterop klib |
| tvOS | `tvosArm64`, `tvosSimulatorArm64` | static archive embedded in the cinterop klib |
| watchOS | `watchosArm64`, `watchosSimulatorArm64`, `watchosDeviceArm64` | static archive embedded in the cinterop klib |
| Kotlin/JS | `js` | embedded WebAssembly module |
| Kotlin/Wasm | `wasmJs` | embedded WebAssembly module |

## Install

```kotlin
commonMain.dependencies {
    implementation("cn.enaium.libpng:libpng-kmp:1.0.0-fixed.1.6.59")
}
```

The JVM variant resolves its `libpng-kmp-jni-jvm-{os}-{arch}` dependency
transitively and extracts the bundled shared library from the classpath at
runtime. The Android variant packages the Kotlin bindings together with the
per-ABI `libpng_jni.so` files. Native klibs carry the static libpng + zlib
archive and its linker flags, so the final binary needs no extra link options.

Keep your Kotlin version in sync with the published klibs (built with
Kotlin 2.4.21); a different Kotlin/Native version can fail to link the
cinterop klib.

## Quick start

### Decode a PNG

```kotlin
import cn.enaium.libpng.Png
import cn.enaium.libpng.PngFormat

val image = Png.decode(pngBytes)                  // RGBA8 by default
println("${image.width}x${image.height}, ${image.data.size} bytes")

val rgb = Png.decode(pngBytes, PngFormat.RGB)     // alpha stripped
val gray = Png.decode(pngBytes, PngFormat.GRAY)   // luminance conversion
```

### Encode a PNG

```kotlin
import cn.enaium.libpng.Png
import cn.enaium.libpng.PngFilter
import cn.enaium.libpng.PngFormat
import cn.enaium.libpng.PngImage

val pixels = ByteArray(width * height * 4) { /* RGBA8 */ }
val image = PngImage(width, height, PngFormat.RGBA, pixels)

val pngBytes = Png.encode(
    image,
    compressionLevel = 9,          // 0 (store) .. 9 (best)
    filter = PngFilter.PAETH,      // or DEFAULT, NONE, SUB, UP, AVG, ALL
)
```

`Png.encode` supports all eight formats listed in [Pixel formats](#pixel-formats) and writes
an 8-bit sRGB PNG (or a 16-bit linear PNG for `_16` formats). The output is a
complete PNG stream with `IHDR`, `sRGB`/`gAMA`, `IDAT` and `IEND`.

### Read header metadata and chunks

```kotlin
import cn.enaium.libpng.Png

val info = Png.info(pngBytes)
println(
    "${info.width}x${info.height}, ${info.bitDepth}-bit ${info.colorType}, " +
        "channels=${info.channels}, interlace=${info.interlace}",
)

for (chunk in Png.chunks(pngBytes)) {
    println("${chunk.type} @${chunk.offset}: ${chunk.data.size} bytes, crc=0x${chunk.crc.toUInt().toString(16)}")
}
```

`Png.info` parses the PNG signature and `IHDR` chunk (width, height, bit depth,
color type, interlace, compression/filter methods and channel count) without
decompressing pixel data. `Png.chunks` walks the raw chunk stream
(`PngChunk(type, data, crc, offset)`) through `IEND`; it is implemented in
common Kotlin and works on every target.

### Errors

Invalid or malformed PNG data raises `PngException`:

```kotlin
try {
    Png.decode(bytes)
} catch (e: PngException) {
    println("decode failed: ${e.message}")
}
```

`Png.version()` and `Png.zlibVersion()` report the bundled library versions
(`"1.6.59"` and `"1.4"`).

## Pixel formats

| `PngFormat` | Channels | Bytes per sample | Notes |
|---|---|---|---|
| `GRAY` | 1 | 1 | 8-bit gray, sRGB |
| `GRAY_ALPHA` | 2 | 1 | straight alpha |
| `RGB` | 3 | 1 | sRGB |
| `RGBA` | 4 | 1 | straight alpha |
| `GRAY_16` | 1 | 2 | 16-bit linear, host byte order |
| `GRAY_ALPHA_16` | 2 | 2 | straight alpha |
| `RGB_16` | 3 | 2 | 16-bit linear |
| `RGBA_16` | 4 | 2 | straight alpha |

Decoding converts palettes, `tRNS` transparency, sub-8-bit gray, Adam7
interlacing, 16-to-8-bit scaling and color/gray conversions through libpng.
Sample layout is always tightly packed, row-major, top-down; 16-bit samples
are 16-bit values in host byte order (all supported targets are little-endian).
Unlike libpng's simplified API, the bindings keep 16-bit samples straight
(unassociated) and do not apply sRGB/linear gamma conversion, so every format
round-trips losslessly through `Png.encode` / `Png.decode`.

## Web (JS / Wasm)

The `js` and `wasmJs` artifacts embed the compiled WebAssembly module and
instantiate it lazily on the first call. No loader script or async init is
required:

```kotlin
commonMain.dependencies {
    implementation("cn.enaium.libpng:libpng-kmp:1.0.0-fixed.1.6.59")
}
```

Plain JavaScript projects can use the standalone package
[`@enaium/libpng-kmp`](https://www.npmjs.com/package/@enaium/libpng-kmp):

```js
import { initLibpngKmp } from "@enaium/libpng-kmp";

const libpng = await initLibpngKmp();
console.log("libpng", libpng.version(), "zlib", libpng.zlibVersion());

const info = libpng.readInfo(pngBytes);
const decoded = libpng.decode(pngBytes, 3); // 3 = RGBA8
const png = libpng.encode(decoded.data, decoded.width, decoded.height, 3, 6, -1);
```

Format codes match the table above (`0`..`7`); filter codes are `-1` default,
`8` none, `16` sub, `32` up, `64` avg, `128` paeth, `248` all.

## Examples

The `examples/` directory contains standalone KMP example modules that target
every platform listed above:

- `examples/decode` — encode a synthetic image, decode it back into several
  formats (RGBA/RGB/GRAY/GRAY_ALPHA/RGBA_16), and handle malformed input.
- `examples/encode` — round-trip every 8-bit and 16-bit format across all row
  filters and compression levels.
- `examples/inspect` — read IHDR metadata, walk and print PNG chunks, and
  demonstrate invalid-stream errors.

Each example has an Android application launcher under
`examples/<name>/android`; the shared example logic also runs on JVM,
Kotlin/Native, Kotlin/JS and Kotlin/Wasm. Build and run commands are in
[AGENTS.md](AGENTS.md).

## License

MIT. The bundled libpng and zlib submodules under `includes/` retain their own
licenses (libpng license, zlib license).
