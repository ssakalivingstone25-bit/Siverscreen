package com.example.model

enum class NewsCategory(
    val id: String,
    val label: String
) {
    ALL("all", "All News"),
    UGANDA("uganda", "Uganda"),
    WORLD("world", "World"),
    ENTERTAINMENT("entertainment", "Cinema & Arts"),
    SPORTS("sports", "Sports"),
    BUSINESS("business", "Business")
}

data class NewsFeedSource(
    val id: String,
    val name: String,
    val url: String,
    val category: NewsCategory,
    val isUgandaFocus: Boolean = false
)

data class NewsArticle(
    val id: String,
    val title: String,
    val summary: String,
    val fullText: String = summary,
    val link: String,
    val sourceName: String,
    val imageUrl: String?,
    val publishedAtMillis: Long,
    val category: NewsCategory,
    val isUgandaFocus: Boolean
) {
    val hasEmbeddedFullText: Boolean
        get() = fullText.length > summary.length + 80 || fullText.contains("\n\n")
}
