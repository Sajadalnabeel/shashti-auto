package dev.caraalink.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CarWebTest {
    @Test fun `video blocks when moving and stays blocked until really stopped`() {
        val g = ParkGuard()
        g.onSpeed(0.8f); assertFalse(g.moving)
        g.onSpeed(4f); assertTrue(g.moving)
        g.onSpeed(1.5f); assertTrue(g.moving)
        g.onSpeed(0f); assertFalse(g.moving)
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
