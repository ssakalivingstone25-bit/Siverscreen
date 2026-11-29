package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

enum class KibandaReactionType(
    val code: String,
    val badgeLabel: String,
    val quickPostText: String
) {
    CHAT("CHAT", "Chat", ""),
    GOAL("GOAL", "GOAL!", "GOOOAL! Kibanda shaking!"),
    FIRE("FIRE", "FIRE", "What a moment! Pure fire!"),
    VJ_CLASSIC("VJ_CLASSIC", "VJ CLASSIC", "This VJ commentary is top tier!"),
    LAUGH("LAUGH", "HAHA", "Hahaha classic scene!"),
    CLAP("CLAP", "CLAP", "Big applause for that play!");

    companion object {
        fun fromCode(raw: String?): KibandaReactionType =
            entries.firstOrNull { it.code == raw } ?: CHAT
    }
}

@Keep
@IgnoreExtraProperties
data class KibandaMessage(
    @DocumentId val id: String = "",
    val roomId: String = "",
    val userId: String = "",
    val senderName: String = "",
    val reactionType: String = KibandaReactionType.CHAT.code,
    val message: String = "",
    val cheersCount: Long = 0L,
    @get:PropertyName("isPublic")
    @PropertyName("isPublic")
    val isPublic: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val reactionEnum: KibandaReactionType
        get() = KibandaReactionType.fromCode(reactionType)

    companion object {
        const val MAX_SENDER_NAME_LEN = 60
        const val MAX_MESSAGE_LEN = 280

        fun createPayload(
            roomId: String,
            userId: String,
            senderName: String,
            reactionType: KibandaReactionType,
            message: String
        ): Map<String, Any> = mapOf(
            "roomId" to roomId,
            "userId" to userId,
            "senderName" to senderName.trim().ifBlank { "SilverScreen Fan" }.take(MAX_SENDER_NAME_LEN),
            "reactionType" to reactionType.code,
            "message" to message.trim().take(MAX_MESSAGE_LEN),
            "cheersCount" to 0L,
            "isPublic" to true,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

object KibandaRoomIds {
    private val sanitizeRegex = Regex("[^a-zA-Z0-9_\\-]+")

    fun forLiveMatch(channelId: String, title: String): String {
        val raw = channelId.trim().ifBlank { title.trim() }.ifBlank { "live_match" }
        val clean = raw.replace(sanitizeRegex, "_").trim('_').take(100).ifBlank { "live_match" }
        return "match_$clean"
    }

    fun forCinemaMovie(movieId: String, title: String): String {
        val raw = movieId.trim().ifBlank { title.trim() }.ifBlank { "cinema" }
        val clean = raw.replace(sanitizeRegex, "_").trim('_').take(100).ifBlank { "cinema" }
        return "movie_$clean"
    }
}
