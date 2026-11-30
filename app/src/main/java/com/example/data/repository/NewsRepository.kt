package com.example.data.repository

import android.util.Log
import com.example.model.NewsArticle
import com.example.model.NewsCategory
import com.example.model.NewsFeedSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.max

data class NewsFetchResult(
    val articles: List<NewsArticle>,
    val fetchedAtMillis: Long,
    val failedSourceCount: Int
)

class NewsRepository(
    private val httpClient: OkHttpClient = defaultNewsHttpClient(),
    private val feeds: List<NewsFeedSource> = DEFAULT_FEEDS
) {
    private val cacheMutex = Mutex()
    private var cachedArticles: List<NewsArticle> = emptyList()
    private var cachedAtMillis: Long = 0L
    private val fullArticleCache = HashMap<String, String>()

    suspend fun getLatestNews(forceRefresh: Boolean = false): Result<NewsFetchResult> {
        val now = System.currentTimeMillis()
        if (!forceRefresh) {
            cacheMutex.withLock {
                if (cachedArticles.isNotEmpty() && now - cachedAtMillis < CACHE_TTL_MS) {
                    return Result.success(
                        NewsFetchResult(
                            articles = cachedArticles,
                            fetchedAtMillis = cachedAtMillis,
                            failedSourceCount = 0
                        )
                    )
                }
            }
        }

        return withContext(Dispatchers.IO) {
            var failures = 0
            val fetchedBatches = coroutineScope {
                feeds.map { source ->
                    async {
                        runCatching { fetchSingleFeed(source) }
                            .onFailure { err ->
                                if (err is CancellationException) throw err
                                failures += 1
                                Log.w(TAG, "Failed to load news feed ${source.id}: ${err.message}")
                            }
                            .getOrNull()
                    }
                }.awaitAll()
            }

            val allArticles = fetchedBatches
                .filterNotNull()
                .flatten()

            if (allArticles.isEmpty()) {
                val fallback = cacheMutex.withLock { cachedArticles to cachedAtMillis }
                if (fallback.first.isNotEmpty()) {
                    return@withContext Result.success(
                        NewsFetchResult(
                            articles = fallback.first,
                            fetchedAtMillis = fallback.second,
                            failedSourceCount = failures
                        )
                    )
                }
                return@withContext Result.failure(
                    IllegalStateException("Unable to load live news right now. Check your internet connection and tap Retry.")
                )
            }

            val merged = deduplicateAndSort(allArticles)
            val stamp = System.currentTimeMillis()
            cacheMutex.withLock {
                cachedArticles = merged
                cachedAtMillis = stamp
            }
            Result.success(
                NewsFetchResult(
                    articles = merged,
                    fetchedAtMillis = stamp,
                    failedSourceCount = failures
                )
            )
        }
    }

    suspend fun loadFullArticleText(article: NewsArticle): Result<String> {
        if (article.hasEmbeddedFullText) {
            return Result.success(article.fullText)
        }

        cacheMutex.withLock {
            fullArticleCache[article.id]?.let { cached ->
                return Result.success(cached)
            }
        }

        return withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(article.link)
                    .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36")
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .build()

                val html = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("HTTP ${response.code}")
                    }
                    response.body?.string().orEmpty()
                }

                val extracted = ArticleHtmlExtractor.extractFromWebPage(html)
                val bestText = when {
                    extracted.length > article.fullText.length + 40 -> extracted
                    article.fullText.isNotBlank() -> article.fullText
                    extracted.isNotBlank() -> extracted
                    else -> article.summary
                }

                if (bestText.isNotBlank()) {
                    cacheMutex.withLock {
                        fullArticleCache[article.id] = bestText
                    }
                }
                bestText
            }.recoverCatching { err ->
                if (err is CancellationException) throw err
                Log.w(TAG, "Full article fetch fallback for ${article.link}: ${err.message}")
                article.fullText.ifBlank { article.summary }.ifBlank { throw err }
            }
        }
    }

    private fun fetchSingleFeed(source: NewsFeedSource): List<NewsArticle> {
        val request = Request.Builder()
            .url(source.url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) SilverScreenNews/1.0")
            .header("Accept", "application/rss+xml, application/xml, text/xml;q=0.9, */*;q=0.8")
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("HTTP ${response.code}")
            }
            val xml = response.body?.string().orEmpty()
            if (xml.isBlank()) return emptyList()
            return NewsRssParser.parse(xml, source)
        }
    }

    companion object {
        private const val TAG = "NewsRepository"
        private const val CACHE_TTL_MS = 5 * 60 * 1000L

        val DEFAULT_FEEDS: List<NewsFeedSource> = listOf(
            NewsFeedSource(
                id = "independent_ug",
                name = "The Independent UG",
                url = "https://www.independent.co.ug/feed/",
                category = NewsCategory.UGANDA,
                isUgandaFocus = true
            ),
            NewsFeedSource(
                id = "softpower_ug",
                name = "SoftPower News",
                url = "https://softpower.ug/feed/",
                category = NewsCategory.UGANDA,
                isUgandaFocus = true
            ),
            NewsFeedSource(
                id = "nile_post_ug",
                name = "Nile Post",
                url = "https://nilepost.co.ug/feed",
                category = NewsCategory.UGANDA,
                isUgandaFocus = true
            ),
            NewsFeedSource(
                id = "observer_ug",
                name = "The Observer UG",
                url = "https://observer.ug/feed/",
                category = NewsCategory.UGANDA,
                isUgandaFocus = true
            ),
            NewsFeedSource(
                id = "kawowo_sports_ug",
                name = "Kawowo Sports",
                url = "https://kawowo.com/feed/",
                category = NewsCategory.SPORTS,
                isUgandaFocus = true
            ),
            NewsFeedSource(
                id = "bbc_africa",
                name = "BBC Africa",
                url = "https://feeds.bbci.co.uk/news/world/africa/rss.xml",
                category = NewsCategory.WORLD,
                isUgandaFocus = false
            ),
            NewsFeedSource(
                id = "bbc_world",
                name = "BBC World",
                url = "https://feeds.bbci.co.uk/news/world/rss.xml",
                category = NewsCategory.WORLD,
                isUgandaFocus = false
            ),
            NewsFeedSource(
                id = "aljazeera_world",
                name = "Al Jazeera",
                url = "https://www.aljazeera.com/xml/rss/all.xml",
                category = NewsCategory.WORLD,
                isUgandaFocus = false
            ),
            NewsFeedSource(
                id = "bbc_entertainment",
                name = "BBC Entertainment",
                url = "https://feeds.bbci.co.uk/news/entertainment_and_arts/rss.xml",
                category = NewsCategory.ENTERTAINMENT,
                isUgandaFocus = false
            ),
            NewsFeedSource(
                id = "bbc_business",
                name = "BBC Business",
                url = "https://feeds.bbci.co.uk/news/business/rss.xml",
                category = NewsCategory.BUSINESS,
                isUgandaFocus = false
            )
        )

        fun defaultNewsHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        fun deduplicateAndSort(articles: List<NewsArticle>): List<NewsArticle> {
            val seenLinks = HashSet<String>(articles.size)
            val seenTitles = HashSet<String>(articles.size)
            return articles
                .sortedWith(
                    compareByDescending<NewsArticle> { it.publishedAtMillis }
                        .thenByDescending { it.isUgandaFocus }
                )
                .filter { article ->
                    val linkKey = article.link.trim().lowercase(Locale.US)
                    val titleKey = article.title
                        .lowercase(Locale.US)
                        .replace(NON_ALNUM_REGEX, " ")
                        .trim()
                    if (linkKey.isBlank() || titleKey.isBlank()) return@filter false
                    val isNewLink = seenLinks.add(linkKey)
                    val isNewTitle = seenTitles.add(titleKey)
                    isNewLink && isNewTitle
                }
        }

        fun formatRelativeTime(publishedAtMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
            if (publishedAtMillis <= 0L) return "Today"
            val diff = max(0L, nowMillis - publishedAtMillis)
            val minutes = diff / 60_000L
            val hours = diff / 3_600_000L
            val days = diff / 86_400_000L
            return when {
                minutes < 2L -> "Just now"
                minutes < 60L -> "${minutes}m ago"
                hours < 24L -> "${hours}h ago"
                days == 1L -> "Yesterday"
                days < 7L -> "${days}d ago"
                else -> synchronized(DISPLAY_DATE_FORMAT) {
                    DISPLAY_DATE_FORMAT.format(publishedAtMillis)
                }
            }
        }

        private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")
        private val DISPLAY_DATE_FORMAT = SimpleDateFormat("MMM d", Locale.US)
    }
}

