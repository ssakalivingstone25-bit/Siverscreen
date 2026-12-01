package com.example.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.example.data.local.TrialDecision
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.ceil

@Keep
@IgnoreExtraProperties
data class MembershipStatusDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val planStatus: String = PLAN_TRIAL,
    @ServerTimestamp val trialStartedAt: Timestamp? = null,
    val paidUntil: Timestamp? = null,
    val paymentProvider: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val DOC_ID_STATUS = "status"
        const val PLAN_TRIAL = "trial"
        const val PLAN_AD_SUPPORTED = "ad_supported"
        const val PLAN_ACTIVE_PAID = "active_paid"
        const val PLAN_EXPIRED = "expired"
        const val PLAN_REVOKED = "revoked"

        fun createTrialPayload(userId: String): Map<String, Any> = mapOf(
            "userId" to userId,
            "planStatus" to PLAN_TRIAL,
            "trialStartedAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}

@Immutable
sealed interface TrialEntitlementState {
    val hasPremiumAccess: Boolean

    @Immutable
    data object Guest : TrialEntitlementState {
        override val hasPremiumAccess: Boolean = false
    }

    @Immutable
    data object Loading : TrialEntitlementState {
        override val hasPremiumAccess: Boolean = false
    }

    @Immutable
    data object CuratorUnlimited : TrialEntitlementState {
        override val hasPremiumAccess: Boolean = true
    }

    @Immutable
    data class ActiveTrial(
        val daysRemaining: Int,
        val totalTrialDays: Int = TrialEntitlementCalculator.TRIAL_DURATION_DAYS,
        val isExpiringSoon: Boolean = daysRemaining <= TrialEntitlementCalculator.EXPIRING_SOON_THRESHOLD_DAYS,
        val startedAtMillis: Long = 0L,
        val expiresAtMillis: Long = 0L
    ) : TrialEntitlementState {
        override val hasPremiumAccess: Boolean = true
    }

    @Immutable
    data class ActiveSubscription(
        val daysRemaining: Int,
        val paymentProvider: String = "",
        val expiresAtMillis: Long = 0L
    ) : TrialEntitlementState {
        override val hasPremiumAccess: Boolean = true
    }

    @Immutable
    data class FreeAdSupported(
        val awaitingTrialChoice: Boolean = false,
        val hasAcceptedTrialBefore: Boolean = false
    ) : TrialEntitlementState {
        override val hasPremiumAccess: Boolean = false
    }

    @Immutable
    data class TrialExpired(
        val endedDaysAgo: Int = 0,
        val startedAtMillis: Long = 0L,
        val expiredAtMillis: Long = 0L
    ) : TrialEntitlementState {
        override val hasPremiumAccess: Boolean = false
    }

    @Immutable
    data class Error(
        val message: String
    ) : TrialEntitlementState {
        override val hasPremiumAccess: Boolean = false
    }
}

object TrialEntitlementCalculator {
    const val TRIAL_DURATION_DAYS = 7
    const val EXPIRING_SOON_THRESHOLD_DAYS = 2
    const val DAY_MILLIS = 24L * 60L * 60L * 1000L
    const val TRIAL_DURATION_MILLIS = TRIAL_DURATION_DAYS * DAY_MILLIS

    fun evaluate(
        doc: MembershipStatusDocument?,
        isCuratorAdmin: Boolean,
        isSignedIn: Boolean,
        trialDecision: TrialDecision = TrialDecision.ACCEPTED_TRIAL,
        nowMillis: Long = System.currentTimeMillis()
    ): TrialEntitlementState {
        if (!isSignedIn) return TrialEntitlementState.Guest
        if (isCuratorAdmin) return TrialEntitlementState.CuratorUnlimited
        if (doc == null) {
            return when (trialDecision) {
                TrialDecision.UNDECIDED -> TrialEntitlementState.FreeAdSupported(
                    awaitingTrialChoice = true,
                    hasAcceptedTrialBefore = false
                )
                TrialDecision.DECLINED_AD_SUPPORTED -> TrialEntitlementState.FreeAdSupported(
                    awaitingTrialChoice = false,
                    hasAcceptedTrialBefore = false
                )
                TrialDecision.ACCEPTED_TRIAL -> TrialEntitlementState.Loading
            }
        }

        return evaluateFields(
            planStatus = doc.planStatus,
            trialStartedAtMillis = doc.trialStartedAt?.toDate()?.time,
            paidUntilMillis = doc.paidUntil?.toDate()?.time,
            paymentProvider = doc.paymentProvider,
            isCuratorAdmin = false,
            isSignedIn = true,
            trialDecision = trialDecision,
            nowMillis = nowMillis
        )
    }

    fun evaluateFields(
        planStatus: String,
        trialStartedAtMillis: Long?,
        paidUntilMillis: Long?,
        paymentProvider: String = "",
        isCuratorAdmin: Boolean,
        isSignedIn: Boolean,
        trialDecision: TrialDecision = TrialDecision.ACCEPTED_TRIAL,
        nowMillis: Long
    ): TrialEntitlementState {
        if (!isSignedIn) return TrialEntitlementState.Guest
        if (isCuratorAdmin) return TrialEntitlementState.CuratorUnlimited

        if (planStatus == MembershipStatusDocument.PLAN_REVOKED) {
            return TrialEntitlementState.TrialExpired(endedDaysAgo = 0)
        }

        if (planStatus == MembershipStatusDocument.PLAN_ACTIVE_PAID && paidUntilMillis != null) {
            if (paidUntilMillis > nowMillis) {
                val remainingMs = paidUntilMillis - nowMillis
                val daysLeft = ceil(remainingMs.toDouble() / DAY_MILLIS).toInt().coerceAtLeast(1)
                return TrialEntitlementState.ActiveSubscription(
                    daysRemaining = daysLeft,
                    paymentProvider = paymentProvider,
                    expiresAtMillis = paidUntilMillis
                )
            }
        }

        if (planStatus == MembershipStatusDocument.PLAN_EXPIRED) {
            val started = trialStartedAtMillis ?: 0L
            val expired = if (started > 0L) started + TRIAL_DURATION_MILLIS else 0L
            val endedAgo = if (expired in 1..nowMillis) {
                ((nowMillis - expired) / DAY_MILLIS).toInt()
            } else {
                0
            }
            return TrialEntitlementState.TrialExpired(
                endedDaysAgo = endedAgo,
                startedAtMillis = started,
                expiredAtMillis = expired
            )
        }

        // If the 7-day window already elapsed in Firestore, mark expired without re-prompting.
        if (trialStartedAtMillis != null) {
            val effectiveNow = maxOf(nowMillis, trialStartedAtMillis)
            val expiresAtMs = trialStartedAtMillis + TRIAL_DURATION_MILLIS
            if (effectiveNow >= expiresAtMs) {
                val endedAgo = ((effectiveNow - expiresAtMs) / DAY_MILLIS).toInt().coerceAtLeast(0)
                return TrialEntitlementState.TrialExpired(
                    endedDaysAgo = endedAgo,
                    startedAtMillis = trialStartedAtMillis,
                    expiredAtMillis = expiresAtMs
                )
            }
        }

        if (planStatus == MembershipStatusDocument.PLAN_AD_SUPPORTED ||
            trialDecision == TrialDecision.DECLINED_AD_SUPPORTED
        ) {
            return TrialEntitlementState.FreeAdSupported(
                awaitingTrialChoice = false,
                hasAcceptedTrialBefore = trialStartedAtMillis != null
            )
        }

        if (trialDecision == TrialDecision.UNDECIDED) {
            return TrialEntitlementState.FreeAdSupported(
                awaitingTrialChoice = true,
                hasAcceptedTrialBefore = trialStartedAtMillis != null
            )
        }

        if (trialStartedAtMillis == null) {
            return TrialEntitlementState.ActiveTrial(
                daysRemaining = TRIAL_DURATION_DAYS,
                isExpiringSoon = false,
                startedAtMillis = nowMillis,
                expiresAtMillis = nowMillis + TRIAL_DURATION_MILLIS
            )
        }

        val effectiveNow = maxOf(nowMillis, trialStartedAtMillis)
        val expiresAtMs = trialStartedAtMillis + TRIAL_DURATION_MILLIS
        val remainingMs = expiresAtMs - effectiveNow
        val daysLeft = ceil(remainingMs.toDouble() / DAY_MILLIS)
            .toInt()
            .coerceIn(1, TRIAL_DURATION_DAYS)
        return TrialEntitlementState.ActiveTrial(
            daysRemaining = daysLeft,
            isExpiringSoon = daysLeft <= EXPIRING_SOON_THRESHOLD_DAYS,
            startedAtMillis = trialStartedAtMillis,
            expiresAtMillis = expiresAtMs
        )
    }
}
