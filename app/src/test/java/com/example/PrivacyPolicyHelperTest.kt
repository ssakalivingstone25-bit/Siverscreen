package com.example

import com.example.util.PrivacyPolicyHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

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
}
