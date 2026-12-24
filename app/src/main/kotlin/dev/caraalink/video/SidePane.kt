package dev.caraalink.video

import android.graphics.Bitmap

/** Finds the black gap between Android Auto's app list and the pane beside it. */
object SidePane {
    /** X of the gap's middle, or null when the view isn't split. [minWidth] in pixels. */
    fun gap(bitmap: Bitmap, minWidth: Int): Int? {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h).also { bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        // A column of the gap is dark all the way down; wallpaper and maps never are.
        val dark = BooleanArray(w) { x ->
            (0 until h step 4).all { y -> val c = px[y * w + x]; (c shr 16 and 255) + (c shr 8 and 255) + (c and 255) < DARK * 3 }
        }
        var x = 0
        while (x < w) {
            if (!dark[x]) { x++; continue }
            val start = x
            while (x < w && dark[x]) x++
            // Touching the edge means a dark picture, not a gap.
            if (x - start in minWidth..minWidth * 6 && start > 0 && x < w) return (start + x) / 2
        }
        return null
    }

    private const val DARK = 24
}
