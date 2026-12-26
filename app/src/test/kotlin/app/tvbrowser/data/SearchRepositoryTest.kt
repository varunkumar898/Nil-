package app.tvbrowser.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchRepositoryTest {

    @Test
    fun `buildSearxngUrl encodes query and requests json format`() {
        val url = SearchRepository.buildSearxngUrl("android tv browser", "https://search.local:8888/")
        assertEquals("https://search.local:8888/search?q=android+tv+browser&format=json", url)
    }

    @Test
    fun `unwrapRedirectUrl extracts real destination from redirect wrappers`() {
        val wrapped = "https://duckduckgo.com/l/?uddg=https%3A%2F%2Fexample.com%2Fdocs%3Fa%3D1&rut=123"
        assertEquals("https://example.com/docs?a=1", SearchRepository.unwrapRedirectUrl(wrapped))

        val direct = "https://wikipedia.org/wiki/Android_TV"
        assertEquals(direct, SearchRepository.unwrapRedirectUrl(direct))
    }

    @Test
    fun `parseSearxngJson parses web image and suggestion entries and skips ads`() {
        val payload = """
            {
              "query": "kotlin",
              "results": [
                {
                  "title": "Kotlin <b>Lang</b>",
                  "url": "https://kotlinlang.org/",
                  "content": "Modern programming language.",
                  "category": "general"
                },
                {
                  "title": "Sponsored Ad",
                  "url": "https://ads.example.com/",
                  "content": "Buy now",
                  "is_ad": true
                },
                {
                  "title": "Kotlin Logo",
                  "url": "https://commons.wikimedia.org/wiki/File:Kotlin.png",
                  "img_src": "https://upload.wikimedia.org/kotlin.png",
                  "category": "images"
                }
              ],
              "suggestions": ["kotlin coroutines", "kotlin compose"]
            }
        """.trimIndent()

        val parsed = SearchRepository.parseSearxngJson("kotlin", payload)
        assertEquals(2, parsed.results.size)
        assertEquals("Kotlin Lang", parsed.results[0].title)
        assertEquals("https://kotlinlang.org/", parsed.results[0].url)
        assertEquals(SearchCategory.IMAGES, parsed.results[1].category)
        assertEquals("https://upload.wikimedia.org/kotlin.png", parsed.results[1].imgSrc)
        assertTrue(parsed.suggestions.contains("kotlin coroutines"))
    }
}
