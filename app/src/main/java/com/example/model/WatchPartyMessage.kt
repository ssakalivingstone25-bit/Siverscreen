package com.example.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ServerTimestamp

enum class WatchPartyReaction(
    val code: String,
    val label: String,
    val defaultQuickMessage: String
) {
    CHAT("CHAT", "Chat", "Joining the Watch Party!"),
    GOAL("GOAL", "Goal", "GOAL! What a strike!"),
    FIRE("FIRE", "Fire", "This moment is pure fire!"),
    VJ_CLASSIC("VJ_CLASSIC", "VJ Classic", "Classic VJ commentary right there!"),
    LAUGH("LAUGH", "Laugh", "Haha, priceless moment!"),
    CLAP("CLAP", "Clap", "Big applause for that performance!");

    companion object {
        fun fromCode(code: String?): WatchPartyReaction =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: CHAT
    }
}

@Keep
@Immutable
data class WatchPartyMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val userId: String = "",
    val senderName: String = "Film Fan",
    val reactionType: String = WatchPartyReaction.CHAT.code,
    val message: String = "",
    val cheersCount: Long = 0L,
    val isPublic: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        private const val MAX_ROOM_ID_LEN = 128
        private const val MAX_SENDER_NAME_LEN = 60
        private const val MAX_MESSAGE_LEN = 280
        private val INVALID_ID_CHARS = Regex("[^a-zA-Z0-9_-]+")

        fun sanitizeRoomId(raw: String, fallbackPrefix: String = "room"): String {
            val cleaned = raw.trim()
                .replace(INVALID_ID_CHARS, "_")
                .replace(Regex("_+"), "_")
                .trim('_', '-')
                .take(MAX_ROOM_ID_LEN)
            return if (cleaned.isNotBlank()) cleaned else "${fallbackPrefix}_general"
        }

        fun matchRoomId(matchKeyOrId: String): String {
            val segment = sanitizeRoomId(matchKeyOrId, fallbackPrefix = "fixture")
            return ("match_$segment").take(MAX_ROOM_ID_LEN)
        }

        fun movieRoomId(movieId: String): String {
            val segment = sanitizeRoomId(movieId, fallbackPrefix = "cinema")
            return ("movie_$segment").take(MAX_ROOM_ID_LEN)
        }

        fun createPayload(
            roomId: String,
            userId: String,
            senderName: String,
            reactionType: WatchPartyReaction,
            messageText: String
        ): Map<String, Any> {
            val safeRoomId = sanitizeRoomId(roomId)
            val safeUserId = userId.trim().take(128)
            require(safeUserId.isNotBlank()) { "Authenticated userId is required." }
            val safeSenderName = senderName.trim().take(MAX_SENDER_NAME_LEN).ifBlank { "Film Fan" }
            val safeMessage = messageText.trim()
                .ifBlank { reactionType.defaultQuickMessage }
                .take(MAX_MESSAGE_LEN)

            return mapOf(
                "roomId" to safeRoomId,
                "userId" to safeUserId,
                "senderName" to safeSenderName,
                "reactionType" to reactionType.code,
                "message" to safeMessage,
                "cheersCount" to 0,
                "isPublic" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        }

        fun cheerUpdatePayload(): Map<String, Any> = mapOf(
            "cheersCount" to FieldValue.increment(1L),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}
