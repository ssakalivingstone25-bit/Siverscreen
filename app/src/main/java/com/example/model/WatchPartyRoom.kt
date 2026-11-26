package com.example.model

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class WatchPartyRoom(
    @DocumentId val id: String = "",
    val roomName: String = "",
    val hostName: String = "",
    val mediaTitle: String = "",
    val mediaUrl: String = "",
    val currentPositionMs: Long = 0L,
    val isPlaying: Boolean = true,
    val participantsCount: Int = 1,
    val createdAtMillis: Long = System.currentTimeMillis()
) {
    fun toMap(): Map<String, Any> = mapOf(
        "roomName" to roomName,
        "hostName" to hostName,
        "mediaTitle" to mediaTitle,
        "mediaUrl" to mediaUrl,
        "currentPositionMs" to currentPositionMs,
        "isPlaying" to isPlaying,
        "participantsCount" to participantsCount,
        "createdAtMillis" to createdAtMillis
    )
}
