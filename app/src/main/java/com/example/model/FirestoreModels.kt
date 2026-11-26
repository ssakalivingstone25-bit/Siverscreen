package com.example.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class WatchlistStatus(val wireValue: String, val label: String) {
    WANT_TO_WATCH("want_to_watch", "Want to Watch"),
    WATCHED("watched", "Watched");

    companion object {
        fun fromWire(raw: String?): WatchlistStatus =
            entries.firstOrNull { it.wireValue == raw } ?: WANT_TO_WATCH
    }
}

@Keep
@IgnoreExtraProperties
data class WatchlistMovie(
    @DocumentId val id: String = "",
    val userId: String = "",
    val movieId: Long = 0L,
    val title: String = "",
    val posterPath: String = "",
    val backdropPath: String = "",
    val overview: String = "",
    val releaseYear: String = "",
    val voteAverage: Double = 0.0,
    val genreIds: List<Long> = emptyList(),
    val status: String = WatchlistStatus.WANT_TO_WATCH.wireValue,
    val userRating: Double? = null,
    val vjId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: WatchlistStatus
        get() = WatchlistStatus.fromWire(status)

    val posterUrl: String?
        get() = posterPath.takeIf { it.isNotBlank() }?.let { path ->
            if (path.startsWith("http://") || path.startsWith("https://")) path
            else null
        }

    fun toSummary(): MovieSummary = MovieSummary(
        id = movieId.toInt(),
        title = title,
        overview = overview,
        posterPath = posterPath,
        backdropPath = backdropPath,
        releaseDate = releaseYear,
        voteAverage = voteAverage,
        voteCount = 0,
        popularity = 0.0,
        genreIds = genreIds.map { it.toInt() }
    )

    companion object {
        fun createPayload(
            userId: String,
            movie: MovieSummary,
            status: WatchlistStatus = WatchlistStatus.WANT_TO_WATCH,
            userRating: Double? = null,
            vjId: String? = null
        ): Map<String, Any> {
            val raw = mutableMapOf<String, Any?>(
                "userId" to userId,
                "movieId" to movie.id.toLong(),
                "title" to movie.title.take(200).ifBlank { "Untitled" },
                "posterPath" to movie.posterPath.take(300),
                "backdropPath" to movie.backdropPath.take(300),
                "overview" to movie.overview.take(2000),
                "releaseYear" to movie.releaseYear.take(10),
                "voteAverage" to movie.voteAverage.coerceIn(0.0, 10.0),
                "genreIds" to movie.genreIds.take(10).map { it.toLong() },
                "status" to status.wireValue,
                "userRating" to userRating?.coerceIn(0.0, 10.0),
                "vjId" to vjId?.take(64)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            @Suppress("UNCHECKED_CAST")
            return raw.filterValues { it != null } as Map<String, Any>
        }
    }
}

@Keep
@IgnoreExtraProperties
data class FollowedVj(
    @DocumentId val id: String = "",
    val userId: String = "",
    val vjId: String = "",
    val vjName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TasteProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val selectedMood: String = MoodPreset.ALL.name,
    val preferredGenreIds: List<Long> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val moodPreset: MoodPreset
        get() = MoodPreset.fromRaw(selectedMood)
}

@Immutable
data class MovieRatingStats(
    val averageRating: Double = 0.0,
    val ratingCount: Int = 0,
    val userRating: Int? = null
)

@Keep
@IgnoreExtraProperties
data class MovieRating(
    @DocumentId val id: String = "",
    val movieId: String = "",
    val userId: String = "",
    val rating: Long = 0L,
    @get:PropertyName("isPublic")
    @PropertyName("isPublic")
    val isPublic: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        fun docId(movieId: String, userId: String): String = "${movieId}_$userId"

        fun createPayload(
            movieId: String,
            userId: String,
            rating: Int
        ): Map<String, Any> = mapOf(
            "movieId" to movieId,
            "userId" to userId,
            "rating" to rating.coerceIn(1, 5).toLong(),
            "isPublic" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FavoriteMovie(
    @DocumentId val id: String = "",
    val userId: String = "",
    val movieId: String = "",
    val title: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val streamUrl: String = "",
    val overview: String = "",
    val releaseYear: String = "",
    val runtimeMinutes: Long = 0L,
    val genreIds: List<Long> = emptyList(),
    val vjName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val effectiveBackdropUrl: String?
        get() = backdropUrl.takeIf { it.isNotBlank() } ?: posterUrl.takeIf { it.isNotBlank() }

    fun toPublishedMovie(): PublishedMovie = PublishedMovie(
        id = movieId.ifBlank { id },
        title = title,
        overview = overview,
        streamUrl = streamUrl,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        releaseYear = releaseYear,
        runtimeMinutes = runtimeMinutes,
        genreIds = genreIds,
        vjName = vjName,
        isPublished = true
    )

    companion object {
        fun createPayload(userId: String, movie: PublishedMovie): Map<String, Any> = mapOf(
            "userId" to userId,
            "movieId" to movie.id,
            "title" to movie.title.trim().take(200).ifBlank { "Untitled Film" },
            "posterUrl" to movie.posterUrl.trim().take(1000).let { if (it.startsWith("https://")) it else "" },
            "backdropUrl" to movie.backdropUrl.trim().take(1000).let { if (it.startsWith("https://")) it else "" },
            "streamUrl" to movie.streamUrl.trim().take(1000),
            "overview" to movie.overview.trim().take(2000),
            "releaseYear" to movie.releaseYear.trim().take(10),
            "runtimeMinutes" to movie.runtimeMinutes.coerceIn(0L, 600L),
            "genreIds" to movie.genreIds.take(10),
            "vjName" to movie.vjName.trim().take(80),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class PublishedMovie(
    @DocumentId val id: String = "",
    val publisherId: String = "",
    val title: String = "",
    val overview: String = "",
    val streamUrl: String = "",
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val releaseYear: String = "",
    val runtimeMinutes: Long = 0L,
    val runtimeSeconds: Long = 0L,
    val genreIds: List<Long> = emptyList(),
    val vjName: String = "",
    val vjNote: String = "",
    val tmdbId: Long = 0L,
    @get:PropertyName("isPublished")
    @PropertyName("isPublished")
    val isPublished: Boolean = true,
    @get:PropertyName("isSeries")
    @PropertyName("isSeries")
    val isSeries: Boolean = false,
    val seasonNumber: Int = 1,
    val episodeNumber: Int = 1,
    val episodeTitle: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val stableNumericId: Int
        get() = if (tmdbId > 0L) {
            tmdbId.toInt()
        } else {
            (id.hashCode() and 0x3FFFFFFF).coerceAtLeast(10_000_000)
        }

    val formattedSeasonEpisode: String
        get() = if (isSeries) {
            val base = "S${seasonNumber} E${episodeNumber}"
            if (episodeTitle.isNotBlank()) "$base: $episodeTitle" else base
        } else {
            ""
        }

    val formattedRuntime: String
        get() {
            val totalSecs = if (runtimeSeconds > 0L) runtimeSeconds else runtimeMinutes * 60L
            if (totalSecs <= 0L) return "HD"
            val h = totalSecs / 3600
            val m = (totalSecs % 3600) / 60
            val s = totalSecs % 60
            return when {
                h > 0 && s > 0 -> "${h}h ${m}m ${s}s"
                h > 0 -> "${h}h ${m}m"
                m > 0 && s > 0 -> "${m}m ${s}s"
                m > 0 -> "${m}m"
                else -> "${s}s"
            }
        }

    val effectiveBackdropUrl: String?
        get() = backdropUrl.takeIf { it.isNotBlank() } ?: posterUrl.takeIf { it.isNotBlank() }

    val effectivePosterUrl: String?
        get() = posterUrl.takeIf { it.isNotBlank() } ?: backdropUrl.takeIf { it.isNotBlank() }

    fun toSummary(ratingStats: MovieRatingStats? = null): MovieSummary = MovieSummary(
        id = stableNumericId,
        title = title,
        overview = overview,
        posterPath = posterUrl,
        backdropPath = backdropUrl.ifBlank { posterUrl },
        releaseDate = releaseYear,
        voteAverage = ratingStats?.averageRating ?: 0.0,
        voteCount = ratingStats?.ratingCount ?: 0,
        popularity = (ratingStats?.ratingCount ?: 0).toDouble(),
        genreIds = genreIds.map { it.toInt() }
    )

    fun toMovieDetail(
        ratingStats: MovieRatingStats? = null,
        genreNameLookup: Map<Int, String> = GenreCatalog.nameLookup
    ): MovieDetail = MovieDetail(
        id = stableNumericId,
        title = title,
        tagline = if (vjName.isNotBlank()) "Narrated by $vjName" else "SilverScreen Stream",
        overview = overview,
        posterPath = posterUrl,
        backdropPath = backdropUrl.ifBlank { posterUrl },
        releaseDate = releaseYear,
        runtimeMinutes = runtimeMinutes.toInt(),
        voteAverage = ratingStats?.averageRating ?: 0.0,
        voteCount = ratingStats?.ratingCount ?: 0,
        genres = genreIds.mapNotNull { gid ->
            val intId = gid.toInt()
            genreNameLookup[intId]?.let { GenreItem(id = intId, name = it) }
        },
        cast = emptyList(),
        trailers = emptyList(),
        similarMovies = emptyList()
    )

    companion object {
        fun createPayload(
            publisherId: String,
            title: String,
            overview: String,
            streamUrl: String,
            posterUrl: String,
            backdropUrl: String,
            releaseYear: String,
            runtimeMinutes: Int,
            runtimeSeconds: Long = 0L,
            genreIds: List<Int>,
            vjName: String,
            vjNote: String,
            tmdbId: Int,
            isPublished: Boolean,
            isSeries: Boolean,
            seasonNumber: Int,
            episodeNumber: Int,
            episodeTitle: String
        ): Map<String, Any> = mapOf(
            "publisherId" to publisherId,
            "title" to title.trim().take(200).ifBlank { "Untitled Film" },
            "overview" to overview.trim().take(2000),
            "streamUrl" to streamUrl.trim().take(1000),
            "posterUrl" to posterUrl.trim().take(1000),
            "backdropUrl" to backdropUrl.trim().take(1000),
            "releaseYear" to releaseYear.trim().take(10),
            "runtimeMinutes" to runtimeMinutes.coerceIn(0, 600).toLong(),
            "runtimeSeconds" to if (runtimeSeconds > 0L) runtimeSeconds.coerceIn(0L, 36000L) else (runtimeMinutes * 60L).coerceIn(0L, 36000L),
            "genreIds" to genreIds.take(10).map { it.toLong() },
            "vjName" to vjName.trim().take(80),
            "vjNote" to vjNote.trim().take(600),
            "tmdbId" to tmdbId.coerceAtLeast(0).toLong(),
            "isPublished" to isPublished,
            "isSeries" to isSeries,
            "seasonNumber" to seasonNumber.coerceIn(1, 1000).toLong(),
            "episodeNumber" to episodeNumber.coerceIn(1, 5000).toLong(),
            "episodeTitle" to episodeTitle.trim().take(200),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        fun updatePayload(
            title: String,
            overview: String,
            streamUrl: String,
            posterUrl: String,
            backdropUrl: String,
            releaseYear: String,
            runtimeMinutes: Int,
            runtimeSeconds: Long = 0L,
            genreIds: List<Int>,
            vjName: String,
            vjNote: String,
            tmdbId: Int,
            isPublished: Boolean,
            isSeries: Boolean,
            seasonNumber: Int,
            episodeNumber: Int,
            episodeTitle: String
        ): Map<String, Any> = mapOf(
            "title" to title.trim().take(200).ifBlank { "Untitled Film" },
            "overview" to overview.trim().take(2000),
            "streamUrl" to streamUrl.trim().take(1000),
            "posterUrl" to posterUrl.trim().take(1000),
            "backdropUrl" to backdropUrl.trim().take(1000),
            "releaseYear" to releaseYear.trim().take(10),
            "runtimeMinutes" to runtimeMinutes.coerceIn(0, 600).toLong(),
            "runtimeSeconds" to if (runtimeSeconds > 0L) runtimeSeconds.coerceIn(0L, 36000L) else (runtimeMinutes * 60L).coerceIn(0L, 36000L),
            "genreIds" to genreIds.take(10).map { it.toLong() },
            "vjName" to vjName.trim().take(80),
            "vjNote" to vjNote.trim().take(600),
            "tmdbId" to tmdbId.coerceAtLeast(0).toLong(),
            "isPublished" to isPublished,
            "isSeries" to isSeries,
            "seasonNumber" to seasonNumber.coerceIn(1, 1000).toLong(),
            "episodeNumber" to episodeNumber.coerceIn(1, 5000).toLong(),
            "episodeTitle" to episodeTitle.trim().take(200),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class AppUpdateInfo(
    val latestVersionCode: Long = 1L,
    val latestVersionName: String = "1.0",
    val updateUrl: String = "",
    val changelog: String = "",
    val apkSha256: String = "",
    @get:PropertyName("isMandatory")
    @PropertyName("isMandatory")
    val isMandatory: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasNewerVersion(currentVersionCode: Int, installedApkSha256: String = ""): Boolean {
        if (updateUrl.isBlank()) return false
        if (apkSha256.isNotBlank() &&
            installedApkSha256.isNotBlank() &&
            apkSha256.equals(installedApkSha256.trim(), ignoreCase = true)
        ) {
            return false
        }
        return latestVersionCode > currentVersionCode
    }

    companion object {
        fun createPayload(
            latestVersionCode: Long,
            latestVersionName: String,
            updateUrl: String,
            changelog: String,
            isMandatory: Boolean,
            apkSha256: String = ""
        ): Map<String, Any> {
            val rawUrl = updateUrl.trim().take(1000)
            val normalizedUrl = when {
                rawUrl.startsWith("https://", ignoreCase = true) -> rawUrl
                rawUrl.startsWith("http://", ignoreCase = true) -> "https://" + rawUrl.substring(7)
                rawUrl.isNotBlank() -> "https://$rawUrl"
                else -> ""
            }
            return mapOf(
                "latestVersionCode" to latestVersionCode.coerceAtLeast(1L),
                "latestVersionName" to latestVersionName.trim().take(30).ifBlank { "1.0" },
                "updateUrl" to normalizedUrl,
                "changelog" to changelog.trim().take(2000),
                "apkSha256" to apkSha256.trim().lowercase().take(64),
                "isMandatory" to isMandatory,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }
    }
}

