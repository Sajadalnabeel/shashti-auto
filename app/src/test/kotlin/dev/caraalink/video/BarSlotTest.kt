package dev.caraalink.video

import org.junit.Assert.assertEquals
import org.junit.Test

class BarSlotTest {
    @Test fun `sits in the gap between the clock and the maps icon on the Azkarra`() {
        val (x, y) = AaCarPresentation.barSlot(1920, 650, 1.5f)
        assertEquals(57f, x, 1f)
        // Photos: the clock ends at 114 px and the maps icon starts at 231 px.
        assertEquals((114 + 231) / 2f + 5, y, 3f)
    }

    @Test fun `large interface has no free slot`() {
        assertEquals(1850f, AaCarPresentation.barSlot(1920, 650, 2f).first, 1f)
        assertEquals(325f, AaCarPresentation.barSlot(1920, 650, 1.5f, step = -1).second, 0f)
    }
}
