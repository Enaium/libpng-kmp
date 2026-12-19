# AGENTS.md — project & build guide

Repository facts, build system, publishing and CI for maintainers and coding
agents. User-facing documentation lives in [README.md](README.md).

## Layout

```
includes/libpng           libpng submodule (pinned v1.6.59, unmodified)
includes/zlib             zlib submodule (pinned v1.4, unmodified)
jni/                      shared C facade + CMake build
  include/libpng_kmp.h    curated C ABI (formats, filters, info struct, API)
  libpng_kmp.c            facade over libpng + zlib (decode/encode/info/version)
  libpng_jni.c            JNI bridge (cn.enaium.libpng.Jni)
  libpng_wasm_entry.c     placeholder translation unit for the wasm executable
  CMakeLists.txt          builds pngkmp static archive, libpng_jni, libpng_wasm
  jvm/<classifier>/       per-OS/arch JNI Gradle modules
libpng-kmp/               the library module
  build.gradle.kts        targets, cinterop, wasm embedding, Android packaging
  src/commonMain          public API (Png, PngImage, PngFormat, PngChunks, ...)
  src/commonTest          shared tests (run on JVM, native, JS, Wasm)
  src/jvmMain             JNI declarations + NativeLoader; shared with androidMain
  src/nativeMain          cinterop actuals
  src/nativeInterop       libpng_kmp.def
  src/webMain             shared JS/Wasm actuals + embedded-module JS glue
  src/jsMain              Kotlin/JS raw bridge
  src/wasmJsMain          Kotlin/Wasm @JsFun bridge
  src/wasmNpm             ESM loader staged into the npm package
examples/decode|encode|inspect
                          standalone KMP examples (all binding targets)
examples/<name>/android   Android application launcher for each example
gradle/                   version catalog + wrapper (Gradle 9.8.2)
```

Two native submodules are pinned under `includes/`:

- `includes/libpng` at `v1.6.59` (commit `cd952f49f95bb27154ae77dbb103032d95f6e580`)
- `includes/zlib` at `v1.4` (commit `99623ef7097352da7993ba614161fd6a311e046e`)

All C code goes through the firewall in `jni/include/libpng_kmp.h` and
`jni/libpng_kmp.c`, so JNI, Kotlin/Native cinterop and the WebAssembly module
share one implementation and identical error messages.

## Versioning

`<binding version>-fixed.<pinned libpng release>` — `1.0.0-fixed.1.6.59` in
`build.gradle.kts`. The same string is used for Maven coordinates and the npm
package (npm accepts prerelease semver). The `includes/libpng` submodule pointer
is the exact upstream commit; the binding version changes independently.

Kotlin is pinned to **2.4.21** in `gradle/libs.versions.toml` (Kotlin 2.4.x is
required for the `macosX64` target; AGP 9.5.0, Gradle 9.8.2).

## Toolchains

| Target | Built on | Requirement |
|---|---|---|
| macOS/iOS/tvOS/watchOS | macOS | Xcode command line tools |
| linuxX64 | Linux | host C compiler |
| linuxArm64 | Linux aarch64, or x86_64 with `aarch64-linux-gnu-gcc` | cross compiler |
| mingwX64 | Linux with `x86_64-w64-mingw32-gcc`, Windows with MinGW, or macOS with Homebrew `mingw-w64` | cross compiler |
| androidNative* | any host with Android NDK | `$ANDROID_HOME/ndk/27.0.12077973` (or `local.properties` `sdk.dir`) |
| android (JVM AAR) | any host with Android NDK + platform 37 | NDK builds `libpng_jni.so` for four ABIs |
| js / wasmJs | any host with Emscripten SDK | `$EMSDK` or `~/emsdk` |
| JVM | current host | CMake, C compiler, JDK 21 |

`canBuildNativeTarget()` in `libpng-kmp/build.gradle.kts` gates per-host native
builds; targets that cannot be cross-compiled on the host still produce
binding-only cinterop klibs unless the task is wired to the static archive.

Emscripten note: libpng handles errors with `setjmp`/`longjmp`. The wasm build
uses `-fwasm-exceptions` (native WebAssembly exception handling), which avoids
Emscripten's JS longjmp runtime and `invoke_*` imports; the standalone module
then only imports `env.emscripten_notify_memory_growth` and three unused WASI
fd stubs (`fd_write`, `fd_close`, `fd_seek`), which the JS glue stubs out.

## How each platform is built

