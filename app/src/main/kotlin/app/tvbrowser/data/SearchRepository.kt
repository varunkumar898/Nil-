package app.tvbrowser.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class TvSearchResult(
    val title: String,
    val url: String,
    val snippet: String
)

@Singleton
class SearchRepository @Inject constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun suggest(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        runCatching {
            val req = Request.Builder()
                .url("https://duckduckgo.com/ac/?q=$encoded&type=list")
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

    suspend fun search(query: String): List<TvSearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val results = mutableListOf<TvSearchResult>()

        // 1. Direct site shortcut if it looks like a well-known brand query
        val slug = trimmed.lowercase().replace(" ", "")
        if (slug in setOf("youtube", "wikipedia", "archive", "reddit", "github")) {
            val tld = if (slug == "wikipedia" || slug == "archive") "org" else "com"
            results.add(
                TvSearchResult(
                    title = "${trimmed.replaceFirstChar { it.uppercase() }} Official",
                    url = "https://www.$slug.$tld",
                    snippet = "Open $slug.$tld directly"
                )
            )
        }

        // 2. DuckDuckGo Instant Answer API (HTTPS, zero cookies)
        runCatching {
            val req = Request.Builder()
                .url("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string() ?: return@use
                val json = JSONObject(body)
                val abstractUrl = json.optString("AbstractURL")
                val abstractText = json.optString("AbstractText")
                val heading = json.optString("Heading")
                if (abstractUrl.startsWith("https://") && heading.isNotBlank()) {
                    results.add(TvSearchResult(heading, abstractUrl, abstractText))
                }
                val related = json.optJSONArray("RelatedTopics") ?: JSONArray()
                for (i in 0 until minOf(related.length(), 6)) {
                    val obj = related.optJSONObject(i) ?: continue
                    val firstUrl = obj.optString("FirstURL")
                    val text = obj.optString("Text")
                    if (firstUrl.startsWith("https://") && text.isNotBlank()) {
                        val title = text.substringBefore(" - ").take(60)
                        results.add(TvSearchResult(title, firstUrl, text))
                    }
                }
            }
        }

        // 3. Wikipedia OpenSearch fallback/supplement
        if (results.size < 4) {
            runCatching {
                val req = Request.Builder()
                    .url("https://en.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=6&format=json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    val body = resp.body?.string() ?: return@use
                    val arr = JSONArray(body)
                    val titles = arr.optJSONArray(1) ?: JSONArray()
                    val urls = arr.optJSONArray(3) ?: JSONArray()
                    for (i in 0 until minOf(titles.length(), urls.length())) {
                        val t = titles.optString(i)
                        val u = urls.optString(i)
                        if (u.startsWith("https://") && results.none { it.url == u }) {
                            results.add(TvSearchResult(t, u, "Wikipedia article"))
                        }
                    }
                }
            }
        }

        // 4. Always provide clean direct TV search cards if APIs returned few results
        if (results.size < 2) {
            results.add(
                TvSearchResult(
                    title = "YouTube: $trimmed",
                    url = "https://www.youtube.com/results?search_query=$encoded",
                    snippet = "Search videos on YouTube"
                )
            )
            results.add(
                TvSearchResult(
                    title = "DuckDuckGo: $trimmed",
                    url = "https://duckduckgo.com/?q=$encoded",
                    snippet = "Private web search"
                )
            )
        }

        results.distinctBy { it.url }.take(8)
    }
}
