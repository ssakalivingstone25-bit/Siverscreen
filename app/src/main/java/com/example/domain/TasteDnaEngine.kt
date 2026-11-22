package com.example.domain

import androidx.compose.runtime.Immutable
import com.example.model.MoodPreset
import com.example.model.MovieSummary
import com.example.model.VjMoviePick
import com.example.model.WatchlistMovie
import com.example.model.WatchlistStatus
import kotlin.math.min
import kotlin.math.roundToInt

@Immutable
data class TasteDnaMatch(
    val scorePercent: Int,
    val primaryReason: String,
    val genreAffinityScore: Int,
    val moodFitScore: Int,
    val vjBoostScore: Int,
    val qualityScore: Int
)

@Immutable
data class RankedMovie(
    val movie: MovieSummary,
    val tasteMatch: TasteDnaMatch,
    val vjPick: VjMoviePick? = null
)

@Immutable
data class UserTasteStats(
    val totalSaved: Int,
    val watchedCount: Int,
    val wantToWatchCount: Int,
    val topGenreIds: List<Int>,
    val averageSavedRating: Double,
    val followedVjCount: Int,
    val activeMood: MoodPreset
)

/**
 * SilverScreen's Taste DNA Recommendation Engine.
 * Blends 4 signals:
 *  - 40% Genre Affinity from the user's cloud Watchlist & explicit preferences
 *  - 25% Active Mood Vector alignment
 *  - 20% Followed VJ Curator & VJ Narrator Spotlight boost
 *  - 15% Quality & Confidence score (TMDb rating weighted by vote volume)
 */
object TasteDnaEngine {

    fun computeUserStats(
        watchlist: List<WatchlistMovie>,
        followedVjIds: Set<String>,
        activeMood: MoodPreset
    ): UserTasteStats {
        val genreCounts = mutableMapOf<Int, Int>()
        watchlist.forEach { item ->
            val weight = if (item.statusEnum == WatchlistStatus.WATCHED) 2 else 1
            item.genreIds.forEach { gid ->
                genreCounts[gid.toInt()] = (genreCounts[gid.toInt()] ?: 0) + weight
            }
        }
        val topGenres = genreCounts.entries
            .sortedByDescending { it.value }
            .take(4)
            .map { it.key }
        val avgRating = if (watchlist.isEmpty()) 0.0 else watchlist.map { it.voteAverage }.average()
        val watchedCount = watchlist.count { it.statusEnum == WatchlistStatus.WATCHED }
        return UserTasteStats(
            totalSaved = watchlist.size,
            watchedCount = watchedCount,
            wantToWatchCount = watchlist.size - watchedCount,
            topGenreIds = topGenres,
            averageSavedRating = avgRating,
            followedVjCount = followedVjIds.size,
            activeMood = activeMood
        )
    }

