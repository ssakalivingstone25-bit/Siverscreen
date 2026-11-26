package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class LiveNewsBroadcast(
    @DocumentId val id: String = "",
    val publisherId: String = "",
    val title: String = "",
    val category: String = "General News",
    val broadcasterName: String = "",
    val streamUrl: String = "",
    val qualityLabel: String = "HD Live",
    val description: String = "",
    val liveNow: Boolean = true,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        fun createPayload(
            publisherId: String,
            title: String,
            category: String,
            broadcasterName: String,
            streamUrl: String,
            qualityLabel: String,
            description: String,
            liveNow: Boolean,
            active: Boolean
        ): Map<String, Any> = mapOf(
            "publisherId" to publisherId,
            "title" to title.trim().take(160).ifBlank { "Live Broadcast" },
            "category" to category.trim().take(80).ifBlank { "General News" },
            "broadcasterName" to broadcasterName.trim().take(80).ifBlank { "Live Broadcaster" },
            "streamUrl" to streamUrl.trim().take(1000),
            "qualityLabel" to qualityLabel.trim().take(40).ifBlank { "HD Live" },
            "description" to description.trim().take(500),
            "liveNow" to liveNow,
            "active" to active,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}
