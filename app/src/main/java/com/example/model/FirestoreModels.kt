package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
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
        get() = posterPath.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w500$it" }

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
