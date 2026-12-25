package app.tvbrowser.util

import app.tvbrowser.data.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InputResolverTest {

    @Test
    fun `empty and whitespace inputs return Empty`() {
        assertEquals(NavigationTarget.Empty, InputResolver.resolveInput(""))
        assertEquals(NavigationTarget.Empty, InputResolver.resolveInput("   "))
    }

    @Test
    fun `domains resolve to https url`() {
        val res = InputResolver.resolveInput("youtube.com")
        assertTrue(res is NavigationTarget.Url)
        assertEquals("https://youtube.com", (res as NavigationTarget.Url).url)
    }

    @Test
    fun `http scheme upgrades to https for public hosts`() {
        val res = InputResolver.resolveInput("http://example.com/path")
        assertTrue(res is NavigationTarget.Url)
        assertEquals("https://example.com/path", (res as NavigationTarget.Url).url)
    }

    @Test
    fun `localhost and LAN ips allow http`() {
        val local = InputResolver.resolveInput("localhost:8080") as NavigationTarget.Url
        assertTrue(local.isLocalNetwork)
        assertEquals("http://localhost:8080", local.url)

        val lan = InputResolver.resolveInput("192.168.1.5:3000") as NavigationTarget.Url
        assertTrue(lan.isLocalNetwork)
        assertEquals("http://192.168.1.5:3000", lan.url)
    }

    @Test
    fun `unsafe schemes are blocked`() {
        listOf("javascript:alert(1)", "data:text/html,hi", "file:///etc/passwd", "intent://foo", "content://bar")
            .forEach { input ->
                val res = InputResolver.resolveInput(input)
                assertTrue("Expected BlockedScheme for $input", res is NavigationTarget.BlockedScheme)
            }
    }

    @Test
    fun `search queries use selected engine`() {
        val google = InputResolver.resolveInput("android tv browser", SearchEngine.GOOGLE) as NavigationTarget.Search
        assertTrue(google.searchUrl.startsWith("https://www.google.com/search?q="))

        val ddg = InputResolver.resolveInput("android tv browser", SearchEngine.DUCKDUCKGO) as NavigationTarget.Search
        assertTrue(ddg.searchUrl.startsWith("https://duckduckgo.com/?q="))
    }

    @Test
    fun `formatDisplayUrl strips scheme and www`() {
        assertEquals("youtube.com/watch?v=123", InputResolver.formatDisplayUrl("https://www.youtube.com/watch?v=123"))
        assertEquals("example.org", InputResolver.formatDisplayUrl("http://example.org/"))
    }

    @Test
    fun `engine list excludes Bing and only contains allowed engines`() {
        val labels = SearchEngine.entries.map { it.label }.toSet()
        assertEquals(setOf("Nil Search", "Google", "Brave", "DuckDuckGo", "Startpage"), labels)
        SearchEngine.entries.forEach { engine ->
            val combined = "${engine.name} ${engine.label} ${engine.searchTemplate}".lowercase()
            assertTrue("Unexpected bing reference in ${engine.name}", !combined.contains("bing"))
        }
    }
}