- **JNI (JVM + Android)** — `jni/CMakeLists.txt` compiles zlib, libpng and
  `libpng_kmp.c` into `libpng_kmp.a` and links `libpng_jni` (output
  `libpng_jni.so`/`libpng_jni.dylib` on Unix, `png_jni.dll` on MinGW). Per-OS
  Gradle modules under `jni/jvm/<classifier>/` build one artifact each and
  embed the shared library as a classpath resource at
  `/cn/enaium/libpng/native/<classifier>/`. `NativeLoader` extracts and loads
  it; on Android it calls `System.loadLibrary("png_jni")` instead (the AAR's
  jniLibs provide it). JNI failures throw `cn.enaium.libpng.PngException`.
- **Kotlin/Native** — each target's cinterop includes `libpng_kmp.h` and embeds
  `build/native/<target>/libpng_kmp.a` via `-libraryPath`/`-staticLibrary`.
  The archive is the same merged static library (zlib + libpng + facade).
  `libpng_kmp.def` adds `-lm` on Linux/Android.
- **Android AAR** — the `:libpng-kmp` Android KMP library target packages
  `build/jniLibs/<abi>/libpng_jni.so` directly through AGP's variant API. No
  separate Java layer or android-jvm module is needed.
- **JS / Wasm** — CMake with the Emscripten toolchain builds
  `build/wasm-cmake/libpng_wasm.wasm`; `generateWebWasmData` base64-encodes it
  into generated `LibpngWasmData.kt` in `webMain`. `webMain` holds the actuals
  and a JS glue string (`LIBPNG_WEB_INIT_JS`) that instantiates the module
  synchronously and exposes `__libpngWeb*` helpers. `jsMain` calls the globals
  with Kotlin/JS `ByteArray` (Int8Array); `wasmJsMain` bridges through
  `org.khronos.webgl.Int8Array` (`kotlinx-browser`). Decode results carry a
  16-byte header (width, height, stride, size) followed by pixels; info
  results are 32 bytes (8 little-endian int32 fields).
- **npm** — `:libpng-kmp:assembleWasmNpm` stages `libpng_kmp.js`,
  `libpng_wasm.wasm`, README and LICENSE in `build/npm`;
  `publishWasmNpm` publishes `@enaium/libpng-kmp` (requires `npm.publish.key`
  in `~/.gradle/gradle.properties` or `-Pnpm.publish.key=...`). The Kotlin
  artifacts embed the wasm themselves and do not depend on npm.

## Build & test

```bash
# JVM + host native + web tests
./gradlew :libpng-kmp:jvmTest
./gradlew :libpng-kmp:macosArm64Test          # on macOS
./gradlew :libpng-kmp:linuxX64Test            # on Linux
./gradlew :libpng-kmp:mingwX64Test            # on Windows / wine not needed on Windows
./gradlew :libpng-kmp:jsNodeTest :libpng-kmp:wasmJsNodeTest

# Compile all Apple / native / Android targets on macOS
./gradlew :libpng-kmp:compileKotlinMacosX64 \
  :libpng-kmp:compileKotlinIosArm64 :libpng-kmp:compileKotlinIosX64 \
  :libpng-kmp:compileKotlinIosSimulatorArm64 \
  :libpng-kmp:compileKotlinTvosArm64 :libpng-kmp:compileKotlinTvosSimulatorArm64 \
  :libpng-kmp:compileKotlinWatchosArm64 :libpng-kmp:compileKotlinWatchosSimulatorArm64 \
  :libpng-kmp:compileKotlinWatchosDeviceArm64 \
  :libpng-kmp:compileKotlinAndroidNativeArm64 :libpng-kmp:compileKotlinAndroidNativeArm32 \
  :libpng-kmp:compileKotlinAndroidNativeX64 :libpng-kmp:compileKotlinAndroidNativeX86

# Build Android JNI libs and the Android example APKs
./gradlew :libpng-kmp:buildAndroidJniLibs
./gradlew :examples:decode-android:assembleDebug \
  :examples:encode-android:assembleDebug \
  :examples:inspect-android:assembleDebug

# Stage the standalone wasm / npm package
./gradlew :libpng-kmp:assembleWasmNpm
```

### Examples

Each example module declares the full binding target matrix (`jvm`, `android`,
all desktop and Apple native targets, all four `androidNative*` targets, `js`,
`wasmJs`) and has platform entry points in `jvmMain`, `nativeMain`, `jsMain`
and `wasmJsMain`; its Android launcher lives in `examples/<name>/android`.

