package dev.caraalink.video

import android.view.MotionEvent.ACTION_DOWN
import android.view.MotionEvent.ACTION_MOVE
import android.view.MotionEvent.ACTION_POINTER_DOWN
import android.view.MotionEvent.ACTION_POINTER_UP
import android.view.MotionEvent.ACTION_UP
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TouchAssemblerTest {
    private val t = TouchAssembler()
    private fun send(action: Int, slot: Int, x: Float) = t.onFinger(action, slot, x, 0f)

    @Test fun `two fingers travel together`() {
        assertEquals(ACTION_DOWN, send(ACTION_DOWN, 0, 10f)!!.action)
        val second = send(ACTION_DOWN, 1, 50f)!!
        assertEquals(ACTION_POINTER_DOWN, second.action)
        assertEquals(1, second.index)
        assertEquals(listOf(10f, 50f), second.fingers.map { it.x })
        assertEquals(listOf(10f, 80f), send(ACTION_MOVE, 1, 80f)!!.fingers.map { it.x })
        val lift = send(ACTION_UP, 0, 10f)!!
        assertEquals(ACTION_POINTER_UP, lift.action)
        assertEquals(0, lift.index)
        val last = send(ACTION_UP, 1, 80f)!!
        assertEquals(ACTION_UP, last.action)
        assertEquals(1, last.fingers.single().id)
    }

    @Test fun `a one-finger screen works whatever number it sends`() {
        send(ACTION_DOWN, 7, 1f)
        assertEquals(5f, send(ACTION_MOVE, 3, 5f)!!.fingers.single().x)
        assertEquals(ACTION_UP, send(ACTION_UP, 0, 5f)!!.action)
        assertNull(send(ACTION_MOVE, 0, 6f))
    }

    @Test fun `a lost lift doesn't leave a ghost finger`() {
        send(ACTION_DOWN, 0, 1f)
        val again = send(ACTION_DOWN, 0, 9f)!!
        assertEquals(ACTION_DOWN, again.action)
        assertEquals(1, again.fingers.size)
    }
}
