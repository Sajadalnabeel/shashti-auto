package dev.caraalink.link

import android.view.KeyEvent

/**
 * Buttons of the car itself, which the head unit sends over the cable while CarbitLink is on its screen: PXC request
 * 0x10350 with {"code", "type"}. The numbers are EasyConn's own (ECBtnCode, ECBtnEventType), as documented by the
 * CarWithin project from another vehicle that uses the same system. Not yet seen from a Geely.
 */
class CarButtons {
    /** [key] is an Android media key, or null for a button with no use here. */
    class Press(val code: Int, val key: Int?)

    private var downCode = -1
    private var downAt = 0L

    /** The press in a message, or null when it holds none, such as the release of a button. */
    fun onMessage(body: ByteArray, nowMs: Long): Press? {
        val (code, type) = parse(body) ?: return null
        when (type) {
            DOWN -> { downCode = code; downAt = nowMs }
            // Some units send the press and then the click it made; others only one of the two.
            CLICK -> if (code == downCode && nowMs - downAt < SAME_PRESS_MS) { downCode = -1; return null }
            else -> return null
        }
        return Press(code, KEYS[code])
    }

    private fun parse(body: ByteArray): Pair<Int, Int>? = runCatching {
        if (body.firstOrNull() == '{'.code.toByte()) {
            val text = String(body, Charsets.UTF_8)
            fun number(name: String) = Regex("\"$name\"\\s*:\\s*\"?(\\d+)").find(text)?.groupValues?.get(1)?.toInt()
            number("code")!! to (number("type") ?: CLICK)
        } else {
            fun short(at: Int) = (body[at].toInt() and 255) or (body[at + 1].toInt() and 255 shl 8)
            short(0) to if (body.size >= 4) short(2) else CLICK
        }
    }.getOrNull()

    companion object {
        const val REQUEST = 0x10350
        private const val DOWN = 1
        private const val CLICK = 2
        private const val SAME_PRESS_MS = 1500L
        private val KEYS = mapOf(
            0x1040 to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            0x1043 to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            0x1044 to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            0x1047 to KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            0x1041 to KeyEvent.KEYCODE_MEDIA_NEXT,
            0x1042 to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
            // Left and right, for wheels that have arrows instead.
            0x1104 to KeyEvent.KEYCODE_MEDIA_NEXT,
            0x1103 to KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        )
    }
}
