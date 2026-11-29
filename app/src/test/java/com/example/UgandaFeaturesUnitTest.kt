package com.example

import com.example.data.local.DataUsageEstimator
import com.example.data.local.NightBundleScheduleCalculator
import com.example.model.KibandaMessage
import com.example.model.KibandaReactionType
import com.example.model.KibandaRoomIds
import com.example.model.MembershipPassIntent
import com.example.model.MobileMoneyNetwork
import com.example.model.UgandaPassPlan
import com.example.model.UgandaPhoneValidator
import com.example.model.VideoQualityPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class UgandaFeaturesUnitTest {

    @Test
    fun `phone validator normalizes MTN and Airtel formats into E164`() {
        assertEquals("+256772123456", UgandaPhoneValidator.normalizeOrNull("0772123456"))
        assertEquals("+256772123456", UgandaPhoneValidator.normalizeOrNull("+256 772 123 456"))
        assertEquals("+256701987654", UgandaPhoneValidator.normalizeOrNull("256701987654"))
        assertEquals("+256752112233", UgandaPhoneValidator.normalizeOrNull("752-112-233"))

        assertNull(UgandaPhoneValidator.normalizeOrNull("07721234")) // too short
        assertNull(UgandaPhoneValidator.normalizeOrNull("0800123456")) // not 07X
        assertNull(UgandaPhoneValidator.normalizeOrNull("+254712345678")) // Kenya number
        assertFalse(UgandaPhoneValidator.isValid(""))
    }

    @Test
    fun `phone validator detects MTN and Airtel prefixes`() {
        assertEquals(MobileMoneyNetwork.MTN_MOMO, UgandaPhoneValidator.detectSuggestedNetwork("0772123456"))
        assertEquals(MobileMoneyNetwork.MTN_MOMO, UgandaPhoneValidator.detectSuggestedNetwork("+256782123456"))
        assertEquals(MobileMoneyNetwork.MTN_MOMO, UgandaPhoneValidator.detectSuggestedNetwork("0761234567"))
        assertEquals(MobileMoneyNetwork.AIRTEL_MONEY, UgandaPhoneValidator.detectSuggestedNetwork("0701123456"))
        assertEquals(MobileMoneyNetwork.AIRTEL_MONEY, UgandaPhoneValidator.detectSuggestedNetwork("0752123456"))
        assertEquals(MobileMoneyNetwork.AIRTEL_MONEY, UgandaPhoneValidator.detectSuggestedNetwork("0740123456"))
    }

    @Test
    fun `pass intent payload emits exact rules-compliant fields and pending_gateway status`() {
        val payload = MembershipPassIntent.createPayload(
            userId = "uid_kampala",
            plan = UgandaPassPlan.WEEKEND_KIBANDA,
            network = MobileMoneyNetwork.MTN_MOMO,
            normalizedPhone = "+256772123456"
        )
        assertEquals(
            setOf(
                "userId",
                "planCode",
                "planLabel",
                "amountUgx",
                "network",
                "phoneNumber",
                "status",
                "createdAt",
                "updatedAt"
            ),
            payload.keys
        )
        assertEquals("pending_gateway", payload["status"])
        assertEquals(4000L, payload["amountUgx"])
        assertEquals("mtn_momo", payload["network"])
    }

    @Test
    fun `data usage estimator reduces bitrate sharply for audio-only and 360p`() {
        val audioMb = DataUsageEstimator.estimateHourlyMb(VideoQualityPreset.HIGH_1080P, isAudioOnly = true)
        val sd360Mb = DataUsageEstimator.estimateHourlyMb(VideoQualityPreset.DATA_SAVER_360P, isAudioOnly = false)
        val hd1080Mb = DataUsageEstimator.estimateHourlyMb(VideoQualityPreset.HIGH_1080P, isAudioOnly = false)

        assertTrue(audioMb < sd360Mb)
        assertTrue(sd360Mb < hd1080Mb)
        assertEquals("Audio ~29 MB/hr", DataUsageEstimator.formatHourlyEstimate(VideoQualityPreset.AUTO_HD, isAudioOnly = true))
    }

    @Test
    fun `night bundle window covers 00_00 through 05_55 and schedules next 00_05 outside window`() {
        val kampalaTz = TimeZone.getTimeZone("Africa/Kampala")
        fun timeAt(hour: Int, minute: Int): Long {
            return Calendar.getInstance(kampalaTz).apply {
                set(2026, Calendar.MAY, 10, hour, minute, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        assertFalse(NightBundleScheduleCalculator.isWithinNightWindow(timeAt(23, 59), kampalaTz))
        assertTrue(NightBundleScheduleCalculator.isWithinNightWindow(timeAt(0, 0), kampalaTz))
        assertTrue(NightBundleScheduleCalculator.isWithinNightWindow(timeAt(3, 30), kampalaTz))
        assertTrue(NightBundleScheduleCalculator.isWithinNightWindow(timeAt(5, 55), kampalaTz))
        assertFalse(NightBundleScheduleCalculator.isWithinNightWindow(timeAt(6, 0), kampalaTz))

        val eveningTrigger = NightBundleScheduleCalculator.nextNightWindowTriggerMillis(timeAt(20, 15), kampalaTz)
        val triggerCal = Calendar.getInstance(kampalaTz).apply { timeInMillis = eveningTrigger }
        assertEquals(0, triggerCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(5, triggerCal.get(Calendar.MINUTE))
    }

    @Test
    fun `kibanda room ids and message payload satisfy firestore validation rules`() {
        val matchRoom = KibandaRoomIds.forLiveMatch("upl match#1!", "KCCA vs Vipers")
        val movieRoom = KibandaRoomIds.forCinemaMovie("ab-12", "Neon Horizon")
        assertTrue(Regex("^[a-zA-Z0-9_\\-]+$").matches(matchRoom))
        assertTrue(Regex("^[a-zA-Z0-9_\\-]+$").matches(movieRoom))
        assertTrue(matchRoom.startsWith("match_"))
        assertTrue(movieRoom.startsWith("movie_"))

        val payload = KibandaMessage.createPayload(
            roomId = matchRoom,
            userId = "uid_1",
            senderName = "   ",
            reactionType = KibandaReactionType.GOAL,
            message = "GOOOAL!"
        )
        assertEquals(
            setOf(
                "roomId",
                "userId",
                "senderName",
                "reactionType",
                "message",
                "cheersCount",
                "isPublic",
                "createdAt",
                "updatedAt"
            ),
            payload.keys
        )
        assertEquals("SilverScreen Fan", payload["senderName"])
        assertEquals(0L, payload["cheersCount"])
        assertEquals(true, payload["isPublic"])
    }
}
