package com.example

import com.example.util.FestiveSeason
import com.example.util.FestiveSeasonHelper
import com.example.util.PrivacyPolicyHelper
import com.example.util.TermsOfServiceHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI
import java.util.Calendar

class PrivacyPolicyHelperTest {

    @Test
    fun verifyPrivacyPolicyUrlTarget() {
        val expected = "https://ssakalivingstone25-bit.github.io/Silverscreenprivacypolicy/"
        assertEquals(expected, PrivacyPolicyHelper.PRIVACY_POLICY_URL)

        val uri = URI(PrivacyPolicyHelper.PRIVACY_POLICY_URL)
        assertEquals("https", uri.scheme)
        assertEquals("ssakalivingstone25-bit.github.io", uri.host)
        assertTrue(uri.path.contains("Silverscreenprivacypolicy"))
    }

    @Test
    fun verifyTermsOfServiceUrlAndSections() {
        val uri = URI(TermsOfServiceHelper.TERMS_OF_SERVICE_URL)
        assertEquals("https", uri.scheme)
        assertEquals("ssakalivingstone25-bit.github.io", uri.host)
        assertTrue(uri.path.contains("terms-of-service"))
        assertTrue(TermsOfServiceHelper.sections.size >= 6)
        assertTrue(TermsOfServiceHelper.sections.all { it.title.isNotBlank() && it.body.isNotBlank() })
    }

    @Test
    fun verifyDecemberFestiveSeasonDetection() {
        val decCalendar = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 1)
        }
        val season = FestiveSeasonHelper.getCurrentSeason(decCalendar)
        assertEquals(FestiveSeason.CHRISTMAS_NEW_YEAR, season)
        assertTrue(season.isFestive)

        val augCalendar = Calendar.getInstance().apply {
            set(2026, Calendar.AUGUST, 15)
        }
        assertFalse(FestiveSeasonHelper.getCurrentSeason(augCalendar).isFestive)
    }
}
