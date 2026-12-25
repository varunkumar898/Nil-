package app.tvbrowser.util

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockMatcherTest {

    private val matcher = AdBlockMatcher()

    @Test
    fun `blocks known ad and tracker domains and subdomains`() {
        assertTrue(matcher.shouldBlockUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
        assertTrue(matcher.shouldBlockUrl("https://sub.doubleclick.net/pixel"))
        assertTrue(matcher.shouldBlockUrl("https://ads.youtube.com/api/stats"))
    }

    @Test
    fun `allows normal content urls`() {
        assertFalse(matcher.shouldBlockUrl("https://www.youtube.com/watch?v=abc"))
        assertFalse(matcher.shouldBlockUrl("https://en.wikipedia.org/wiki/Android_TV"))
    }

    @Test
    fun `detects external app redirects`() {
        assertTrue(matcher.isExternalAppRedirect("intent://play.google.com/store"))
        assertTrue(matcher.isExternalAppRedirect("market://details?id=com.example"))
        assertTrue(matcher.isExternalAppRedirect("tel:+123456789"))
        assertFalse(matcher.isExternalAppRedirect("https://example.com"))
        assertFalse(matcher.isExternalAppRedirect("about:blank"))
        assertFalse(matcher.isExternalAppRedirect("data:text/html,hello"))
        assertFalse(matcher.isExternalAppRedirect("blob:https://example.com/123"))
    }

    @Test
    fun `detects same-site hosts`() {
        assertTrue(matcher.isSameSite("https://cdn.youtube.com/a.js", "https://www.youtube.com/tv"))
        assertFalse(matcher.isSameSite("https://doubleclick.net/ad.js", "https://www.youtube.com/tv"))
    }
}
