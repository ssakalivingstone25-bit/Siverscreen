package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast

/**
 * Helper to open the official SilverScreen Privacy Policy webpage.
 */
object PrivacyPolicyHelper {
    const val PRIVACY_POLICY_URL = "https://ssakalivingstone25-bit.github.io/Silverscreenprivacypolicy/"

    fun openPrivacyPolicy(context: Context) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY_POLICY_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure { error ->
            Log.e("PrivacyPolicyHelper", "Failed to launch privacy policy URL: $PRIVACY_POLICY_URL", error)
            Toast.makeText(
                context,
                "Unable to open browser. Please visit: $PRIVACY_POLICY_URL",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
