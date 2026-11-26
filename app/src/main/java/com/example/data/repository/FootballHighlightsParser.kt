package com.example.data.repository

import com.example.model.FootballHighlight
import com.example.model.HighlightFilter
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import javax.xml.parsers.DocumentBuilderFactory

object FootballHighlightsParser {

    private val IFRAME_SRC_REGEX = Regex("""src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val DATE_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss+0000",
        "yyyy-MM-dd HH:mm:ss"
    )

    fun parseScoreBatJson(rawJson: String): List<FootballHighlight> {
        val parsed = runCatching { SimpleJsonParser.parse(rawJson) }.getOrNull()
        val array = SimpleJsonParser.asArray(parsed) ?: return emptyList()
        val results = ArrayList<FootballHighlight>(array.size)

        array.forEachIndexed { index, item ->
            val obj = SimpleJsonParser.asObject(item) ?: return@forEachIndexed
            val title = SimpleJsonParser.asString(obj["title"]).trim()
            if (title.isBlank()) return@forEachIndexed

            val pageUrl = ensureHttps(SimpleJsonParser.asString(obj["url"]))
            val thumbUrl = ensureHttps(SimpleJsonParser.asString(obj["thumbnail"]))
            val dateRaw = SimpleJsonParser.asString(obj["date"])
            val compName = SimpleJsonParser.asObject(obj["competition"])
                ?.let { SimpleJsonParser.asString(it["name"]).trim() }
                ?.ifBlank { "World Football" }
                ?: "World Football"

            val videos = SimpleJsonParser.asArray(obj["videos"]).orEmpty()
            var embedHtml = ""
            var embedUrl = ""
            for (videoItem in videos) {
                val videoObj = SimpleJsonParser.asObject(videoItem) ?: continue
                val html = SimpleJsonParser.asString(videoObj["embed"]).trim()
                if (html.isNotBlank()) {
                    val iframeUrl = IFRAME_SRC_REGEX.find(html)?.groupValues?.getOrNull(1).orEmpty()
                    val safeIframeUrl = ensureHttps(iframeUrl)
                    embedHtml = if (iframeUrl.isNotBlank() && safeIframeUrl.isNotBlank()) {
                        html.replace(iframeUrl, safeIframeUrl)
                    } else {
                        html
                    }
                    embedUrl = safeIframeUrl
                    break
                }
            }

            if (pageUrl.isBlank() && embedUrl.isBlank()) return@forEachIndexed
            val resolvedPageUrl = pageUrl.ifBlank { embedUrl }

            results.add(
                FootballHighlight(
                    id = "sb_${(title + compName + dateRaw).hashCode()}_$index",
                    title = title,
                    competition = compName,
                    thumbnailUrl = thumbUrl,
                    videoPageUrl = resolvedPageUrl,
                    embedUrl = embedUrl,
                    embedHtml = embedHtml,
                    publishedAtMillis = parseIsoDateMillis(dateRaw),
                    sourceName = "ScoreBat Matchday"
                )
            )
        }
        return results
    }

    fun parseYouTubeAtomXml(
        xml: String,
        competitionLabel: String,
        sourceName: String
    ): List<FootballHighlight> {
        val trimmed = xml.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (trimmed.isBlank()) return emptyList()

        return runCatching {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                isCoalescing = true
                isIgnoringComments = true
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            }
            val doc = factory.newDocumentBuilder().parse(InputSource(StringReader(trimmed)))
            val entries = doc.getElementsByTagName("entry")
            val results = ArrayList<FootballHighlight>(entries.length)

            for (i in 0 until entries.length) {
                val entry = entries.item(i) as? Element ?: continue
                var videoId = ""
                var title = ""
                var pageUrl = ""
                var published = ""
                var thumbUrl = ""

                val children = entry.childNodes
                for (j in 0 until children.length) {
                    val node = children.item(j)
                    if (node.nodeType != Node.ELEMENT_NODE) continue
                    val el = node as Element
                    when (el.tagName.lowercase(Locale.US)) {
                        "yt:videoid", "videoid" -> {
                            if (videoId.isBlank()) videoId = el.textContent.orEmpty().trim()
                        }
                        "title" -> {
                            if (title.isBlank()) title = el.textContent.orEmpty().trim()
                        }
                        "published", "updated" -> {
                            if (published.isBlank()) published = el.textContent.orEmpty().trim()
                        }
                        "link" -> {
                            val href = el.getAttribute("href").trim()
                            if (pageUrl.isBlank() && href.isNotBlank()) {
                                pageUrl = ensureHttps(href)
                            }
                        }
                        "media:group", "group" -> {
                            val groupKids = el.childNodes
                            for (k in 0 until groupKids.length) {
                                val gk = groupKids.item(k)
                                if (gk.nodeType != Node.ELEMENT_NODE) continue
                                val gkEl = gk as Element
                                if (gkEl.tagName.lowercase(Locale.US).endsWith("thumbnail")) {
                                    val u = ensureHttps(gkEl.getAttribute("url"))
                                    if (u.isNotBlank() && thumbUrl.isBlank()) thumbUrl = u
                                }
                            }
                        }
                    }
                }

                if (title.isBlank() || (videoId.isBlank() && pageUrl.isBlank())) continue
                if (thumbUrl.isBlank() && videoId.isNotBlank()) {
                    thumbUrl = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                }
                val finalPageUrl = pageUrl.ifBlank { "https://www.youtube.com/watch?v=$videoId" }
                val embedUrl = if (videoId.isNotBlank()) {
                    "https://www.youtube.com/embed/$videoId?autoplay=1&rel=0"
                } else {
                    ""
                }

                results.add(
                    FootballHighlight(
                        id = "yt_${videoId.ifBlank { title.hashCode().toString() }}",
                        title = title,
                        competition = competitionLabel,
                        thumbnailUrl = thumbUrl,
                        videoPageUrl = finalPageUrl,
                        embedUrl = embedUrl,
                        embedHtml = "",
                        publishedAtMillis = parseIsoDateMillis(published),
                        sourceName = sourceName
                    )
                )
            }
            results
        }.getOrDefault(emptyList())
    }

    fun matchesFilter(highlight: FootballHighlight, filter: HighlightFilter): Boolean {
        if (filter == HighlightFilter.ALL) return true
        val hay = "${highlight.competition} ${highlight.title} ${highlight.sourceName}".lowercase(Locale.US)
        return when (filter) {
            HighlightFilter.ALL -> true
            HighlightFilter.PREMIER_LEAGUE ->
                hay.contains("premier league") || hay.contains("england") || hay.contains("epl")
            HighlightFilter.LA_LIGA ->
                hay.contains("la liga") || hay.contains("laliga") || hay.contains("spain")
            HighlightFilter.UCL_EURO ->
                hay.contains("champions league") || hay.contains("europa") || hay.contains("uefa") || hay.contains("ucl")
            HighlightFilter.SERIE_A_BUNDESLIGA ->
                hay.contains("serie a") || hay.contains("italy") || hay.contains("bundesliga") || hay.contains("germany")
        }
    }

    fun deduplicateAndSort(items: List<FootballHighlight>): List<FootballHighlight> {
        val seenKeys = HashSet<String>()
        return items
            .filter { item ->
                val normTitle = item.title.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
                val key = item.videoPageUrl.lowercase(Locale.US).ifBlank { normTitle }
                seenKeys.add(key)
            }
            .sortedByDescending { it.publishedAtMillis }
    }

    private fun ensureHttps(raw: String): String {
        val trimmed = raw.trim()
        return when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.startsWith("//") -> "https:$trimmed"
            else -> ""
        }
    }

    private fun parseIsoDateMillis(raw: String): Long {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return 0L
        for (pattern in DATE_PATTERNS) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(trimmed)?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }
}
