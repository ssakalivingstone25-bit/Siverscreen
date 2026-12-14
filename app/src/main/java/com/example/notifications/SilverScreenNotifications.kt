package com.example.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.remote.R2UploadService
import com.example.data.remote.R2UploadTarget
import com.example.data.remote.formatByteCount
import com.example.model.FootballMatch
import com.example.model.PublishedMovie
import com.example.player.PlaybackBackgroundService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object SilverScreenNotifications {

    const val CHANNEL_UPLOADS = "silverscreen_uploads"
    const val CHANNEL_UPLOAD_COMPLETE = "silverscreen_upload_complete"
    const val CHANNEL_NEW_MOVIES = "silverscreen_new_movies"
    const val CHANNEL_PLAYBACK = "silverscreen_media_playback"
    const val CHANNEL_FOOTBALL_ALERTS = "silverscreen_football_alerts"
    const val CHANNEL_GOAL_ALERTS = "silverscreen_live_goal_alerts"
    const val CHANNEL_LIVE_MATCH_MONITOR = "silverscreen_live_match_monitor"

    const val NOTIFICATION_ID_UPLOAD_PROGRESS = 4001
    const val NOTIFICATION_ID_UPLOAD_RESULT = 4002
    const val NOTIFICATION_ID_PLAYBACK = 4003
    const val NOTIFICATION_ID_LIVE_GOAL_MONITOR = 4004
    private const val NOTIFICATION_ID_NEW_MOVIE_BASE = 5000
    private const val NOTIFICATION_ID_FOOTBALL_BASE = 6000

    const val EXTRA_OPEN_STUDIO = "extra_open_studio"
    const val EXTRA_OPEN_FOOTBALL_HUB = "extra_open_football_hub"
    const val EXTRA_MATCH_LEAGUE_CODE = "extra_match_league_code"
    const val EXTRA_MATCH_ID = "extra_match_id"
    const val EXTRA_MOVIE_DOC_ID = "extra_movie_doc_id"
    const val EXTRA_MOVIE_NUMERIC_ID = "extra_movie_numeric_id"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val uploadChannel = NotificationChannel(
            CHANNEL_UPLOADS,
            "Background Movie Uploads",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Live upload progress while movies or artwork upload in the background."
            setShowBadge(false)
        }

        val uploadDoneChannel = NotificationChannel(
            CHANNEL_UPLOAD_COMPLETE,
            "Upload Completed Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifies you when a movie upload finishes so you can finalize publishing."
        }

        val newMoviesChannel = NotificationChannel(
            CHANNEL_NEW_MOVIES,
            "New Movie & Episode Releases",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts you whenever a new movie or series episode is published on SilverScreen."
        }

        val playbackChannel = NotificationChannel(
            CHANNEL_PLAYBACK,
            "Background Audio & Mini-Player",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps cinema audio and live match commentary running while using other apps."
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val footballAlertsChannel = NotificationChannel(
            CHANNEL_FOOTBALL_ALERTS,
            "Live Football & Kickoff Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Champions League, Premier League & matchday kickoff reminders with live team badges."
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        val soundUri = runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }.getOrNull()
        val goalAlertsChannel = NotificationChannel(
            CHANNEL_GOAL_ALERTS,
            "Real-Time Goal Pop-Ups",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Instant heads-up pop-up alerts with sound and vibration the moment a goal is scored."
            enableVibration(true)
            vibrationPattern = longArrayOf(0L, 180L, 80L, 260L)
            enableLights(true)
            lightColor = Color.GREEN
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            if (soundUri != null) {
                setSound(
                    soundUri,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
            }
        }

        val liveMonitorChannel = NotificationChannel(
            CHANNEL_LIVE_MATCH_MONITOR,
            "Live Match Score Radar",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Tracks live scores in real time while matches are underway so goal alerts arrive immediately."
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }

        manager.createNotificationChannels(
            listOf(
                uploadChannel,
                uploadDoneChannel,
                newMoviesChannel,
                playbackChannel,
                footballAlertsChannel,
                goalAlertsChannel,
                liveMonitorChannel
            )
        )
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val systemEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        if (!systemEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun safeNotify(context: Context, notificationId: Int, notification: Notification) {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (_: SecurityException) {
            // Ignore if POST_NOTIFICATIONS permission is revoked mid-flight.
        }
    }

    fun buildUploadProgressNotification(
        context: Context,
        fileName: String,
        target: R2UploadTarget,
        uploadedBytes: Long,
        totalBytes: Long,
        partNumber: Int,
        totalParts: Int,
        isPreparing: Boolean
    ): Notification {
        ensureChannels(context)

        val openStudioIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_STUDIO, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            101,
            openStudioIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = R2UploadService.createCancelIntent(context)
        val cancelPendingIntent = PendingIntent.getService(
            context,
            102,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pct = if (totalBytes > 0L) {
            ((uploadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val title = when {
            isPreparing -> "Preparing ${target.label}: $fileName"
            pct > 0 -> "Uploading ${target.label} ($pct%)"
            else -> "Uploading ${target.label}…"
        }

        val detail = when {
            isPreparing -> "Opening file from device storage…"
            totalBytes > 0L && totalParts > 1 ->
                "$fileName • ${formatByteCount(uploadedBytes)} / ${formatByteCount(totalBytes)} (Part $partNumber/$totalParts)"
            totalBytes > 0L ->
                "$fileName • ${formatByteCount(uploadedBytes)} / ${formatByteCount(totalBytes)}"
            else -> fileName
        }

        return NotificationCompat.Builder(context, CHANNEL_UPLOADS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, pct, isPreparing || totalBytes <= 0L)
            .setContentIntent(contentPendingIntent)
            .addAction(0, "Cancel", cancelPendingIntent)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    fun showUploadCompletedNotification(
        context: Context,
        displayTitle: String,
        target: R2UploadTarget
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val openStudioIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_STUDIO, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            103,
            openStudioIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (target == R2UploadTarget.VIDEO) {
            "Upload Finished: $displayTitle"
        } else {
            "${target.label} Uploaded"
        }
        val body = if (target == R2UploadTarget.VIDEO) {
            "Video, poster & runtime are ready. Tap to open Curator Studio and finalize publishing."
        } else {
            "$displayTitle is uploaded and ready in Curator Studio."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_UPLOAD_COMPLETE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        safeNotify(context, NOTIFICATION_ID_UPLOAD_RESULT, notification)
    }

    fun showUploadFailedNotification(
        context: Context,
        fileName: String,
        reason: String
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val openStudioIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_STUDIO, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            104,
            openStudioIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_UPLOAD_COMPLETE)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Upload Interrupted: $fileName")
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        safeNotify(context, NOTIFICATION_ID_UPLOAD_RESULT, notification)
    }

    fun showNewMoviePublishedNotification(
        context: Context,
        movie: PublishedMovie
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val detailIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_MOVIE_DOC_ID, movie.id)
            putExtra(EXTRA_MOVIE_NUMERIC_ID, movie.stableNumericId)
        }
        val requestCode = NOTIFICATION_ID_NEW_MOVIE_BASE + (movie.id.hashCode() and 0x7FFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            detailIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val headline = if (movie.isSeries) {
            "New Episode: ${movie.title} (${movie.formattedSeasonEpisode})"
        } else {
            "New Movie on SilverScreen: ${movie.title}"
        }

        val details = buildList {
            if (movie.vjName.isNotBlank()) add("Narrated by ${movie.vjName}")
            if (movie.formattedRuntime.isNotBlank() && movie.formattedRuntime != "HD") add(movie.formattedRuntime)
            add("Tap to watch or download now")
        }.joinToString(" • ")

        val notification = NotificationCompat.Builder(context, CHANNEL_NEW_MOVIES)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(headline)
            .setContentText(details)
            .setStyle(NotificationCompat.BigTextStyle().bigText(details))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        safeNotify(context, requestCode, notification)
    }

    const val EXTRA_OPEN_AUDIO_PLAYER = "extra_open_audio_player"

    fun buildBackgroundPlaybackNotification(
        context: Context,
        title: String,
        subtitle: String,
        isPlaying: Boolean,
        isLive: Boolean,
        mediaSessionToken: android.media.session.MediaSession.Token? = null,
        albumArt: Bitmap? = null,
        hasSkipControls: Boolean = false,
        openAudioPlayerOnTap: Boolean = false
    ): Notification {
        ensureChannels(context)

        val openPlayerIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            if (openAudioPlayerOnTap) {
                putExtra(EXTRA_OPEN_AUDIO_PLAYER, true)
            }
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            201,
            openPlayerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevPendingIntent = PendingIntent.getService(
            context,
            204,
            PlaybackBackgroundService.createPrevIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val togglePendingIntent = PendingIntent.getService(
            context,
            202,
            PlaybackBackgroundService.createTogglePlayIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val nextPendingIntent = PendingIntent.getService(
            context,
            205,
            PlaybackBackgroundService.createNextIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopPendingIntent = PendingIntent.getService(
            context,
            203,
            PlaybackBackgroundService.createStopIntent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentLabel = buildList {
            if (isLive) add("LIVE")
            if (subtitle.isNotBlank()) add(subtitle)
            if (!isPlaying) add("Paused")
        }.joinToString(" • ").ifBlank { if (isPlaying) "Playing" else "Paused" }

        val builder = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(context, CHANNEL_PLAYBACK)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(context)
        })
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title.ifBlank { "SilverScreen Audio" })
            .setContentText(contentLabel)
            .setOnlyAlertOnce(true)
            .setOngoing(isPlaying)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setContentIntent(contentPendingIntent)

        if (albumArt != null) {
            builder.setLargeIcon(albumArt)
        }

        if (hasSkipControls) {
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_previous,
                    "Previous",
                    prevPendingIntent
                ).build()
            )
        }

        builder.addAction(
            Notification.Action.Builder(
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isPlaying) "Pause" else "Play",
                togglePendingIntent
            ).build()
        )

        if (hasSkipControls) {
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_next,
                    "Next",
                    nextPendingIntent
                ).build()
            )
        }

        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                stopPendingIntent
            ).build()
        )

        val style = Notification.MediaStyle()
        if (mediaSessionToken != null) {
            style.setMediaSession(mediaSessionToken)
        }
        if (hasSkipControls) {
            style.setShowActionsInCompactView(0, 1, 2)
        } else {
            style.setShowActionsInCompactView(0, 1)
        }
        builder.setStyle(style)

        return builder.build()
    }

    fun showFootballMatchReminderNotification(
        context: Context,
        entry: MatchReminderEntry,
        stage: MatchReminderStage,
        homeBitmap: Bitmap,
        awayBitmap: Bitmap
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val openFootballIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_FOOTBALL_HUB, true)
            putExtra(EXTRA_MATCH_LEAGUE_CODE, entry.leagueCode)
        }
        val requestCode = NOTIFICATION_ID_FOOTBALL_BASE + (entry.matchKey.hashCode() and 0x3FFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            openFootballIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val statusPill = when (stage) {
            MatchReminderStage.ONE_HOUR -> "KICKOFF IN 1 HR"
            MatchReminderStage.FIFTEEN_MINUTES -> "STARTING IN 15M"
            MatchReminderStage.KICKOFF_LIVE -> "LIVE KICKOFF"
        }
        val headline = "${entry.homeName} vs ${entry.awayName}"
        val kickoffTime = SimpleDateFormat("HH:mm", Locale.getDefault())
            .format(Date(entry.kickoffEpochMillis))
        val collapsedSummary = when (stage) {
            MatchReminderStage.ONE_HOUR ->
                "${entry.leagueName} • Kickoff at $kickoffTime — Get ready to watch live on SilverScreen"
            MatchReminderStage.FIFTEEN_MINUTES ->
                "${entry.leagueName} • Starting in 15 min! Open SilverScreen to catch kickoff live"
            MatchReminderStage.KICKOFF_LIVE ->
                "${entry.leagueName} • Match starting now! Tap to watch live on SilverScreen"
        }

        val dualCrestIcon = MatchupBitmapRenderer.createDualCrestLargeIcon(homeBitmap, awayBitmap)

        val expandedViews = RemoteViews(context.packageName, R.layout.notification_match_vs).apply {
            setTextViewText(R.id.tv_match_league, entry.leagueName.ifBlank { "Live Matchday" })
            setTextViewText(R.id.tv_match_status_pill, statusPill)
            setImageViewBitmap(R.id.iv_home_crest, homeBitmap)
            setTextViewText(R.id.tv_home_name, entry.homeName)
            setImageViewBitmap(R.id.iv_away_crest, awayBitmap)
            setTextViewText(R.id.tv_away_name, entry.awayName)
            setTextViewText(R.id.tv_center_vs, "VS")
            setTextViewText(
                R.id.tv_kickoff_clock,
                if (stage == MatchReminderStage.KICKOFF_LIVE) "LIVE" else kickoffTime
            )
            setTextViewText(
                R.id.tv_match_cta_hint,
                if (entry.venueName.isNotBlank()) {
                    "${entry.venueName} • Catch it live on SilverScreen"
                } else {
                    "Catch the match live on SilverScreen"
                }
            )
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_FOOTBALL_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setLargeIcon(dualCrestIcon)
            .setContentTitle(headline)
            .setContentText(collapsedSummary)
            .setCustomBigContentView(expandedViews)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                android.R.drawable.ic_media_play,
                "Watch Live",
                pendingIntent
            )
            .build()

        safeNotify(context, requestCode, notification)
    }

    fun showFootballGoalUpdateNotification(
        context: Context,
        entry: MatchReminderEntry,
        match: FootballMatch,
        homeBitmap: Bitmap,
        awayBitmap: Bitmap,
        scoringTeamName: String = "",
        scorerSummary: String = match.latestGoalText
    ) {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) return

        val openFootballIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_FOOTBALL_HUB, true)
            putExtra(EXTRA_MATCH_LEAGUE_CODE, entry.leagueCode)
            putExtra(EXTRA_MATCH_ID, match.id.ifBlank { entry.matchId })
        }
        val perGoalKey = "${entry.matchKey}_${match.homeScore}_${match.awayScore}"
        val requestCode = NOTIFICATION_ID_FOOTBALL_BASE + 2000 + (perGoalKey.hashCode() and 0x3FFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            openFootballIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val clockInfo = match.clockLabel.ifBlank { match.statusLabel }.ifBlank { "LIVE" }
        val headline = "GOAL! ${match.homeName} ${match.homeScore} - ${match.awayScore} ${match.awayName}"
        val scorerLead = buildList {
            if (scoringTeamName.isNotBlank()) add("$scoringTeamName scores!")
            if (scorerSummary.isNotBlank()) add(scorerSummary)
        }.joinToString(" • ")
        val collapsedSummary = buildList {
            if (scorerLead.isNotBlank()) add(scorerLead)
            add("${match.leagueName.ifBlank { entry.leagueName }} ($clockInfo)")
        }.joinToString(" • ")

        val dualCrestIcon = MatchupBitmapRenderer.createDualCrestLargeIcon(homeBitmap, awayBitmap)

        val expandedViews = RemoteViews(context.packageName, R.layout.notification_match_vs).apply {
            setTextViewText(R.id.tv_match_league, match.leagueName.ifBlank { entry.leagueName })
            setTextViewText(R.id.tv_match_status_pill, "GOAL! • $clockInfo")
            setImageViewBitmap(R.id.iv_home_crest, homeBitmap)
            setTextViewText(R.id.tv_home_name, match.homeName)
            setImageViewBitmap(R.id.iv_away_crest, awayBitmap)
            setTextViewText(R.id.tv_away_name, match.awayName)
            setTextViewText(R.id.tv_center_vs, "${match.homeScore} - ${match.awayScore}")
            setTextViewText(R.id.tv_kickoff_clock, clockInfo)
            setTextViewText(
                R.id.tv_match_cta_hint,
                if (scorerLead.isNotBlank()) {
                    "$scorerLead • Tap to open match center"
                } else {
                    "Live Goal Update • Tap to open SilverScreen match center"
                }
            )
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_GOAL_ALERTS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setLargeIcon(dualCrestIcon)
            .setContentTitle(headline)
            .setContentText(collapsedSummary)
            .setCustomBigContentView(expandedViews)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setOnlyAlertOnce(false)
            .setCategory(NotificationCompat.CATEGORY_EVENT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(
                android.R.drawable.ic_media_play,
                "Match Center",
                pendingIntent
            )
            .build()

        safeNotify(context, requestCode, notification)
    }

    fun buildLiveGoalMonitorNotification(
        context: Context,
        trackedMatchesCount: Int,
        liveMatchesCount: Int,
        stopPendingIntent: PendingIntent
    ): Notification {
        ensureChannels(context)
        val openFootballIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_FOOTBALL_HUB, true)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            405,
            openFootballIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (liveMatchesCount > 0) {
            "Live Goal Radar Active ($liveMatchesCount live)"
        } else {
            "Live Goal Radar Standing By"
        }
        val detail = "Monitoring $trackedMatchesCount match(es) in real time for instant goal pop-ups."

        return NotificationCompat.Builder(context, CHANNEL_LIVE_MATCH_MONITOR)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(detail)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(contentPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Pause",
                stopPendingIntent
            )
            .build()
    }
}

