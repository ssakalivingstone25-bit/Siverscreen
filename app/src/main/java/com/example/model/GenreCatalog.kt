package com.example.model

object GenreCatalog {
    val allGenres: List<GenreItem> = listOf(
        GenreItem(28, "Action"),
        GenreItem(12, "Adventure"),
        GenreItem(16, "Animation"),
        GenreItem(35, "Comedy"),
        GenreItem(80, "Crime"),
        GenreItem(99, "Documentary"),
        GenreItem(18, "Drama"),
        GenreItem(10751, "Family"),
        GenreItem(14, "Fantasy"),
        GenreItem(27, "Horror"),
        GenreItem(10402, "Music"),
        GenreItem(9648, "Mystery"),
        GenreItem(10749, "Romance"),
        GenreItem(878, "Sci-Fi"),
        GenreItem(53, "Thriller")
    )

    val nameLookup: Map<Int, String> = allGenres.associate { it.id to it.name }

    fun itemsFor(genreIds: List<Long>): List<GenreItem> =
        genreIds.mapNotNull { gid ->
            val intId = gid.toInt()
            nameLookup[intId]?.let { GenreItem(id = intId, name = it) }
        }
}
