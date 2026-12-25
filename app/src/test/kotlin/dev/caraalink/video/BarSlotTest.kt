package dev.caraalink.video

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BarSlotTest {
    @Test fun `sits between the unread dot and the maps icon on the Azkarra`() {
        val (x, y) = AaCarPresentation.barSlot(1920, 650, 1.5f)
        val half = AaCarPresentation.BAR_ICON_DP * 1.5f / 2
        assertEquals(57f, x, 1f)
        // Photos: the dot ends at 150 px and the maps icon starts at 240 px.
        assertTrue(y - half > 150)
        assertTrue(y + half < 236)
    }

    @Test fun `large interface has no free slot`() {
        assertEquals(1852f, AaCarPresentation.barSlot(1920, 650, 2f).first, 1f)
    }
}
