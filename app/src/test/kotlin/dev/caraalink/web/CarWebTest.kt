package dev.caraalink.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarWebTest {
    private fun ParkGuard.speed(second: Int, speed: Float) = onFix(second * 1000L, 33.0, 44.0, speed)

    @Test fun `video covers when moving and returns once stopped`() {
        val g = ParkGuard()
        g.speed(1, 0.8f); assertFalse(g.moving)
        g.speed(2, 4f); assertTrue(g.moving)
        g.speed(3, 1.8f); assertTrue(g.moving)
        g.speed(4, 0.4f); assertFalse(g.moving)
    }

    @Test fun `fixes without a speed go by distance`() {
        val g = ParkGuard()
        g.speed(1, 12f)
        g.onFix(2000, 33.0001, 44.0, null); assertTrue(g.moving)   // 11 m in a second
        g.onFix(3000, 33.0001, 44.0, null); assertFalse(g.moving)
    }

    @Test fun `losing GPS uncovers a car that had nearly stopped but not one at speed`() {
        val parked = ParkGuard()
        parked.speed(1, 8f); parked.speed(2, 2f)
        parked.onTick(9_000); assertTrue(parked.moving)
        parked.onTick(13_000); assertFalse(parked.moving)
        val tunnel = ParkGuard()
        tunnel.speed(1, 20f)
        tunnel.onTick(600_000); assertTrue(tunnel.moving)
    }

    @Test fun `keys pressed while the page is busy go as one step`() {
        val q = TypingQueue()
        q.type("س"); q.type("ج"); q.backspace(); q.type("ي")
        assertEquals(PageScripts.insert("سي"), q.take())
        assertTrue(q.isEmpty)
        q.backspace(); q.backspace(); q.type("a")
        assertEquals("${PageScripts.BACKSPACE};${PageScripts.BACKSPACE};" + PageScripts.insert("a"), q.take())
    }

    @Test fun `only Google's own sites may listen`() {
        assertTrue(CarWeb.mayUseMicrophone("https", "m.youtube.com"))
        assertTrue(CarWeb.mayUseMicrophone("https", "www.google.com"))
        assertFalse(CarWeb.mayUseMicrophone("https", "notyoutube.com"))
        assertFalse(CarWeb.mayUseMicrophone("https", "youtube.com.evil.net"))
        assertFalse(CarWeb.mayUseMicrophone("http", "m.youtube.com"))
    }

    @Test fun `addresses open and words search`() {
        assertEquals("https://example.com/a", CarWeb.addressFor(" example.com/a "))
        assertEquals("https://example.com", CarWeb.addressFor("http://example.com"))
        assertEquals("https://m.youtube.com/results?search_query=a+b.com", CarWeb.addressFor("a b.com"))
        assertTrue(CarWeb.addressFor("javascript:alert(1)").startsWith("https://m.youtube.com/results"))
    }
}
