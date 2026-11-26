package com.example.model

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class MatchChatMessage(
    @DocumentId val id: String = "",
    val matchKey: String = "",
    val senderName: String = "",
    val text: String = "",
    val timestampMillis: Long = System.currentTimeMillis(),
    val likes: Int = 0
) {
    fun toMap(): Map<String, Any> = mapOf(
        "matchKey" to matchKey,
        "senderName" to senderName,
        "text" to text,
        "timestampMillis" to timestampMillis,
        "likes" to likes
    )
}
