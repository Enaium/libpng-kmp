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

#include <jni.h>
#include <stdint.h>
#include <stdlib.h>

#include "libpng_kmp.h"

static void throw_png_exception(JNIEnv* env, const char* message) {
  jclass cls = (*env)->FindClass(env, "cn/enaium/libpng/PngException");
  if (cls == NULL) return;
  (*env)->ThrowNew(env, cls, (message != NULL && message[0] != '\0') ? message : "libpng error");
  (*env)->DeleteLocalRef(env, cls);
}

JNIEXPORT jstring JNICALL Java_cn_enaium_libpng_Jni_nativeVersion(JNIEnv* env, jobject thiz) {
  (void)thiz;
  return (*env)->NewStringUTF(env, libpng_kmp_version());
}

JNIEXPORT jstring JNICALL Java_cn_enaium_libpng_Jni_nativeZlibVersion(JNIEnv* env, jobject thiz) {
  (void)thiz;
  return (*env)->NewStringUTF(env, libpng_kmp_zlib_version());
}

JNIEXPORT void JNICALL Java_cn_enaium_libpng_Jni_nativeReadInfo(
    JNIEnv* env, jobject thiz, jbyteArray data, jintArray out) {
  (void)thiz;
  if (data == NULL || out == NULL || (*env)->GetArrayLength(env, out) < 8) {
    throw_png_exception(env, "invalid argument");
    return;
  }

  jsize len = (*env)->GetArrayLength(env, data);
  jbyte* bytes = (*env)->GetByteArrayElements(env, data, NULL);
  if (bytes == NULL) {
    throw_png_exception(env, "out of memory");
    return;
  }

  libpng_kmp_info info;
  char err[256];
  int32_t rc = libpng_kmp_read_info((const uint8_t*)bytes, (int32_t)len, &info, err,
                                    (int32_t)sizeof(err));
  (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
  if (rc != 0) {
    throw_png_exception(env, err);
    return;
  }

  jint values[8] = {
      (jint)info.width,        (jint)info.height,      (jint)info.bit_depth,
      (jint)info.color_type,   (jint)info.interlace,   (jint)info.compression_type,
      (jint)info.filter_method, (jint)info.channels,
  };
  (*env)->SetIntArrayRegion(env, out, 0, 8, values);
}

JNIEXPORT jbyteArray JNICALL Java_cn_enaium_libpng_Jni_nativeDecode(
    JNIEnv* env, jobject thiz, jbyteArray data, jint format, jintArray outDims) {
  (void)thiz;
  if (data == NULL || outDims == NULL || (*env)->GetArrayLength(env, outDims) < 2) {
    throw_png_exception(env, "invalid argument");
    return NULL;
  }

  jsize len = (*env)->GetArrayLength(env, data);
  jbyte* bytes = (*env)->GetByteArrayElements(env, data, NULL);
  if (bytes == NULL) {
    throw_png_exception(env, "out of memory");
    return NULL;
  }

  int32_t width = 0;
  int32_t height = 0;
  int32_t stride = 0;
  int32_t size = 0;
  char err[256];
  uint8_t* decoded = libpng_kmp_decode((const uint8_t*)bytes, (int32_t)len, (int32_t)format,
                                       &width, &height, &stride, &size, err,
                                       (int32_t)sizeof(err));
  (*env)->ReleaseByteArrayElements(env, data, bytes, JNI_ABORT);
  if (decoded == NULL) {
    throw_png_exception(env, err);
    return NULL;
  }

  jbyteArray result = (*env)->NewByteArray(env, (jsize)size);
  if (result == NULL) {
    libpng_kmp_free(decoded);
    return NULL;
  }
  (*env)->SetByteArrayRegion(env, result, 0, (jsize)size, (const jbyte*)decoded);
  libpng_kmp_free(decoded);

  jint dims[2] = {(jint)width, (jint)height};
  (*env)->SetIntArrayRegion(env, outDims, 0, 2, dims);
  return result;
}

JNIEXPORT jbyteArray JNICALL Java_cn_enaium_libpng_Jni_nativeEncode(
    JNIEnv* env, jobject thiz, jbyteArray pixels, jint width, jint height, jint format,
    jint compressionLevel, jint filter) {
  (void)thiz;
  if (pixels == NULL) {
    throw_png_exception(env, "invalid argument");
    return NULL;
  }

  jsize len = (*env)->GetArrayLength(env, pixels);
  jbyte* bytes = (*env)->GetByteArrayElements(env, pixels, NULL);
  if (bytes == NULL) {
    throw_png_exception(env, "out of memory");
    return NULL;
  }

  int32_t outSize = 0;
  char err[256];
  uint8_t* encoded = libpng_kmp_encode((const uint8_t*)bytes, (int32_t)width, (int32_t)height,
                                       (int32_t)format, (int32_t)compressionLevel,
                                       (int32_t)filter, &outSize, err,
                                       (int32_t)sizeof(err));
  (*env)->ReleaseByteArrayElements(env, pixels, bytes, JNI_ABORT);
  (void)len;
  if (encoded == NULL) {
    throw_png_exception(env, err);
    return NULL;
  }

  jbyteArray result = (*env)->NewByteArray(env, (jsize)outSize);
  if (result == NULL) {
    libpng_kmp_free(encoded);
    return NULL;
  }
  (*env)->SetByteArrayRegion(env, result, 0, (jsize)outSize, (const jbyte*)encoded);
  libpng_kmp_free(encoded);
  return result;
}
