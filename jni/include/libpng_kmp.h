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

#ifndef LIBPNG_KMP_H
#define LIBPNG_KMP_H

#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

/*
 * Curated C ABI shared by the JNI bridge, Kotlin/Native cinterop and the
 * standalone WebAssembly module. Keeping one facade means every platform
 * validates arguments and reports errors identically.
 */

/* Pixel formats accepted by libpng_kmp_decode/encode. Keep in sync with PngFormat. */
enum {
  LIBPNG_KMP_FORMAT_GRAY = 0,
  LIBPNG_KMP_FORMAT_GRAY_ALPHA = 1,
  LIBPNG_KMP_FORMAT_RGB = 2,
  LIBPNG_KMP_FORMAT_RGBA = 3,
  LIBPNG_KMP_FORMAT_GRAY_16 = 4,
  LIBPNG_KMP_FORMAT_GRAY_ALPHA_16 = 5,
  LIBPNG_KMP_FORMAT_RGB_16 = 6,
  LIBPNG_KMP_FORMAT_RGBA_16 = 7
};

/* PNG row filter selection for encode. Keep in sync with PngFilter. */
enum {
  LIBPNG_KMP_FILTER_DEFAULT = -1,
  LIBPNG_KMP_FILTER_NONE = 0x08,
  LIBPNG_KMP_FILTER_SUB = 0x10,
  LIBPNG_KMP_FILTER_UP = 0x20,
  LIBPNG_KMP_FILTER_AVG = 0x40,
  LIBPNG_KMP_FILTER_PAETH = 0x80,
  LIBPNG_KMP_FILTER_ALL = 0xF8
};

/* Metadata returned by libpng_kmp_read_info. Keep in sync with PngInfo. */
typedef struct libpng_kmp_info {
  int32_t width;
  int32_t height;
  int32_t bit_depth;
  int32_t color_type;
  int32_t interlace;
  int32_t compression_type;
  int32_t filter_method;
  int32_t channels;
} libpng_kmp_info;

/* libpng and bundled zlib version strings, e.g. "1.6.59" and "1.4". */
const char* libpng_kmp_version(void);
const char* libpng_kmp_zlib_version(void);

/* Parses the PNG signature and IHDR chunk only.
 * Returns 0 on success, -1 on failure with `err` filled in. */
int32_t libpng_kmp_read_info(const uint8_t* data, int32_t len, libpng_kmp_info* out,
                             char* err, int32_t err_len);

/* Decodes a PNG into the requested pixel format.
 * Returns a malloc'ed buffer freed with libpng_kmp_free(), or NULL on failure.
 * width/height/stride/size are only written on success. */
uint8_t* libpng_kmp_decode(const uint8_t* data, int32_t len, int32_t format,
                           int32_t* out_width, int32_t* out_height,
                           int32_t* out_stride, int32_t* out_size,
                           char* err, int32_t err_len);

/* Encodes raw pixels as an 8-bit or 16-bit PNG.
 * compression_level is 0..9; filter is one of LIBPNG_KMP_FILTER_*.
 * Returns a malloc'ed buffer freed with libpng_kmp_free(), or NULL on failure. */
uint8_t* libpng_kmp_encode(const uint8_t* pixels, int32_t width, int32_t height,
                           int32_t format, int32_t compression_level, int32_t filter,
                           int32_t* out_size, char* err, int32_t err_len);

void* libpng_kmp_alloc(int32_t size);
void libpng_kmp_free(void* ptr);

#ifdef __cplusplus
}
#endif

#endif /* LIBPNG_KMP_H */
