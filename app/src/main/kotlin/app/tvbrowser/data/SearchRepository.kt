package app.tvbrowser.data

import app.tvbrowser.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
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
    val category: SearchCategory = SearchCategory.ALL,
    val imgSrc: String = ""
)

data class TvSearchResponse(
    val query: String,
    val results: List<TvSearchResult>,
    val suggestions: List<String> = emptyList(),
    val errorMessage: String? = null
)

@Singleton
class SearchRepository @Inject constructor() {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    suspend fun suggest(query: String): List<String> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return@withContext emptyList()
        runCatching {
            val req = Request.Builder()
                .url(buildSearxngUrl(trimmed, BuildConfig.SEARXNG_BASE_URL))
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val body = resp.body?.string() ?: return@withContext emptyList()
                parseSearxngJson(trimmed, body).suggestions.take(5)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun search(query: String): TvSearchResponse = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext TvSearchResponse(trimmed, emptyList())

        val requestUrl = buildSearxngUrl(trimmed, BuildConfig.SEARXNG_BASE_URL)
        runCatching {
            val req = Request.Builder()
                .url(requestUrl)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext TvSearchResponse(
                        query = trimmed,
                        results = emptyList(),
                        errorMessage = "Search server returned HTTP ${resp.code}"
                    )
                }
                val body = resp.body?.string().orEmpty()
                parseSearxngJson(trimmed, body)
            }
        }.getOrElse { err ->
            TvSearchResponse(
                query = trimmed,
                results = emptyList(),
                errorMessage = err.message ?: "Unable to reach Nil Search server"
            )
        }
    }

    companion object {
        fun buildSearxngUrl(query: String, baseUrl: String = BuildConfig.SEARXNG_BASE_URL): String {
            val cleanBase = baseUrl.trim().trimEnd('/')
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            return "$cleanBase/search?q=$encoded&format=json"
        }

        fun unwrapRedirectUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return ""
            val normalized = if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
            val lower = normalized.lowercase()
            if (lower.contains("uddg=") || lower.contains("u=") || lower.contains("url=")) {
                val queryPart = normalized.substringAfter('?', "")
                for (param in queryPart.split('&')) {
                    val key = param.substringBefore('=').lowercase()
                    val value = param.substringAfter('=', "")
                    if ((key == "uddg" || key == "url" || key == "u") && value.isNotBlank()) {
                        val decoded = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
                        if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                            return decoded
                        }
                    }
                }
            }
            return normalized
        }

        fun parseSearxngJson(query: String, jsonBody: String): TvSearchResponse {
            if (jsonBody.isBlank()) return TvSearchResponse(query, emptyList())
            val root = runCatching { JSONObject(jsonBody) }.getOrNull()
                ?: return TvSearchResponse(query, emptyList(), errorMessage = "Invalid search response")

            val resultsArray = root.optJSONArray("results") ?: JSONArray()
            val parsed = mutableListOf<TvSearchResult>()
            val seenUrls = HashSet<String>()

            for (i in 0 until resultsArray.length()) {
                val obj = resultsArray.optJSONObject(i) ?: continue
                if (obj.optBoolean("is_ad", false)) continue
                val rawUrl = obj.optString("url", "")
                val cleanUrl = unwrapRedirectUrl(rawUrl)
                if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) continue
                if (!seenUrls.add(cleanUrl)) continue

                val title = stripHtml(obj.optString("title", ""))
                if (title.isBlank()) continue
                val content = stripHtml(obj.optString("content", ""))
                val imgSrc = obj.optString("img_src", "").trim()
                val categoryRaw = obj.optString("category", "").lowercase()
                val category = when {
                    categoryRaw == "images" || imgSrc.isNotBlank() -> SearchCategory.IMAGES
                    categoryRaw == "videos" -> SearchCategory.VIDEOS
                    else -> classifyCategory(cleanUrl, title)
                }

                parsed.add(
                    TvSearchResult(
                        title = title,
                        url = cleanUrl,
                        snippet = content.ifBlank { formatHost(cleanUrl) },
                        category = category,
                        imgSrc = imgSrc
                    )
                )
            }

            val suggestionsArray = root.optJSONArray("suggestions") ?: JSONArray()
            val suggestions = (0 until suggestionsArray.length())
                .mapNotNull { idx -> suggestionsArray.optString(idx).trim().takeIf { it.isNotBlank() } }
                .distinct()
                .take(6)

            return TvSearchResponse(
                query = query,
                results = parsed,
                suggestions = suggestions
            )
        }

        private fun formatHost(url: String): String {
            return runCatching { URI(url).host?.removePrefix("www.").orEmpty() }.getOrDefault(url)
        }

        internal fun stripHtml(raw: String): String {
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
                    lower.contains("vimeo.com") || lower.contains("dailymotion") -> SearchCategory.VIDEOS
                else -> SearchCategory.ALL
            }
        }
    }
}
