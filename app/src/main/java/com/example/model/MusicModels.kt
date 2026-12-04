package com.example.model

import androidx.compose.runtime.Immutable
import com.example.data.download.MovieDownloadState
import java.util.Locale

enum class DiscoverTabMode(val id: String) {
    VJ_MOVIES("vj_movies"),
    MUSIC_VIDEOS("music_videos")
}

enum class MusicSubTabMode(val id: String, val label: String) {
    ALL("all", "All"),
    AUDIO("audio", "Audio Songs"),
    VIDEO("video", "Music Videos")
}

enum class MusicGenreFilter(
    val id: String,
    val label: String,
    val audiusGenreParam: String?
) {
    TRENDING("trending", "Trending", null),
    COUNTRY("country", "Country", "Country"),
    AFROBEATS("afrobeats", "Afrobeats", "Afrobeats"),
    GOSPEL("gospel", "Gospel", "Gospel"),
    HIP_HOP("hiphop", "Hip-Hop/Rap", "Hip-Hop/Rap"),
    RNB("rnb", "R&B/Soul", "R&B/Soul"),
    POP("pop", "Pop", "Pop"),
    REGGAE("reggae", "Reggae", "Reggae"),
    ELECTRONIC("electronic", "Electronic", "Electronic"),
    WORLD("world", "World", "World")
}

@Immutable
data class AudiusTrack(
    val id: String,
    val title: String,
    val artistName: String,
    val artistHandle: String = "",
    val isArtistVerified: Boolean = false,
    val genre: String = "",
    val mood: String = "",
    val durationSeconds: Int = 0,
    val playCount: Long = 0L,
    val favoriteCount: Long = 0L,
    val artworkUrl: String = "",
    val streamUrl: String = "",
    val permalink: String = ""
) {
    val formattedDuration: String
        get() {
            if (durationSeconds <= 0) return "--:--"
            val mins = durationSeconds / 60
            val secs = durationSeconds % 60
            return String.format(Locale.US, "%d:%02d", mins, secs)
        }

    val formattedPlays: String
        get() = when {
            playCount >= 1_000_000L -> String.format(Locale.US, "%.1fM plays", playCount / 1_000_000.0)
            playCount >= 1_000L -> String.format(Locale.US, "%.1fK plays", playCount / 1_000.0)
            playCount > 0L -> "$playCount plays"
            else -> "Ready to stream"
        }

    fun toDownloadableMovie(): PublishedMovie = PublishedMovie(
        id = if (id.startsWith("audius_") || id.startsWith("curator_") || id.startsWith("archive_")) id else "audius_$id",
        title = title.ifBlank { "SilverScreen Audio" },
        overview = if (artistName.isNotBlank()) "Audio track by $artistName" else "",
        streamUrl = streamUrl.trim(),
        posterUrl = artworkUrl,
        backdropUrl = artworkUrl,
        runtimeMinutes = ((durationSeconds + 59) / 60).toLong().coerceAtLeast(1L),
        runtimeSeconds = durationSeconds.toLong().coerceAtLeast(0L),
        genreIds = listOf(10402L),
        vjName = encodeMusicVjName("Music & Audio", artistName),
        isPublished = true
    )
}

@Immutable
data class MusicVideoItem(
    val id: String,
    val title: String,
    val artistName: String,
    val category: String = "Music Video",
    val durationSeconds: Int = 0,
    val downloadsCount: Long = 0L,
    val thumbnailUrl: String = "",
    val streamUrl: String = ""
) {
    val formattedDuration: String
        get() {
            if (durationSeconds <= 0) return "HD Video"
            val mins = durationSeconds / 60
            val secs = durationSeconds % 60
            return String.format(Locale.US, "%d:%02d", mins, secs)
        }

    fun toPublishedMovie(): PublishedMovie = PublishedMovie(
        id = if (id.startsWith("archive_video_") || id.startsWith("curator_")) id else "archive_video_$id",
        title = title.ifBlank { "Music Video" },
        overview = if (artistName.isNotBlank()) "Music video & performance by $artistName" else "",
        streamUrl = streamUrl.trim(),
        posterUrl = thumbnailUrl,
        backdropUrl = thumbnailUrl,
        runtimeMinutes = ((durationSeconds + 59) / 60).toLong().coerceAtLeast(1L),
        runtimeSeconds = durationSeconds.toLong().coerceAtLeast(0L),
        genreIds = listOf(10402L),
        vjName = encodeMusicVjName("Music Video", artistName),
        isPublished = true
    )
}

@Immutable
data class ArtistSpotlightProfile(
    val releaseMode: String = "Music Video",
    val artistName: String = "",
    val originCity: String = "",
    val bookingContact: String = "",
    val spotlightTag: String = "",
    val artistBio: String = ""
)

fun encodeMusicVjName(mode: String, artistName: String): String {
    val cleanMode = when {
        mode.equals("Music & Audio", ignoreCase = true) ||
            mode.equals("Music Audio", ignoreCase = true) -> "Music & Audio"
        else -> "Music Video"
    }
    val cleanArtist = artistName.trim()
    return if (cleanArtist.isBlank()) {
        cleanMode
    } else {
        "$cleanMode • $cleanArtist".take(80)
    }
}

