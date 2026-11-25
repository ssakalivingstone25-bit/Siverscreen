package com.example.model

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale

enum class OriginalCinemaCategory(
    val id: String,
    val label: String,
    val archiveQuery: String
) {
    FEATURED(
        id = "featured",
        label = "Featured",
        archiveQuery = "collection:(feature_films) AND mediatype:movies AND (format:MPEG4 OR format:h.264) AND -title:(sex OR erotic OR nudist OR stag OR molester OR naked OR nude) AND -subject:(sex OR erotic OR exploitation OR nudity OR adult)"
    ),
    ACTION_ADVENTURE(
        id = "action",
        label = "Action & Adventure",
        archiveQuery = "collection:(feature_films) AND mediatype:movies AND (format:MPEG4 OR format:h.264) AND (subject:action OR subject:adventure OR subject:western OR subject:thriller) AND -title:(sex OR erotic OR nudist OR naked OR nude) AND -subject:(sex OR erotic OR exploitation OR nudity)"
    ),
    MYSTERY_NOIR(
        id = "noir",
        label = "Mystery & Noir",
        archiveQuery = "collection:(Film_Noir) AND mediatype:movies AND (format:MPEG4 OR format:h.264) AND -title:(sex OR erotic OR naked OR nude) AND -subject:(sex OR erotic OR exploitation)"
    ),
    SCIFI_THRILLER(
        id = "scifi",
        label = "Sci-Fi & Chills",
        archiveQuery = "collection:(SciFi_Horror) AND mediatype:movies AND (format:MPEG4 OR format:h.264) AND -title:(sex OR erotic OR nudist OR molester OR naked OR nude OR witch) AND -subject:(sex OR erotic OR exploitation OR nudity)"
    ),
    COMEDY_FAMILY(
        id = "comedy",
        label = "Comedy & Classics",
        archiveQuery = "collection:(Comedy_Films) AND mediatype:movies AND (format:MPEG4 OR format:h.264) AND -title:(sex OR erotic OR naked OR nude) AND -subject:(sex OR erotic OR exploitation)"
    )
}

@Immutable
data class OriginalCinemaFilm(
    val id: String,
    val title: String,
    val synopsis: String,
    val releaseYear: String,
    val runtimeMinutes: Int,
    val runtimeLabel: String,
    val posterUrl: String,
    val backdropUrl: String,
    val streamUrl: String,
    val genres: List<String>,
    val categoryId: String,
    val ratingLabel: String = "HD Original"
) {
    fun toPublishedMovie(): PublishedMovie = PublishedMovie(
        id = "orig_$id",
        publisherId = "silverscreen_originals",
        title = title,
        overview = synopsis,
        streamUrl = streamUrl,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        releaseYear = releaseYear,
        runtimeMinutes = runtimeMinutes.toLong(),
        runtimeSeconds = runtimeMinutes * 60L,
        genreIds = emptyList(),
        vjName = "Original Audio",
        vjNote = "",
        tmdbId = 0L,
        isPublished = true,
        isSeries = false
    )
}

data class ArchiveCandidateDoc(
    val identifier: String,
    val title: String,
    val synopsis: String,
    val releaseYear: String,
    val runtimeMinutes: Int,
    val runtimeLabel: String,
    val genres: List<String>
)

data class ArchiveResolvedVideo(
    val streamUrl: String,
    val lengthSeconds: Long
)

object UntranslatedArchiveParser {

    private val BLOCKED_CONTENT_TERMS = listOf(
        "sex ", "sex_", "sexual", "erotic", "nudist", "nudity", "nude", "naked",
        "molester", "porn", "fetish", "stag film", "exploitation", "burlesque",
        "strip tease", "striptease", "softcore", "x-rated", "xxx"
    )

    fun parseSearchDocs(rawJson: String): List<ArchiveCandidateDoc> {
        val root = JSONObject(rawJson)
        val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: return emptyList()
        val results = ArrayList<ArchiveCandidateDoc>(docs.length())
        val seenIds = HashSet<String>()

        for (i in 0 until docs.length()) {
            val doc = docs.optJSONObject(i) ?: continue
            val id = doc.optString("identifier").trim()
            if (id.isBlank() || !seenIds.add(id)) continue

            val rawTitle = readFlexibleString(doc.opt("title")).trim()
            if (rawTitle.isBlank()) continue

            val subjects = readStringList(doc.opt("subject"))
            val rawDesc = readFlexibleString(doc.opt("description"))

            if (isUnsafeContent(id, rawTitle, subjects, rawDesc)) continue

            val cleanTitle = cleanTitle(rawTitle)
            val year = extractYear(readFlexibleString(doc.opt("year")))
            val runtimeMinutes = parseRuntimeMinutes(readFlexibleString(doc.opt("runtime")))
            val runtimeLabel = formatRuntime(runtimeMinutes)
            val cleanSynopsis = sanitizeSynopsis(rawDesc).ifBlank {
                "Full-length feature presentation available in original English audio on SilverScreen."
            }
            val cleanGenres = subjects
                .flatMap { it.split(",", ";") }
                .map { it.trim() }
                .filter { it.length in 3..24 && !it.contains("archive", ignoreCase = true) }
                .distinct()
                .take(3)
                .ifEmpty { listOf("Classic Cinema") }

            results.add(
                ArchiveCandidateDoc(
                    identifier = id,
                    title = cleanTitle,
                    synopsis = cleanSynopsis,
                    releaseYear = year,
                    runtimeMinutes = runtimeMinutes,
                    runtimeLabel = runtimeLabel,
                    genres = cleanGenres
                )
            )
        }
        return results
    }

