package com.example.notifications

import androidx.compose.runtime.Immutable
import com.example.model.FootballMatch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

@Immutable
data class GoalAlertEvent(
    val id: String,
    val match: FootballMatch,
    val scoringSideLabel: String,
    val headline: String,
    val detail: String,
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * Shared real-time event bus emitting live goal alerts immediately to both the active UI
 * (floating pop-up overlay anywhere in the app) and notification logs.
 */
object FootballGoalAlertBus {

    private val _events = MutableSharedFlow<GoalAlertEvent>(extraBufferCapacity = 12)
    val events: SharedFlow<GoalAlertEvent> = _events.asSharedFlow()

    private val _activePopup = MutableStateFlow<GoalAlertEvent?>(null)
    val activePopup: StateFlow<GoalAlertEvent?> = _activePopup.asStateFlow()

    fun emitGoal(event: GoalAlertEvent) {
        _activePopup.value = event
        _events.tryEmit(event)
    }

    fun dismissPopup(eventId: String? = null) {
        val current = _activePopup.value ?: return
        if (eventId == null || current.id == eventId) {
            _activePopup.value = null
        }
    }

    fun clearForTests() {
        _activePopup.value = null
    }
}
