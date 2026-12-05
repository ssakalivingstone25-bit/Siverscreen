package com.example.model

import androidx.compose.runtime.Immutable

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(
        val message: String
    ) : UiState<Nothing>
}

@Immutable
data class GenreItem(
    val id: Int,
    val name: String
)

enum class SortOption(
    val label: String
) {
    POPULARITY("Latest Uploads"),
    TOP_RATED("Highest Rated"),
    NEWEST("Newest Releases"),
    TITLE_AZ("Title (A–Z)")
}

@Immutable
data class SearchFilterState(
    val query: String = "",
    val selectedGenreIds: Set<Int> = emptySet(),
    val minRating: Float = 0f,
    val minYear: Int = 1980,
    val maxYear: Int = 2026,
    val sortOption: SortOption = SortOption.POPULARITY,
    val onlyVjPicks: Boolean = false
) {
    val activeFilterCount: Int
        get() = (if (selectedGenreIds.isNotEmpty()) 1 else 0) +
            (if (minRating > 0f) 1 else 0) +
            (if (minYear > 1980 || maxYear < 2026) 1 else 0) +
            (if (sortOption != SortOption.POPULARITY) 1 else 0) +
            (if (onlyVjPicks) 1 else 0)
}
