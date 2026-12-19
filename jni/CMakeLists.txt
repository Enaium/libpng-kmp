#
# Copyright (c) 2026 Enaium
#
# Permission is hereby granted, free of charge, to any person obtaining a copy
# of this software and associated documentation files (the "Software"), to deal
# in the Software without restriction, including without limitation the rights
# to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
# copies of the Software, and to permit persons to whom the Software is
# furnished to do so, subject to the following conditions:
#
# The above copyright notice and this permission notice shall be included in all
# copies or substantial portions of the Software.
#
# THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
# IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
# FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
# AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
# LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
# OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
# SOFTWARE.
#
# Builds libpng, zlib and the KMP C facade as one static archive, and
# (optionally) the JNI shared library or the standalone WebAssembly module.
#
#   cmake -S jni -B build -DBUILD_JNI=ON          desktop JVM / Android JNI
#   cmake -S jni -B build                         static archive only
#   emcmake cmake -S jni -B build-wasm -DBUILD_WASM=ON   WebAssembly
#
# The archive is embedded into every Kotlin/Native cinterop klib. The JNI and
# WebAssembly targets link the same facade implementation, so all platforms
# share identical argument validation and error reporting.
#
cmake_minimum_required(VERSION 3.20)

project(libpng_kmp C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

option(BUILD_JNI "Build the JNI shared library" OFF)
option(BUILD_WASM "Build the standalone WebAssembly module" OFF)
# Set by the Gradle mingwX64 cinterop build: use the setjmp entry point present
# in Kotlin/Native's bundled MinGW sysroot (see libpng_kmp.c).
option(PNGKMP_KONAN_MINGW_COMPAT "Build for Kotlin/Native's MinGW sysroot" OFF)

set(LIBPNG_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../includes/libpng")
set(ZLIB_DIR "${CMAKE_CURRENT_SOURCE_DIR}/../includes/zlib")
if(NOT EXISTS "${LIBPNG_DIR}/png.h")
  message(FATAL_ERROR "libpng submodule is missing at ${LIBPNG_DIR}")
endif()
if(NOT EXISTS "${ZLIB_DIR}/zlib.h")
  message(FATAL_ERROR "zlib submodule is missing at ${ZLIB_DIR}")
endif()

# libpng normally generates pnglibconf.h with AWK from its DFA files; using
# the checked-in prebuilt header keeps the build deterministic and avoids an
# AWK dependency on Windows/MinGW. It enables the full read, write and
# simplified APIs.
file(MAKE_DIRECTORY "${CMAKE_CURRENT_BINARY_DIR}/include")
configure_file("${LIBPNG_DIR}/scripts/pnglibconf.h.prebuilt"
               "${CMAKE_CURRENT_BINARY_DIR}/include/pnglibconf.h" COPYONLY)

# zlib's source tree ships a portable zconf.h; only the core compression
# sources are needed (libpng never touches the gz* file I/O helpers).
set(ZLIB_SOURCES
  ${ZLIB_DIR}/adler32.c
  ${ZLIB_DIR}/compress.c
  ${ZLIB_DIR}/crc32.c
  ${ZLIB_DIR}/deflate.c
  ${ZLIB_DIR}/infback.c
  ${ZLIB_DIR}/inffast.c
  ${ZLIB_DIR}/inflate.c
  ${ZLIB_DIR}/inftrees.c
  ${ZLIB_DIR}/trees.c
  ${ZLIB_DIR}/uncompr.c
  ${ZLIB_DIR}/zutil.c
)

set(LIBPNG_SOURCES
  ${LIBPNG_DIR}/png.c
  ${LIBPNG_DIR}/pngerror.c
  ${LIBPNG_DIR}/pngget.c
  ${LIBPNG_DIR}/pngmem.c
  ${LIBPNG_DIR}/pngpread.c
  ${LIBPNG_DIR}/pngread.c
  ${LIBPNG_DIR}/pngrio.c
  ${LIBPNG_DIR}/pngrtran.c
  ${LIBPNG_DIR}/pngrutil.c
  ${LIBPNG_DIR}/pngset.c
  ${LIBPNG_DIR}/pngtrans.c
  ${LIBPNG_DIR}/pngwio.c
  ${LIBPNG_DIR}/pngwrite.c
  ${LIBPNG_DIR}/pngwtran.c
  ${LIBPNG_DIR}/pngwutil.c
)

# Select the intrinsics implementations for 64-bit targets. 32-bit x86 and
# ARM keep the portable C filters, which avoids requiring SSE2/NEON
# guarantees on every Android ABI.
set(PNGKMP_ARCH "${CMAKE_SYSTEM_PROCESSOR}")
if(APPLE AND CMAKE_OSX_ARCHITECTURES)
  set(PNGKMP_ARCH "${CMAKE_OSX_ARCHITECTURES}")
endif()
string(TOLOWER "${PNGKMP_ARCH}" PNGKMP_ARCH)

set(PNGKMP_ARM_NEON OFF)
set(PNGKMP_INTEL_SSE2 OFF)
if(ANDROID)
  if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(PNGKMP_ARM_NEON ON)
  elseif(ANDROID_ABI STREQUAL "x86_64")
    set(PNGKMP_INTEL_SSE2 ON)
  endif()
elseif(EMSCRIPTEN)
  # No SIMD filters in the portable wasm build.
elseif(APPLE)
  if(PNGKMP_ARCH MATCHES "arm64|aarch64")
    set(PNGKMP_ARM_NEON ON)
  elseif(PNGKMP_ARCH MATCHES "x86_64")
    set(PNGKMP_INTEL_SSE2 ON)
  endif()
else()
  if(PNGKMP_ARCH MATCHES "aarch64|arm64")
    set(PNGKMP_ARM_NEON ON)
  elseif(PNGKMP_ARCH MATCHES "x86_64|amd64")
    set(PNGKMP_INTEL_SSE2 ON)
  endif()
endif()

if(PNGKMP_ARM_NEON)
  list(APPEND LIBPNG_SOURCES
    ${LIBPNG_DIR}/arm/arm_init.c
    ${LIBPNG_DIR}/arm/filter_neon_intrinsics.c
    ${LIBPNG_DIR}/arm/palette_neon_intrinsics.c
  )
endif()
if(PNGKMP_INTEL_SSE2)
  list(APPEND LIBPNG_SOURCES
    ${LIBPNG_DIR}/intel/intel_init.c
    ${LIBPNG_DIR}/intel/filter_sse2_intrinsics.c
  )
endif()

add_library(pngkmp STATIC
  ${ZLIB_SOURCES}
  ${LIBPNG_SOURCES}
  "${CMAKE_CURRENT_SOURCE_DIR}/libpng_kmp.c"
)
set_target_properties(pngkmp PROPERTIES OUTPUT_NAME png_kmp)
target_include_directories(pngkmp
  PUBLIC "${CMAKE_CURRENT_SOURCE_DIR}/include"
  PRIVATE
    "${CMAKE_CURRENT_BINARY_DIR}/include"
    "${LIBPNG_DIR}"
    "${ZLIB_DIR}"
)
if(PNGKMP_ARM_NEON)
  target_compile_definitions(pngkmp PRIVATE PNG_ARM_NEON_OPT=2 PNG_INTEL_SSE_OPT=0)
elseif(PNGKMP_INTEL_SSE2)
  target_compile_definitions(pngkmp PRIVATE PNG_ARM_NEON_OPT=0 PNG_INTEL_SSE_OPT=1)
else()
  target_compile_definitions(pngkmp PRIVATE PNG_ARM_NEON_OPT=0 PNG_INTEL_SSE_OPT=0)
endif()
if(PNGKMP_KONAN_MINGW_COMPAT)
  target_compile_options(pngkmp PRIVATE
    -include "${CMAKE_CURRENT_SOURCE_DIR}/include/libpng_kmp_mingw_compat.h"
  )
endif()

if(UNIX)
  # libpng's gamma helpers use pow()/floor() from libm (built into libSystem
  # on Apple, but still accepted as -lm there and in Emscripten).
  target_link_libraries(pngkmp PUBLIC m)
endif()

if(EMSCRIPTEN)
  # libpng handles errors with setjmp/longjmp. Native WebAssembly exception
  # handling keeps the standalone module free of Emscripten's JS longjmp
  # runtime imports (and of the invoke_* wrapper imports).
  target_compile_options(pngkmp PRIVATE -fwasm-exceptions)
endif()

if(BUILD_JNI)
  add_library(libpng_jni SHARED "${CMAKE_CURRENT_SOURCE_DIR}/libpng_jni.c")
  target_link_libraries(libpng_jni PRIVATE pngkmp)
  set_target_properties(libpng_jni PROPERTIES OUTPUT_NAME png_jni)

  if(WIN32)
    # MinGW names shared libraries lib*.dll by default; the Kotlin loader uses
    # the unprefixed png_jni.dll.
    set_target_properties(libpng_jni PROPERTIES PREFIX "")
  endif()

  if(ANDROID)
    find_library(log-lib log)
    if(log-lib)
      target_link_libraries(libpng_jni PRIVATE ${log-lib})
    endif()
    # 16 KB page-size devices (Android 15+).
    target_link_options(libpng_jni PRIVATE
      "-Wl,-z,max-page-size=16384"
      "-Wl,-z,common-page-size=16384"
    )
  else()
    if(JNI_INCLUDE_DIR)
      target_include_directories(libpng_jni PRIVATE "${JNI_INCLUDE_DIR}")
    endif()
    if(JNI_INCLUDE_DIR_PLATFORM)
      target_include_directories(libpng_jni PRIVATE "${JNI_INCLUDE_DIR_PLATFORM}")
    endif()
    if(NOT JNI_INCLUDE_DIR)
      find_package(JNI REQUIRED)
      target_include_directories(libpng_jni PRIVATE ${JNI_INCLUDE_DIRS})
    endif()
  endif()
endif()

if(BUILD_WASM OR EMSCRIPTEN)
  add_executable(libpng_wasm "${CMAKE_CURRENT_SOURCE_DIR}/libpng_wasm_entry.c")
  target_link_libraries(libpng_wasm PRIVATE pngkmp)
  set_target_properties(libpng_wasm PROPERTIES SUFFIX ".wasm")
  if(EMSCRIPTEN)
    target_link_options(libpng_wasm PRIVATE -fwasm-exceptions)
  endif()
  target_link_options(libpng_wasm PRIVATE
    "-sSTANDALONE_WASM=1"
    "-sALLOW_MEMORY_GROWTH=1"
    "-sINITIAL_MEMORY=33554432"
    "-sERROR_ON_UNDEFINED_SYMBOLS=1"
    "-sEXPORTED_FUNCTIONS=_libpng_kmp_version,_libpng_kmp_zlib_version,_libpng_kmp_alloc,_libpng_kmp_free,_libpng_kmp_read_info,_libpng_kmp_decode,_libpng_kmp_encode"
    "--no-entry"
  )
endif()
