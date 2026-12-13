package com.example.player

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RenderEffect
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.RgbMatrix
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.example.model.CameraBoothCaptureMode
import com.example.model.CameraBoothFilter
import com.example.model.CameraEmojiLens
import com.example.model.LiveQualityPreset
import com.example.model.LocalStudioRecording
import com.example.model.TrackedFaceOverlay
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetector
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class StudioHardwareState(
    val cameraBound: Boolean = false,
    val useFrontCamera: Boolean = true,
    val torchEnabled: Boolean = false,
    val hasTorchUnit: Boolean = false,
    val isVideoRecording: Boolean = false,
    val isBakingVideoFilter: Boolean = false,
    val recordingElapsedSeconds: Long = 0L,
    val linearZoom: Float = 0f,
    val micLevel: Float = 0f,
    val spectrumBands: List<Float> = List(28) { 0.08f },
    val activeQualityLabel: String = "1080p FHD",
    val activeFilter: CameraBoothFilter = CameraBoothFilter.NATURAL,
    val filterIntensity: Float = 1f,
    val activeEmojiLens: CameraEmojiLens = CameraEmojiLens.NONE,
    val captureMode: CameraBoothCaptureMode = CameraBoothCaptureMode.CONTINUOUS,
    val trackedFaces: List<TrackedFaceOverlay> = emptyList(),
    val previewWidthPx: Int = 0,
    val previewHeightPx: Int = 0,
    val lastRecordingMessage: String? = null,
    val hardwareError: String? = null
)

