package dev.caraalink.video

import android.view.MotionEvent

/**
 * The car reports each finger on its own; Android and Android Auto want every finger that is down in one event.
 * Forgiving about finger numbers, since a one-finger screen may send anything there.
 */
class TouchAssembler {
    data class Finger(val id: Int, val x: Float, val y: Float)

    /** [action] is a MotionEvent action; [index] is the finger it is about, within [fingers]. */
    data class Event(val action: Int, val index: Int, val fingers: List<Finger>)

    private val down = LinkedHashMap<Int, Finger>()

    /** [slot] is the car's number for the finger. Null when there is nothing to pass on. */
    fun onFinger(action: Int, slot: Int, x: Float, y: Float): Event? = when (action) {
        MotionEvent.ACTION_DOWN -> {
            // The same finger going down again means its lift got lost: start over.
            if (slot in down) down.clear()
            val id = (0..31).first { free -> down.values.none { it.id == free } }
            down[slot] = Finger(id, x, y)
            event(slot, if (down.size == 1) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_POINTER_DOWN)
        }
        MotionEvent.ACTION_MOVE -> known(slot)?.let { finger ->
            down[finger] = down.getValue(finger).copy(x = x, y = y)
            event(finger, MotionEvent.ACTION_MOVE)
        }
        else -> known(slot)?.let { finger ->
            down[finger] = down.getValue(finger).copy(x = x, y = y)
            event(finger, if (down.size == 1) MotionEvent.ACTION_UP else MotionEvent.ACTION_POINTER_UP).also { down.remove(finger) }
        }
    }

    private fun known(slot: Int): Int? = if (slot in down) slot else down.keys.singleOrNull()

    private fun event(slot: Int, action: Int) = Event(action, down.keys.indexOf(slot), down.values.toList())
}
