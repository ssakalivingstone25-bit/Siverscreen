package com.example.player

import android.app.Activity
import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.drawable.Icon
import android.os.Build
import android.util.Log
import android.util.Rational
import androidx.annotation.RequiresApi

object PipWindowHelper {
    private const val TAG = "PipWindowHelper"

    fun isPipSupported(context: Context): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    fun buildPipParams(
        context: Context,
        isPlaying: Boolean,
        isLive: Boolean,
        bounds: Rect?,
        autoEnterEnabled: Boolean
    ): PictureInPictureParams {
        val toggleIntent = Intent(ActivePlaybackBridge.ACTION_PIP_TOGGLE_PLAY).apply {
            setPackage(context.packageName)
        }
        val togglePendingIntent = PendingIntent.getBroadcast(
            context,
            301,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val playPauseAction = RemoteAction(
            Icon.createWithResource(
                context,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            ),
            if (isPlaying) "Pause" else "Play",
            if (isPlaying) "Pause playback" else "Resume playback",
            togglePendingIntent
        )

        val secondaryIntent = Intent(ActivePlaybackBridge.ACTION_PIP_SECONDARY).apply {
            setPackage(context.packageName)
        }
        val secondaryPendingIntent = PendingIntent.getBroadcast(
            context,
            302,
            secondaryIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val secondaryAction = RemoteAction(
            Icon.createWithResource(
                context,
                if (isLive) android.R.drawable.ic_popup_sync else android.R.drawable.ic_media_ff
            ),
            if (isLive) "Go Live" else "+10s",
            if (isLive) "Jump to live edge" else "Forward 10 seconds",
            secondaryPendingIntent
        )

        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 9))
            .setActions(listOf(playPauseAction, secondaryAction))

        if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
            builder.setSourceRectHint(bounds)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnterEnabled)
            builder.setSeamlessResizeEnabled(true)
        }

        return builder.build()
    }

    fun syncActivityPipParams(activity: Activity?) {
        if (activity == null || !isPipSupported(activity) || activity.isDestroyed) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val params = buildPipParams(
                context = activity,
                isPlaying = ActivePlaybackBridge.isPlaying,
                isLive = ActivePlaybackBridge.isLive,
                bounds = ActivePlaybackBridge.videoBoundsRect,
                autoEnterEnabled = ActivePlaybackBridge.shouldAutoEnterPip()
            )
            activity.setPictureInPictureParams(params)
        }.onFailure { err ->
            Log.w(TAG, "Unable to update PiP params", err)
        }
    }

    fun enterPipWindow(activity: Activity?): Boolean {
        if (activity == null || !isPipSupported(activity) || activity.isDestroyed) return false
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        return runCatching {
            val params = buildPipParams(
                context = activity,
                isPlaying = ActivePlaybackBridge.isPlaying,
                isLive = ActivePlaybackBridge.isLive,
                bounds = ActivePlaybackBridge.videoBoundsRect,
                autoEnterEnabled = ActivePlaybackBridge.shouldAutoEnterPip()
            )
            activity.enterPictureInPictureMode(params)
        }.getOrElse { err ->
            Log.w(TAG, "Failed to enter PiP mode", err)
            false
        }
    }
}