    fun resolveBestMp4FromFilesJson(identifier: String, rawFilesJson: String): ArchiveResolvedVideo? {
        val root = JSONObject(rawFilesJson)
        val files = root.optJSONArray("result") ?: return null
        return resolveBestMp4FromArray(identifier, files)
    }

    fun resolveBestMp4FromArray(identifier: String, files: JSONArray): ArchiveResolvedVideo? {
        data class CandidateFile(
            val name: String,
            val score: Int,
            val lengthSeconds: Long
        )

        val candidates = ArrayList<CandidateFile>()
        for (i in 0 until files.length()) {
            val item = files.optJSONObject(i) ?: continue
            val name = item.optString("name").trim()
            val lower = name.lowercase(Locale.US)
            if (!lower.endsWith(".mp4")) continue
            if (lower.contains("trailer") || lower.contains("sample") || lower.contains("preview")) continue

            val format = item.optString("format").lowercase(Locale.US)
            val sizeBytes = item.optString("size").toLongOrNull() ?: 0L
            val lengthSeconds = item.optString("length").toDoubleOrNull()?.toLong()?.coerceAtLeast(0L) ?: 0L

            // Reject tiny clips under 5 minutes when duration metadata is provided
            if (lengthSeconds in 1L..299L) continue
            // Avoid massive multi-gigabyte uncompressed masters if smaller H.264/MPEG4 derivatives exist
            val sizePenalty = if (sizeBytes > 2_200_000_000L) -20 else 0

            var score = 0
            if (format.contains("h.264") && !format.contains("512kb")) score += 50
            else if (format == "mpeg4" || format.contains("mpeg4") && !format.contains("512kb")) score += 45
            else if (format.contains("512kb")) score += 25
            else score += 20

            if (!lower.contains("_512kb")) score += 10
            if (lengthSeconds >= 1800L) score += 15
            score += sizePenalty

            candidates.add(CandidateFile(name = name, score = score, lengthSeconds = lengthSeconds))
        }

        val best = candidates.maxByOrNull { it.score } ?: return null
        val encodedPath = best.name
            .split("/")
            .joinToString("/") { segment ->
                URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
            }
        return ArchiveResolvedVideo(
            streamUrl = "https://archive.org/download/$identifier/$encodedPath",
            lengthSeconds = best.lengthSeconds
        )
    }

    fun isUnsafeContent(
        identifier: String,
        title: String,
        subjects: List<String>,
        description: String
    ): Boolean {
        val combined = buildString {
            append(' ')
            append(identifier.lowercase(Locale.US))
            append(' ')
            append(title.lowercase(Locale.US))
            append(' ')
            subjects.forEach {
                append(it.lowercase(Locale.US))
                append(' ')
            }
            append(description.take(300).lowercase(Locale.US))
            append(' ')
        }
        return BLOCKED_CONTENT_TERMS.any { term -> combined.contains(term) }
    }

    fun sanitizeSynopsis(raw: String): String {
        if (raw.isBlank()) return ""
        return raw
            .replace(Regex("<[^>]+>"), " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("https?://[^\\s]*archive\\.org[^\\s]*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\b(internet\\s+archive|archive\\.org)\\b", RegexOption.IGNORE_CASE), "SilverScreen")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(700)
    }

    fun parseRuntimeMinutes(raw: String): Int {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return 0
        if (trimmed.contains(":")) {
            val parts = trimmed.split(":").mapNotNull { it.trim().toIntOrNull() }
            return when (parts.size) {
                3 -> (parts[0] * 60 + parts[1]).coerceIn(0, 600)
                2 -> parts[0].coerceIn(0, 600)
                else -> 0
            }
        }
        val digits = Regex("(\\d+)").find(trimmed)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        return digits.coerceIn(0, 600)
    }

    fun formatRuntime(minutes: Int): String {
        if (minutes <= 0) return "Feature"
        val h = minutes / 60
        val m = minutes % 60
        return if (h > 0) "${h}h ${m}m" else "${m}m"
    }

    private fun cleanTitle(raw: String): String {
        return raw
            .replace(Regex("\\s*\\((?:19|20)\\d{2}\\)\\s*$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(120)
    }

    private fun extractYear(raw: String): String {
        return Regex("(19\\d{2}|20\\d{2})").find(raw)?.groupValues?.getOrNull(1).orEmpty()
    }

    private fun readFlexibleString(value: Any?): String {
        return when (value) {
            null, JSONObject.NULL -> ""
            is String -> value
            is JSONArray -> (0 until value.length())
                .mapNotNull { value.optString(it).takeIf(String::isNotBlank) }
                .joinToString(" ")
            else -> value.toString()
        }
    }

    private fun readStringList(value: Any?): List<String> {
        return when (value) {
            null, JSONObject.NULL -> emptyList()
            is String -> listOf(value)
            is JSONArray -> (0 until value.length()).mapNotNull {
                value.optString(it).trim().takeIf(String::isNotBlank)
            }
            else -> listOf(value.toString())
        }
    }
}