fun encodeArtistSpotlightNote(
    originCity: String,
    bookingContact: String,
    spotlightTag: String,
    artistBio: String
): String {
    val metaParts = buildList {
        originCity.trim().takeIf { it.isNotBlank() }?.let { add("From: ${it.replace("|", "/")}") }
        bookingContact.trim().takeIf { it.isNotBlank() }?.let { add("Contact: ${it.replace("|", "/")}") }
        spotlightTag.trim().takeIf { it.isNotBlank() }?.let { add("Tag: ${it.replace("|", "/")}") }
    }
    val cleanBio = artistBio.trim()
    return when {
        metaParts.isNotEmpty() && cleanBio.isNotBlank() ->
            "${metaParts.joinToString(" | ")}\n$cleanBio".take(600)
        metaParts.isNotEmpty() -> metaParts.joinToString(" | ").take(600)
        else -> cleanBio.take(600)
    }
}

fun PublishedMovie.isMusicRelease(): Boolean {
    val cleanVj = vjName.trim()
    if (cleanVj.startsWith("Music Video", ignoreCase = true) ||
        cleanVj.startsWith("Music & Audio", ignoreCase = true) ||
        cleanVj.startsWith("Music Audio", ignoreCase = true) ||
        cleanVj.equals("Music", ignoreCase = true)
    ) {
        return true
    }
    return 10402L in genreIds && !cleanVj.startsWith("VJ ", ignoreCase = true)
}

fun PublishedMovie.isAudioOnlyRelease(): Boolean = isAudioStreamUrl(streamUrl)

fun isAudioStreamUrl(urlOrUri: String?): Boolean {
    val lowerPath = urlOrUri.orEmpty().substringBefore('?').lowercase(Locale.US)
    return lowerPath.endsWith(".mp3") ||
        lowerPath.endsWith(".m4a") ||
        lowerPath.endsWith(".aac") ||
        lowerPath.endsWith(".ogg") ||
        lowerPath.endsWith(".wav") ||
        lowerPath.endsWith(".flac") ||
        lowerPath.contains("/v1/tracks/") && lowerPath.endsWith("/stream")
}

fun PublishedMovie.parseArtistSpotlight(): ArtistSpotlightProfile {
    val cleanVj = vjName.trim()
    val releaseMode = when {
        cleanVj.startsWith("Music & Audio", ignoreCase = true) ||
            cleanVj.startsWith("Music Audio", ignoreCase = true) ||
            isAudioOnlyRelease() -> "Music & Audio"
        else -> "Music Video"
    }
    val extractedArtist = when {
        cleanVj.contains("•") -> cleanVj.substringAfter("•").trim()
        cleanVj.equals("Music Video", ignoreCase = true) ||
            cleanVj.equals("Music & Audio", ignoreCase = true) ||
            cleanVj.equals("Music Audio", ignoreCase = true) ||
            cleanVj.equals("Music", ignoreCase = true) ||
            cleanVj.equals("Original Audio", ignoreCase = true) ||
            cleanVj.equals("Audio", ignoreCase = true) -> ""
        else -> cleanVj
    }

    val rawNote = vjNote.trim()
    var origin = ""
    var contact = ""
    var tag = ""
    var bio = rawNote

    val lines = rawNote.lines()
    val firstLine = lines.firstOrNull().orEmpty()
    if (firstLine.contains("From:") || firstLine.contains("Contact:") || firstLine.contains("Tag:")) {
        firstLine.split("|").map { it.trim() }.forEach { part ->
            when {
                part.startsWith("From:", ignoreCase = true) -> origin = part.substringAfter(':').trim()
                part.startsWith("Contact:", ignoreCase = true) -> contact = part.substringAfter(':').trim()
                part.startsWith("Tag:", ignoreCase = true) -> tag = part.substringAfter(':').trim()
            }
        }
        bio = lines.drop(1).joinToString("\n").trim()
    }

    return ArtistSpotlightProfile(
        releaseMode = releaseMode,
        artistName = extractedArtist,
        originCity = origin,
        bookingContact = contact,
        spotlightTag = tag,
        artistBio = bio
    )
}

fun PublishedMovie.musicArtistName(): String =
    parseArtistSpotlight().artistName.ifBlank { "SilverScreen Artist" }

fun PublishedMovie.toAudiusAudioTrack(overrideStreamUrl: String? = null): AudiusTrack {
    val spotlight = parseArtistSpotlight()
    return AudiusTrack(
        id = "curator_$id",
        title = title.ifBlank { "SilverScreen Audio" },
        artistName = spotlight.artistName.ifBlank { "SilverScreen Artist" },
        isArtistVerified = true,
        genre = spotlight.spotlightTag.ifBlank { "Curator Drop" },
        durationSeconds = runtimeSeconds.toInt().takeIf { it > 0 } ?: (runtimeMinutes.toInt() * 60),
        artworkUrl = effectiveBackdropUrl ?: effectivePosterUrl.orEmpty(),
        streamUrl = overrideStreamUrl?.takeIf { it.isNotBlank() } ?: streamUrl.trim()
    )
}

fun MovieDownloadState.isAudioDownload(): Boolean =
    movieId.startsWith("audius_") ||
        movieId.startsWith("archive_audio_") ||
        isAudioStreamUrl(localUri) ||
        isAudioStreamUrl(streamUrl)

fun MovieDownloadState.toAudiusTrack(): AudiusTrack = AudiusTrack(
    id = movieId,
    title = title.ifBlank { "Downloaded Audio" },
    artistName = "Offline Download",
    isArtistVerified = true,
    genre = "Offline",
    durationSeconds = (runtimeMinutes * 60L).toInt().coerceAtLeast(0),
    artworkUrl = posterUrl,
    streamUrl = localUri?.takeIf { it.isNotBlank() } ?: streamUrl
)
