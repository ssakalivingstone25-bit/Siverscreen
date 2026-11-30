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
                    val el = node as? Element ?: continue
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
                                val gkEl = gk as? Element ?: continue
                                if (gkEl.tagName.lowercase(Locale.US).endsWith("thumbnail")) {
                                    val u = ensureHttps(gkEl.getAttribute("url"))
                                    if (u.isNotBlank() && thumbUrl.isBlank()) thumbUrl = u
                                }
                            }
                        }
                    }
                }

                if (title.isBlank() || (videoId.isBlank() && pageUrl.isBlank())) continue
                if (isShortsUrlOrTitle(pageUrl, title)) continue
                if (!isLegalMajorFootballHighlight(title, pageUrl)) continue

                val resolvedVideoId = videoId.ifBlank { extractYouTubeVideoIdFromUrl(pageUrl).orEmpty() }
                if (resolvedVideoId.isBlank()) continue
                if (!resolvedVideoId.all { it.isLetterOrDigit() || it == '-' || it == '_' }) continue

                if (thumbUrl.isBlank()) {
                    thumbUrl = "https://i.ytimg.com/vi/$resolvedVideoId/hqdefault.jpg"
                }
                val finalPageUrl = pageUrl.ifBlank { "https://www.youtube.com/watch?v=$resolvedVideoId" }
                val embedUrl = "https://www.youtube.com/embed/$resolvedVideoId?autoplay=1&rel=0"

                results.add(
                    FootballHighlight(
                        id = "yt_$resolvedVideoId",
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

    fun isShortsUrlOrTitle(url: String, title: String): Boolean {
        val urlLower = url.lowercase(Locale.US)
        if (urlLower.contains("/shorts/")) return true
        val titleLower = title.lowercase(Locale.US)
        return titleLower.contains("#short") ||
            titleLower.contains("#shorts") ||
            titleLower.contains("[shorts]") ||
            titleLower.contains("(shorts)") ||
            Regex("""\bshorts\b""").containsMatchIn(titleLower)
    }

    fun isLegalMajorFootballHighlight(title: String, pageUrl: String): Boolean {
        if (isShortsUrlOrTitle(pageUrl, title)) return false
        val lower = title.lowercase(Locale.US)

        // Exclude non-football sports from multi-sport broadcasters
        val nonFootballKeywords = listOf(
            "cricket", "t20", "odi", "ashes", "innings", "wicket",
            "rugby", "harlequins", "saracens", "bristol bears", "leicester tigers",
            "motogp", "sprint race", "grand prix", "formula 1", "qatar gp", "portugal gp",
            "ufc", "boxing", "tennis", "golf", "nba", "nfl", "darts", "snooker",
            "esports", "eserie", "ea fc", "efootball"
        )
        if (nonFootballKeywords.any { lower.contains(it) }) return false

        // Exclude press conferences, challenges, podcasts, interviews, previews, youth scrimmages
        val nonHighlightKeywords = listOf(
            "press conference", "presser", "rueda de prensa",
            "training", "smile challenge", "challenge", "quiz", "podcast",
            "fantasy", "fpl", "interview", "behind the scenes", "inside view",
            "tunnel cam", "mic'd up", "watchalong", "comms cam", "reaction", "reacts",
            "post-match analysis", "pre-match", "half-time", "half time",
            "matchday live", "gardening", "unseen", "hard at work", "rates his",
            "all access", "u18", "u19", "u21", "u23", "primavera",
            "years since", "classic highlights", "munoz update", "goals from kick-off"
        )
        if (nonHighlightKeywords.any { lower.contains(it) }) return false

        // Require positive football match highlight signal
        val hasHighlightWord = lower.contains("highlight") ||
            lower.contains("extended") ||
            lower.contains("all the action") ||
            lower.contains("every champions league goal") ||
            lower.contains("resumen") ||
            lower.contains("sintesi")
        val hasScoreline = Regex("""\b\d+\s*[-–:]\s*\d+\b""").containsMatchIn(lower)
        return hasHighlightWord || hasScoreline
    }

    fun matchesFilter(highlight: FootballHighlight, filter: HighlightFilter): Boolean {
        if (filter == HighlightFilter.ALL) return true
        val hay = "${highlight.competition} ${highlight.title} ${highlight.sourceName}".lowercase(Locale.US)
        return when (filter) {
            HighlightFilter.ALL -> true
            HighlightFilter.PREMIER_LEAGUE ->
                hay.contains("premier league") || hay.contains("england") || hay.contains("epl") ||
                    hay.contains("efl") || hay.contains("sky sports") ||
                    hay.contains("arsenal") || hay.contains("chelsea") ||
                    hay.contains("liverpool") || hay.contains("man city") ||
                    hay.contains("manchester") || hay.contains("aston villa") ||
                    hay.contains("tottenham") || hay.contains("newcastle")
            HighlightFilter.LA_LIGA ->
                hay.contains("la liga") || hay.contains("laliga") || hay.contains("spain") ||
                    hay.contains("real madrid") || hay.contains("barcelona") || hay.contains("atlético") ||
                    hay.contains("atletico")
            HighlightFilter.UCL_EURO ->
                hay.contains("champions league") || hay.contains("europa") || hay.contains("uefa") ||
                    hay.contains("ucl") || hay.contains("conference league")
            HighlightFilter.SERIE_A_BUNDESLIGA ->
                hay.contains("serie a") || hay.contains("italy") || hay.contains("bundesliga") ||
                    hay.contains("germany") || hay.contains("juventus") || hay.contains("milan") ||
                    hay.contains("inter") || hay.contains("bayern") || hay.contains("dortmund")
        }
    }

    fun extractYouTubeVideoId(highlight: FootballHighlight): String? {
        if (highlight.id.startsWith("yt_")) {
            val cand = highlight.id.removePrefix("yt_").trim()
            if (cand.length in 10..15 && cand.all { it.isLetterOrDigit() || it == '-' || it == '_' }) {
                return cand
            }
        }
        val fromEmbed = extractYouTubeVideoIdFromUrl(highlight.embedUrl)
        if (!fromEmbed.isNullOrBlank()) return fromEmbed

        val fromPage = extractYouTubeVideoIdFromUrl(highlight.videoPageUrl)
        if (!fromPage.isNullOrBlank()) return fromPage

        val fromHtml = Regex("""(?:embed/|v=)([a-zA-Z0-9_-]{11})""").find(highlight.embedHtml)?.groupValues?.get(1)
        if (!fromHtml.isNullOrBlank()) return fromHtml

        return null
    }

    fun extractYouTubeVideoIdFromUrl(url: String): String? {
        if (url.isBlank()) return null
        val embedMatch = Regex("""embed/([a-zA-Z0-9_-]{11})""").find(url)?.groupValues?.get(1)
        if (!embedMatch.isNullOrBlank()) return embedMatch

        val watchMatch = Regex("""[?&]v=([a-zA-Z0-9_-]{11})""").find(url)?.groupValues?.get(1)
        if (!watchMatch.isNullOrBlank()) return watchMatch

        val shortMatch = Regex("""youtu\.be/([a-zA-Z0-9_-]{11})""").find(url)?.groupValues?.get(1)
        if (!shortMatch.isNullOrBlank()) return shortMatch

        return null
    }

    fun buildEmbedHtml(highlight: FootballHighlight): String {
        val ytVideoId = extractYouTubeVideoId(highlight)
        return if (!ytVideoId.isNullOrBlank()) {
            """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
              <meta name="referrer" content="strict-origin-when-cross-origin"/>
              <style>
                * { margin:0; padding:0; box-sizing:border-box; }
                html, body {
                  width:100%;
                  height:100%;
                  background:transparent;
                  overflow:hidden;
                  user-select:none;
                  -webkit-user-select:none;
                }
                .video-container {
                  position:relative;
                  width:100%;
                  height:100%;
                  background:transparent;
                  overflow:hidden;
                }
                iframe {
                  position:absolute;
                  top:0;
                  left:0;
                  width:100%;
                  height:100%;
                  border:0;
                  display:block;
                  pointer-events:none;
                }
              </style>
            </head>
            <body>
              <div class="video-container">
                <iframe
                  id="yt_player_frame"
                  src="https://www.youtube-nocookie.com/embed/$ytVideoId?autoplay=1&playsinline=1&enablejsapi=1&origin=https://localhost&rel=0&modestbranding=1&controls=0&fs=0&iv_load_policy=3&disablekb=1"
                  referrerpolicy="strict-origin-when-cross-origin"
                  allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share"
                  allowfullscreen>
                </iframe>
              </div>
              <script>
                (function() {
                  var bridge = window.SilverScreenBridge;
                  var frame = document.getElementById('yt_player_frame');
                  var acked = false;
                  var lastState = -999;
                  var knownDuration = 0;

                  function sendListening() {
                    try {
                      if (frame && frame.contentWindow) {
                        frame.contentWindow.postMessage(JSON.stringify({ event: 'listening', id: 1, channel: 'widget' }), '*');
                      }
                    } catch (e) {}
                  }

                  function sendCommand(func, args) {
                    try {
                      if (frame && frame.contentWindow) {
                        frame.contentWindow.postMessage(JSON.stringify({
                          event: 'command',
                          func: func,
                          args: args || []
                        }), '*');
                      }
                    } catch (e) {}
                  }

                  window.silverscreenPlay = function() {
                    sendCommand('playVideo');
                  };
                  window.silverscreenPause = function() {
                    sendCommand('pauseVideo');
                  };
                  window.silverscreenSeek = function(seconds) {
                    sendCommand('seekTo', [seconds, true]);
                  };
                  window.silverscreenMute = function(isMuted) {
                    sendCommand(isMuted ? 'mute' : 'unMute');
                  };

                  window.addEventListener('message', function(ev) {
                    try {
                      if (!ev || !ev.data) return;
                      var data = typeof ev.data === 'string' ? JSON.parse(ev.data) : ev.data;
                      if (!data) return;
                      if (data.event === 'onReady') {
                        acked = true;
                        if (bridge && bridge.onPlayerReady) bridge.onPlayerReady();
                      } else if (data.event === 'infoDelivery' && data.info) {
                        acked = true;
                        var info = data.info;
                        if (typeof info.duration === 'number' && info.duration > 0) {
                          knownDuration = info.duration;
                        }
                        if (typeof info.currentTime === 'number') {
                          if (bridge && bridge.onTimeUpdate) {
                            bridge.onTimeUpdate(info.currentTime, knownDuration || info.duration || 0);
                          }
                        }
                        if (typeof info.playerState === 'number' && info.playerState !== lastState) {
                          lastState = info.playerState;
                          if (bridge && bridge.onPlayerStateChange) bridge.onPlayerStateChange(lastState);
                        }
                      } else if (data.event === 'onStateChange' && typeof data.info === 'number') {
                        acked = true;
                        lastState = data.info;
                        if (bridge && bridge.onPlayerStateChange) bridge.onPlayerStateChange(lastState);
                      } else if (data.event === 'onError') {
                        acked = true;
                        var code = typeof data.info === 'number' ? data.info : -1;
                        if (bridge && bridge.onPlayerError) bridge.onPlayerError(code);
                      }
                    } catch (e) {}
                  }, false);

                  if (frame) {
                    frame.addEventListener('load', function() {
                      if (bridge && bridge.onIframeLoaded) bridge.onIframeLoaded();
                      sendListening();
                    });
                  }

                  setInterval(function() {
                    if (lastState === 1) {
                      sendListening();
                    }
                  }, 500);

                  var tries = 0;
                  var timer = setInterval(function() {
                    if (acked || tries > 20) { clearInterval(timer); return; }
                    tries++;
                    sendListening();
                  }, 350);
                })();
              </script>
            </body>
            </html>
            """.trimIndent()
        } else if (highlight.embedUrl.isNotBlank()) {
            """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
              <style>
                * { margin:0; padding:0; box-sizing:border-box; }
                html, body { width:100%; height:100%; background:transparent; overflow:hidden; }
                iframe { border:0; width:100%; height:100%; display:block; }
              </style>
            </head>
            <body>
              <iframe id="ext_frame" src="${highlight.embedUrl}" allowfullscreen allow="autoplay; encrypted-media; picture-in-picture"></iframe>
              <script>
                window.silverscreenPlay = function() { var v = document.querySelector('video'); if (v) v.play(); };
                window.silverscreenPause = function() { var v = document.querySelector('video'); if (v) v.pause(); };
                window.silverscreenSeek = function(s) { var v = document.querySelector('video'); if (v) v.currentTime = s; };
                window.silverscreenMute = function(m) { var v = document.querySelector('video'); if (v) v.muted = m; };
              </script>
            </body>
            </html>
            """.trimIndent()
        } else if (highlight.embedHtml.isNotBlank()) {
            """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
              <style>
                * { margin:0; padding:0; box-sizing:border-box; }
                html, body { width:100%; height:100%; background:transparent; overflow:hidden; }
                iframe, div { width:100% !important; height:100% !important; }
              </style>
            </head>
            <body>
              ${highlight.embedHtml}
              <script>
                window.silverscreenPlay = function() { var v = document.querySelector('video'); if (v) v.play(); };
                window.silverscreenPause = function() { var v = document.querySelector('video'); if (v) v.pause(); };
                window.silverscreenSeek = function(s) { var v = document.querySelector('video'); if (v) v.currentTime = s; };
                window.silverscreenMute = function(m) { var v = document.querySelector('video'); if (v) v.muted = m; };
              </script>
            </body>
            </html>
            """.trimIndent()
        } else {
            ""
        }
    }

    fun deduplicateAndSort(items: List<FootballHighlight>): List<FootballHighlight> {
        val seenIds = HashSet<String>()
        val seenUrls = HashSet<String>()
        return items
            .filter { item ->
                val normTitle = item.title.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
                val urlKey = item.videoPageUrl.lowercase(Locale.US).ifBlank { normTitle }
                val idOk = item.id.isNotBlank() && seenIds.add(item.id)
                val urlOk = seenUrls.add(urlKey)
                idOk && urlOk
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
