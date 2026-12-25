package app.tvbrowser.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SiteModeTest {

    @Test
    fun `youtube defaults to TV mode and rewrites to tv path`() {
        val settings = UserSettings()
        assertEquals(SiteMode.TV, settings.siteModeFor("https://www.youtube.com"))
        assertEquals(
            "https://www.youtube.com/tv",
            SiteMode.applyUrlRewrite("https://www.youtube.com", SiteMode.TV)
        )
    }

    @Test
    fun `non-youtube domains default to Desktop mode`() {
        val settings = UserSettings()
        assertEquals(SiteMode.DESKTOP, settings.siteModeFor("https://en.wikipedia.org/wiki/TV"))
    }

    @Test
    fun `per-domain override is respected`() {
        val settings = UserSettings(domainSiteModes = mapOf("youtube.com" to SiteMode.DESKTOP))
        assertEquals(SiteMode.DESKTOP, settings.siteModeFor("https://www.youtube.com"))
    }
}
