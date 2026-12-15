package app.tvbrowser.util

import app.tvbrowser.data.SearchEngine
import java.net.URLEncoder

sealed class NavigationTarget {
    data object Empty : NavigationTarget()
    data class Url(val url: String, val isLocalNetwork: Boolean = false) : NavigationTarget()
    data class Search(val query: String, val searchUrl: String) : NavigationTarget()
    data class BlockedScheme(val scheme: String) : NavigationTarget()
}

object InputResolver {
    private val blockedSchemes = setOf(
        "javascript", "data", "file", "content", "intent", "market", "tel", "mailto", "vbscript", "about"
    )
    private val hostRegex = Regex(
        """^([a-zA-Z0-9-]+\.)+[a-zA-Z]{2,}(:\d{1,5})?(/.*)?$"""
    )
    private val ipv4Regex = Regex(
        """^(\d{1,3}\.){3}\d{1,3}(:\d{1,5})?(/.*)?$"""
    )
    private val localhostRegex = Regex(
        """^localhost(:\d{1,5})?(/.*)?$""",
        RegexOption.IGNORE_CASE
    )

    fun resolveInput(raw: String, engine: SearchEngine = SearchEngine.GOOGLE): NavigationTarget {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return NavigationTarget.Empty

        if (!trimmed.contains(' ') && !trimmed.contains("://")) {
            if (localhostRegex.matches(trimmed) || ipv4Regex.matches(trimmed)) {
                return NavigationTarget.Url("http://$trimmed", isLocalNetwork = true)
            }
            if (hostRegex.matches(trimmed)) {
                return NavigationTarget.Url("https://$trimmed", isLocalNetwork = false)
            }
        }

        val schemeMatch = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*):(.*)$""").matchEntire(trimmed)
        if (schemeMatch != null) {
            val scheme = schemeMatch.groupValues[1].lowercase()
            if (scheme in blockedSchemes || (scheme != "http" && scheme != "https")) {
                return NavigationTarget.BlockedScheme(scheme)
            }
            val rest = trimmed.removePrefix("https://").removePrefix("http://").trim()
            if (rest.isEmpty()) return NavigationTarget.Empty
            val isLocal = isLocalAddress(rest)
            val finalScheme = if (isLocal && scheme == "http") "http" else "https"
            return NavigationTarget.Url("$finalScheme://$rest", isLocalNetwork = isLocal)
        }

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return NavigationTarget.Search(
            query = trimmed,
            searchUrl = engine.searchTemplate.replace("%s", encoded)
        )
    }

    fun formatDisplayUrl(rawUrl: String): String {
        return rawUrl
            .trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .trimEnd('/')
    }

    private fun isLocalAddress(hostAndPath: String): Boolean {
        val host = hostAndPath.substringBefore('/').substringBefore(':').lowercase()
        return host == "localhost" ||
            host == "127.0.0.1" ||
            host.startsWith("192.168.") ||
            host.startsWith("10.") ||
            host.matches(Regex("""^172\.(1[6-9]|2\d|3[0-1])\..*"""))
    }
}
