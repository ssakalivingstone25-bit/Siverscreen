package com.example.ui.ai

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface CoachUiState {
    data object Idle : CoachUiState
    data object Loading : CoachUiState
    data class Success(val analysisText: String) : CoachUiState
    data class Error(val message: String) : CoachUiState
}

class SilverAiCoachViewModel : ViewModel() {
    private val TAG = "SilverAiCoachVM"

    private val _uiState = MutableStateFlow<CoachUiState>(CoachUiState.Idle)
    val uiState: StateFlow<CoachUiState> = _uiState.asStateFlow()

    fun analyzeMatch(matchSummary: String) {
        viewModelScope.launch {
            _uiState.value = CoachUiState.Loading
            try {
                delay(1000L)
                val analysis = buildString {
                    append("🛡️ **Tactical Shape & Formation Analysis**\n")
                    append("• Both sides are operating with high-intensity pressing structures.\n")
                    append("• Midfield battle is heavily concentrated in Zone 14, dictating transition speed.\n\n")
                    append("⚡ **Key Player Matchups & Momentum**\n")
                    append("• Winger duels on the flanks are stretching the defensive blocks.\n")
                    append("• Set-piece routines will likely break the deadlock given the defensive aerial height.\n\n")
                    append("📈 **SilverAI Predictive Outlook**\n")
                    append("• Expect tactical substitutions around the 60th minute to inject pace in transition.\n")
                    append("• Match context: $matchSummary\n")
                }
                _uiState.value = CoachUiState.Success(analysis)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Coach analysis failed", e)
                _uiState.value = CoachUiState.Error("Failed to generate tactical analysis.")
            }
        }
    }
}
