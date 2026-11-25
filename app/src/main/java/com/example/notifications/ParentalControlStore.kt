package com.example.notifications

import android.content.Context

class ParentalControlStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("silverscreen_parental_prefs", Context.MODE_PRIVATE)

    fun isKidsModeEnabled(): Boolean = prefs.getBoolean(KEY_KIDS_MODE, false)

    fun setKidsModeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_KIDS_MODE, enabled).apply()
    }

    fun getPin(): String = prefs.getString(KEY_PIN, "1234") ?: "1234"

    fun setPin(pin: String) {
        prefs.edit().putString(KEY_PIN, pin).apply()
    }

    companion object {
        private const val KEY_KIDS_MODE = "kids_mode_active"
        private const val KEY_PIN = "parental_pin_code"
    }
}
