package com.anidum.eraser.processor

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect

object FrameInpainter {
    fun eraseBoxes(source: Bitmap, boxes: List<Rect>, padding: Int = 8): Bitmap {
        val result = source.copy(Bitmap.Config.ARGB_8888, true)
        val w = result.width
        val h = result.height

        for (box in boxes) {
            val left = (box.left - padding).coerceAtLeast(1)
            val top = (box.top - padding).coerceAtLeast(1)
            val right = (box.right + padding).coerceAtMost(w - 2)
            val bottom = (box.bottom + padding).coerceAtMost(h - 2)

            val boxW = right - left + 1
            val boxH = bottom - top + 1
            val isMasked = Array(boxH) { BooleanArray(boxW) { true } }

            // বাউন্ডারি পিক্সেল প্রোপাগেশন (দ্রুত ও স্মুথ ইনপেইন্টিং)
            for (pass in 0 until 40) {
                var remaining = 0
                val nextMask = Array(boxH) { y -> isMasked[y].clone() }

                for (y in 0 until boxH) {
                    for (x in 0 until boxW) {
                        if (!isMasked[y][x]) continue
                        val px = left + x
                        val py = top + y

                        var r = 0; var g = 0; var b = 0; var n = 0
                        val neighbors = listOf(px - 1 to py, px + 1 to py, px to py - 1, px to py + 1)

                        for ((nx, ny) in neighbors) {
                            val inside = nx in left..right && ny in top..bottom
                            val maskedNeighbor = inside && isMasked[ny - top][nx - left]
                            if (!maskedNeighbor && nx in 0 until w && ny in 0 until h) {
                                val c = result.getPixel(nx, ny)
                                r += Color.red(c)
                                g += Color.green(c)
                                b += Color.blue(c)
                                n++
                            }
                        }

                        if (n > 0) {
                            result.setPixel(px, py, Color.rgb(r / n, g / n, b / n))
                            nextMask[y][x] = false
                        } else {
                            remaining++
                        }
                    }
                }
                for (y in 0 until boxH) isMasked[y] = nextMask[y]
                if (remaining == 0) break
            }
        }
        return result
    }
}
