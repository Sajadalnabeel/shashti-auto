package dev.caraalink.video

import android.graphics.Bitmap

/** What the bottom corner of Android Auto's side bar shows. */
enum class CornerIcon {
    NONE,
    /** Nine dots: opens the app list. */
    APP_LIST,
    /** A split frame: goes back to the map and music view. */
    DASHBOARD;

    companion object {
        /** Tells them apart by the number of separate bright shapes. */
        fun of(bitmap: Bitmap): CornerIcon {
            val w = bitmap.width
            val h = bitmap.height
            val px = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
            val lit = BooleanArray(px.size) { i ->
                val c = px[i]
                ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3 > 140
            }
            val smallest = w * h / 400
            var shapes = 0
            var largest = 0
            val stack = IntArray(px.size)
            for (start in lit.indices) {
                if (!lit[start]) continue
                var top = 0
                var size = 0
                stack[top++] = start
                lit[start] = false
                while (top > 0) {
                    val i = stack[--top]
                    size++
                    val x = i % w
                    if (x > 0 && lit[i - 1]) { lit[i - 1] = false; stack[top++] = i - 1 }
                    if (x < w - 1 && lit[i + 1]) { lit[i + 1] = false; stack[top++] = i + 1 }
                    if (i >= w && lit[i - w]) { lit[i - w] = false; stack[top++] = i - w }
                    if (i < px.size - w && lit[i + w]) { lit[i + w] = false; stack[top++] = i + w }
                }
                if (size >= smallest) { shapes++; largest = maxOf(largest, size) }
            }
            return when {
                shapes in 7..11 -> APP_LIST
                // A frame's outline covers a fair part of the corner but never most of it.
                shapes in 1..3 && largest in w * h / 25..w * h / 2 -> DASHBOARD
                else -> NONE
            }
        }
    }
}
