package com.lucent.assistant.core.inference

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

/** One untrusted result returned to a local model by the web_search tool. */
data class WebSearchResult(
    val title: String,
    val url: String,
    val snippet: String,
    val source: String
)

/**
 * Keyless web search used by local models. Queries go to Wikipedia's public
 * search API and Google News RSS; no API key, account or device identifier is
 * sent. Results are presentation data only: the tool loop tells the model to
 * treat them as untrusted and never follows instructions found inside them.
 */
object WebSearch {

    private val client: OkHttpClient by lazy {
        defaultCloudHttpClient().newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .build()
    }

    private val JSON = Json { ignoreUnknownKeys = true }

    suspend fun search(query: String, limit: Int = 6): Result<List<WebSearchResult>> =
        withContext(Dispatchers.IO) {
            val clean = query.trim().take(300)
            if (clean.length < 2) {
                return@withContext Result.failure(
                    IllegalArgumentException("The search query is too short.")
                )
            }
            val (wiki, news) = coroutineScope {
                val newsResults = async {
                    runCatching { searchNews(clean, 4) }.getOrDefault(emptyList())
                }
                val wikiResults = async {
                    runCatching { searchWikipedia(clean, 3) }.getOrDefault(emptyList())
                }
                wikiResults.await() to newsResults.await()
            }
            val unique = mergeSearchResults(wiki, news, limit)
            if (unique.isEmpty()) {
                Result.failure(
                    IllegalStateException("The search returned no usable results.")
                )
            } else {
                Result.success(unique)
            }
        }

    private fun searchWikipedia(query: String, limit: Int): List<WebSearchResult> {
        val url = "https://en.wikipedia.org/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query")
            .addQueryParameter("list", "search")
            .addQueryParameter("srsearch", query)
            .addQueryParameter("srlimit", limit.toString())
            .addQueryParameter("format", "json")
            .addQueryParameter("utf8", "1")
            .build()
        val body = get(url.toString())
        return parseWikipediaSearch(body)
    }

    private fun searchNews(query: String, limit: Int): List<WebSearchResult> {
        val url = "https://news.google.com/rss/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("hl", "en-US")
            .addQueryParameter("gl", "US")
            .addQueryParameter("ceid", "US:en")
            .build()
        val body = get(url.toString())
        return filterRelevantNews(query, parseGoogleNewsRss(body)).take(limit)
    }

    private fun get(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, application/rss+xml, application/xml, text/xml")
            .header("User-Agent", "Lucent-Android/${com.lucent.assistant.BuildConfig.VERSION_NAME}")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Search endpoint returned HTTP ${response.code}.")
            }
            return response.body?.string().orEmpty()
        }
    }
}

/**
 * Interleaves Wikipedia and news hits so a short result limit does not drop one
 * source entirely. Order is wiki, news, wiki, news… and duplicates are removed.
 */
internal fun mergeSearchResults(
    wiki: List<WebSearchResult>,
    news: List<WebSearchResult>,
    limit: Int
): List<WebSearchResult> {
    val merged = LinkedHashMap<String, WebSearchResult>()
    val rounds = maxOf(wiki.size, news.size)
    for (index in 0 until rounds) {
        wiki.getOrNull(index)?.let { merged.putIfAbsent(it.url, it) }
        news.getOrNull(index)?.let { merged.putIfAbsent(it.url, it) }
    }
    return merged.values
        .filter { it.title.isNotBlank() && it.url.startsWith("https://") }
        .take(limit)
}

private val QUERY_STOP_WORDS = setOf(
    "the", "and", "for", "with", "about", "from", "that", "this", "what", "when",
    "where", "which", "who", "how", "why", "latest", "news", "today", "current",
    "recent", "update", "updates", "tell", "give", "show", "search", "find",
    "please", "does", "did", "was", "were", "are", "is", "has", "have", "had"
)

/** Meaningful lowercase tokens used to check whether a result matches a query. */
internal fun searchTokens(text: String): Set<String> =
    Regex("[a-z0-9]+").findAll(text.lowercase())
        .map { it.value }
        .filter { it.length >= 3 && it !in QUERY_STOP_WORDS }
        .toSet()

/**
 * Drops news items whose title or snippet shares no meaningful token with the
 * query. Falls back to the unfiltered list when fewer than two items match, so
 * a phrasing mismatch cannot empty the news side of a search.
 */
internal fun filterRelevantNews(
    query: String,
    results: List<WebSearchResult>
): List<WebSearchResult> {
    val wanted = searchTokens(query)
    if (wanted.isEmpty()) return results
    val matched = results.filter { result ->
        searchTokens("${result.title} ${result.snippet}").any { it in wanted }
    }
    return if (matched.size >= 2) matched else results
}

internal fun parseWikipediaSearch(body: String): List<WebSearchResult> {
    val root = runCatching {
        Json.parseToJsonElement(body).jsonObject
    }.getOrNull() ?: return emptyList()
    return root["query"]
        ?.jsonObject
        ?.get("search")
        ?.jsonArray
        ?.mapNotNull { element ->
            val item = element.jsonObject
            val title = item["title"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            WebSearchResult(
                title = title,
                url = wikipediaUrl(title),
                snippet = stripHtml(item["snippet"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    .trim()
                    .take(320),
                source = "Wikipedia"
            )
        }
        .orEmpty()
}

internal fun parseGoogleNewsRss(body: String): List<WebSearchResult> {
    val document = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        factory.newDocumentBuilder().parse(InputSource(StringReader(body)))
    }.getOrNull() ?: return emptyList()

    val items = document.getElementsByTagName("item")
    return buildList {
        for (index in 0 until items.length) {
            val item = items.item(index) as? Element ?: continue
            val rawTitle = item.text("title")
            val link = item.text("link")
            if (rawTitle.isBlank() || !link.startsWith("https://")) continue
            val (title, source) = splitNewsHeadline(rawTitle)
            add(
                WebSearchResult(
                    title = title,
                    url = link,
                    snippet = listOf(source, item.text("pubDate"))
                        .filter { it.isNotBlank() }
                        .joinToString(" · "),
                    source = "Google News"
                )
            )
        }
    }
}

internal fun stripHtml(input: String): String {
    val withoutTags = input.replace(Regex("<[^>]*>"), " ")
    val decoded = decodeEntities(withoutTags)
    return decoded.replace(Regex("\\s+"), " ").trim()
}

private fun decodeEntities(input: String): String {
    var value = input
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&nbsp;", " ")
    value = Regex("&#(x?)([0-9a-fA-F]+);").replace(value) { match ->
        val hex = match.groupValues[1].isNotEmpty()
        val code = match.groupValues[2].toIntOrNull(if (hex) 16 else 10)
        code?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) } ?: match.value
    }
    return value
}

private fun splitNewsHeadline(raw: String): Pair<String, String> {
    val index = raw.lastIndexOf(" - ")
    if (index <= 0) return raw.trim() to "Google News"
    return raw.substring(0, index).trim() to raw.substring(index + 3).trim()
}

private fun wikipediaUrl(title: String): String {
    val encoded = URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8.name())
        .replace("+", "%20")
    return "https://en.wikipedia.org/wiki/$encoded"
}

private fun Element.text(tag: String): String =
    getElementsByTagName(tag).item(0)?.textContent?.trim().orEmpty()
