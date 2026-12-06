package com.example.recorder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

class ScreenRecorderService : Service() {

    companion object {
        private const val TAG = "ScreenRecorderService"
        const val NOTIFICATION_ID = 5055
        const val CHANNEL_ID = "silverscreen_screen_recorder_channel"

        const val ACTION_START = "com.example.recorder.ACTION_START"
        const val ACTION_STOP = "com.example.recorder.ACTION_STOP"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_PROJECTION_DATA = "extra_projection_data"
        const val EXTRA_INCLUDE_AUDIO = "extra_include_audio"
        const val EXTRA_MODE = "extra_mode"
        const val EXTRA_CROP_LEFT = "extra_crop_left"
        const val EXTRA_CROP_TOP = "extra_crop_top"
        const val EXTRA_CROP_RIGHT = "extra_crop_right"
        const val EXTRA_CROP_BOTTOM = "extra_crop_bottom"

        fun start(
            context: Context,
            resultCode: Int,
            data: Intent,
            config: ScreenRecordingConfig
        ) {
            val intent = Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
                putExtra(EXTRA_INCLUDE_AUDIO, config.audioSource == ScreenRecordAudioSource.MIC_AND_DEVICE)
                putExtra(EXTRA_MODE, config.mode.name)
                config.cropRect?.let {
                    putExtra(EXTRA_CROP_LEFT, it.left)
                    putExtra(EXTRA_CROP_TOP, it.top)
                    putExtra(EXTRA_CROP_RIGHT, it.right)
                    putExtra(EXTRA_CROP_BOTTOM, it.bottom)
                }
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, ScreenRecorderService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var tickerJob: Job? = null

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null

    private var rawOutputFile: File? = null
    private var durationSeconds: Int = 0
    private var activeConfig: ScreenRecordingConfig = ScreenRecordingConfig()
    private var isFinalizing: Boolean = false

    private var videoWidth: Int = 1080
    private var videoHeight: Int = 1920
    private var screenDensity: Int = 420

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: return START_NOT_STICKY

        when (action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0)
                val projectionData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                }

                val includeAudio = intent.getBooleanExtra(EXTRA_INCLUDE_AUDIO, true)
                val modeName = intent.getStringExtra(EXTRA_MODE) ?: ScreenRecordMode.FULL_SCREEN.name
                val mode = try {
                    ScreenRecordMode.valueOf(modeName)
                } catch (_: Exception) {
                    ScreenRecordMode.FULL_SCREEN
                }

                val cropRect = if (intent.hasExtra(EXTRA_CROP_LEFT)) {
                    val l = intent.getFloatExtra(EXTRA_CROP_LEFT, 0f)
                    val t = intent.getFloatExtra(EXTRA_CROP_TOP, 0f)
                    val r = intent.getFloatExtra(EXTRA_CROP_RIGHT, 1f)
                    val b = intent.getFloatExtra(EXTRA_CROP_BOTTOM, 1f)
                    NormalizedCropRect(l, t, r, b)
                } else null

                activeConfig = ScreenRecordingConfig(
                    mode = mode,
                    audioSource = if (includeAudio) ScreenRecordAudioSource.MIC_AND_DEVICE else ScreenRecordAudioSource.MUTED,
                    cropRect = cropRect
                )

                if (resultCode != 0 && projectionData != null) {
                    startRecordingInternal(resultCode, projectionData, includeAudio)
                } else {
                    Log.e(TAG, "Missing projection result or data")
                    ScreenRecorderManager.onServiceError("Screen capture permission was not provided.")
                    stopSelf()
                }
            }
            ACTION_STOP -> {
                stopAndFinalize()
            }
        }

        return START_NOT_STICKY
    }

    private fun startRecordingInternal(resultCode: Int, projectionData: Intent, includeAudio: Boolean) {
        isFinalizing = false
        val initialNotification = buildNotification("Starting recording...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        try {
            val metrics = resources.displayMetrics
            // Cap max short edge at 1080px while preserving aspect ratio & even dimensions
            // so hardware H.264 encoders on all phones handle it reliably.
            val rawW = metrics.widthPixels.coerceAtLeast(360)
            val rawH = metrics.heightPixels.coerceAtLeast(360)
            val shortSide = min(rawW, rawH)
            val scale = if (shortSide > 1080) 1080f / shortSide.toFloat() else 1f
            videoWidth = (((rawW * scale).roundToInt() / 2) * 2).coerceAtLeast(360)
            videoHeight = (((rawH * scale).roundToInt() / 2) * 2).coerceAtLeast(360)
            screenDensity = metrics.densityDpi

            val outputDir = File(cacheDir, "recordings")
            if (!outputDir.exists()) outputDir.mkdirs()
            val outputFile = File(outputDir, "silverscreen_raw_${System.currentTimeMillis()}.mp4")
            rawOutputFile = outputFile

            val hasMicPermission = ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val shouldRecordAudio = includeAudio && hasMicPermission

            @Suppress("DEPRECATION")
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                MediaRecorder()
            }
            mediaRecorder = recorder

            if (shouldRecordAudio) {
                recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)

            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            if (shouldRecordAudio) {
                recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                recorder.setAudioChannels(1)
                recorder.setAudioEncodingBitRate(128_000)
                recorder.setAudioSamplingRate(44_100)
            }

            recorder.setVideoSize(videoWidth, videoHeight)
            recorder.setVideoFrameRate(activeConfig.targetFps)
            recorder.setVideoEncodingBitRate(activeConfig.targetBitrate)
            recorder.setOutputFile(outputFile.absolutePath)

            recorder.prepare()

            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = projectionManager.getMediaProjection(resultCode, projectionData) ?: run {
                Log.e(TAG, "MediaProjection was null")
                ScreenRecorderManager.onServiceError("Failed to obtain media projection session.")
                stopForegroundCompat()
                stopSelf()
                return
            }
            mediaProjection = projection

            projection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    Log.i(TAG, "MediaProjection stopped by system")
                    stopAndFinalize()
                }
            }, Handler(Looper.getMainLooper()))

            virtualDisplay = projection.createVirtualDisplay(
                "SilverScreenVirtualDisplay",
                videoWidth,
                videoHeight,
                screenDensity,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                recorder.surface,
                null,
                null
            )

            recorder.start()

            durationSeconds = 0
            ScreenRecorderManager.onServiceStarted(activeConfig)
            startTicker()
            Log.i(TAG, "Screen recording started (audio=$shouldRecordAudio, size=${videoWidth}x$videoHeight)")
        } catch (e: Exception) {
            Log.e(TAG, "Error starting screen recording", e)
            cleanupMediaResources()
            stopForegroundCompat()
            ScreenRecorderManager.onServiceError("Failed to start screen recording: ${e.message ?: "Unknown error"}")
            stopSelf()
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                durationSeconds++
                ScreenRecorderManager.onServiceTick(durationSeconds)
                val m = durationSeconds / 60
                val s = durationSeconds % 60
                val timeStr = "%02d:%02d".format(m, s)
                val modeLabel = if (activeConfig.mode == ScreenRecordMode.REGION) "Selected Area" else "Full Screen"
                updateNotification("Recording $modeLabel ($timeStr)")
            }
        }
    }

    private fun stopAndFinalize() {
        if (isFinalizing) return
        isFinalizing = true

        tickerJob?.cancel()
        tickerJob = null

        try {
            mediaRecorder?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping mediaRecorder", e)
        }

        cleanupMediaResources()
        stopForegroundCompat()

        val rawFile = rawOutputFile
        if (rawFile != null && rawFile.exists() && rawFile.length() > 0) {
            ScreenRecorderManager.onServiceFinished(
                context = applicationContext,
                rawFile = rawFile,
                config = activeConfig,
                durationSeconds = durationSeconds.coerceAtLeast(1),
                displayWidth = videoWidth,
                displayHeight = videoHeight
            )
        } else {
            ScreenRecorderManager.onServiceError("Recording stopped before video frames could be saved.")
        }

        stopSelf()
    }

    private fun cleanupMediaResources() {
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing mediaRecorder", e)
        }
        mediaRecorder = null

        try {
            virtualDisplay?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing virtualDisplay", e)
        }
        virtualDisplay = null

        try {
            mediaProjection?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping mediaProjection", e)
        }
        mediaProjection = null
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SilverScreen Screen Recorder",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live status and controls for in-app screen and region recordings."
                setShowBadge(false)
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val appIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val appPendingIntent = PendingIntent.getActivity(
            this,
            0,
            appIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, ScreenRecorderService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.img_app_icon)
            .setContentTitle("SilverScreen Recorder")
            .setContentText(statusText)
            .setContentIntent(appPendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Stop Recording",
                stopPendingIntent
            )
            .build()
    }

    private fun updateNotification(statusText: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(statusText))
    }

    override fun onDestroy() {
        serviceScope.cancel()
        cleanupMediaResources()
        super.onDestroy()
    }
}
