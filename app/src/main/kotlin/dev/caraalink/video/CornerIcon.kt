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
        /**
         * Tells them apart by the number of separate bright shapes, and the frame by its form too: other screens may
         * have another icon in this place, and pressing the phone's would open the dialer.
         */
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
            var frame = false
            var most = 0
            var least = Int.MAX_VALUE
            val stack = IntArray(px.size)
            // Every shape's pixels, one shape after the other.
            val order = IntArray(px.size)
            var filled = 0
            for (start in lit.indices) {
                if (!lit[start]) continue
                var top = 0
                var size = 0
                var left = w; var right = 0; var up = h; var down = 0
                val from = filled
                stack[top++] = start
                lit[start] = false
                while (top > 0) {
                    val i = stack[--top]
                    size++
                    order[filled++] = i
                    val x = i % w
                    left = minOf(left, x); right = maxOf(right, x); up = minOf(up, i / w); down = maxOf(down, i / w)
                    if (x > 0 && lit[i - 1]) { lit[i - 1] = false; stack[top++] = i - 1 }
                    if (x < w - 1 && lit[i + 1]) { lit[i + 1] = false; stack[top++] = i + 1 }
                    if (i >= w && lit[i - w]) { lit[i - w] = false; stack[top++] = i - w }
                    if (i < px.size - w && lit[i + w]) { lit[i + w] = false; stack[top++] = i + w }
                }
                if (size >= smallest) {
                    shapes++
                    most = maxOf(most, size); least = minOf(least, size)
                    if (isFrame(order, from, filled, w, left, up, right, down)) frame = true
                }
            }
            return when {
                // Letters come in many sizes, the dots in one.
                shapes in 7..11 && most <= least * 5 / 2 -> APP_LIST
                shapes in 1..3 && frame -> DASHBOARD
                else -> NONE
            }
        }

        /** Lines along all four sides of its box and room inside; a handset, a pin, a bubble or a disc lacks one of these. */
        private fun isFrame(pixels: IntArray, from: Int, until: Int, rowWidth: Int, left: Int, up: Int, right: Int, down: Int): Boolean {
            val w = right - left + 1
            val h = down - up + 1
            if (w < rowWidth / 3 || h < rowWidth / 3 || w > h * 3 / 2 || h > w * 3 / 2) return false
            if (until - from !in w * h / 4..w * h * 2 / 3) return false
            // Wide enough for a photographed or slightly turned line.
            val band = minOf(w, h) / 5
            val top = BooleanArray(w); val bottom = BooleanArray(w)
            val start = BooleanArray(h); val end = BooleanArray(h)
            for (n in from until until) {
                val x = pixels[n] % rowWidth - left
                val y = pixels[n] / rowWidth - up
                if (y < band) top[x] = true
                if (y >= h - band) bottom[x] = true
                if (x < band) start[y] = true
                if (x >= w - band) end[y] = true
            }
            return listOf(top, bottom, start, end).all { side -> side.count { it } >= side.size * 0.85f }
        }
    }
}
