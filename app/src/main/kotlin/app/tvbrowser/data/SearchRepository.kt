package app.tvbrowser.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class SearchCategory(val label: String) {
    ALL("All"),
    IMAGES("Images"),
    VIDEOS("Videos")
}

data class TvSearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    val category: SearchCategory = SearchCategory.ALL
)

data class TvSearchResponse(
    val query: String,
    val results: List<TvSearchResult>
)

@Singleton
class SearchRepository @Inject constructor() {

    private val desktopUa =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun suggest(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        runCatching {
            val req = Request.Builder()
                .url("https://duckduckgo.com/ac/?q=$encoded&type=list")
                .header("User-Agent", desktopUa)
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: return@withContext emptyList()
                val outer = JSONArray(body)
                val items = outer.optJSONArray(1) ?: return@withContext emptyList()
                (0 until minOf(items.length(), 5)).mapNotNull { i ->
                    items.optString(i).takeIf { it.isNotBlank() }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun search(query: String): TvSearchResponse = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext TvSearchResponse(trimmed, emptyList())

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val results = mutableListOf<TvSearchResult>()

        // 1. Primary: Desktop PC organic search via Bing (b_algo blocks only, zero b_ad paid ads)
        runCatching {
            val req = Request.Builder()
                .url("https://www.bing.com/search?q=$encoded&setlang=en")
                .header("User-Agent", desktopUa)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            client.newCall(req).execute().use { resp ->
                val html = resp.body?.string() ?: return@use
                val algoRegex = Regex(
                    """<li class="b_algo"[^>]*>(.*?)</li>""",
                    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
                )
                val titleLinkRegex = Regex(
                    """<h2[^>]*>.*?<a[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
                    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
                )
                val snippetRegex = Regex(
                    """<p[^>]*>(.*?)</p>""",
                    setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
                )
                for (match in algoRegex.findAll(html)) {
                    val block = match.groupValues[1]
                    val linkMatch = titleLinkRegex.find(block) ?: continue
                    val rawUrl = linkMatch.groupValues[1]
                    if (!rawUrl.startsWith("http") || rawUrl.contains("bing.com/aclick")) continue
                    val title = stripHtml(linkMatch.groupValues[2])
                    val snippet = snippetRegex.find(block)?.groupValues?.get(1)?.let { stripHtml(it) }.orEmpty()
                    if (title.isNotBlank() && results.none { it.url == rawUrl }) {
                        results.add(
                            TvSearchResult(
                                title = title,
                                url = rawUrl,
                                snippet = snippet.ifBlank { rawUrl },
                                category = classifyCategory(rawUrl, title)
                            )
                        )
                    }
                    if (results.size >= 20) break
                }
            }
        }

        // 2. Secondary: DuckDuckGo HTML organic results with full desktop headers
        if (results.size < 3) {
            runCatching {
                val req = Request.Builder()
                    .url("https://html.duckduckgo.com/html/?q=$encoded")
                    .header("User-Agent", desktopUa)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                client.newCall(req).execute().use { resp ->
                    val html = resp.body?.string() ?: return@use
                    val linkRegex = Regex(
                        """<a[^>]*class="[^"]*result__a[^"]*"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""",
                        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
                    )
                    val snippetRegex = Regex(
                        """class="[^"]*result__snippet[^"]*"[^>]*>(.*?)</(?:a|div|span)>""",
                        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
                    )
                    val links = linkRegex.findAll(html).toList()
                    val snippets = snippetRegex.findAll(html).toList()
                    for (i in links.indices) {
                        val rawHref = links[i].groupValues[1]
                        if (rawHref.contains("/y.js") || rawHref.contains("ad_domain=")) continue
                        val cleanUrl = decodeDuckDuckGoUrl(rawHref)
                        if (!cleanUrl.startsWith("http")) continue
                        val title = stripHtml(links[i].groupValues[2])
                        val snippet = if (i < snippets.size) stripHtml(snippets[i].groupValues[1]) else ""
                        if (title.isNotBlank() && results.none { it.url == cleanUrl }) {
                            results.add(
                                TvSearchResult(
                                    title = title,
                                    url = cleanUrl,
                                    snippet = snippet.ifBlank { cleanUrl },
                                    category = classifyCategory(cleanUrl, title)
                                )
                            )
                        }
                        if (results.size >= 20) break
                    }
                }
            }
        }

        // 3. Last fallback: Wikipedia OpenSearch
        if (results.isEmpty()) {
            runCatching {
                val req = Request.Builder()
                    .url("https://en.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=10&format=json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string() ?: return@use
                    val arr = JSONArray(body)
                    val titles = arr.optJSONArray(1) ?: JSONArray()
                    val descs = arr.optJSONArray(2) ?: JSONArray()
                    val urls = arr.optJSONArray(3) ?: JSONArray()
                    for (i in 0 until minOf(titles.length(), urls.length())) {
                        val t = titles.optString(i)
                        val d = descs.optString(i)
                        val u = urls.optString(i)
                        if (u.startsWith("https://")) {
                            results.add(
                                TvSearchResult(
                                    title = t,
                                    url = u,
                                    snippet = d.ifBlank { "Encyclopedia reference for $t." },
                                    category = SearchCategory.ALL
                                )
                            )
                        }
                    }
                }
            }
        }

        TvSearchResponse(
            query = trimmed,
            results = results.distinctBy { it.url }
        )
    }

    private fun decodeDuckDuckGoUrl(rawHref: String): String {
        val normalized = if (rawHref.startsWith("//")) "https:$rawHref" else rawHref
        val uddgIndex = normalized.indexOf("uddg=")
        if (uddgIndex != -1) {
            val encoded = normalized.substring(uddgIndex + 5).substringBefore('&')
            return runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrDefault(normalized)
        }
        return normalized
    }

    private fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("<[^>]+>"), "")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun classifyCategory(url: String, title: String): SearchCategory {
        val lower = (url + " " + title).lowercase()
        return when {
            lower.contains("youtube.com") || lower.contains("youtu.be") ||
                lower.contains("vimeo.com") || lower.contains("dailymotion") ||
                lower.contains("video") -> SearchCategory.VIDEOS
            lower.contains("images") || lower.contains("imgur") ||
                lower.contains("pinterest") || lower.contains("unsplash") ||
                lower.contains("pexels") -> SearchCategory.IMAGES
            else -> SearchCategory.ALL
        }
    }
}
