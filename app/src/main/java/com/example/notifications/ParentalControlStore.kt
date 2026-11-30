package com.example.notifications

import android.content.Context
import com.example.model.PublishedMovie
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ParentalControlStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    init {
        // Initialize state flow with persisted value if not yet synchronized
        val stored = prefs.getBoolean(KEY_KIDS_MODE, false)
        _isKidsMode.value = stored
    }

    fun isKidsModeEnabled(): Boolean = prefs.getBoolean(KEY_KIDS_MODE, false)

    fun setKidsModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KIDS_MODE, enabled).apply()
        _isKidsMode.value = enabled
    }

    fun getPin(): String = prefs.getString(KEY_PIN, DEFAULT_PIN) ?: DEFAULT_PIN

    fun setPin(pin: String) {
        prefs.edit().putString(KEY_PIN, pin).apply()
    }

    companion object {
        private const val PREFS_NAME = "silverscreen_parental_prefs"
        private const val KEY_KIDS_MODE = "kids_mode_active"
        private const val KEY_PIN = "parental_pin_code"
        const val DEFAULT_PIN = "1234"

        // Restricted mature genre IDs (Horror=27, Crime=80, Thriller=53)
        val RESTRICTED_GENRE_IDS = setOf(27L, 80L, 53L)

        // Family-friendly genre IDs (Animation=16, Comedy=35, Adventure=12, Family=10751, Fantasy=14)
        val KIDS_ALLOWED_GENRE_IDS = setOf(16L, 35L, 12L, 10751L, 14L)

        private val _isKidsMode = MutableStateFlow(false)
        val isKidsModeFlow: StateFlow<Boolean> = _isKidsMode.asStateFlow()

        fun isKidsModeActive(): Boolean = _isKidsMode.value

        fun isKidsSafe(movie: PublishedMovie): Boolean {
            // Strictly exclude movies with mature genres
            if (movie.genreIds.any { it in RESTRICTED_GENRE_IDS }) {
                return false
            }
            // Allow if it contains a verified family/animation/comedy/adventure genre
            if (movie.genreIds.any { it in KIDS_ALLOWED_GENRE_IDS }) {
                return true
            }
            // If movie has no explicit genre tags, check for mature text tokens in overview or title
            val combinedText = "${movie.title} ${movie.overview}".lowercase()
            val matureKeywords = listOf("horror", "murder", "explicit", "nudity", "massacre", "erotic", "kill")
            return matureKeywords.none { combinedText.contains(it) }
        }
    }
}
