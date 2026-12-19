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

#include "libpng_kmp.h"

#include <limits.h>
#include <setjmp.h>
#include <stdint.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

#include "png.h"
#include "zlib.h"

typedef struct kmp_err {
  char* buf;
  int32_t len;
} kmp_err;

static void kmp_set_err(char* buf, int32_t len, const char* msg) {
  if (buf == NULL || len <= 0) return;
  if (msg == NULL || msg[0] == '\0') msg = "libpng error";
  size_t n = strlen(msg);
  if (n >= (size_t)len) n = (size_t)len - 1;
  memcpy(buf, msg, n);
  buf[n] = '\0';
}

static void kmp_error_fn(png_structp png, png_const_charp msg) {
  kmp_err* err = (kmp_err*)png_get_error_ptr(png);
  if (err != NULL) kmp_set_err(err->buf, err->len, msg);
  png_longjmp(png, 1);
}

static void kmp_warning_fn(png_structp png, png_const_charp msg) {
  (void)png;
  (void)msg;
}

/*
 * Decodes a facade format into the channel count, bytes per sample and PNG
 * color type. Returns 0 on success, -1 for an unknown format.
 */
static int32_t kmp_parse_format(int32_t format, int* channels, int* bytes_per_sample,
                                int* color_type) {
  switch (format) {
    case LIBPNG_KMP_FORMAT_GRAY:
      *channels = 1;
      *bytes_per_sample = 1;
      *color_type = PNG_COLOR_TYPE_GRAY;
      return 0;
    case LIBPNG_KMP_FORMAT_GRAY_ALPHA:
      *channels = 2;
      *bytes_per_sample = 1;
      *color_type = PNG_COLOR_TYPE_GRAY_ALPHA;
      return 0;
    case LIBPNG_KMP_FORMAT_RGB:
      *channels = 3;
      *bytes_per_sample = 1;
      *color_type = PNG_COLOR_TYPE_RGB;
      return 0;
    case LIBPNG_KMP_FORMAT_RGBA:
      *channels = 4;
      *bytes_per_sample = 1;
      *color_type = PNG_COLOR_TYPE_RGBA;
      return 0;
    case LIBPNG_KMP_FORMAT_GRAY_16:
      *channels = 1;
      *bytes_per_sample = 2;
      *color_type = PNG_COLOR_TYPE_GRAY;
      return 0;
    case LIBPNG_KMP_FORMAT_GRAY_ALPHA_16:
      *channels = 2;
      *bytes_per_sample = 2;
      *color_type = PNG_COLOR_TYPE_GRAY_ALPHA;
      return 0;
    case LIBPNG_KMP_FORMAT_RGB_16:
      *channels = 3;
      *bytes_per_sample = 2;
      *color_type = PNG_COLOR_TYPE_RGB;
      return 0;
    case LIBPNG_KMP_FORMAT_RGBA_16:
      *channels = 4;
      *bytes_per_sample = 2;
      *color_type = PNG_COLOR_TYPE_RGBA;
      return 0;
    default:
      return -1;
  }
}

static int32_t kmp_valid_filter(int32_t filter) {
  switch (filter) {
    case LIBPNG_KMP_FILTER_DEFAULT:
    case LIBPNG_KMP_FILTER_NONE:
    case LIBPNG_KMP_FILTER_SUB:
    case LIBPNG_KMP_FILTER_UP:
    case LIBPNG_KMP_FILTER_AVG:
    case LIBPNG_KMP_FILTER_PAETH:
    case LIBPNG_KMP_FILTER_ALL:
      return 1;
    default:
      return 0;
  }
}

const char* libpng_kmp_version(void) {
  return PNG_LIBPNG_VER_STRING;
}

const char* libpng_kmp_zlib_version(void) {
  return zlibVersion();
}

void* libpng_kmp_alloc(int32_t size) {
  if (size <= 0) return NULL;
  return malloc((size_t)size);
}