```bash
# JVM
./gradlew :examples:decode:jvmRun
./gradlew :examples:encode:jvmRun
./gradlew :examples:inspect:jvmRun

# Native desktop (macOS arm64 host shown; use LinuxX64 / MingwX64 on those hosts)
./gradlew :examples:decode:runDebugExecutableMacosArm64
./gradlew :examples:encode:runDebugExecutableMacosArm64
./gradlew :examples:inspect:runDebugExecutableMacosArm64

# JS and Wasm (Node)
./gradlew :examples:decode:jsNodeDevelopmentRun :examples:decode:wasmJsNodeDevelopmentRun
./gradlew :examples:encode:jsNodeDevelopmentRun :examples:encode:wasmJsNodeDevelopmentRun
./gradlew :examples:inspect:jsNodeDevelopmentRun :examples:inspect:wasmJsNodeDevelopmentRun

# Compile the remaining example targets (they share commonMain code)
./gradlew :examples:decode:compileKotlinLinuxArm64 :examples:decode:compileKotlinIosArm64
```

## Publishing

Maven artifacts: metadata + JVM + all native klibs + JS/Wasm klibs + the
Android AAR + five `libpng-kmp-jni-jvm-*` artifacts.

Signing uses the standard Gradle properties:
`signing.keyId`, `signing.secretKeyRingFile`, `signing.password`. Signing only
runs when `signing.keyId` or `signing.secretKeyRingFile` is present
(`hasSigningKey` in the root build script). Maven Central credentials are
`mavenCentralUsername` and `mavenCentralPassword` (Gradle properties or
`ORG_GRADLE_PROJECT_*` env vars).

Local publish:

```bash
# macOS host (metadata + jvm + Apple + web + darwin JNI)
./gradlew :libpng-kmp:publishToMavenLocal \
  -x :libpng-kmp:publishAndroidPublicationToMavenLocal \
  -x :libpng-kmp:publishLinuxX64PublicationToMavenLocal \
  -x :libpng-kmp:publishLinuxArm64PublicationToMavenLocal \
  -x :libpng-kmp:publishMingwX64PublicationToMavenLocal \
  -x :libpng-kmp:publishAndroidNativeArm64PublicationToMavenLocal \
  -x :libpng-kmp:publishAndroidNativeArm32PublicationToMavenLocal \
  -x :libpng-kmp:publishAndroidNativeX64PublicationToMavenLocal \
  -x :libpng-kmp:publishAndroidNativeX86PublicationToMavenLocal \
  :jni-jvm-darwin-aarch64:publishToMavenLocal \
  :jni-jvm-darwin-x86_64:publishToMavenLocal

# Linux host (android + linux/mingw/androidNative + linux JNI)
./gradlew :libpng-kmp:publishAndroidPublicationToMavenLocal \
  :libpng-kmp:publishLinuxX64PublicationToMavenLocal \
  :libpng-kmp:publishLinuxArm64PublicationToMavenLocal \
  :libpng-kmp:publishMingwX64PublicationToMavenLocal \
  :libpng-kmp:publishAndroidNativeArm64PublicationToMavenLocal \
  :libpng-kmp:publishAndroidNativeArm32PublicationToMavenLocal \
  :libpng-kmp:publishAndroidNativeX64PublicationToMavenLocal \
  :libpng-kmp:publishAndroidNativeX86PublicationToMavenLocal \
  :jni-jvm-linux-x86_64:publishToMavenLocal \
  :jni-jvm-linux-aarch64:publishToMavenLocal

# Windows host (windows JNI)
./gradlew :jni-jvm-windows-x86_64:publishToMavenLocal
```

Kotlin/Native static archives on a host are gated by `canBuildNativeTarget`;
only publish each target's klib from the host that embeds its static archive
(macOS for Apple, Linux for Linux/MinGW/AndroidNative, Windows for the Windows
JNI DLL).

## CI

Both workflows are manually triggered (`workflow_dispatch`):

