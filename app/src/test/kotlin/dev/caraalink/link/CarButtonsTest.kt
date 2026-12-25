package dev.caraalink.link

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CarButtonsTest {
    private fun json(code: Int, type: Int) = """{"code":$code,"type":$type}""".toByteArray()

    @Test fun mapsMusicButtons() {
        val b = CarButtons()
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, b.onMessage(json(0x1041, 2), 0)!!.key)
        assertEquals(KeyEvent.KEYCODE_MEDIA_PREVIOUS, b.onMessage(json(0x1042, 2), 10)!!.key)
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, b.onMessage(byteArrayOf(0x41, 0x10, 2, 0), 20)!!.key)
        val other = b.onMessage(json(0x1050, 2), 30)!!
        assertNull(other.key)
        assertEquals(0x1050, other.code)
    }

    @Test fun onePressActsOnce() {
        val b = CarButtons()
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, b.onMessage(json(0x1041, 1), 0)!!.key)
        assertNull(b.onMessage(json(0x1041, 0), 100))
        assertNull(b.onMessage(json(0x1041, 2), 110))
        // The next click stands on its own.
        assertEquals(KeyEvent.KEYCODE_MEDIA_NEXT, b.onMessage(json(0x1041, 2), 300)!!.key)
    }

    @Test fun ignoresNonsense() {
        val b = CarButtons()
        for (body in listOf("", "{", "{}", "x")) assertNull(b.onMessage(body.toByteArray(), 0))
    }
}
