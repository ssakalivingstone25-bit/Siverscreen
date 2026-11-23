package com.example.model

import androidx.annotation.Keep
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
            else "https://image.tmdb.org/t/p/w500$path"
        }

    fun toSummary(): MovieSummary = MovieSummary(
        id = movieId.toInt(),
        title = title,
        overview = overview,
        posterPath = posterPath,
        backdropPath = backdropPath,
        releaseDate = releaseYear,
        voteAverage = voteAverage,
        voteCount = 100,
        popularity = 50.0,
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
    val genreIds: List<Long> = emptyList(),
    val vjName: String = "",
    val vjNote: String = "",
    val tmdbId: Long = 0L,
    @get:PropertyName("isPublished")
    @PropertyName("isPublished")
    val isPublished: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val stableNumericId: Int
        get() = if (tmdbId > 0L) {
            tmdbId.toInt()
        } else {
            (id.hashCode() and 0x3FFFFFFF).coerceAtLeast(10_000_000)
        }

    val effectiveBackdropUrl: String?
        get() = backdropUrl.takeIf { it.isNotBlank() } ?: posterUrl.takeIf { it.isNotBlank() }

    fun toSummary(): MovieSummary = MovieSummary(
        id = stableNumericId,
        title = title,
        overview = overview,
        posterPath = posterUrl,
        backdropPath = backdropUrl.ifBlank { posterUrl },
        releaseDate = releaseYear,
        voteAverage = 8.5,
        voteCount = 120,
        popularity = 100.0,
        genreIds = genreIds.map { it.toInt() }
    )

    fun toMovieDetail(genreNameLookup: Map<Int, String> = emptyMap()): MovieDetail = MovieDetail(
        id = stableNumericId,
        title = title,
        tagline = if (vjName.isNotBlank()) "Presented by $vjName" else "SilverScreen Feature",
        overview = overview,
        posterPath = posterUrl,
        backdropPath = backdropUrl.ifBlank { posterUrl },
        releaseDate = releaseYear,
        runtimeMinutes = runtimeMinutes.toInt(),
        voteAverage = 8.5,
        voteCount = 120,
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
            genreIds: List<Int>,
            vjName: String,
            vjNote: String,
            tmdbId: Int,
            isPublished: Boolean
        ): Map<String, Any> = mapOf(
            "publisherId" to publisherId,
            "title" to title.trim().take(200).ifBlank { "Untitled Film" },
            "overview" to overview.trim().take(2000),
            "streamUrl" to streamUrl.trim().take(1000),
            "posterUrl" to posterUrl.trim().take(1000),
            "backdropUrl" to backdropUrl.trim().take(1000),
            "releaseYear" to releaseYear.trim().take(10),
            "runtimeMinutes" to runtimeMinutes.coerceIn(0, 600).toLong(),
            "genreIds" to genreIds.take(10).map { it.toLong() },
            "vjName" to vjName.trim().take(80),
            "vjNote" to vjNote.trim().take(600),
            "tmdbId" to tmdbId.coerceAtLeast(0).toLong(),
            "isPublished" to isPublished,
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
            genreIds: List<Int>,
            vjName: String,
            vjNote: String,
            tmdbId: Int,
            isPublished: Boolean
        ): Map<String, Any> = mapOf(
            "title" to title.trim().take(200).ifBlank { "Untitled Film" },
            "overview" to overview.trim().take(2000),
            "streamUrl" to streamUrl.trim().take(1000),
            "posterUrl" to posterUrl.trim().take(1000),
            "backdropUrl" to backdropUrl.trim().take(1000),
            "releaseYear" to releaseYear.trim().take(10),
            "runtimeMinutes" to runtimeMinutes.coerceIn(0, 600).toLong(),
            "genreIds" to genreIds.take(10).map { it.toLong() },
            "vjName" to vjName.trim().take(80),
            "vjNote" to vjNote.trim().take(600),
            "tmdbId" to tmdbId.coerceAtLeast(0).toLong(),
            "isPublished" to isPublished,
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

