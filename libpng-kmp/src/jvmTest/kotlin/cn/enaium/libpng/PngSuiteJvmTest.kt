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

import java.io.File
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Exercises every image in libpng's official pngsuite fixture set (from the
 * pinned `includes/libpng` submodule) across all facade formats, including
 * non-interlaced/interlaced pairs.
 */
class PngSuiteJvmTest {
    private val suiteDir = File("../includes/libpng/contrib/pngsuite")

    private fun pngFiles(): List<File> {
        val top = suiteDir.listFiles { f -> f.isFile && f.name.endsWith(".png") }
            ?.sortedBy { it.name }
            ?: emptyList()
        val interlaced = File(suiteDir, "interlaced")
            .listFiles { f -> f.isFile && f.name.endsWith(".png") }
            ?.sortedBy { it.name }
            ?: emptyList()
        return top + interlaced
    }

    @Test
    fun decodesEveryPngSuiteImageInEveryFormat() {
        val files = pngFiles()
        assertTrue(files.size >= 50, "pngsuite fixtures missing at ${suiteDir.absolutePath}: found ${files.size}")
        for (file in files) {
            val bytes = file.readBytes()
            val info = Png.info(bytes)
            assertTrue(info.width > 0 && info.height > 0, file.name)
            assertTrue(
                info.bitDepth in setOf(1, 2, 4, 8, 16),
                "${file.name}: unexpected bit depth ${info.bitDepth}",
            )
            if (file.name.startsWith("ibasn")) {
                assertEquals(PngInterlace.ADAM7, info.interlace, "${file.name} interlace")
            } else if (file.name.startsWith("basn")) {
                assertEquals(PngInterlace.NONE, info.interlace, "${file.name} interlace")
            }
            for (format in PngFormat.entries) {
                val image = Png.decode(bytes, format)
                assertEquals(info.width, image.width, "${file.name} $format width")
                assertEquals(info.height, image.height, "${file.name} $format height")
                assertEquals(
                    info.width * info.height * format.bytesPerPixel,
                    image.data.size,
                    "${file.name} $format byte count",
                )
            }
        }
    }

    @Test
    fun interlacedMatchesNonInterlacedPair() {
        val pairs = listOf(
            "basn0g08.png" to "ibasn0g08.png",
            "basn0g16.png" to "ibasn0g16.png",
            "basn2c08.png" to "ibasn2c08.png",
            "basn2c16.png" to "ibasn2c16.png",
            "basn3p08.png" to "ibasn3p08.png",
            "basn4a08.png" to "ibasn4a08.png",
            "basn4a16.png" to "ibasn4a16.png",
            "basn6a08.png" to "ibasn6a08.png",
            "basn6a16.png" to "ibasn6a16.png",
            "basn0g01.png" to "interlaced/ibasn0g01.png",
            "basn0g02.png" to "interlaced/ibasn0g02.png",
            "basn0g04.png" to "interlaced/ibasn0g04.png",
            "basn3p01.png" to "interlaced/ibasn3p01.png",
            "basn3p02.png" to "interlaced/ibasn3p02.png",
            "basn3p04.png" to "interlaced/ibasn3p04.png",
        )
        for ((plain, interlaced) in pairs) {
            val a = File(suiteDir, plain)
            val b = File(suiteDir, interlaced)
            assertTrue(a.isFile, "missing fixture ${a.path}")
            assertTrue(b.isFile, "missing fixture ${b.path}")
            assertContentEquals(
                Png.decode(a.readBytes()).data,
                Png.decode(b.readBytes()).data,
                "$plain vs $interlaced",
            )
        }
    }
}
