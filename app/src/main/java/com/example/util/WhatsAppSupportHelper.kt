package com.example.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast

/**
 * Redirects users directly to SilverScreen real-time WhatsApp support chat
 * without exposing the underlying support phone number in the UI.
 */
object WhatsAppSupportHelper {
    private const val TAG = "WhatsAppSupportHelper"
    private const val SUPPORT_WHATSAPP_E164_DIGITS = "256789368436"
    private const val DEFAULT_HELP_MESSAGE = "Hello SilverScreen Support, I need help with the app."
    private const val PUBLISH_CONTENT_MESSAGE =
        "Hello SilverScreen, I would like to pay to feature my movie, comedy skit, music, or video content on the app."

    fun buildWhatsAppNativeUri(message: String = DEFAULT_HELP_MESSAGE): Uri {
        val encoded = Uri.encode(message.trim().ifBlank { DEFAULT_HELP_MESSAGE })
        return Uri.parse("whatsapp://send?phone=$SUPPORT_WHATSAPP_E164_DIGITS&text=$encoded")
    }

    fun buildWhatsAppWebUrl(message: String = DEFAULT_HELP_MESSAGE): String {
        val encoded = Uri.encode(message.trim().ifBlank { DEFAULT_HELP_MESSAGE })
        return "https://wa.me/$SUPPORT_WHATSAPP_E164_DIGITS?text=$encoded"
    }

    fun openPublishInquiryChat(context: Context) {
        openSupportChat(context, PUBLISH_CONTENT_MESSAGE)
    }

    fun openSupportChat(
        context: Context,
        message: String = DEFAULT_HELP_MESSAGE
    ) {
        val nativeIntent = Intent(Intent.ACTION_VIEW, buildWhatsAppNativeUri(message)).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val launchedNative = runCatching {
            context.startActivity(nativeIntent)
        }.isSuccess
        if (launchedNative) return

        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(buildWhatsAppWebUrl(message))).apply {
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching {
            context.startActivity(webIntent)
        }.onFailure { error ->
            Log.e(TAG, "Failed to launch WhatsApp support chat", error)
            Toast.makeText(
                context,
                "Please install WhatsApp or open a browser to chat with support.",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
