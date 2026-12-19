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

/*
 * Forced-include shim for the Kotlin/Native mingwX64 static archive.
 *
 * Newer MinGW-w64 UCRT headers redirect setjmp() to the CRT's
 * __intrinsic_setjmpex symbol. Kotlin/Native links mingwX64 binaries against
 * its bundled MinGW sysroot (libmsvcrt), which exposes the classic _setjmp
 * entry point instead. libpng itself (png.c / pngerror.c) and the facade both
 * call setjmp, so the redirection is installed globally via -include for this
 * build only; the JNI DLL keeps the compiler's native setjmp.
 */
#ifndef LIBPNG_KMP_MINGW_COMPAT_H
#define LIBPNG_KMP_MINGW_COMPAT_H

#include <setjmp.h>

#if defined(_WIN32) && defined(__x86_64__)
extern int kmp_setjmp_win64(jmp_buf, void *) __asm__("_setjmp")
    __attribute__((returns_twice));
#ifdef setjmp
#undef setjmp
#endif
#define setjmp(buf) kmp_setjmp_win64((buf), __builtin_frame_address(0))
#endif

#endif /* LIBPNG_KMP_MINGW_COMPAT_H */
