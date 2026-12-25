package app.tvbrowser.util

/**
 * Lightweight, low-RAM host & rule matcher plus external redirect guard.
 * Uses a HashSet for O(1) host lookup to keep memory well under low-RAM TV limits (<1 GB).
 */
class AdBlockMatcher(
    blockedHosts: Set<String> = DEFAULT_AD_HOSTS
) {
    private val hosts = HashSet<String>(blockedHosts.size).apply {
        blockedHosts.forEach { add(it.lowercase()) }
    }

    fun shouldBlockUrl(url: String): Boolean {
        val lower = url.lowercase()
        if (lower.contains("/pagead/") || lower.contains("/player/ad_break") || lower.contains("ptracking?")) {
            return true
        }
        val host = extractHost(lower) ?: return false
        if (hosts.contains(host)) return true
        var idx = host.indexOf('.')
        while (idx != -1) {
            val parent = host.substring(idx + 1)
            if (hosts.contains(parent)) return true
            idx = host.indexOf('.', idx + 1)
        }
        return false
    }

    fun isExternalAppRedirect(url: String): Boolean {
        val lower = url.trim().lowercase()
        if (lower.startsWith("http://") ||
            lower.startsWith("https://") ||
            lower.startsWith("about:") ||
            lower.startsWith("data:") ||
            lower.startsWith("blob:")
        ) {
            return false
        }
        return true
    }

    fun isSameSite(urlA: String, urlB: String): Boolean {
        val hostA = extractHost(urlA.lowercase()) ?: return false
        val hostB = extractHost(urlB.lowercase()) ?: return false
        if (hostA == hostB) return true
        val rootA = hostA.split('.').takeLast(2).joinToString(".")
        val rootB = hostB.split('.').takeLast(2).joinToString(".")
        return rootA == rootB
    }

    private fun extractHost(url: String): String? {
        val noScheme = url.substringAfter("://", "")
        if (noScheme.isEmpty()) return null
        return noScheme.substringBefore('/').substringBefore(':').lowercase()
    }

    companion object {
        val DEFAULT_AD_HOSTS = setOf(
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com",
            "googletagmanager.com",
            "google-analytics.com",
            "adservice.google.com",
            "ads.youtube.com",
            "pagead2.googlesyndication.com",
            "adnxs.com",
            "adsrvr.org",
            "taboola.com",
            "outbrain.com",
            "criteo.com",
            "pubmatic.com",
            "rubiconproject.com",
            "openx.net",
            "scorecardresearch.com",
            "facebook.net",
            "connect.facebook.net",
            "amazon-adsystem.com",
            "popads.net",
            "propellerads.com"
        )
    }
}
