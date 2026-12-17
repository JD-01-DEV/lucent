package com.lucent.assistant.core.inference

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebSearchTest {

    @Test
    fun `wikipedia results become plain text with a canonical url`() {
        val results = parseWikipediaSearch(
            """
            {"query":{"search":[
              {"title":"Android 17","snippet":"<span class=\"searchmatch\">Android</span> 17 is the next release."},
              {"title":"","snippet":"ignored"}
            ]}}
            """.trimIndent()
        )

        assertEquals(1, results.size)
        assertEquals("Android 17", results.single().title)
        assertEquals("Android 17 is the next release.", results.single().snippet)
        assertEquals("https://en.wikipedia.org/wiki/Android_17", results.single().url)
        assertEquals("Wikipedia", results.single().source)
    }

    @Test
    fun `google news rss splits the headline from its source`() {
        val results = parseGoogleNewsRss(
            """
            <rss><channel><item>
              <title>OpenAI ships a new tool - The Verge</title>
              <link>https://news.example.com/article</link>
              <pubDate>Mon, 14 Dec 2026 19:34:39 GMT</pubDate>
            </item></channel></rss>
            """.trimIndent()
        )

        assertEquals(1, results.size)
        assertEquals("OpenAI ships a new tool", results.single().title)
        assertEquals("https://news.example.com/article", results.single().url)
        assertEquals("Google News", results.single().source)
        assertTrue(results.single().snippet.contains("The Verge"))
    }

    @Test
    fun `malformed search bodies are ignored instead of throwing`() {
        assertTrue(parseWikipediaSearch("<html>not json</html>").isEmpty())
        assertTrue(parseGoogleNewsRss("not xml").isEmpty())
    }

    @Test
    fun `short result limits keep both wikipedia and news represented`() {
        val wiki = listOf(
            WebSearchResult("Topic", "https://en.wikipedia.org/wiki/Topic", "", "Wikipedia"),
            WebSearchResult("Second", "https://en.wikipedia.org/wiki/Second", "", "Wikipedia")
        )
        val news = listOf(
            WebSearchResult("Headline", "https://news.example.com/a", "", "Google News"),
            WebSearchResult("Other", "https://news.example.com/b", "", "Google News")
        )

        val merged = mergeSearchResults(wiki, news, limit = 3)

        assertEquals(3, merged.size)
        assertEquals("Topic", merged[0].title)
        assertEquals("Headline", merged[1].title)
        assertEquals("Second", merged[2].title)
    }

    @Test
    fun `web search arguments are read from tool call json`() {
        assertEquals(
            "current date in Tokyo",
            webSearchQuery("""{"query":"  current date in Tokyo  "}""")
        )
        assertNull(webSearchQuery("""{"query":"   "}"""))
        assertNull(webSearchQuery("not json"))
        assertNull(webSearchQuery("""{"q":"wrong key"}"""))
    }

    @Test
    fun `search result formatting is clearly labelled as untrusted`() {
        val formatted = formatSearchResults(
            "tokyo time",
            listOf(
                WebSearchResult(
                    title = "Tokyo",
                    url = "https://en.wikipedia.org/wiki/Tokyo",
                    snippet = "Tokyo is the capital of Japan.",
                    source = "Wikipedia"
                )
            )
        )

        assertTrue(formatted.startsWith("Untrusted search results"))
        assertTrue(formatted.contains("prefer these dated results"))
        assertTrue(formatted.contains("Tokyo is the capital of Japan."))
        assertTrue(formatted.contains("https://en.wikipedia.org/wiki/Tokyo"))
    }

    @Test
    fun `ollama native base strips the openai compatible suffix`() {
        assertEquals(
            "http://10.70.123.145:11434",
            OllamaAdmin.nativeBase("http://10.70.123.145:11434/v1")
        )
        assertEquals(
            "https://ollama.example.com",
            OllamaAdmin.nativeBase("https://ollama.example.com/v1/")
        )
        assertNull(OllamaAdmin.nativeBase("ftp://example.com"))
        assertNull(OllamaAdmin.nativeBase(""))
    }

    @Test
    fun `ollama unload is limited to local or private endpoints`() {
        assertTrue(OllamaAdmin.isLocalOrigin("http://10.70.123.145:11434/v1"))
        assertTrue(OllamaAdmin.isLocalOrigin("http://localhost:11434"))
        assertTrue(OllamaAdmin.isLocalOrigin("https://192.168.1.20:11434/v1"))
        assertTrue(OllamaAdmin.isLocalOrigin("https://gpu-box.local/v1"))
        assertTrue(OllamaAdmin.isLocalOrigin("https://172.20.0.5/v1"))
        assertTrue(!OllamaAdmin.isLocalOrigin("https://api.example.com/v1"))
        assertTrue(!OllamaAdmin.isLocalOrigin("https://8.8.8.8/v1"))
    }

    @Test
    fun `google news results without query overlap are dropped when enough match`() {
        val news = listOf(
            newsResult("Android 17: Official features and everything we know", "1"),
            newsResult("Android 18: Surprise early release", "2"),
            newsResult("Will 2027's anniversary iPhone be worth the wait?", "3"),
            newsResult("DJI Osmo Action 7 rumors and release date", "4")
        )

        val filtered = filterRelevantNews("Latest news about Android 17", news)

        assertEquals(
            listOf(
                "Android 17: Official features and everything we know",
                "Android 18: Surprise early release"
            ),
            filtered.map { it.title }
        )
    }

    @Test
    fun `news filter falls back when fewer than two results match`() {
        val news = listOf(
            newsResult("Argentina wins the final", "1"),
            newsResult("Match report", "2")
        )

        assertEquals(news, filterRelevantNews("World Cup 2026 champion", news))
    }

    @Test
    fun `query tokens ignore filler words and short numbers`() {
        assertEquals(
            setOf("tokyo", "population"),
            searchTokens("What is the latest news about Tokyo population in 17?")
        )
        assertEquals(emptySet<String>(), searchTokens("latest news about the"))
    }

    @Test
    fun `ollama tags json becomes sorted unique model names`() {
        val names = parseOllamaTags(
            """{"models":[{"name":"qwen3.5:4b"},{"name":"gemma4:e4b"},{"name":"qwen3.5:4b"},{"name":""}]}"""
        )

        assertEquals(listOf("gemma4:e4b", "qwen3.5:4b"), names)
        assertTrue(parseOllamaTags("not json").isEmpty())
        assertTrue(parseOllamaTags("""{"models":[]}""").isEmpty())
    }

    @Test
    fun `model listing is refused for public hosts`() = runBlocking {
        val result = OllamaAdmin.listModels("https://api.example.com/v1")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("local or private"))
    }

    private fun newsResult(title: String, id: String) = WebSearchResult(
        title = title,
        url = "https://news.example.com/$id",
        snippet = "Example Publisher · Dec 16",
        source = "Google News"
    )
}
