package com.example.data.remote

import com.example.model.CastMember
import com.example.model.GenreItem
import com.example.model.MovieDetail
import com.example.model.MovieSummary
import com.example.model.VideoTrailer
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class TmdbMovieListResponse(
    @Json(name = "page") val page: Int = 1,
    @Json(name = "results") val results: List<TmdbMovieDto> = emptyList(),
    @Json(name = "total_pages") val totalPages: Int = 1
)

@JsonClass(generateAdapter = true)
data class TmdbMovieDto(
    @Json(name = "id") val id: Int = 0,
    @Json(name = "title") val title: String? = null,
    @Json(name = "overview") val overview: String? = null,
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "vote_average") val voteAverage: Double? = null,
    @Json(name = "vote_count") val voteCount: Int? = null,
    @Json(name = "popularity") val popularity: Double? = null,
    @Json(name = "genre_ids") val genreIds: List<Int>? = null
) {
    fun toDomain(): MovieSummary = MovieSummary(
        id = id,
        title = title.orEmpty().ifBlank { "Untitled" },
        overview = overview.orEmpty(),
        posterPath = posterPath.orEmpty(),
        backdropPath = backdropPath.orEmpty(),
        releaseDate = releaseDate.orEmpty(),
        voteAverage = voteAverage ?: 0.0,
        voteCount = voteCount ?: 0,
        popularity = popularity ?: 0.0,
        genreIds = genreIds.orEmpty()
    )
}

@JsonClass(generateAdapter = true)
data class TmdbGenreListResponse(
    @Json(name = "genres") val genres: List<TmdbGenreDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TmdbGenreDto(
    @Json(name = "id") val id: Int = 0,
    @Json(name = "name") val name: String = ""
) {
    fun toDomain(): GenreItem = GenreItem(id = id, name = name)
}

@JsonClass(generateAdapter = true)
data class TmdbMovieDetailDto(
    @Json(name = "id") val id: Int = 0,
    @Json(name = "title") val title: String? = null,
    @Json(name = "tagline") val tagline: String? = null,
    @Json(name = "overview") val overview: String? = null,
    @Json(name = "poster_path") val posterPath: String? = null,
    @Json(name = "backdrop_path") val backdropPath: String? = null,
    @Json(name = "release_date") val releaseDate: String? = null,
    @Json(name = "runtime") val runtime: Int? = null,
    @Json(name = "vote_average") val voteAverage: Double? = null,
    @Json(name = "vote_count") val voteCount: Int? = null,
    @Json(name = "genres") val genres: List<TmdbGenreDto>? = null,
    @Json(name = "credits") val credits: TmdbCreditsDto? = null,
    @Json(name = "videos") val videos: TmdbVideosDto? = null,
    @Json(name = "similar") val similar: TmdbMovieListResponse? = null
) {
    fun toDomain(): MovieDetail = MovieDetail(
        id = id,
        title = title.orEmpty().ifBlank { "Untitled" },
        tagline = tagline.orEmpty(),
        overview = overview.orEmpty(),
        posterPath = posterPath.orEmpty(),
        backdropPath = backdropPath.orEmpty(),
        releaseDate = releaseDate.orEmpty(),
        runtimeMinutes = runtime ?: 0,
        voteAverage = voteAverage ?: 0.0,
        voteCount = voteCount ?: 0,
        genres = genres.orEmpty().map { it.toDomain() },
        cast = credits?.cast.orEmpty().take(15).map { it.toDomain() },
        trailers = videos?.results.orEmpty().map { it.toDomain() },
        similarMovies = similar?.results.orEmpty().take(12).map { it.toDomain() }
    )
}

@JsonClass(generateAdapter = true)
data class TmdbCreditsDto(
    @Json(name = "cast") val cast: List<TmdbCastDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TmdbCastDto(
    @Json(name = "id") val id: Int = 0,
    @Json(name = "name") val name: String? = null,
    @Json(name = "character") val character: String? = null,
    @Json(name = "profile_path") val profilePath: String? = null
) {
    fun toDomain(): CastMember = CastMember(
        id = id,
        name = name.orEmpty(),
        character = character.orEmpty(),
        profilePath = profilePath.orEmpty()
    )
}

@JsonClass(generateAdapter = true)
data class TmdbVideosDto(
    @Json(name = "results") val results: List<TmdbVideoDto> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TmdbVideoDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "name") val name: String? = null,
    @Json(name = "key") val key: String? = null,
    @Json(name = "site") val site: String? = null,
    @Json(name = "type") val type: String? = null,
    @Json(name = "official") val official: Boolean? = null
) {
    fun toDomain(): VideoTrailer = VideoTrailer(
        id = id,
        name = name.orEmpty(),
        key = key.orEmpty(),
        site = site.orEmpty(),
        type = type.orEmpty(),
        official = official ?: false
    )
}
