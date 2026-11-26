package com.example.model

import androidx.compose.runtime.Immutable

enum class HighlightFilter(val id: String, val label: String) {
    ALL("all", "All Highlights"),
    PREMIER_LEAGUE("epl", "Premier League"),
    LA_LIGA("laliga", "La Liga"),
    UCL_EURO("ucl", "UCL & Euro"),
    SERIE_A_BUNDESLIGA("italy_germany", "Serie A & Bundesliga")
}

@Immutable
data class FootballHighlight(
    val id: String,
    val title: String,
    val competition: String,
    val thumbnailUrl: String,
    val videoPageUrl: String,
    val embedUrl: String = "",
    val embedHtml: String = "",
    val publishedAtMillis: Long = 0L,
    val sourceName: String = "Official Highlights"
)
