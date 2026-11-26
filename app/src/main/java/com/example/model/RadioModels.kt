package com.example.model

import androidx.compose.runtime.Immutable

enum class RadioCategory(val id: String, val label: String) {
    ALL("all", "All Stations"),
    UGANDA_FM("uganda", "Uganda FM"),
    MUSIC("music", "Music & Hits"),
    TALK_NEWS("talk", "Talk & Sports")
}

@Immutable
data class RadioStation(
    val id: String,
    val name: String,
    val frequency: String,
    val tagline: String,
    val category: RadioCategory,
    val streamUrl: String,
    val bitrateKbps: Int = 96,
    val country: String = "Uganda",
    val logoUrl: String = "",
    val isUgandan: Boolean = true
)
