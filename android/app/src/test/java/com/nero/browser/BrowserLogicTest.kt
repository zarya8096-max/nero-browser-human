package com.nero.browser

import org.junit.Assert.*
import org.junit.Test

class BrowserLogicTest {
    @Test
    fun normalizesUrlsAndSearchQueries() {
        val engine = "https://duckduckgo.com/?q="
        assertEquals(NEWTAB_URL, normalizeInputToUrl("   ", engine))
        assertEquals("https://github.com", normalizeInputToUrl("github.com", engine))
        assertEquals("http://example.com/a", normalizeInputToUrl("http://example.com/a", engine))
        assertEquals(
            "https://duckduckgo.com/?q=nero+browser",
            normalizeInputToUrl("nero browser", engine)
        )
    }

    @Test
    fun extractsDisplayHostSafely() {
        assertEquals("Nero", displayHost(NEWTAB_URL))
        assertEquals("Nero", displayHost("about:blank"))
        assertEquals("github.com", displayHost("https://www.github.com/zarya8096-max"))
        assertEquals("slowroads.io", displayHost("https://slowroads.io/"))
    }

    @Test
    fun detectsKnownGameSites() {
        assertTrue(isKnownGameUrl("https://slowroads.io/"))
        assertTrue(isKnownGameUrl("https://KRUNKER.IO/?game=1"))
        assertTrue(isKnownGameUrl("https://lichess.org"))
        assertFalse(isKnownGameUrl("https://en.wikipedia.org/wiki/Main_Page"))
    }

    @Test
    fun resolvesWorkspacesAndScripts() {
        assertEquals(BrowserWorkspace.GAMING, BrowserWorkspace.fromId("gaming"))
        assertEquals(BrowserWorkspace.WORK, BrowserWorkspace.fromId("work"))
        assertEquals(BrowserWorkspace.MAIN, BrowserWorkspace.fromId("unknown"))
        assertTrue(buildGameBoostJs(true).contains("1%Low"))
        assertTrue(COSMETIC_SHIELD_JS.contains("adsbygoogle"))
    }
}