void libpng_kmp_free(void* ptr) {
  free(ptr);
}

/* -------------------------------------------------------------------------
 * Info: parse the signature and IHDR with the low-level read API.
 * ------------------------------------------------------------------------- */

typedef struct kmp_reader {
  const uint8_t* data;
  size_t size;
  size_t offset;
} kmp_reader;

static void kmp_read_fn(png_structp png, png_bytep out, size_t count) {
  kmp_reader* reader = (kmp_reader*)png_get_io_ptr(png);
  if (reader->offset > reader->size || count > reader->size - reader->offset) {
    png_error(png, "unexpected end of PNG data");
  }
  memcpy(out, reader->data + reader->offset, count);
  reader->offset += count;
}

int32_t libpng_kmp_read_info(const uint8_t* data, int32_t len, libpng_kmp_info* out,
                             char* err, int32_t err_len) {
  if (err != NULL && err_len > 0) err[0] = '\0';
  if (data == NULL || len <= 0 || out == NULL) {
    kmp_set_err(err, err_len, "invalid argument");
    return -1;
  }
  if (len < 8 || png_sig_cmp((png_const_bytep)data, 0, 8) != 0) {
    kmp_set_err(err, err_len, "not a PNG file");
    return -1;
  }

  kmp_err error_ctx = {err, err_len};
  png_structp png = png_create_read_struct(PNG_LIBPNG_VER_STRING, &error_ctx,
                                           kmp_error_fn, kmp_warning_fn);
  if (png == NULL) {
    kmp_set_err(err, err_len, "out of memory");
    return -1;
  }
  png_infop info = png_create_info_struct(png);
  if (info == NULL) {
    png_destroy_read_struct(&png, NULL, NULL);
    kmp_set_err(err, err_len, "out of memory");
    return -1;
  }
  if (setjmp(png_jmpbuf(png))) {
    png_destroy_read_struct(&png, &info, NULL);
    return -1;
  }

  kmp_reader reader = {data, (size_t)len, 0};
  png_set_read_fn(png, &reader, kmp_read_fn);
  png_read_info(png, info);

  png_uint_32 width = 0;
  png_uint_32 height = 0;
  int bit_depth = 0;
  int color_type = 0;
  int interlace = 0;
  int compression = 0;
  int filter = 0;
  if (!png_get_IHDR(png, info, &width, &height, &bit_depth, &color_type, &interlace,
                    &compression, &filter)) {
    png_error(png, "missing IHDR chunk");
  }
  if (width > INT32_MAX || height > INT32_MAX) {
    png_error(png, "image dimensions too large");
  }

  out->width = (int32_t)width;
  out->height = (int32_t)height;
  out->bit_depth = (int32_t)bit_depth;
  out->color_type = (int32_t)color_type;
  out->interlace = (int32_t)interlace;
  out->compression_type = (int32_t)compression;
  out->filter_method = (int32_t)filter;
  out->channels = (int32_t)png_get_channels(png, info);

  png_destroy_read_struct(&png, &info, NULL);
  return 0;
}

/* -------------------------------------------------------------------------
 * Decode: low-level read pipeline with explicit transforms. Unlike libpng's
 * simplified read API, this keeps 16-bit samples straight (unassociated) and
 * does not apply sRGB<->linear gamma conversion, so encode/decode round-trips
 * every format losslessly. Palette, tRNS, sub-8-bit gray, 16-bit scaling and
 * Adam7 interlacing are still handled by libpng.
 * ------------------------------------------------------------------------- */