@OptIn(UnstableApi::class)
class LiveSessionMediaEngine(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var cameraProvider: ProcessCameraProvider? = null
    private var boundCamera: Camera? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var imageAnalysis: ImageAnalysis? = null
    private var analysisExecutor: ExecutorService? = null
    private var boundPreviewView: PreviewView? = null
    private var boundLifecycleOwner: LifecycleOwner? = null
    private var boundQualityPreset: LiveQualityPreset = LiveQualityPreset.FHD_1080P
    private var activeRecording: Recording? = null
    private var micMeterJob: Job? = null
    private var faceDetector: FaceDetector? = null
    private var activeTransformer: Transformer? = null
    private var lastFaceAnalysisMs: Long = 0L

    private val _hardwareState = MutableStateFlow(StudioHardwareState())
    val hardwareState: StateFlow<StudioHardwareState> = _hardwareState.asStateFlow()

    private val _localRecordings = MutableStateFlow<List<LocalStudioRecording>>(emptyList())
    val localRecordings: StateFlow<List<LocalStudioRecording>> = _localRecordings.asStateFlow()

    fun hasCameraPermission(): Boolean = ContextCompat.checkSelfPermission(
        appContext,
        Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    fun hasAudioPermission(): Boolean = ContextCompat.checkSelfPermission(
        appContext,
        Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED

    fun selectFilter(filter: CameraBoothFilter) {
        _hardwareState.value = _hardwareState.value.copy(activeFilter = filter)
        boundPreviewView?.let {
            runCatching { applyPreviewColorFilter(it, filter, _hardwareState.value.filterIntensity) }
        }
    }

    fun setFilterIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0f, 1f)
        _hardwareState.value = _hardwareState.value.copy(filterIntensity = clamped)
        boundPreviewView?.let {
            runCatching { applyPreviewColorFilter(it, _hardwareState.value.activeFilter, clamped) }
        }
    }

    fun selectEmojiLens(lens: CameraEmojiLens) {
        val prevNeedsTracking = _hardwareState.value.activeEmojiLens.needsFaceTracking
        _hardwareState.value = _hardwareState.value.copy(
            activeEmojiLens = lens,
            trackedFaces = if (lens.needsFaceTracking) _hardwareState.value.trackedFaces else emptyList()
        )
        if (prevNeedsTracking != lens.needsFaceTracking &&
            _hardwareState.value.cameraBound &&
            !_hardwareState.value.isVideoRecording
        ) {
            val owner = boundLifecycleOwner
            val view = boundPreviewView
            if (owner != null && view != null) {
                bindStudioCamera(owner, view, _hardwareState.value.useFrontCamera, boundQualityPreset)
            }
        }
    }

    fun setLinearZoom(zoom: Float) {
        val clamped = zoom.coerceIn(0f, 1f)
        runCatching { boundCamera?.cameraControl?.setLinearZoom(clamped) }
        _hardwareState.value = _hardwareState.value.copy(linearZoom = clamped)
    }

    fun selectCaptureMode(mode: CameraBoothCaptureMode) {
        if (_hardwareState.value.isVideoRecording) return
        _hardwareState.value = _hardwareState.value.copy(captureMode = mode)
    }

    fun bindStudioCamera(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        useFrontCamera: Boolean,
        qualityPreset: LiveQualityPreset
    ) {
        if (!hasCameraPermission()) {
            _hardwareState.value = _hardwareState.value.copy(
                cameraBound = false,
                hardwareError = null
            )
            return
        }

        if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
            return
        }

        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
        boundPreviewView = previewView
        boundLifecycleOwner = lifecycleOwner
        boundQualityPreset = qualityPreset

        val mainExecutor = ContextCompat.getMainExecutor(appContext)
        runCatching {
            val providerFuture = ProcessCameraProvider.getInstance(appContext)
            providerFuture.addListener({
                try {
                    if (boundPreviewView !== previewView ||
                        lifecycleOwner.lifecycle.currentState == Lifecycle.State.DESTROYED
                    ) {
                        return@addListener
                    }

                    val provider = providerFuture.get()
                    cameraProvider = provider

                    val selector = pickBestCameraSelector(provider, useFrontCamera)
                    val targetQuality = when (qualityPreset) {
                        LiveQualityPreset.FHD_1080P -> Quality.FHD
                        LiveQualityPreset.HD_720P -> Quality.HD
                        LiveQualityPreset.AUDIO_STUDIO -> Quality.HD
                    }

                    val preview = Preview.Builder().build().apply {
                        surfaceProvider = previewView.surfaceProvider
                    }

                    val recorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                targetQuality,
                                FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
                            )
                        )
                        .build()
                    val candidateVideoCapture = VideoCapture.withOutput(recorder)

                    val needsTracking = _hardwareState.value.activeEmojiLens.needsFaceTracking
                    val candidateAnalysis = if (needsTracking) {
                        buildFaceAnalysis(previewView, useFrontCamera)
                    } else {
                        null
                    }

                    var bound: Camera? = null
                    var activeVideoCap: VideoCapture<Recorder>? = null
                    var activeAnalysis: ImageAnalysis? = null

                    // Progressive surface-combination fallback avoids Camera2 LIMITED/LEGACY crashes
                    if (candidateAnalysis != null) {
                        try {
                            provider.unbindAll()
                            bound = provider.bindToLifecycle(
                                lifecycleOwner,
                                selector,
                                preview,
                                candidateVideoCapture,
                                candidateAnalysis
                            )
                            activeVideoCap = candidateVideoCapture
                            activeAnalysis = candidateAnalysis
                        } catch (e: Throwable) {
                            Log.w(TAG, "3-use-case bind unsupported, retrying without ImageAnalysis", e)
                        }
                    }

                    if (bound == null) {
                        try {
                            provider.unbindAll()
                            bound = provider.bindToLifecycle(
                                lifecycleOwner,
                                selector,
                                preview,
                                candidateVideoCapture
                            )
                            activeVideoCap = candidateVideoCapture
                        } catch (e: Throwable) {
                            Log.w(TAG, "Preview+VideoCapture unsupported, falling back to Preview only", e)
                        }
                    }

                    if (bound == null) {
                        provider.unbindAll()
                        bound = provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview
                        )
                    }

                    boundCamera = bound
                    videoCapture = activeVideoCap
                    imageAnalysis = activeAnalysis

                    runCatching {
                        bound.cameraControl.setLinearZoom(_hardwareState.value.linearZoom)
                    }
                    val hasFlash = runCatching { bound.cameraInfo.hasFlashUnit() }.getOrDefault(false)

                    _hardwareState.value = _hardwareState.value.copy(
                        cameraBound = true,
                        useFrontCamera = useFrontCamera,
                        hasTorchUnit = hasFlash,
                        torchEnabled = false,
                        activeQualityLabel = qualityPreset.specBadge,
                        hardwareError = null
                    )

                    previewView.post {
                        runCatching {
                            applyPreviewColorFilter(
                                previewView,
                                _hardwareState.value.activeFilter,
                                _hardwareState.value.filterIntensity
                            )
                        }
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "Unable to bind CameraX studio pipeline", t)
                    boundCamera = null
                    videoCapture = null
                    imageAnalysis = null
                    _hardwareState.value = _hardwareState.value.copy(
                        cameraBound = false,
                        hasTorchUnit = false,
                        torchEnabled = false,
                        hardwareError = "Camera preview unavailable on this device."
                    )
                }
            }, mainExecutor)
        }.onFailure { err ->
            Log.w(TAG, "Failed requesting ProcessCameraProvider", err)
            _hardwareState.value = _hardwareState.value.copy(
                cameraBound = false,
                hardwareError = "Camera preview unavailable on this device."
            )
        }
    }

    fun unbindStudioCamera() {
        stopStudioRecording()
        runCatching { imageAnalysis?.clearAnalyzer() }
        imageAnalysis = null
        videoCapture = null
        boundCamera = null
        runCatching { cameraProvider?.unbindAll() }
        boundPreviewView?.let { runCatching { clearPreviewColorFilter(it) } }
        boundPreviewView = null
        boundLifecycleOwner = null
        _hardwareState.value = _hardwareState.value.copy(
            cameraBound = false,
            torchEnabled = false,
            hasTorchUnit = false,
            trackedFaces = emptyList()
        )
    }

    fun toggleTorch(): Boolean {
        val cam = boundCamera ?: return false
        val hasFlash = runCatching { cam.cameraInfo.hasFlashUnit() }.getOrDefault(false)
        if (!hasFlash) return false
        val next = !_hardwareState.value.torchEnabled
        return runCatching {
            cam.cameraControl.enableTorch(next)
            _hardwareState.value = _hardwareState.value.copy(torchEnabled = next)
            next
        }.getOrDefault(_hardwareState.value.torchEnabled)
    }

    fun startStudioRecording(
        sessionTitle: String,
        qualityPreset: LiveQualityPreset,
        onRecordingSaved: (LocalStudioRecording?) -> Unit = {}
    ): Boolean {
        if (_hardwareState.value.isVideoRecording) return true
        val activeVc = videoCapture ?: run {
            _hardwareState.value = _hardwareState.value.copy(
                hardwareError = "Enable Studio Camera before recording an HD take."
            )
            return false
        }

        // Release standalone AudioRecord mic meter first so VideoCapture has exclusive mic access.
        stopMicMeter()

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeTitle = sessionTitle
            .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "Stage" }
        val fileName = "SilverScreen_Live_${safeTitle}_$stamp.mp4"

        val activeFilter = _hardwareState.value.activeFilter
        val filterIntensity = _hardwareState.value.filterIntensity
        val needsFilterBake = activeFilter != CameraBoothFilter.NATURAL && filterIntensity > 0.05f
        val maxDurationLimitSec = _hardwareState.value.captureMode.maxDurationSeconds

        val rawTempFile = if (needsFilterBake) {
            File(appContext.cacheDir, "raw_$fileName")
        } else null

        val mainExecutor = ContextCompat.getMainExecutor(appContext)
        val hasMic = hasAudioPermission()

        return try {
            val recording = if (rawTempFile != null) {
                val fileOpts = FileOutputOptions.Builder(rawTempFile).build()
                val pending = activeVc.output.prepareRecording(appContext, fileOpts).let {
                    if (hasMic) {
                        @SuppressLint("MissingPermission")
                        it.withAudioEnabled()
                    } else it
                }
                pending.start(mainExecutor) { event ->
                    handleVideoRecordEvent(
                        event = event,
                        fileName = fileName,
                        rawTempFile = rawTempFile,
                        activeFilter = activeFilter,
                        filterIntensity = filterIntensity,
                        qualityPreset = qualityPreset,
                        maxDurationLimitSec = maxDurationLimitSec,
                        onRecordingSaved = onRecordingSaved
                    )
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SilverScreen Studio")
                }
                val options = MediaStoreOutputOptions.Builder(
                    appContext.contentResolver,
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                ).setContentValues(values).build()
                val pending = activeVc.output.prepareRecording(appContext, options).let {
                    if (hasMic) {
                        @SuppressLint("MissingPermission")
                        it.withAudioEnabled()
                    } else it
                }
                pending.start(mainExecutor) { event ->
                    handleVideoRecordEvent(
                        event = event,
                        fileName = fileName,
                        rawTempFile = null,
                        activeFilter = activeFilter,
                        filterIntensity = filterIntensity,
                        qualityPreset = qualityPreset,
                        maxDurationLimitSec = maxDurationLimitSec,
                        onRecordingSaved = onRecordingSaved
                    )
                }
            } else {
                val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                    ?: File(appContext.filesDir, "studio_takes").also { it.mkdirs() }
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                val options = FileOutputOptions.Builder(outFile).build()
                val pending = activeVc.output.prepareRecording(appContext, options).let {
                    if (hasMic) {
                        @SuppressLint("MissingPermission")
                        it.withAudioEnabled()
                    } else it
                }
                pending.start(mainExecutor) { event ->
                    handleVideoRecordEvent(
                        event = event,
                        fileName = fileName,
                        rawTempFile = null,
                        activeFilter = activeFilter,
                        filterIntensity = filterIntensity,
                        qualityPreset = qualityPreset,
                        maxDurationLimitSec = maxDurationLimitSec,
                        onRecordingSaved = onRecordingSaved
                    )
                }
            }

            activeRecording = recording
            true
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to start HD recording", t)
            rawTempFile?.delete()
            activeRecording = null
            _hardwareState.value = _hardwareState.value.copy(
                isVideoRecording = false,
                hardwareError = "Unable to start video recording on this device."
            )
            false
        }
    }

    private fun handleVideoRecordEvent(
        event: VideoRecordEvent,
        fileName: String,
        rawTempFile: File?,
        activeFilter: CameraBoothFilter,
        filterIntensity: Float,
        qualityPreset: LiveQualityPreset,
        maxDurationLimitSec: Long?,
        onRecordingSaved: (LocalStudioRecording?) -> Unit
    ) {
        when (event) {
            is VideoRecordEvent.Start -> {
                _hardwareState.value = _hardwareState.value.copy(
                    isVideoRecording = true,
                    recordingElapsedSeconds = 0L,
                    lastRecordingMessage = null,
                    hardwareError = null
                )
            }
            is VideoRecordEvent.Status -> {
                val secs = event.recordingStats.recordedDurationNanos / 1_000_000_000L
                val amp = event.recordingStats.audioStats.audioAmplitude
                val normalized = ((amp.coerceAtLeast(0.0)) / 32767.0).toFloat().coerceIn(0f, 1f)
                updateSpectrumFromLevel(normalized)
                _hardwareState.value = _hardwareState.value.copy(
                    isVideoRecording = true,
                    recordingElapsedSeconds = secs,
                    micLevel = normalized
                )
                if (maxDurationLimitSec != null && secs >= maxDurationLimitSec) {
                    stopStudioRecording()
                }
            }
            is VideoRecordEvent.Finalize -> {
                activeRecording = null
                if (event.hasError()) {
                    rawTempFile?.delete()
                    _hardwareState.value = _hardwareState.value.copy(
                        isVideoRecording = false,
                        hardwareError = "Recording stopped (error ${event.error})"
                    )
                    onRecordingSaved(null)
                    return
                }

                if (rawTempFile != null && rawTempFile.exists()) {
                    bakeFilterWithMedia3Transformer(
                        rawInputFile = rawTempFile,
                        finalFileName = fileName,
                        filter = activeFilter,
                        intensity = filterIntensity,
                        qualityPreset = qualityPreset,
                        onComplete = onRecordingSaved
                    )
                } else {
                    val savedUri = event.outputResults.outputUri.toString()
                    _hardwareState.value = _hardwareState.value.copy(
                        isVideoRecording = false,
                        lastRecordingMessage = "Saved ${qualityPreset.label} MP4 to Studio Takes",
                        hardwareError = null
                    )
                    scope.launch {
                        refreshLocalRecordings()
                        val latest = _localRecordings.value.firstOrNull { it.contentUri == savedUri }
                            ?: _localRecordings.value.firstOrNull()
                        onRecordingSaved(latest)
                    }
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun bakeFilterWithMedia3Transformer(
        rawInputFile: File,
        finalFileName: String,
        filter: CameraBoothFilter,
        intensity: Float,
        qualityPreset: LiveQualityPreset,
        onComplete: (LocalStudioRecording?) -> Unit
    ) {
        _hardwareState.value = _hardwareState.value.copy(
            isVideoRecording = false,
            isBakingVideoFilter = true,
            lastRecordingMessage = "Applying ${filter.displayName} GPU grade..."
        )

        val gradedTempFile = File(appContext.cacheDir, "graded_$finalFileName")
        val glMatrix = filter.buildGlMatrix4x4(intensity)
        val rgbMatrixEffect: Effect = RgbMatrix { _, _ -> glMatrix }
        val editedItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(rawInputFile)))
            .setEffects(Effects(emptyList(), listOf(rgbMatrixEffect)))
            .build()

        val transformer = Transformer.Builder(appContext)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    activeTransformer = null
                    scope.launch {
                        val finalUri = withContext(Dispatchers.IO) {
                            val persisted = persistMp4ToGallery(gradedTempFile, finalFileName)
                            rawInputFile.delete()
                            gradedTempFile.delete()
                            persisted
                        }
                        refreshLocalRecordings()
                        val latest = _localRecordings.value.firstOrNull {
                            finalUri != null && it.contentUri == finalUri.toString()
                        } ?: _localRecordings.value.firstOrNull()
                        _hardwareState.value = _hardwareState.value.copy(
                            isBakingVideoFilter = false,
                            lastRecordingMessage = "Saved ${filter.displayName} ${qualityPreset.label} MP4!"
                        )
                        onComplete(latest)
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    Log.w(TAG, "Media3 Transformer fallback to raw HD MP4: ${exportException.message}")
                    activeTransformer = null
                    scope.launch {
                        val fallbackUri = withContext(Dispatchers.IO) {
                            val persisted = persistMp4ToGallery(rawInputFile, finalFileName)
                            rawInputFile.delete()
                            gradedTempFile.delete()
                            persisted
                        }
                        refreshLocalRecordings()
                        val latest = _localRecordings.value.firstOrNull {
                            fallbackUri != null && it.contentUri == fallbackUri.toString()
                        } ?: _localRecordings.value.firstOrNull()
                        _hardwareState.value = _hardwareState.value.copy(
                            isBakingVideoFilter = false,
                            lastRecordingMessage = "Saved ${qualityPreset.label} MP4 take to Studio Takes"
                        )
                        onComplete(latest)
                    }
                }
            })
            .build()

        activeTransformer = transformer
        runCatching {
            transformer.start(editedItem, gradedTempFile.absolutePath)
        }.onFailure { err ->
            Log.w(TAG, "Unable to start Transformer; persisting raw MP4", err)
            scope.launch {
                val fallbackUri = withContext(Dispatchers.IO) {
                    val persisted = persistMp4ToGallery(rawInputFile, finalFileName)
                    rawInputFile.delete()
                    persisted
                }
                refreshLocalRecordings()
                val latest = _localRecordings.value.firstOrNull {
                    fallbackUri != null && it.contentUri == fallbackUri.toString()
                } ?: _localRecordings.value.firstOrNull()
                _hardwareState.value = _hardwareState.value.copy(
                    isBakingVideoFilter = false,
                    lastRecordingMessage = "Saved ${qualityPreset.label} MP4 take"
                )
                onComplete(latest)
            }
        }
    }

    private fun persistMp4ToGallery(sourceFile: File, displayName: String): Uri? {
        if (!sourceFile.exists()) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SilverScreen Studio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: File(appContext.filesDir, "studio_takes").also { it.mkdirs() }
            if (!dir.exists()) dir.mkdirs()
            val dest = File(dir, displayName)
            sourceFile.copyTo(dest, overwrite = true)
            Uri.fromFile(dest)
        }
    }

    fun stopStudioRecording() {
        runCatching { activeRecording?.stop() }
        activeRecording = null
        _hardwareState.value = _hardwareState.value.copy(isVideoRecording = false)
    }

    fun startMicMeter(isMuted: Boolean) {
        if (isMuted || _hardwareState.value.isVideoRecording || !hasAudioPermission()) {
            stopMicMeter()
            return
        }
        if (micMeterJob?.isActive == true) return
        micMeterJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 16000
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            var recorder: AudioRecord? = null
            try {
                @SuppressLint("MissingPermission")
                val created = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuffer
                )
                if (created.state != AudioRecord.STATE_INITIALIZED) {
                    created.release()
                    return@launch
                }
                recorder = created
                recorder.startRecording()
                val pcm = ShortArray(minBuffer / 2)
                while (isActive && !_hardwareState.value.isVideoRecording) {
                    val readCount = recorder.read(pcm, 0, pcm.size)
                    if (readCount > 0) {
                        var sumSquares = 0.0
                        for (i in 0 until readCount) {
                            val sample = pcm[i].toDouble()
                            sumSquares += sample * sample
                        }
                        val rms = sqrt(sumSquares / readCount)
                        val normalized = (rms / 6500.0).toFloat().coerceIn(0.03f, 1f)
                        updateSpectrumFromLevel(normalized)
                    }
                    delay(75L)
                }
            } catch (e: Exception) {
                Log.d(TAG, "Mic RMS sampler idle: ${e.message}")
            } finally {
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
            }
        }
    }

    fun stopMicMeter() {
        micMeterJob?.cancel()
        micMeterJob = null
        _hardwareState.value = _hardwareState.value.copy(
            micLevel = 0f,
            spectrumBands = List(28) { 0.06f }
        )
    }

    suspend fun refreshLocalRecordings() {
        val loaded = withContext(Dispatchers.IO) {
            val results = mutableListOf<LocalStudioRecording>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val projection = arrayOf(
                        MediaStore.Video.Media._ID,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.DURATION,
                        MediaStore.Video.Media.SIZE,
                        MediaStore.Video.Media.DATE_ADDED,
                        MediaStore.Video.Media.HEIGHT
                    )
                    appContext.contentResolver.query(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        projection,
                        "${MediaStore.Video.Media.DISPLAY_NAME} LIKE ?",
                        arrayOf("SilverScreen_Live_%"),
                        "${MediaStore.Video.Media.DATE_ADDED} DESC"
                    )?.use { cursor ->
                        val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                        val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                        val durIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                        val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                        val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
                        val heightIdx = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idIdx)
                            val rawName = cursor.getString(nameIdx).orEmpty()
                            val height = cursor.getInt(heightIdx)
                            val uri = ContentUris.withAppendedId(
                                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                id
                            )
                            results += LocalStudioRecording(
                                id = "ms_v_$id",
                                title = formatTakeTitle(rawName),
                                contentUri = uri.toString(),
                                durationMs = cursor.getLong(durIdx),
                                sizeBytes = cursor.getLong(sizeIdx),
                                qualityLabel = if (height >= 1000) "1080p FHD" else "720p HD",
                                createdAtMs = cursor.getLong(dateIdx) * 1000L
                            )
                        }
                    }
                }
            }

            val videoDirs = listOfNotNull(
                appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
                File(appContext.filesDir, "studio_takes")
            )
            videoDirs.filter { it.exists() }.forEach { dir ->
                dir.listFiles()
                    ?.filter { it.isFile && it.name.startsWith("SilverScreen_Live_") && it.name.endsWith(".mp4") }
                    ?.forEach { file ->
                        val dur = readLocalDurationMs(file)
                        results += LocalStudioRecording(
                            id = "file_v_${file.name}",
                            title = formatTakeTitle(file.name),
                            contentUri = Uri.fromFile(file).toString(),
                            durationMs = dur,
                            sizeBytes = file.length(),
                            qualityLabel = "HD MP4",
                            createdAtMs = file.lastModified()
                        )
                    }
            }

            results.distinctBy { it.contentUri }.sortedByDescending { it.createdAtMs }
        }
        _localRecordings.value = loaded
    }

    @OptIn(UnstableApi::class)
    fun releaseAll() {
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
        stopMicMeter()
        unbindStudioCamera()
        runCatching { analysisExecutor?.shutdownNow() }
        analysisExecutor = null
        runCatching { faceDetector?.close() }
        faceDetector = null
    }

    @OptIn(ExperimentalGetImage::class)
    private fun buildFaceAnalysis(
        previewView: PreviewView,
        isFrontCamera: Boolean
    ): ImageAnalysis {
        val executor = analysisExecutor ?: Executors.newSingleThreadExecutor().also {
            analysisExecutor = it
        }
        val detector = ensureFaceDetector()
        return ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
            .apply {
                setAnalyzer(executor) { imageProxy: ImageProxy ->
                    val now = System.currentTimeMillis()
                    if (now - lastFaceAnalysisMs < 85L || !_hardwareState.value.activeEmojiLens.needsFaceTracking) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    lastFaceAnalysisMs = now

                    val mediaImage = imageProxy.image
                    if (mediaImage == null) {
                        imageProxy.close()
                        return@setAnalyzer
                    }

                    val rotation = imageProxy.imageInfo.rotationDegrees
                    val rotatedW = if (rotation == 90 || rotation == 270) imageProxy.height else imageProxy.width
                    val rotatedH = if (rotation == 90 || rotation == 270) imageProxy.width else imageProxy.height

                    runCatching {
                        val inputImage = InputImage.fromMediaImage(mediaImage, rotation)
                        detector.process(inputImage)
                            .addOnSuccessListener { faces ->
                                val vw = previewView.width
                                val vh = previewView.height
                                val mapped = if (vw > 0 && vh > 0 && rotatedW > 0 && rotatedH > 0) {
                                    faces.map { face ->
                                        mapFaceToPreviewOverlay(
                                            face = face,
                                            imageW = rotatedW.toFloat(),
                                            imageH = rotatedH.toFloat(),
                                            viewW = vw.toFloat(),
                                            viewH = vh.toFloat(),
                                            mirrorX = isFrontCamera
                                        )
                                    }
                                } else {
                                    emptyList()
                                }
                                _hardwareState.value = _hardwareState.value.copy(
                                    trackedFaces = mapped,
                                    previewWidthPx = vw,
                                    previewHeightPx = vh
                                )
                            }
                            .addOnCompleteListener {
                                imageProxy.close()
                            }
                    }.onFailure {
                        imageProxy.close()
                    }
                }
            }
    }

    private fun applyPreviewColorFilter(
        previewView: PreviewView,
        filter: CameraBoothFilter,
        intensity: Float
    ) {
        val isIdentity = filter == CameraBoothFilter.NATURAL || intensity <= 0.01f
        val colorFilter = if (isIdentity) null
        else ColorMatrixColorFilter(ColorMatrix(filter.buildColorMatrixArray(intensity)))

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            previewView.setRenderEffect(
                if (colorFilter != null) RenderEffect.createColorFilterEffect(colorFilter) else null
            )
        }

        val textureView = findTextureView(previewView)
        if (textureView != null) {
            if (colorFilter != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                val paint = Paint().apply { this.colorFilter = colorFilter }
                textureView.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
            } else {
                textureView.setLayerType(View.LAYER_TYPE_HARDWARE, null)
            }
        }
    }

    private fun clearPreviewColorFilter(previewView: PreviewView) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            previewView.setRenderEffect(null)
        }
        findTextureView(previewView)?.setLayerType(View.LAYER_TYPE_NONE, null)
    }

    private fun findTextureView(group: ViewGroup): TextureView? {
        for (i in 0 until group.childCount) {
            val child = group.getChildAt(i)
            if (child is TextureView) return child
            if (child is ViewGroup) {
                val nested = findTextureView(child)
                if (nested != null) return nested
            }
        }
        return null
    }

    private fun ensureFaceDetector(): FaceDetector {
        val existing = faceDetector
        if (existing != null) return existing
        val options = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .enableTracking()
            .build()
        return FaceDetection.getClient(options).also { faceDetector = it }
    }

    private fun mapFaceToPreviewOverlay(
        face: Face,
        imageW: Float,
        imageH: Float,
        viewW: Float,
        viewH: Float,
        mirrorX: Boolean
    ): TrackedFaceOverlay {
        val scale = maxOf(viewW / imageW, viewH / imageH)
        val offsetX = (viewW - imageW * scale) / 2f
        val offsetY = (viewH - imageH * scale) / 2f

        fun tx(x: Float): Float {
            val scaled = x * scale + offsetX
            return if (mirrorX) viewW - scaled else scaled
        }

        fun ty(y: Float): Float = y * scale + offsetY

        val box = face.boundingBox
        val mappedX1 = tx(box.left.toFloat())
        val mappedX2 = tx(box.right.toFloat())
        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
        val mouth = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position

        return TrackedFaceOverlay(
            trackingId = face.trackingId ?: box.hashCode(),
            left = min(mappedX1, mappedX2),
            top = ty(box.top.toFloat()),
            right = max(mappedX1, mappedX2),
            bottom = ty(box.bottom.toFloat()),
            leftEyeX = leftEye?.let { tx(it.x) },
            leftEyeY = leftEye?.let { ty(it.y) },
            rightEyeX = rightEye?.let { tx(it.x) },
            rightEyeY = rightEye?.let { ty(it.y) },
            noseX = nose?.let { tx(it.x) },
            noseY = nose?.let { ty(it.y) },
            mouthX = mouth?.let { tx(it.x) },
            mouthY = mouth?.let { ty(it.y) },
            headTiltZ = if (mirrorX) -face.headEulerAngleZ else face.headEulerAngleZ,
            smilingProbability = face.smilingProbability ?: 0f
        )
    }

    private fun updateSpectrumFromLevel(level: Float) {
        val phase = System.currentTimeMillis() / 120.0
        val bands = List(28) { idx ->
            val centerBias = 1f - (abs(idx - 13.5f) / 16f)
            val harmonic = (sin(phase + idx * 0.55) * 0.5 + 0.5).toFloat()
            val value = (level * (0.45f + 0.55f * harmonic) * (0.55f + 0.45f * centerBias))
            value.coerceIn(0.06f, 1f)
        }
        _hardwareState.value = _hardwareState.value.copy(
            micLevel = level,
            spectrumBands = bands
        )
    }

    private fun pickBestCameraSelector(
        provider: ProcessCameraProvider,
        preferFront: Boolean
    ): CameraSelector {
        val primary = if (preferFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val secondary = if (preferFront) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
        return when {
            runCatching { provider.hasCamera(primary) }.getOrDefault(false) -> primary
            runCatching { provider.hasCamera(secondary) }.getOrDefault(false) -> secondary
            else -> primary
        }
    }

    private fun readLocalDurationMs(file: File): Long = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } finally {
            retriever.release()
        }
    }.getOrDefault(0L)

    private fun formatTakeTitle(fileName: String): String {
        return fileName
            .removePrefix("SilverScreen_Live_")
            .removeSuffix(".mp4")
            .replace('_', ' ')
            .trim()
            .ifBlank { "Studio Take" }
    }

    companion object {
        private const val TAG = "LiveStageMedia"
    }
}
