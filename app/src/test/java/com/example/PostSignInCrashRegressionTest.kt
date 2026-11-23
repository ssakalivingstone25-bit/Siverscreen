package com.example

import com.example.data.remote.MissingTmdbApiKeyException
import com.example.data.remote.TmdbApiService
import com.example.data.remote.TmdbGenreDto
import com.example.data.remote.TmdbGenreListResponse
import com.example.data.remote.TmdbMovieDetailDto
import com.example.data.remote.TmdbMovieListResponse
import com.example.data.repository.MovieRepository
import com.example.model.FollowedVj
import com.example.model.PublishedMovie
import com.example.model.TasteProfile
import com.example.model.WatchlistMovie
import com.google.firebase.firestore.PropertyName
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

class PostSignInCrashRegressionTest {

    @Test
    fun `TmdbApiService interceptor throws IOException rather than killing OkHttp dispatcher thread`() = runTest {
        if (TmdbApiService.hasConfiguredApiKey()) {
            // Skip interceptor failure check only if a real key is explicitly present in build env
            return@runTest
        }

        val uncaughtOnAnyThread = AtomicReference<Throwable?>(null)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            uncaughtOnAnyThread.compareAndSet(null, throwable)
        }

        try {
            val api = TmdbApiService.create()
            var caught: Throwable? = null
            try {
                api.getGenres()
            } catch (t: Throwable) {
                caught = t
            }

            assertTrue(
                "Expected MissingTmdbApiKeyException to be returned cleanly via coroutine, got: $caught",
                caught is MissingTmdbApiKeyException
            )
            assertTrue(
                "MissingTmdbApiKeyException must extend IOException so OkHttp never rethrows on dispatcher thread",
                caught is IOException
            )
            assertNull(
                "OkHttp dispatcher thread threw an uncaught exception: ${uncaughtOnAnyThread.get()}",
                uncaughtOnAnyThread.get()
            )
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        }
    }

    @Test
    fun `MovieRepository fails fast cleanly when TMDb key is not configured`() = runTest {
        var apiWasCalled = false
        val fakeApi = object : TmdbApiService {
            override suspend fun getTrendingMovies(page: Int): TmdbMovieListResponse {
                apiWasCalled = true
                return TmdbMovieListResponse()
            }

            override suspend fun getNowPlayingMovies(page: Int): TmdbMovieListResponse {
                apiWasCalled = true
                return TmdbMovieListResponse()
            }

            override suspend fun getTopRatedMovies(page: Int): TmdbMovieListResponse {
                apiWasCalled = true
                return TmdbMovieListResponse()
            }

            override suspend fun getGenres(): TmdbGenreListResponse {
                apiWasCalled = true
                return TmdbGenreListResponse(listOf(TmdbGenreDto(28, "Action")))
            }

            override suspend fun discoverMovies(
                withGenres: String?,
                sortBy: String,
                voteAverageGte: Float?,
                voteCountGte: Int,
                releaseDateGte: String?,
                releaseDateLte: String?,
                page: Int
            ): TmdbMovieListResponse {
                apiWasCalled = true
                return TmdbMovieListResponse()
            }

            override suspend fun searchMovies(
                query: String,
                includeAdult: Boolean,
                year: Int?,
                page: Int
            ): TmdbMovieListResponse {
                apiWasCalled = true
                return TmdbMovieListResponse()
            }

            override suspend fun getMovieDetail(
                movieId: Int,
                appendToResponse: String
            ): TmdbMovieDetailDto {
                apiWasCalled = true
                return TmdbMovieDetailDto(id = movieId, title = "Sample")
            }
        }

        val repo = MovieRepository(
            api = fakeApi,
            hasApiKeyConfigured = { false }
        )

        var caught: Throwable? = null
        try {
            repo.loadDiscoverBundle()
        } catch (t: Throwable) {
            caught = t
        }

        assertFalse("Repository should fail fast before spawning network calls", apiWasCalled)
        assertTrue(caught is MissingTmdbApiKeyException)

        val (message, isMissingKey) = repo.mapErrorMessage(IOException("Wrapped", caught))
        assertTrue(isMissingKey)
        assertTrue(message.contains("TMDB_API_KEY"))
    }

    @Test
    fun `sanitizeApiKey and hasConfiguredApiKey reject placeholders and normalize quotes and whitespace`() {
        assertFalse(TmdbApiService.hasConfiguredApiKey(""))
        assertFalse(TmdbApiService.hasConfiguredApiKey("   "))
        assertFalse(TmdbApiService.hasConfiguredApiKey("MY_TMDB_API_KEY"))
        assertFalse(TmdbApiService.hasConfiguredApiKey(" \"MY_TMDB_API_KEY\"\n "))

        assertEquals("abc123token", TmdbApiService.sanitizeApiKey(" \"abc123token\"\r\n "))
        assertTrue(TmdbApiService.hasConfiguredApiKey("abc123token"))
    }

    @Test
    fun `Firestore models preserve no-arg constructors and isPublished PropertyName annotation`() {
        assertNotNull(PublishedMovie())
        assertNotNull(WatchlistMovie())
        assertNotNull(FollowedVj())
        assertNotNull(TasteProfile())

        val getter = PublishedMovie::class.java.getMethod("isPublished")
        val getterAnnotation = getter.getAnnotation(PropertyName::class.java)
        assertEquals("isPublished", getterAnnotation?.value)
    }
}
