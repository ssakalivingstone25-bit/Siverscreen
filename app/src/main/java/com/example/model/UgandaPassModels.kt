package com.example.model

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MobileMoneyNetwork(
    val code: String,
    val displayName: String,
    val prefixHint: String
) {
    MTN_MOMO(
        code = "mtn_momo",
        displayName = "MTN MoMo",
        prefixHint = "077 / 078 / 076"
    ),
    AIRTEL_MONEY(
        code = "airtel_money",
        displayName = "Airtel Money",
        prefixHint = "070 / 075 / 074"
    );

    companion object {
        fun fromCode(code: String): MobileMoneyNetwork? =
            entries.firstOrNull { it.code == code }
    }
}

@Immutable
enum class UgandaPassPlan(
    val code: String,
    val title: String,
    val priceUgx: Int,
    val formattedPrice: String,
    val durationLabel: String,
    val durationDays: Int,
    val badgeText: String?
) {
    DAILY_PASS(
        code = "daily_ugx_1500",
        title = "Daily Pass",
        priceUgx = 1_500,
        formattedPrice = "UGX 1,500",
        durationLabel = "24 hours full access",
        durationDays = 1,
        badgeText = "QUICK TONIGHT"
    ),
    WEEKEND_KIBANDA(
        code = "weekend_ugx_4000",
        title = "Weekend Kibanda",
        priceUgx = 4_000,
        formattedPrice = "UGX 4,000",
        durationLabel = "3 days Fri–Sun",
        durationDays = 3,
        badgeText = "POPULAR"
    ),
    MONTHLY_PRO(
        code = "monthly_ugx_12000",
        title = "Monthly Pro Pass",
        priceUgx = 12_000,
        formattedPrice = "UGX 12,000",
        durationLabel = "30 days unlimited",
        durationDays = 30,
        badgeText = "BEST VALUE"
    );

    companion object {
        fun fromCode(code: String): UgandaPassPlan? =
            entries.firstOrNull { it.code == code }
    }
}

object UgandaPhoneValidator {
    private val ugandaE164DigitsRegex = Regex("^2567[0-9]{8}$")

    /**
     * Normalizes Ugandan mobile numbers formatted as 0772123456, +256772123456, 256772123456,
     * or 772123456 into canonical E.164 `+2567XXXXXXXX`. Returns null when invalid.
     */
    fun normalizeOrNull(rawInput: String): String? {
        val stripped = rawInput.trim().replace(Regex("[\\s\\-().+]"), "")
        val digits = when {
            stripped.length == 10 && stripped.startsWith("07") -> "256" + stripped.substring(1)
            stripped.length == 9 && stripped.startsWith("7") -> "256$stripped"
            stripped.length == 12 && stripped.startsWith("2567") -> stripped
            else -> return null
        }
        return if (ugandaE164DigitsRegex.matches(digits)) "+$digits" else null
    }

    fun isValid(rawInput: String): Boolean = normalizeOrNull(rawInput) != null

    fun detectSuggestedNetwork(rawInput: String): MobileMoneyNetwork? {
        val normalized = normalizeOrNull(rawInput) ?: return null
        val prefixTwo = normalized.substring(4, 6) // after "+256" -> e.g. "77", "70"
        return when (prefixTwo) {
            "77", "78", "76", "79" -> MobileMoneyNetwork.MTN_MOMO
            "70", "75", "74" -> MobileMoneyNetwork.AIRTEL_MONEY
            else -> null
        }
    }

    fun formatLocalDisplay(normalizedPhone: String): String {
        val norm = normalizeOrNull(normalizedPhone) ?: return normalizedPhone
        // +256 772 123 456
        return "${norm.substring(0, 4)} ${norm.substring(4, 7)} ${norm.substring(7, 10)} ${norm.substring(10)}"
    }
}

@Keep
@IgnoreExtraProperties
data class MembershipPassIntent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val planCode: String = "",
    val planLabel: String = "",
    val amountUgx: Long = 0L,
    val network: String = "",
    val phoneNumber: String = "",
    val status: String = STATUS_PENDING_GATEWAY,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        const val STATUS_PENDING_GATEWAY = "pending_gateway"
        const val STATUS_CANCELLED = "cancelled"

        fun createPayload(
            userId: String,
            plan: UgandaPassPlan,
            network: MobileMoneyNetwork,
            normalizedPhone: String
        ): Map<String, Any> = mapOf(
            "userId" to userId,
            "planCode" to plan.code,
            "planLabel" to plan.title,
            "amountUgx" to plan.priceUgx.toLong(),
            "network" to network.code,
            "phoneNumber" to normalizedPhone,
            "status" to STATUS_PENDING_GATEWAY,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
    }
}