object ArticleHtmlExtractor {
    private val SCRIPT_NOISE_REGEX = Regex("<script(?![^>]*application/ld\\+json)[^>]*>.*?</script>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val STYLE_NOISE_REGEX = Regex("<(style|noscript|svg|nav|header|footer|aside|form|figure|figcaption|iframe)[^>]*>.*?</\\1>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val ARTICLE_TAG_REGEX = Regex("<article[^>]*>(.*?)</article>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val MAIN_TAG_REGEX = Regex("<main[^>]*>(.*?)</main>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val WYSIWYG_DIV_REGEX = Regex("""<div[^>]*class=["'][^"']*\bwysiwyg\b[^"']*["'][^>]*>(.*?)</div>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val P_TAG_REGEX = Regex("<p[^>]*>(.*?)</p>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val BLOCK_BREAK_REGEX = Regex("</(p|div|h[1-6]|li|blockquote|section|tr)>|<br\\s*/?>", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("<[^>]*>")
    private val WHITESPACE_REGEX = Regex("[ \\t\\x0B\\f\\r]+")
    private val MULTI_NEWLINE_REGEX = Regex("\\n{2,}")
    private val NUMERIC_ENTITY_REGEX = Regex("&#(\\d+);")
    private val HEX_ENTITY_REGEX = Regex("&#x([0-9a-fA-F]+);")
    private val JSON_LD_BODY_REGEX = Regex(""""articleBody"\s*:\s*"((?:\\.|[^"\\])*)"""")
    private val WP_APPEARED_FIRST_REGEX = Regex("""The post .+ appeared first on .+\.?$""", RegexOption.IGNORE_CASE)

    fun extractParagraphsFromRssHtml(rawHtml: String): String {
        if (rawHtml.isBlank()) return ""
        var working = unescapeHtmlEntities(rawHtml)
        working = SCRIPT_NOISE_REGEX.replace(working, " ")
        working = STYLE_NOISE_REGEX.replace(working, " ")
        working = BLOCK_BREAK_REGEX.replace(working, "\n\n")
        working = HTML_TAG_REGEX.replace(working, " ")
        working = unescapeHtmlEntities(working)

        val paragraphs = cleanAndFilterParagraphs(working.split(MULTI_NEWLINE_REGEX))
        return paragraphs.joinToString("\n\n")
    }

    fun extractFromWebPage(html: String): String {
        if (html.isBlank()) return ""

        // 1. Prefer structured JSON-LD articleBody when available and substantial
        val ldBodyMatch = JSON_LD_BODY_REGEX.find(html)
        val ldBody = ldBodyMatch?.groupValues?.getOrNull(1)?.let { decodeJsonString(it) }.orEmpty()
        val cleanedLdParagraphs = cleanAndFilterParagraphs(
            ldBody.replace("\r\n", "\n").split(Regex("\\n+"))
        )

        // 2. Also inspect HTML body (<div class="wysiwyg"> / <article> / <main>)
        var strippedHtml = SCRIPT_NOISE_REGEX.replace(html, " ")
        strippedHtml = STYLE_NOISE_REGEX.replace(strippedHtml, " ")

        val container = WYSIWYG_DIV_REGEX.find(strippedHtml)?.groupValues?.getOrNull(1)
            ?: ARTICLE_TAG_REGEX.find(strippedHtml)?.groupValues?.getOrNull(1)
            ?: MAIN_TAG_REGEX.find(strippedHtml)?.groupValues?.getOrNull(1)
            ?: strippedHtml

        val rawParagraphs = P_TAG_REGEX.findAll(container)
            .map { match ->
                val text = HTML_TAG_REGEX.replace(match.groupValues[1], " ")
                unescapeHtmlEntities(text)
            }
            .toList()

        val htmlParagraphs = cleanAndFilterParagraphs(rawParagraphs)
            .filter { it.length >= 35 }

        val htmlJoined = htmlParagraphs.joinToString("\n\n")
        val ldJoined = cleanedLdParagraphs.joinToString("\n\n")

        return when {
            htmlParagraphs.size >= 3 && htmlJoined.length >= ldJoined.length -> htmlJoined
            ldParagraphsHasRichText(cleanedLdParagraphs) -> ldJoined
            htmlJoined.isNotBlank() -> htmlJoined
            else -> ldJoined
        }
    }

    private fun ldParagraphsHasRichText(paragraphs: List<String>): Boolean {
        val totalLen = paragraphs.sumOf { it.length }
        return paragraphs.isNotEmpty() && totalLen >= 220
    }

    private fun cleanAndFilterParagraphs(rawParagraphs: List<String>): List<String> {
        val seen = HashSet<String>()
        val result = ArrayList<String>(rawParagraphs.size)
        for (raw in rawParagraphs) {
            val normalized = WHITESPACE_REGEX.replace(raw.replace('\n', ' '), " ").trim()
            if (normalized.isBlank()) continue
            if (isBoilerplateLine(normalized)) continue
            if (seen.add(normalized)) {
                result += normalized
            }
        }
        return result
    }

    private fun isBoilerplateLine(line: String): Boolean {
        val lower = line.lowercase(Locale.US)
        if (WP_APPEARED_FIRST_REGEX.containsMatchIn(line)) return true
        return lower.startsWith("image source,") ||
            lower.startsWith("image caption,") ||
            lower.startsWith("skip to content") ||
            lower.startsWith("show navigation menu") ||
            lower.startsWith("add al jazeera on google") ||
            lower.startsWith("follow us on ") ||
            lower.startsWith("share on ") ||
            lower == "advertisement" ||
            lower == "sign up" ||
            lower == "related topics" ||
            lower == "more on this story"
    }

    private fun decodeJsonString(encoded: String): String {
        val unescaped = encoded
            .replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\t", " ")
            .replace("\\\"", "\"")
            .replace("\\/", "/")
            .replace("\\\\", "\\")
        return unescapeHtmlEntities(HTML_TAG_REGEX.replace(unescaped, " "))
    }

    fun unescapeHtmlEntities(input: String): String {
        var result = input
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#039;", "'")
            .replace("&apos;", "'")
            .replace("&nbsp;", " ")
            .replace("&rsquo;", "’")
            .replace("&lsquo;", "‘")
            .replace("&rdquo;", "”")
            .replace("&ldquo;", "“")
            .replace("&ndash;", "–")
            .replace("&mdash;", "—")
            .replace("&hellip;", "…")
        result = NUMERIC_ENTITY_REGEX.replace(result) { m ->
            m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
        }
        result = HEX_ENTITY_REGEX.replace(result) { m ->
            m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
        }
        return result
    }
}

object NewsRssParser {

    private val IMG_SRC_REGEX = Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val HTML_TAG_REGEX = Regex("<[^>]*>")
    private val WHITESPACE_REGEX = Regex("\\s+")

    private val DATE_PATTERNS = listOf(
        "EEE, dd MMM yyyy HH:mm:ss Z",
        "EEE, dd MMM yyyy HH:mm:ss zzz",
        "EEE, d MMM yyyy HH:mm:ss Z",
        "EEE, d MMM yyyy HH:mm:ss zzz",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd HH:mm:ss"
    )

    fun parse(xml: String, source: NewsFeedSource): List<NewsArticle> {
        val trimmedXml = xml.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (trimmedXml.isBlank()) return emptyList()

        val doc = runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                isCoalescing = true
                isIgnoringComments = true
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            factory.newDocumentBuilder().parse(InputSource(StringReader(trimmedXml)))
        }.getOrNull() ?: return emptyList()
        val itemNodes = doc.getElementsByTagName("item")
        val entryNodes = if (itemNodes.length == 0) doc.getElementsByTagName("entry") else null
        val nodes = entryNodes ?: itemNodes
        val isAtom = entryNodes != null

        val results = mutableListOf<NewsArticle>()
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as? Element ?: continue

            var title = ""
            var link = ""
            var description = ""
            var contentEncoded = ""
            var pubDate = ""
            var explicitSource = ""
            var imageUrl: String? = null

            val children = element.childNodes
            for (j in 0 until children.length) {
                val child = children.item(j)
                if (child.nodeType != Node.ELEMENT_NODE) continue
                val childEl = child as? Element ?: continue
                when (childEl.tagName.lowercase(Locale.US)) {
                    "title" -> if (title.isBlank()) title = childEl.textContent.orEmpty()
                    "link" -> {
                        val href = childEl.getAttribute("href").trim()
                        val rel = childEl.getAttribute("rel").trim()
                        val textLink = childEl.textContent.orEmpty().trim()
                        if (link.isBlank()) {
                            link = when {
                                isAtom && href.isNotBlank() && (rel.isBlank() || rel == "alternate") -> href
                                href.isNotBlank() && rel == "alternate" -> href
                                textLink.isNotBlank() -> textLink
                                href.isNotBlank() -> href
                                else -> ""
                            }
                        }
                    }
                    "description", "summary" -> {
                        if (description.isBlank()) description = childEl.textContent.orEmpty()
                    }
                    "content:encoded", "content" -> {
                        if (contentEncoded.isBlank()) contentEncoded = childEl.textContent.orEmpty()
                    }
                    "pubdate", "published", "updated", "dc:date" -> {
                        if (pubDate.isBlank()) pubDate = childEl.textContent.orEmpty()
                    }
                    "source" -> {
                        val text = childEl.textContent.orEmpty().trim()
                        if (text.isNotBlank()) explicitSource = text
                    }
                    "media:thumbnail", "media:content" -> {
                        val mediaUrl = childEl.getAttribute("url").trim()
                        val medium = childEl.getAttribute("medium").trim().lowercase(Locale.US)
                        if (mediaUrl.isNotBlank() &&
                            imageUrl == null &&
                            (medium.isBlank() || medium == "image") &&
                            isHttpUrl(mediaUrl)
                        ) {
                            imageUrl = mediaUrl
                        }
                    }
                    "enclosure" -> {
                        val encUrl = childEl.getAttribute("url").trim()
                        val encType = childEl.getAttribute("type").trim().lowercase(Locale.US)
                        if (encUrl.isNotBlank() &&
                            imageUrl == null &&
                            (encType.isBlank() || encType.startsWith("image/")) &&
                            isHttpUrl(encUrl)
                        ) {
                            imageUrl = encUrl
                        }
                    }
                }
            }

            val cleanedLink = link.trim()
            val rawTitle = decodeAndCleanText(title)
            val resolvedSource = explicitSource.ifBlank { source.name }
            val cleanedTitle = stripTrailingSource(rawTitle, resolvedSource)
            val rawHtmlBody = contentEncoded.ifBlank { description }
            val resolvedImage = imageUrl ?: extractFirstImageUrl(rawHtmlBody)
            val fullText = buildFullText(description, contentEncoded, source.id)
            val cleanedSummary = buildSummary(description, fullText, source.id)

            if (cleanedTitle.isNotBlank() && isHttpUrl(cleanedLink)) {
                val isUganda = source.isUgandaFocus ||
                    cleanedTitle.contains("uganda", ignoreCase = true) ||
                    cleanedTitle.contains("kampala", ignoreCase = true) ||
                    fullText.contains("uganda", ignoreCase = true)

                results += NewsArticle(
                    id = stableId(cleanedLink, cleanedTitle),
                    title = cleanedTitle,
                    summary = cleanedSummary,
                    fullText = fullText,
                    link = cleanedLink,
                    sourceName = resolvedSource,
                    imageUrl = resolvedImage,
                    publishedAtMillis = parseDateMillis(pubDate),
                    category = source.category,
                    isUgandaFocus = isUganda
                )
            }
        }
        return results
    }

    fun parseDateMillis(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return 0L
        for (pattern in DATE_PATTERNS) {
            runCatching {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = true
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                sdf.parse(trimmed)?.time
            }.getOrNull()?.let { return it }
        }
        return 0L
    }

    private fun stripTrailingSource(title: String, sourceName: String): String {
        if (sourceName.isBlank()) return title
        val suffix = " - $sourceName"
        return if (title.endsWith(suffix, ignoreCase = true) && title.length > suffix.length + 10) {
            title.dropLast(suffix.length).trim()
        } else {
            title
        }
    }

    private fun buildFullText(description: String, contentEncoded: String, sourceId: String): String {
        if (sourceId.startsWith("google_news")) return ""
        val richEncoded = ArticleHtmlExtractor.extractParagraphsFromRssHtml(contentEncoded)
        val richDesc = ArticleHtmlExtractor.extractParagraphsFromRssHtml(description)
        return if (richEncoded.length >= richDesc.length) richEncoded else richDesc
    }

    private fun buildSummary(description: String, fullText: String, sourceId: String): String {
        if (sourceId.startsWith("google_news")) return ""
        val primary = ArticleHtmlExtractor.extractParagraphsFromRssHtml(description)
            .replace("\n\n", " ")
            .ifBlank { fullText.replace("\n\n", " ") }
        return if (primary.length > 210) {
            primary.take(207).trimEnd() + "…"
        } else {
            primary
        }
    }

    private fun extractFirstImageUrl(html: String): String? {
        if (html.isBlank()) return null
        val match = IMG_SRC_REGEX.find(html) ?: return null
        val url = match.groupValues.getOrNull(1)?.trim().orEmpty()
        return url.takeIf { isHttpUrl(it) }
    }

    fun decodeAndCleanText(raw: String): String {
        if (raw.isBlank()) return ""
        val unescaped = ArticleHtmlExtractor.unescapeHtmlEntities(raw)
        val stripped = HTML_TAG_REGEX.replace(unescaped, " ")
        return WHITESPACE_REGEX.replace(ArticleHtmlExtractor.unescapeHtmlEntities(stripped), " ").trim()
    }

    private fun isHttpUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    private fun stableId(link: String, title: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$link|$title".toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
