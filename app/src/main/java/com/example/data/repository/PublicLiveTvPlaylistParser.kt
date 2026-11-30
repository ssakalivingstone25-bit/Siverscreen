package com.example.data.repository

import com.example.model.LiveNewsBroadcast
import java.security.MessageDigest
import java.util.Locale

object PublicLiveTvPlaylistParser {

    private val TVG_ID_REGEX = Regex("""tvg-id="([^"]*)"""", RegexOption.IGNORE_CASE)
    private val GROUP_TITLE_REGEX = Regex("""group-title="([^"]*)"""", RegexOption.IGNORE_CASE)
    private val RESOLUTION_TAG_REGEX = Regex("""\((\d{3,4}p)\)""", RegexOption.IGNORE_CASE)
    private val BRACKET_TAG_REGEX = Regex("""\[([^\]]+)]""")
    private val WHITESPACE_REGEX = Regex("""\s+""")
    private val NON_ALNUM_REGEX = Regex("""[^a-z0-9]+""")

    fun parseM3uPlaylist(
        rawM3u: String,
        countryLabel: String = "Uganda Free-to-Air",
        idPrefix: String = "ug_iptv_",
        publisherId: String = "system_public_uganda"
    ): List<LiveNewsBroadcast> {
        if (rawM3u.isBlank()) return emptyList()

        val lines = rawM3u
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        val parsed = ArrayList<LiveNewsBroadcast>()
        var pendingExtInf: String? = null

        for (line in lines) {
            if (line.startsWith("#EXTM3U", ignoreCase = true)) {
                continue
            }
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                pendingExtInf = line
                continue
            }
            if (line.startsWith("#")) {
                continue
            }

            val extInf = pendingExtInf
            pendingExtInf = null
            if (extInf == null) continue

            val streamUrl = line.trim()
            if (!isPlayableHttpsStreamUrl(streamUrl)) continue

            val commaIndex = extInf.lastIndexOf(',')
            val rawName = if (commaIndex >= 0 && commaIndex < extInf.lastIndex) {
                extInf.substring(commaIndex + 1).trim()
            } else {
                ""
            }
            if (rawName.isBlank()) continue

            val resolutionMatch = RESOLUTION_TAG_REGEX.find(rawName)?.groupValues?.getOrNull(1)
            val bracketTags = BRACKET_TAG_REGEX.findAll(rawName)
                .map { it.groupValues[1].trim() }
                .filter { it.isNotBlank() }
                .toList()

            val cleanedChannelName = rawName
                .let { RESOLUTION_TAG_REGEX.replace(it, " ") }
                .let { BRACKET_TAG_REGEX.replace(it, " ") }
                .let { WHITESPACE_REGEX.replace(it, " ") }
                .trim()

            if (cleanedChannelName.isBlank()) continue

            val tvgId = TVG_ID_REGEX.find(extInf)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val groupTitle = GROUP_TITLE_REGEX.find(extInf)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val qualityLabel = when {
                !resolutionMatch.isNullOrBlank() -> "${resolutionMatch.lowercase(Locale.US)} Live"
                else -> "HD Live"
            }

            val cleanGroup = groupTitle.split(';')
                .firstOrNull { it.isNotBlank() }
                ?.trim()
                .orEmpty()
                .ifBlank { "Live TV" }

            val scheduleNote = bracketTags.joinToString(" • ").takeIf { it.isNotBlank() }
            val description = buildString {
                append("Free-to-air ")
                append(countryLabel)
                append(" live television broadcast")
                if (cleanGroup != "Live TV") {
                    append(" • ")
                    append(cleanGroup)
                }
                if (scheduleNote != null) {
                    append(" (")
                    append(scheduleNote)
                    append(")")
                }
                append(".")
            }

            val normalizedSlug = tvgId
                .ifBlank { cleanedChannelName }
                .lowercase(Locale.US)
                .replace(NON_ALNUM_REGEX, "_")
                .trim('_')
                .take(40)

            val id = if (normalizedSlug.isNotBlank()) {
                "$idPrefix$normalizedSlug"
            } else {
                "$idPrefix${shortHash(streamUrl)}"
            }

            parsed += LiveNewsBroadcast(
                id = id,
                publisherId = publisherId,
                title = "$cleanedChannelName Live",
                category = "$countryLabel • $cleanGroup",
                broadcasterName = cleanedChannelName,
                streamUrl = streamUrl,
                qualityLabel = qualityLabel,
                description = description,
                liveNow = true,
                active = true
            )
        }

        return deduplicateBroadcasts(parsed)
    }

    fun isPlayableHttpsStreamUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val lower = trimmed.lowercase(Locale.US)
        if (lower.endsWith(".html") || lower.endsWith(".htm") || lower.endsWith(".php")) {
            return false
        }
        return lower.contains(".m3u8") ||
            lower.contains(".mpd") ||
            lower.contains("/hls/") ||
            lower.contains("playlist") ||
            lower.contains("chunklist") ||
            lower.contains("manifest") ||
            lower.contains(".ts")
    }

    fun deduplicateBroadcasts(items: List<LiveNewsBroadcast>): List<LiveNewsBroadcast> {
        val seenUrls = HashSet<String>(items.size)
        val seenNames = HashSet<String>(items.size)
        return items.filter { item ->
            val urlKey = item.streamUrl.trim().lowercase(Locale.US)
            val nameKey = normalizedChannelKey(item.broadcasterName.ifBlank { item.title })
            if (urlKey.isBlank() || nameKey.isBlank()) return@filter false
            seenUrls.add(urlKey) && seenNames.add(nameKey)
        }
    }

    fun normalizedChannelKey(name: String): String = name
        .lowercase(Locale.US)
        .replace("uganda", " ")
        .replace("live", " ")
        .replace(NON_ALNUM_REGEX, "")
        .trim()

    private fun shortHash(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }
}
