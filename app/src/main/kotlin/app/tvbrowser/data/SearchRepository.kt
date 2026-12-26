package app.tvbrowser.data

import app.tvbrowser.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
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
            val root = runCatching { MiniJsonParser(jsonBody).parseValue() as? Map<*, *> }.getOrNull()
                ?: return TvSearchResponse(query, emptyList(), errorMessage = "Invalid search response")

            val resultsArray = root["results"] as? List<*> ?: emptyList<Any?>()
            val parsed = mutableListOf<TvSearchResult>()
            val seenUrls = HashSet<String>()

            for (entry in resultsArray) {
                val obj = entry as? Map<*, *> ?: continue
                if (obj["is_ad"] == true) continue
                val rawUrl = obj["url"] as? String ?: ""
                val cleanUrl = unwrapRedirectUrl(rawUrl)
                if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) continue
                if (!seenUrls.add(cleanUrl)) continue

                val title = stripHtml(obj["title"] as? String ?: "")
                if (title.isBlank()) continue
                val content = stripHtml(obj["content"] as? String ?: "")
                val imgSrc = (obj["img_src"] as? String ?: "").trim()
                val categoryRaw = (obj["category"] as? String ?: "").lowercase()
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

            val suggestionsArray = root["suggestions"] as? List<*> ?: emptyList<Any?>()
            val suggestions = suggestionsArray
                .mapNotNull { (it as? String)?.trim()?.takeIf { s -> s.isNotBlank() } }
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

private class MiniJsonParser(private val src: String) {
    private var pos = 0

    fun parseValue(): Any? {
        skipWs()
        if (pos >= src.length) return null
        return when (src[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> { pos += 4; true }
            'f' -> { pos += 5; false }
            'n' -> { pos += 4; null }
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        val map = LinkedHashMap<String, Any?>()
        pos++ // '{'
        skipWs()
        if (pos < src.length && src[pos] == '}') { pos++; return map }
        while (pos < src.length) {
            skipWs()
            val key = parseString()
            skipWs()
            if (pos < src.length && src[pos] == ':') pos++
            map[key] = parseValue()
            skipWs()
            if (pos < src.length && src[pos] == ',') { pos++; continue }
            if (pos < src.length && src[pos] == '}') { pos++; break }
            break
        }
        return map
    }

    private fun parseArray(): List<Any?> {
        val list = ArrayList<Any?>()
        pos++ // '['
        skipWs()
        if (pos < src.length && src[pos] == ']') { pos++; return list }
        while (pos < src.length) {
            list.add(parseValue())
            skipWs()
            if (pos < src.length && src[pos] == ',') { pos++; continue }
            if (pos < src.length && src[pos] == ']') { pos++; break }
            break
        }
        return list
    }

    private fun parseString(): String {
        if (pos >= src.length || src[pos] != '"') return ""
        pos++ // '"'
        val sb = StringBuilder()
        while (pos < src.length) {
            val c = src[pos++]
            if (c == '"') return sb.toString()
            if (c == '\\' && pos < src.length) {
                when (val esc = src[pos++]) {
                    '"', '\\', '/' -> sb.append(esc)
                    'b' -> sb.append('\b')
                    'f' -> sb.append('\u000C')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    't' -> sb.append('\t')
                    'u' -> if (pos + 4 <= src.length) {
                        sb.append(src.substring(pos, pos + 4).toInt(16).toChar())
                        pos += 4
                    }
                    else -> sb.append(esc)
                }
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun parseNumber(): Number {
        val start = pos
        while (pos < src.length && src[pos] in "0123456789.-+eE") pos++
        val raw = src.substring(start, pos)
        return raw.toLongOrNull() ?: raw.toDoubleOrNull() ?: 0
    }

    private fun skipWs() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }
}