- `.github/workflows/test.yml` — publishes signed artifacts to the local Maven
  repository and verifies the signatures/artifacts, plus runs the test matrix:
  - macOS: `jvmTest`, `macosArm64Test`, `jsNodeTest`, `wasmJsNodeTest`, all
    Apple target compiles, examples on JVM/macOS/JS/Wasm, signed Maven Local
    publish of metadata/JVM/Apple/web + darwin JNI, artifact/signature checks,
    npm staging + wasm smoke test.
  - Linux: `jvmTest`, `linuxX64Test`, cross-link `linuxArm64`/`mingwX64` test
    binaries, `androidNative*` compiles, Linux example runs, Android example
    APKs, Android JNI libs per ABI, signed Maven Local publish of
    android/linux/mingw/androidNative klibs + linux JNI, artifact/signature
    checks.
  - Windows: `jvmTest`, `mingwX64Test`, signed Maven Local publish of the
    windows JNI artifact, jar/signature checks.
- `.github/workflows/publish.yml` — publishes to Maven Central:
  - macOS publishes metadata + JVM + Apple + js/wasmJs + darwin JNI.
  - Linux publishes Android + Linux + MinGW + AndroidNative + linux JNI.
  - Windows publishes the Windows JNI artifact.

Repository secrets:

| Secret | Local Gradle property | Contents |
|---|---|---|
| `MAVEN_CENTRAL_USERNAME` | `mavenCentralUsername` | Sonatype Central Portal token username |
| `MAVEN_CENTRAL_PASSWORD` | `mavenCentralPassword` | Sonatype Central Portal token password |
| `SIGNING_KEY_ID` | `signing.keyId` | 8-hex-digit key id |
| `SIGNING_PASSWORD` | `signing.password` | signing key passphrase |
| `SIGNING_KEY` | `signing.secretKeyRingFile` (base64-encoded) | base64 of the `.gpg` secret key ring; decoded to `$RUNNER_TEMP/signing-key.gpg` |

npm publishing is manual (`:libpng-kmp:publishWasmNpm` with
`npm.publish.key`); CI does not publish npm.

## Invariants & gotchas

- `PngFormat`, `PngFilter`, `PngColorType` and `PngInterlace` numeric values in
  common Kotlin must stay in sync with `jni/include/libpng_kmp.h` and libpng's
  `PNG_COLOR_TYPE_*`/`PNG_INTERLACE_*` constants.
- `libpng_kmp_decode` uses the low-level read pipeline (not the simplified API)
  so 16-bit samples stay straight and lossless and gamma matches the raw PNG
  data. `png_set_swap` is applied for little-endian 16-bit targets.
- On the write side, `png_set_swap` must be called **after** `png_write_info`
  and before the first `png_write_row` (matching libpng's simplified writer);
  calling it before `png_write_info` loses the swap.
- `pnglibconf.h` is copied from `includes/libpng/scripts/pnglibconf.h.prebuilt`
  (no AWK dependency, full read/write/simplified API surface). Hardware
  optimizations are enabled only for 64-bit ARM (NEON) and 64-bit x86 (SSE2).
- JNI: every `external fun` in `libpng-kmp/src/jvmMain/.../Jni.kt` has a
  matching `Java_cn_enaium_libpng_Jni_<name>` export in `jni/libpng_jni.c`.
- MinGW: the mingwX64 cinterop archive is compiled with
  `PNGKMP_KONAN_MINGW_COMPAT=ON`, which force-includes
  `jni/include/libpng_kmp_mingw_compat.h` so all `setjmp` calls use the classic
  `_setjmp` entry point present in Kotlin/Native's bundled MinGW sysroot
  instead of the newer UCRT `__intrinsic_setjmpex` symbol. The Windows JNI DLL
  build does not set this option and keeps the native compiler's setjmp.
- Native: `nativeMain` is a shared intermediate source set; avoid platform
  declarations with target-width-dependent types (e.g. `platform.posix.memcpy`
  with `size_t`) in shared code because metadata compilation rejects them. Use
  `readBytes` for copying from C pointers and pass pinned arrays to the facade.
- Web: the embedded wasm uses `-fwasm-exceptions` so longjmp does not pull in
  Emscripten JS runtime imports. `generateWebWasmData` output must be a
  dependency of every JS/Wasm compile/sources-jar task (wired in
  `libpng-kmp/build.gradle.kts`).
- `kotlin-js-store/` (root and `wasm/` package locks) is committed; run
  `:kotlinUpgradePackageLock` / `:kotlinWasmUpgradePackageLock` after changing
  JS/Wasm dependencies. Keep `:kotlinWasmStorePackageLock` happy by committing
  the updated locks.
- Examples use unique Android application project leaf names
  (`:examples:<name>-android` mapped to `examples/<name>/android`) to avoid AGP
  9 duplicate-leaf task graph cycles.
- User-facing facts belong in README.md; build/publishing/CI details belong
  here.
