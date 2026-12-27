package dev.caraalink.video

import android.graphics.Bitmap

/**
 * Where Android Auto put its bar of icons, read from its picture: down the left on wide screens, along the bottom on
 * others. Everything answers null rather than guess. [dp] is one of Android Auto's dp in pixels.
 */
object SideBar {
    enum class Side { LEFT, BOTTOM }

    /** The app list icon, or the dashboard's in its place; its middle in pixels. */
    class Launcher(val icon: CornerIcon, val x: Int, val y: Int)

    private const val BLACK = 30
    private const val LIT = 140
    /** Icons stay well inside the bar's outer [STRIP] dp. */
    private const val STRIP = 64f

    private fun Bitmap.brightness(left: Int, top: Int, w: Int, h: Int) =
        IntArray(w * h).also { getPixels(it, 0, w, left, top, w, h) }.also { px ->
            for (i in px.indices) { val c = px[i]; px[i] = ((c shr 16 and 255) + (c shr 8 and 255) + (c and 255)) / 3 }
        }

    /** The bar is black by day and by night; the other edge then shows the app. Null when both or neither look black. */
    fun side(b: Bitmap, dp: Float): Side? {
        val strip = (STRIP * dp).toInt()
        if (b.width < strip * 3 || b.height < strip * 3) return null
        fun black(px: IntArray) = px.count { it < BLACK } > px.size * 6 / 10
        // The corner belongs to both.
        val left = black(b.brightness(0, 0, strip, b.height - strip))
        val bottom = black(b.brightness(strip, b.height - strip, b.width - strip, strip))
        return if (left == bottom) null else if (left) Side.LEFT else Side.BOTTOM
    }

    private class Blob(val size: Int, val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val w get() = right - left + 1
        val h get() = bottom - top + 1
        val x get() = (left + right) / 2f
        val y get() = (top + bottom) / 2f
    }

    /** Looks along the bottom, where both kinds of bar have this icon. */
    fun launcher(b: Bitmap, dp: Float): Launcher? {
        val h = minOf((100 * dp).toInt(), b.height)
        val top = b.height - h
        val px = b.brightness(0, top, b.width, h)
        val blobs = blobs(px, b.width, h)
        dots(blobs, dp)?.let { return Launcher(CornerIcon.APP_LIST, it.first.toInt(), top + it.second.toInt()) }
        val half = (22 * dp).toInt()
        for (blob in blobs) {
            if (blob.w !in (20 * dp).toInt()..(40 * dp).toInt() || blob.h !in (18 * dp).toInt()..(40 * dp).toInt()) continue
            val left = blob.x.toInt() - half
            val up = blob.y.toInt() - half
            if (left < 0 || up < 0 || left + 2 * half > b.width || up + 2 * half > h) continue
            // On black: a square on the map is no icon.
            var dark = 0
            for (x in left until left + 2 * half) { if (px[up * b.width + x] < 70) dark++; if (px[(up + 2 * half - 1) * b.width + x] < 70) dark++ }
            if (dark < 4 * half * 9 / 10) continue
            if (CornerIcon.of(Bitmap.createBitmap(b, left, top + up, 2 * half, 2 * half)) == CornerIcon.DASHBOARD) {
                return Launcher(CornerIcon.DASHBOARD, blob.x.toInt(), top + blob.y.toInt())
            }
        }
        return null
    }

    /** The middle of three rows of three equal dots. */
    private fun dots(blobs: List<Blob>, dp: Float): Pair<Float, Float>? {
        val small = blobs.filter { it.w >= 2.5f * dp && it.h >= 2.5f * dp && it.w <= 13 * dp && it.h <= 13 * dp && it.size * 10 >= it.w * it.h * 5 }
        for (c in small) {
            fun at(x: Float, y: Float, slack: Float) = small.any {
                Math.abs(it.x - x) < slack && Math.abs(it.y - y) < slack && it.size in c.size / 2..c.size * 2
            }
            for (n in small) {
                val step = n.x - c.x
                if (step < 5 * dp || step > 18 * dp || Math.abs(n.y - c.y) > step / 4) continue
                val slack = step * 0.3f
                if ((-1..1).all { i -> (-1..1).all { j -> at(c.x + i * step, c.y + j * step, slack) } }) return c.x to c.y
            }
        }
        return null
    }

    private fun blobs(px: IntArray, w: Int, h: Int): List<Blob> {
        val lit = BooleanArray(px.size) { px[it] > LIT }
        val stack = IntArray(px.size)
        val all = ArrayList<Blob>()
        for (start in lit.indices) {
            if (!lit[start]) continue
            var n = 0; var size = 0
            var l = w; var r = 0; var t = h; var b = 0
            stack[n++] = start; lit[start] = false
            while (n > 0) {
                val i = stack[--n]
                size++
                val x = i % w; val y = i / w
                l = minOf(l, x); r = maxOf(r, x); t = minOf(t, y); b = maxOf(b, y)
                if (x > 0 && lit[i - 1]) { lit[i - 1] = false; stack[n++] = i - 1 }
                if (x < w - 1 && lit[i + 1]) { lit[i + 1] = false; stack[n++] = i + 1 }
                if (y > 0 && lit[i - w]) { lit[i - w] = false; stack[n++] = i - w }
                if (y < h - 1 && lit[i + w]) { lit[i + w] = false; stack[n++] = i + w }
            }
            if (size >= 6) all += Blob(size, l, t, r, b)
        }
        return all
    }

    /** X of the first empty place for an icon of [icon] dp in a bar along the bottom; null when it is full. */
    fun freeAlongBottom(b: Bitmap, dp: Float, icon: Float): Int? {
        val strip = (STRIP * dp).toInt()
        val inset = (6 * dp).toInt()
        val h = strip - 2 * inset
        val px = b.brightness(0, b.height - strip + inset, b.width, h)
        val need = ((icon + 12) * dp).toInt()
        var run = 0
        for (x in 0 until b.width) {
            if ((0 until h step 2).any { px[it * b.width + x] > 80 }) { run = 0; continue }
            if (++run >= need) return x - need / 2
        }
        return null
    }

    /** Whether the bar's place around [x] still has nothing drawn in it. */
    fun isFreeAlongBottom(b: Bitmap, dp: Float, x: Int, icon: Float): Boolean {
        val half = (icon / 2 * dp).toInt()
        val strip = (STRIP * dp).toInt()
        val left = (x - half).coerceIn(0, b.width - 2 * half)
        val px = b.brightness(left, b.height - strip, 2 * half, strip)
        return px.count { it > 100 } < px.size / 10
    }

    /** Height of the middle of the bar along the bottom, above the lower edge, in dp. */
    const val BOTTOM_CENTRE_DP = STRIP / 2
}