    fun scoreMovie(
        movie: MovieSummary,
        watchlist: List<WatchlistMovie>,
        followedVjIds: Set<String>,
        activeMood: MoodPreset,
        preferredGenreIds: Set<Int>,
        vjPick: VjMoviePick?,
        genreNameLookup: Map<Int, String> = emptyMap()
    ): TasteDnaMatch {
        // 1. Genre Affinity (0..40)
        val genreWeights = mutableMapOf<Int, Double>()
        watchlist.forEach { saved ->
            val multiplier = when {
                saved.userRating != null && saved.userRating >= 8.0 -> 2.2
                saved.statusEnum == WatchlistStatus.WATCHED -> 1.5
                else -> 1.0
            }
            saved.genreIds.forEach { gid ->
                val intId = gid.toInt()
                genreWeights[intId] = (genreWeights[intId] ?: 0.0) + multiplier
            }
        }
        preferredGenreIds.forEach { gid ->
            genreWeights[gid] = (genreWeights[gid] ?: 0.0) + 2.0
        }

        val maxWeight = genreWeights.values.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
        var matchedGenreName: String? = null
        var bestSingleGenreRatio = 0.0
        val genreAffinityFloat = if (genreWeights.isEmpty() || movie.genreIds.isEmpty()) {
            24.0 // Warm baseline for brand-new users
        } else {
            val ratios = movie.genreIds.map { gid ->
                val ratio = (genreWeights[gid] ?: 0.0) / maxWeight
                if (ratio > bestSingleGenreRatio) {
                    bestSingleGenreRatio = ratio
                    matchedGenreName = genreNameLookup[gid]
                }
                ratio
            }
            val topMatch = ratios.maxOrNull() ?: 0.0
            val avgMatch = ratios.average()
            ((topMatch * 0.65 + avgMatch * 0.35) * 40.0).coerceIn(10.0, 40.0)
        }

        // 2. Mood Fit (0..25)
        val moodFitFloat = if (activeMood == MoodPreset.ALL || activeMood.targetGenreIds.isEmpty()) {
            20.0
        } else {
            val overlap = movie.genreIds.count { it in activeMood.targetGenreIds }
            when {
                overlap >= 2 -> 25.0
                overlap == 1 -> 20.0
                else -> 8.0
            }
        }

        // 3. VJ Curator Boost (0..20)
        val vjBoostFloat = when {
            vjPick != null && vjPick.vjId in followedVjIds -> 20.0
            vjPick != null -> 15.0
            else -> 6.0
        }

        // 4. Quality & Confidence (0..15)
        val ratingNorm = (movie.voteAverage / 10.0).coerceIn(0.0, 1.0)
        val confidence = min(1.0, movie.voteCount / 350.0).coerceAtLeast(0.35)
        val qualityFloat = (ratingNorm * (0.7 + 0.3 * confidence) * 15.0).coerceIn(4.0, 15.0)

        val total = (genreAffinityFloat + moodFitFloat + vjBoostFloat + qualityFloat)
            .roundToInt()
            .coerceIn(52, 99)

        val reason = buildString {
            when {
                vjPick != null && vjPick.vjId in followedVjIds ->
                    append("Followed ${vjPick.vjName} Pick")
                activeMood != MoodPreset.ALL && moodFitFloat >= 20.0 ->
                    append("${activeMood.label} Match")
                matchedGenreName != null && bestSingleGenreRatio > 0.3 ->
                    append("Matches your $matchedGenreName DNA")
                vjPick != null ->
                    append("${vjPick.vjName} Spotlight")
                movie.voteAverage >= 8.0 ->
                    append("Acclaimed Cinema")
                else ->
                    append("Trending Discovery")
            }
        }

        return TasteDnaMatch(
            scorePercent = total,
            primaryReason = reason,
            genreAffinityScore = genreAffinityFloat.roundToInt(),
            moodFitScore = moodFitFloat.roundToInt(),
            vjBoostScore = vjBoostFloat.roundToInt(),
            qualityScore = qualityFloat.roundToInt()
        )
    }

    fun rankMovies(
        movies: List<MovieSummary>,
        watchlist: List<WatchlistMovie>,
        followedVjIds: Set<String>,
        activeMood: MoodPreset,
        preferredGenreIds: Set<Int>,
        vjPicksByMovieId: Map<Int, VjMoviePick>,
        genreNameLookup: Map<Int, String> = emptyMap(),
        excludeSavedIds: Boolean = false
    ): List<RankedMovie> {
        val savedIds = watchlist.map { it.movieId.toInt() }.toSet()
        return movies
            .filter { !excludeSavedIds || it.id !in savedIds }
            .distinctBy { it.id }
            .map { movie ->
                val pick = vjPicksByMovieId[movie.id]
                val match = scoreMovie(
                    movie = movie,
                    watchlist = watchlist,
                    followedVjIds = followedVjIds,
                    activeMood = activeMood,
                    preferredGenreIds = preferredGenreIds,
                    vjPick = pick,
                    genreNameLookup = genreNameLookup
                )
                RankedMovie(movie = movie, tasteMatch = match, vjPick = pick)
            }
            .sortedByDescending { it.tasteMatch.scorePercent }
    }
}
