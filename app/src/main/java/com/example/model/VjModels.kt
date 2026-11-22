package com.example.model

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable

@Immutable
data class VjMoviePick(
    val movieId: Int,
    val vjId: String,
    val vjName: String,
    val commentaryNote: String,
    val highlightTag: String
)

@Immutable
data class VjProfile(
    val id: String,
    val name: String,
    val handle: String,
    val specialty: String,
    val tagline: String,
    val bio: String,
    val narrationStyle: String,
    val specialtyGenreIds: List<Int>,
    @DrawableRes val avatarRes: Int,
    val picks: List<VjMoviePick>
)