uint8_t* libpng_kmp_decode(const uint8_t* data, int32_t len, int32_t format,
                           int32_t* out_width, int32_t* out_height,
                           int32_t* out_stride, int32_t* out_size,
                           char* err, int32_t err_len) {
  if (err != NULL && err_len > 0) err[0] = '\0';
  if (data == NULL || len <= 0 || out_width == NULL || out_height == NULL ||
      out_stride == NULL || out_size == NULL) {
    kmp_set_err(err, err_len, "invalid argument");
    return NULL;
  }

  int channels = 0;
  int bytes_per_sample = 0;
  int requested_color_type = 0;
  if (kmp_parse_format(format, &channels, &bytes_per_sample, &requested_color_type) < 0) {
    kmp_set_err(err, err_len, "unsupported pixel format");
    return NULL;
  }
  if (len < 8 || png_sig_cmp((png_const_bytep)data, 0, 8) != 0) {
    kmp_set_err(err, err_len, "not a PNG file");
    return NULL;
  }

  const int target_color = (format == LIBPNG_KMP_FORMAT_RGB ||
                            format == LIBPNG_KMP_FORMAT_RGBA ||
                            format == LIBPNG_KMP_FORMAT_RGB_16 ||
                            format == LIBPNG_KMP_FORMAT_RGBA_16);
  const int target_alpha = (format == LIBPNG_KMP_FORMAT_GRAY_ALPHA ||
                            format == LIBPNG_KMP_FORMAT_RGBA ||
                            format == LIBPNG_KMP_FORMAT_GRAY_ALPHA_16 ||
                            format == LIBPNG_KMP_FORMAT_RGBA_16);
  const int target_depth = bytes_per_sample * 8;

  kmp_err error_ctx = {err, err_len};
  png_structp png = png_create_read_struct(PNG_LIBPNG_VER_STRING, &error_ctx,
                                           kmp_error_fn, kmp_warning_fn);
  if (png == NULL) {
    kmp_set_err(err, err_len, "out of memory");
    return NULL;
  }
  png_infop info = png_create_info_struct(png);
  if (info == NULL) {
    png_destroy_read_struct(&png, NULL, NULL);
    kmp_set_err(err, err_len, "out of memory");
    return NULL;
  }

  uint8_t* volatile out = NULL;
  png_bytep* volatile rows = NULL;
  if (setjmp(png_jmpbuf(png))) {
    uint8_t* out_bytes = out;
    png_bytep* row_ptrs = rows;
    free(out_bytes);
    free(row_ptrs);
    png_destroy_read_struct(&png, &info, NULL);
    return NULL;
  }

  kmp_reader reader = {data, (size_t)len, 0};
  png_set_read_fn(png, &reader, kmp_read_fn);
  png_read_info(png, info);

  png_uint_32 width = 0;
  png_uint_32 height = 0;
  int bit_depth = 0;
  int color_type = 0;
  int interlace = 0;
  int compression = 0;
  int filter = 0;
  if (!png_get_IHDR(png, info, &width, &height, &bit_depth, &color_type, &interlace,
                    &compression, &filter)) {
    png_error(png, "missing IHDR chunk");
  }
  if (width == 0 || height == 0 || width > INT32_MAX || height > INT32_MAX) {
    png_error(png, "image dimensions too large");
  }

  int has_trns = png_get_valid(png, info, PNG_INFO_tRNS) != 0;
  int color = (color_type & PNG_COLOR_MASK_COLOR) != 0;
  int alpha = (color_type & PNG_COLOR_MASK_ALPHA) != 0;

  if (color_type == PNG_COLOR_TYPE_PALETTE) {
    png_set_palette_to_rgb(png);
    color = 1;
    bit_depth = 8;
    alpha = 0;
  } else if (color_type == PNG_COLOR_TYPE_GRAY && bit_depth < 8) {
    png_set_expand_gray_1_2_4_to_8(png);
    bit_depth = 8;
  }

  if (has_trns && target_alpha) {
    png_set_tRNS_to_alpha(png);
    alpha = 1;
  }

  if (target_depth == 16) {
    if (bit_depth < 16) {
      /* png_set_expand_16 expands palette, low-bit gray and tRNS to 16 bits. */
      png_set_expand_16(png);
      bit_depth = 16;
    }
  } else if (bit_depth == 16) {
    png_set_scale_16(png);
    bit_depth = 8;
  }

  if (target_alpha) {
    if (!alpha) {
      png_set_filler(png, bit_depth == 16 ? 0xFFFFu : 0xFFu, PNG_FILLER_AFTER);
      alpha = 1;
    }
  } else if (alpha || has_trns) {
    png_set_strip_alpha(png);
    alpha = 0;
  }

  if (target_color) {
    if (!color) {
      png_set_gray_to_rgb(png);
      color = 1;
    }
  } else if (color) {
    png_set_rgb_to_gray_fixed(png, PNG_ERROR_ACTION_NONE, -1, -1);
    color = 0;
  }

  png_set_interlace_handling(png);

  /* PNG stores 16-bit samples big-endian; the facade uses host byte order. */
  if (target_depth == 16) {
    const uint16_t endian_probe = 1;
    if (*(const uint8_t*)&endian_probe == 1) {
      png_set_swap(png);
    }
  }

  png_read_update_info(png, info);

  uint64_t expected_stride64 =
      (uint64_t)width * (uint64_t)channels * (uint64_t)bytes_per_sample;
  size_t stride = png_get_rowbytes(png, info);
  if (expected_stride64 > (uint64_t)INT32_MAX || stride != (size_t)expected_stride64 ||
      (uint64_t)height > (uint64_t)INT32_MAX / expected_stride64) {
    png_error(png, "unsupported PNG layout");
  }
  size_t total_size = stride * (size_t)height;
  out = (uint8_t*)malloc(total_size);
  rows = (png_bytep*)malloc((size_t)height * sizeof(png_bytep));
  if (out == NULL || rows == NULL) {
    png_error(png, "out of memory");
  }
  for (png_uint_32 y = 0; y < height; ++y) {
    rows[y] = (png_bytep)(out + (size_t)y * stride);
  }
  png_read_image(png, rows);
  png_read_end(png, NULL);

  png_bytep* row_ptrs = (png_bytep*)rows;
  free(row_ptrs);
  rows = NULL;

  *out_width = (int32_t)width;
  *out_height = (int32_t)height;
  *out_stride = (int32_t)stride;
  *out_size = (int32_t)total_size;

  uint8_t* result = out;
  png_destroy_read_struct(&png, &info, NULL);
  return result;
}

