package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

class MissingTmdbApiKeyException : IOException(
    "TMDb API key is missing. Add TMDB_API_KEY in the AI Studio Secrets panel."
)

interface TmdbApiService {

    @GET("trending/movie/week")
    suspend fun getTrendingMovies(
        @Query("page") page: Int = 1
    ): TmdbMovieListResponse

    @GET("movie/now_playing")
    suspend fun getNowPlayingMovies(
        @Query("page") page: Int = 1
    ): TmdbMovieListResponse

    @GET("movie/top_rated")
    suspend fun getTopRatedMovies(
        @Query("page") page: Int = 1
    ): TmdbMovieListResponse

    @GET("genre/movie/list")
    suspend fun getGenres(): TmdbGenreListResponse

    @GET("discover/movie")
    suspend fun discoverMovies(
        @Query("with_genres") withGenres: String? = null,
        @Query("sort_by") sortBy: String = "popularity.desc",
        @Query("vote_average.gte") voteAverageGte: Float? = null,
        @Query("vote_count.gte") voteCountGte: Int = 50,
        @Query("primary_release_date.gte") releaseDateGte: String? = null,
        @Query("primary_release_date.lte") releaseDateLte: String? = null,
        @Query("page") page: Int = 1
    ): TmdbMovieListResponse

    @GET("search/movie")
    suspend fun searchMovies(
        @Query("query") query: String,
        @Query("include_adult") includeAdult: Boolean = false,
        @Query("primary_release_year") year: Int? = null,
        @Query("page") page: Int = 1
    ): TmdbMovieListResponse

    @GET("movie/{movie_id}")
    suspend fun getMovieDetail(
        @Path("movie_id") movieId: Int,
        @Query("append_to_response") appendToResponse: String = "credits,videos,similar"
    ): TmdbMovieDetailDto

    companion object {
        private const val BASE_URL = "https://api.themoviedb.org/3/"

        fun sanitizeApiKey(raw: String = BuildConfig.TMDB_API_KEY): String =
            raw.trim().trim('"', '\'').replace("\r", "").replace("\n", "")

        fun hasConfiguredApiKey(raw: String = BuildConfig.TMDB_API_KEY): Boolean {
            val key = sanitizeApiKey(raw)
            return key.isNotEmpty() && key != "MY_TMDB_API_KEY"
        }

        fun create(): TmdbApiService {
            val authInterceptor = Interceptor { chain ->
                val apiKey = sanitizeApiKey()
                if (apiKey.isEmpty() || apiKey == "MY_TMDB_API_KEY") {
                    throw MissingTmdbApiKeyException()
                }
                val original = chain.request()
                val newRequest = try {
                    if (apiKey.startsWith("eyJ")) {
                        // Support TMDb v4 Read Access Token
                        original.newBuilder()
                            .header("Authorization", "Bearer $apiKey")
                            .header("Accept", "application/json")
                            .build()
                    } else {
                        // Support TMDb v3 API Key
                        val url = original.url.newBuilder()
                            .addQueryParameter("api_key", apiKey)
                            .build()
                        original.newBuilder()
                            .url(url)
                            .header("Accept", "application/json")
                            .build()
                    }
                } catch (e: Exception) {
                    throw IOException("Invalid TMDb API key format.", e)
                }
                chain.proceed(newRequest)
            }

            val logging = HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
                else HttpLoggingInterceptor.Level.NONE
            }

            val client = OkHttpClient.Builder()
                .addInterceptor(authInterceptor)
                .addInterceptor(logging)
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .build()

            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()

            return Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(TmdbApiService::class.java)
        }
    }
}
