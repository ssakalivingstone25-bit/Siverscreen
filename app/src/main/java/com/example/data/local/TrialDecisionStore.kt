package com.example.data.local

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TrialDecision {
    UNDECIDED,
    ACCEPTED_TRIAL,
    DECLINED_AD_SUPPORTED
}

/**
 * Stores whether a signed-in user has explicitly accepted the 7-day free trial or chosen
 * the free ad-supported tier. Ensures existing and new users are only prompted once.
 */
class TrialDecisionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getDecision(userId: String): TrialDecision {
        if (userId.isBlank()) return TrialDecision.UNDECIDED
        val raw = prefs.getString(keyForUser(userId), null) ?: return TrialDecision.UNDECIDED
        return when (raw) {
            "accepted" -> TrialDecision.ACCEPTED_TRIAL
            "declined" -> TrialDecision.DECLINED_AD_SUPPORTED
            else -> TrialDecision.UNDECIDED
        }
    }

    fun hasUserDecided(userId: String): Boolean =
        getDecision(userId) != TrialDecision.UNDECIDED

    fun setDecision(userId: String, decision: TrialDecision) {
        if (userId.isBlank()) return
        val value = when (decision) {
            TrialDecision.ACCEPTED_TRIAL -> "accepted"
            TrialDecision.DECLINED_AD_SUPPORTED -> "declined"
            TrialDecision.UNDECIDED -> null
        }
        if (value != null) {
            prefs.edit().putString(keyForUser(userId), value).apply()
        } else {
            prefs.edit().remove(keyForUser(userId)).apply()
        }
        _decisionUpdateTick.value += 1
    }

    companion object {
        private const val PREFS_NAME = "silverscreen_trial_decision_prefs"
        private const val KEY_PREFIX = "trial_choice_decision_v1_"

        private fun keyForUser(userId: String): String = "$KEY_PREFIX$userId"

        private val _decisionUpdateTick = MutableStateFlow(0)
        val decisionUpdateTick: StateFlow<Int> = _decisionUpdateTick.asStateFlow()
    }
}