/* -------------------------------------------------------------------------
 * Encode: low-level write API with an in-memory growable stream so callers
 * control compression level and row filtering.
 * ------------------------------------------------------------------------- */

typedef struct kmp_writer {
  uint8_t* data;
  size_t size;
  size_t capacity;
} kmp_writer;

static void kmp_write_fn(png_structp png, png_bytep data, size_t length) {
  kmp_writer* writer = (kmp_writer*)png_get_io_ptr(png);
  if (length > SIZE_MAX - writer->size) {
    png_error(png, "encoded PNG too large");
  }
  size_t needed = writer->size + length;
  if (needed > writer->capacity) {
    size_t capacity = writer->capacity != 0 ? writer->capacity : 4096;
    while (capacity < needed) {
      if (capacity > SIZE_MAX / 2) {
        capacity = needed;
        break;
      }
      capacity *= 2;
    }
    uint8_t* grown = (uint8_t*)realloc(writer->data, capacity);
    if (grown == NULL) {
      png_error(png, "out of memory");
    }
    writer->data = grown;
    writer->capacity = capacity;
  }
  memcpy(writer->data + writer->size, data, length);
  writer->size = needed;
}

static void kmp_flush_fn(png_structp png) {
  (void)png;
}

uint8_t* libpng_kmp_encode(const uint8_t* pixels, int32_t width, int32_t height,
                           int32_t format, int32_t compression_level, int32_t filter,
                           int32_t* out_size, char* err, int32_t err_len) {
  if (err != NULL && err_len > 0) err[0] = '\0';
  if (pixels == NULL || width <= 0 || height <= 0 || out_size == NULL) {
    kmp_set_err(err, err_len, "invalid argument");
    return NULL;
  }

  int channels = 0;
  int bytes_per_sample = 0;
  int color_type = 0;
  if (kmp_parse_format(format, &channels, &bytes_per_sample, &color_type) < 0) {
    kmp_set_err(err, err_len, "unsupported pixel format");
    return NULL;
  }
  if (compression_level < 0 || compression_level > 9) {
    kmp_set_err(err, err_len, "compression level must be in 0..9");
    return NULL;
  }
  if (!kmp_valid_filter(filter)) {
    kmp_set_err(err, err_len, "unsupported filter");
    return NULL;
  }

  uint64_t row_bytes64 = (uint64_t)width * (uint64_t)channels * (uint64_t)bytes_per_sample;
  if (row_bytes64 > (uint64_t)INT32_MAX ||
      (uint64_t)height > (uint64_t)INT32_MAX / row_bytes64) {
    kmp_set_err(err, err_len, "image too large");
    return NULL;
  }
  const int bit_depth = bytes_per_sample * 8;

  kmp_err error_ctx = {err, err_len};
  png_structp png = png_create_write_struct(PNG_LIBPNG_VER_STRING, &error_ctx,
                                            kmp_error_fn, kmp_warning_fn);
  if (png == NULL) {
    kmp_set_err(err, err_len, "out of memory");
    return NULL;
  }
  png_infop info = png_create_info_struct(png);
  if (info == NULL) {
    png_destroy_write_struct(&png, NULL);
    kmp_set_err(err, err_len, "out of memory");
    return NULL;
  }
  kmp_writer* writer = (kmp_writer*)calloc(1, sizeof(kmp_writer));
  if (writer == NULL) {
    png_destroy_write_struct(&png, &info);
    kmp_set_err(err, err_len, "out of memory");
    return NULL;
  }

  if (setjmp(png_jmpbuf(png))) {
    png_destroy_write_struct(&png, &info);
    free(writer->data);
    free(writer);
    return NULL;
  }

  png_set_write_fn(png, writer, kmp_write_fn, kmp_flush_fn);
  png_set_IHDR(png, info, (png_uint_32)width, (png_uint_32)height, bit_depth, color_type,
               PNG_INTERLACE_NONE, PNG_COMPRESSION_TYPE_BASE, PNG_FILTER_TYPE_BASE);

  if (bit_depth == 16) {
    /* 16-bit input formats are linear; match libpng's simplified writer. */
    png_set_gAMA_fixed(png, info, PNG_GAMMA_LINEAR);
    png_set_cHRM_fixed(png, info, 31270, 32900, 64000, 33000, 30000, 60000, 15000, 6000);
  } else {
    png_set_sRGB(png, info, PNG_sRGB_INTENT_PERCEPTUAL);
  }

  png_set_compression_level(png, compression_level);
  if (filter != LIBPNG_KMP_FILTER_DEFAULT) {
    png_set_filter(png, PNG_FILTER_TYPE_BASE, filter);
  }

  png_write_info(png, info);

  /* The facade's 16-bit samples use the host byte order. Write transforms
   * are applied per row, like libpng's simplified writer sets them after
   * png_write_info and before the first row. */
  const uint16_t endian_probe = 1;
  if (bit_depth == 16 && *(const uint8_t*)&endian_probe == 1) {
    png_set_swap(png);
  }
  const size_t row_bytes = (size_t)row_bytes64;
  for (int32_t y = 0; y < height; ++y) {
    png_write_row(png, (png_const_bytep)(pixels + (size_t)y * row_bytes));
  }
  png_write_end(png, NULL);
  png_destroy_write_struct(&png, &info);

  if (writer->size > (size_t)INT32_MAX) {
    free(writer->data);
    free(writer);
    kmp_set_err(err, err_len, "encoded PNG too large");
    return NULL;
  }

  uint8_t* result = writer->data;
  *out_size = (int32_t)writer->size;
  free(writer);
  return result;
}
