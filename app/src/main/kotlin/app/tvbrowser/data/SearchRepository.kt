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
                .url("https://en.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=5&format=json")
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

        // 1. Direct official website resolution
        val slug = trimmed.lowercase().replace(" ", "")
        if (slug.matches(Regex("[a-z0-9-]+"))) {
            val tld = if (slug in setOf("wikipedia", "archive", "mozilla")) "org" else "com"
            results.add(
                TvSearchResult(
                    title = "${trimmed.replaceFirstChar { it.uppercase() }} Official",
                    url = "https://www.$slug.$tld",
                    snippet = "Open $slug.$tld directly in Nil Browser."
                )
            )
        }

        // 2. Wikipedia OpenSearch (direct article URLs + summaries, zero ads)
        runCatching {
            val req = Request.Builder()
                .url("https://en.wikipedia.org/w/api.php?action=opensearch&search=$encoded&limit=6&format=json")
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
                    if (u.startsWith("https://") && results.none { it.url == u }) {
                        results.add(
                            TvSearchResult(
                                title = t,
                                url = u,
                                snippet = d.ifBlank { "Wikipedia reference for $t." }
                            )
                        )
                    }
                }
            }
        }

        // 3. Direct destination cards (YouTube Videos, Images, Reddit, Archive)
        val directSites = listOf(
            TvSearchResult(
                title = "$trimmed — Videos",
                url = "https://www.youtube.com/results?search_query=$encoded",
                snippet = "Watch videos for $trimmed on YouTube.",
                category = SearchCategory.VIDEOS
            ),
            TvSearchResult(
                title = "$trimmed — Images",
                url = "https://www.bing.com/images/search?q=$encoded",
                snippet = "Browse high-resolution images for $trimmed.",
                category = SearchCategory.IMAGES
            ),
            TvSearchResult(
                title = "$trimmed — Reddit",
                url = "https://www.reddit.com/search/?q=$encoded",
                snippet = "Community posts and discussions on $trimmed.",
                category = SearchCategory.ALL
            ),
            TvSearchResult(
                title = "$trimmed — Archive.org",
                url = "https://archive.org/search?query=$encoded",
                snippet = "Free media and web archives for $trimmed.",
                category = SearchCategory.VIDEOS
            )
        )
        directSites.forEach { item ->
            if (results.size < 12 && results.none { it.url == item.url }) {
                results.add(item)
            }
        }

        TvSearchResponse(
            query = trimmed,
            results = results.distinctBy { it.url }.take(12)
        )
    }
}
