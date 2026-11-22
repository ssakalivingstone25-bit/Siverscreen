package com.example

import com.example.domain.TasteDnaEngine
import com.example.model.MoodPreset
import com.example.model.MovieSummary
import com.example.model.VjMoviePick
import com.example.model.WatchlistMovie
import com.example.model.WatchlistStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TasteDnaEngineTest {

    @Test
    fun `rankMovies boosts followed VJ picks and matching genres`() {
        val sciFiMovie = MovieSummary(
            id = 157336,
            title = "Interstellar",
            overview = "Space epic",
            posterPath = "/p.jpg",
            backdropPath = "/b.jpg",
            releaseDate = "2014-11-05",
            voteAverage = 8.4,
            voteCount = 3000,
            popularity = 120.0,
            genreIds = listOf(878, 18)
        )
        val unrelatedComedy = MovieSummary(
            id = 999999,
            title = "Random Comedy",
            overview = "Funny",
            posterPath = "/c.jpg",
            backdropPath = "/cb.jpg",
            releaseDate = "2020-05-01",
            voteAverage = 6.2,
            voteCount = 120,
            popularity = 20.0,
            genreIds = listOf(35)
        )

        val watchlist = listOf(
            WatchlistMovie(
                userId = "u1",
                movieId = 603L,
                title = "The Matrix",
                genreIds = listOf(878L, 28L),
                voteAverage = 8.7,
                status = WatchlistStatus.WATCHED.wireValue,
                userRating = 9.0
            )
        )

        val vjPicks = mapOf(
            157336 to VjMoviePick(
                movieId = 157336,
                vjId = "vj_nova",
                vjName = "VJ Nova",
                commentaryNote = "Cosmic epic",
                highlightTag = "Cosmic Epic"
            )
        )

        val ranked = TasteDnaEngine.rankMovies(
            movies = listOf(unrelatedComedy, sciFiMovie),
            watchlist = watchlist,
            followedVjIds = setOf("vj_nova"),
            activeMood = MoodPreset.MIND_BENDER,
            preferredGenreIds = setOf(878),
            vjPicksByMovieId = vjPicks,
            genreNameLookup = mapOf(878 to "Sci-Fi", 35 to "Comedy")
        )

        assertEquals(2, ranked.size)
        assertEquals(157336, ranked.first().movie.id)
        assertTrue(ranked.first().tasteMatch.scorePercent > ranked.last().tasteMatch.scorePercent)
    }

    @Test
    fun `computeUserStats aggregates watched count and top genres`() {
        val watchlist = listOf(
            WatchlistMovie(movieId = 1, title = "A", genreIds = listOf(28L, 18L), voteAverage = 8.0, status = WatchlistStatus.WATCHED.wireValue),
            WatchlistMovie(movieId = 2, title = "B", genreIds = listOf(28L), voteAverage = 7.0, status = WatchlistStatus.WANT_TO_WATCH.wireValue)
        )
        val stats = TasteDnaEngine.computeUserStats(watchlist, setOf("vj_junior"), MoodPreset.ADRENALINE)
        assertEquals(2, stats.totalSaved)
        assertEquals(1, stats.watchedCount)
        assertEquals(1, stats.wantToWatchCount)
        assertEquals(28, stats.topGenreIds.first())
        assertEquals(1, stats.followedVjCount)
    }
}
