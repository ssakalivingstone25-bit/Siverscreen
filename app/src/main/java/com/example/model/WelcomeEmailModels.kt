package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class WelcomeEmailRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val recipientEmail: String = "",
    val status: String = STATUS_SENT,
    val provider: String = PROVIDER_BACKEND_PROXY,
    @ServerTimestamp val sentAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val COLLECTION_ONBOARDING = "onboarding"
        const val DOC_ID_WELCOME_EMAIL = "welcome_email"
        const val COLLECTION_APP_CONFIG = "appConfig"
        const val DOC_ID_WELCOME_EMAIL_CONFIG = "welcomeEmail"
        const val STATUS_SENT = "sent"
        const val PROVIDER_BACKEND_PROXY = "backend_proxy"

        fun createPayload(
            userId: String,
            recipientEmail: String
        ): Map<String, Any> = mapOf(
            "userId" to userId,
            "recipientEmail" to recipientEmail,
            "status" to STATUS_SENT,
            "provider" to PROVIDER_BACKEND_PROXY,
            "sentAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

sealed interface WelcomeEmailDispatchResult {
    data object Sent : WelcomeEmailDispatchResult
    data object AlreadySent : WelcomeEmailDispatchResult
    data object NotFirstSignIn : WelcomeEmailDispatchResult
    data object MissingEmail : WelcomeEmailDispatchResult
    data object MissingAuthToken : WelcomeEmailDispatchResult
    data object NotConfigured : WelcomeEmailDispatchResult
    data class Failed(val statusCode: Int? = null, val reason: String) : WelcomeEmailDispatchResult
}
