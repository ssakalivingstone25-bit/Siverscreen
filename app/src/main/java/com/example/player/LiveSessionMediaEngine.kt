package com.example.player

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RenderEffect
import android.graphics.Shader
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
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recording
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.camera.view.video.AudioConfig
import androidx.core.content.ContextCompat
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
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

data class StudioHardwareState(
    val cameraBound: Boolean = false,
    val useFrontCamera: Boolean = true,
    val torchEnabled: Boolean = false,
    val hasTorchUnit: Boolean = false,
    val isVideoRecording: Boolean = false,
    val isCapturingPhoto: Boolean = false,
    val isBakingVideoFilter: Boolean = false,
    val recordingElapsedSeconds: Long = 0L,
    val linearZoom: Float = 0f,
    val micLevel: Float = 0f,
    val spectrumBands: List<Float> = List(28) { 0.08f },
    val activeQualityLabel: String = "1080p FHD",
    val activeFilter: CameraBoothFilter = CameraBoothFilter.NATURAL,
    val filterIntensity: Float = 1f,
    val activeEmojiLens: CameraEmojiLens = CameraEmojiLens.NONE,
    val captureMode: CameraBoothCaptureMode = CameraBoothCaptureMode.STUDIO_60S,
    val trackedFaces: List<TrackedFaceOverlay> = emptyList(),
    val previewWidthPx: Int = 0,
    val previewHeightPx: Int = 0,
    val lastRecordingMessage: String? = null,
    val hardwareError: String? = null
)

class LiveSessionMediaEngine(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var cameraController: LifecycleCameraController? = null
    private var boundPreviewView: PreviewView? = null
    private var activeRecording: Recording? = null
    private var micMeterJob: Job? = null
    private var faceDetector: FaceDetector? = null
    private var activeTransformer: Transformer? = null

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
            applyPreviewColorFilter(it, filter, _hardwareState.value.filterIntensity)
        }
    }

    fun setFilterIntensity(intensity: Float) {
        val clamped = intensity.coerceIn(0f, 1f)
        _hardwareState.value = _hardwareState.value.copy(filterIntensity = clamped)
        boundPreviewView?.let {
            applyPreviewColorFilter(it, _hardwareState.value.activeFilter, clamped)
        }
    }

    fun selectEmojiLens(lens: CameraEmojiLens) {
        _hardwareState.value = _hardwareState.value.copy(activeEmojiLens = lens)
    }

    fun setLinearZoom(zoom: Float) {
        val clamped = zoom.coerceIn(0f, 1f)
        cameraController?.setLinearZoom(clamped)
        _hardwareState.value = _hardwareState.value.copy(linearZoom = clamped)
    }

    fun setBoothCaptureMode(
        mode: CameraBoothCaptureMode,
        lifecycleOwner: LifecycleOwner? = null,
        previewView: PreviewView? = null,
        qualityPreset: LiveQualityPreset = LiveQualityPreset.FHD_1080P
    ) {
        if (_hardwareState.value.isVideoRecording) return
        _hardwareState.value = _hardwareState.value.copy(captureMode = mode)
        val controller = cameraController ?: return
        val desiredUseCases = desiredUseCasesFor(mode)
        runCatching {
            controller.setEnabledUseCases(desiredUseCases)
        }.onFailure {
            // Rebind safely if device hardware requires reconfiguring the session
            if (lifecycleOwner != null && previewView != null) {
                bindStudioCamera(
                    lifecycleOwner = lifecycleOwner,
                    previewView = previewView,
                    useFrontCamera = _hardwareState.value.useFrontCamera,
                    qualityPreset = qualityPreset
                )
            }
        }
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

        previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
        boundPreviewView = previewView

        runCatching {
            val mainExecutor = ContextCompat.getMainExecutor(appContext)
            val controller = cameraController ?: LifecycleCameraController(appContext).also {
                cameraController = it
            }

            val targetQuality = when (qualityPreset) {
                LiveQualityPreset.FHD_1080P -> Quality.FHD
                LiveQualityPreset.HD_720P -> Quality.HD
                LiveQualityPreset.AUDIO_STUDIO -> Quality.HD
            }
            controller.videoCaptureQualitySelector = QualitySelector.from(
                targetQuality,
                FallbackStrategy.higherQualityOrLowerThan(Quality.HD)
            )

            val selector = pickBestCameraSelector(controller, useFrontCamera)
            controller.cameraSelector = selector

            val detector = ensureFaceDetector()
            val desiredUseCases = desiredUseCasesFor(_hardwareState.value.captureMode)
            try {
                controller.setEnabledUseCases(desiredUseCases)
            } catch (_: IllegalArgumentException) {
                val minimalUseCases = if (_hardwareState.value.captureMode == CameraBoothCaptureMode.PHOTO) {
                    CameraController.IMAGE_CAPTURE
                } else {
                    CameraController.VIDEO_CAPTURE
                }
                controller.setEnabledUseCases(minimalUseCases)
            }

            controller.setImageAnalysisAnalyzer(
                mainExecutor,
                MlKitAnalyzer(
                    listOf(detector),
                    CameraController.COORDINATE_SYSTEM_VIEW_REFERENCED,
                    mainExecutor
                ) { result ->
                    val faces = result.getValue(detector).orEmpty()
                    val vw = previewView.width
                    val vh = previewView.height
                    val mapped = if (vw > 0 && vh > 0) {
                        faces.map { face -> mapFaceToOverlay(face) }
                    } else {
                        emptyList()
                    }
                    _hardwareState.value = _hardwareState.value.copy(
                        trackedFaces = mapped,
                        previewWidthPx = vw,
                        previewHeightPx = vh
                    )
                }
            )

            if (previewView.controller !== controller) {
                previewView.controller = controller
            }
            controller.bindToLifecycle(lifecycleOwner)
            controller.setLinearZoom(_hardwareState.value.linearZoom)

            controller.initializationFuture.addListener({
                val hasFlash = controller.cameraInfo?.hasFlashUnit() ?: false
                _hardwareState.value = _hardwareState.value.copy(
                    cameraBound = true,
                    useFrontCamera = useFrontCamera,
                    hasTorchUnit = hasFlash,
                    torchEnabled = false,
                    activeQualityLabel = qualityPreset.specBadge,
                    hardwareError = null
                )
            }, mainExecutor)

            _hardwareState.value = _hardwareState.value.copy(
                cameraBound = true,
                useFrontCamera = useFrontCamera,
                activeQualityLabel = qualityPreset.specBadge,
                hardwareError = null
            )

            previewView.post {
                applyPreviewColorFilter(
                    previewView,
                    _hardwareState.value.activeFilter,
                    _hardwareState.value.filterIntensity
                )
            }
        }.onFailure { err ->
            Log.w(TAG, "Unable to bind Studio CameraX controller", err)
            _hardwareState.value = _hardwareState.value.copy(
                cameraBound = false,
                hardwareError = "Camera preview unavailable on this device."
            )
        }
    }

    fun unbindStudioCamera() {
        stopStudioRecording()
        runCatching { cameraController?.clearImageAnalysisAnalyzer() }
        runCatching { cameraController?.unbind() }
        boundPreviewView?.let { clearPreviewColorFilter(it) }
        boundPreviewView = null
        _hardwareState.value = _hardwareState.value.copy(
            cameraBound = false,
            torchEnabled = false,
            hasTorchUnit = false,
            trackedFaces = emptyList()
        )
    }

    fun toggleTorch(): Boolean {
        val controller = cameraController ?: return false
        val hasFlash = controller.cameraInfo?.hasFlashUnit() ?: false
        if (!hasFlash) return false
        val next = !_hardwareState.value.torchEnabled
        controller.enableTorch(next)
        _hardwareState.value = _hardwareState.value.copy(torchEnabled = next)
        return next
    }

    fun captureBoothPhoto(
        sessionTitle: String,
        onPhotoSaved: (LocalStudioRecording?) -> Unit = {}
    ) {
        val controller = cameraController
        if (controller == null || !hasCameraPermission()) {
            _hardwareState.value = _hardwareState.value.copy(
                hardwareError = "Enable Studio Camera permission to snap HD booth photos."
            )
            return
        }
        if (_hardwareState.value.isCapturingPhoto) return

        val needsUseCaseSwitch = !controller.isImageCaptureEnabled
        _hardwareState.value = _hardwareState.value.copy(
            isCapturingPhoto = true,
            hardwareError = null,
            lastRecordingMessage = null
        )

        val snapshotFilter = _hardwareState.value.activeFilter
        val snapshotIntensity = _hardwareState.value.filterIntensity
        val snapshotLens = _hardwareState.value.activeEmojiLens
        val snapshotFaces = _hardwareState.value.trackedFaces
        val previewW = _hardwareState.value.previewWidthPx
        val previewH = _hardwareState.value.previewHeightPx
        val isFront = _hardwareState.value.useFrontCamera

        val restoreUseCasesIfNeeded = {
            if (_hardwareState.value.captureMode != CameraBoothCaptureMode.PHOTO) {
                runCatching {
                    controller.setEnabledUseCases(desiredUseCasesFor(_hardwareState.value.captureMode))
                }
            }
        }

        val invokeCapture = {
            controller.takePicture(
                ContextCompat.getMainExecutor(appContext),
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        scope.launch {
                            val saved = withContext(Dispatchers.IO) {
                                processAndSaveBoothPhoto(
                                    image = image,
                                    sessionTitle = sessionTitle,
                                    filter = snapshotFilter,
                                    intensity = snapshotIntensity,
                                    lens = snapshotLens,
                                    trackedFaces = snapshotFaces,
                                    previewW = previewW,
                                    previewH = previewH,
                                    mirrorSelfie = isFront
                                )
                            }
                            image.close()
                            restoreUseCasesIfNeeded()
                            _hardwareState.value = _hardwareState.value.copy(
                                isCapturingPhoto = false,
                                lastRecordingMessage = if (saved != null) {
                                    "Saved ${snapshotFilter.displayName} HD booth photo"
                                } else {
                                    null
                                },
                                hardwareError = if (saved == null) "Could not save booth photo." else null
                            )
                            refreshLocalRecordings()
                            onPhotoSaved(saved)
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.w(TAG, "Booth photo snap failed", exception)
                        restoreUseCasesIfNeeded()
                        _hardwareState.value = _hardwareState.value.copy(
                            isCapturingPhoto = false,
                            hardwareError = "Camera snap failed: ${exception.message ?: "Retry"}"
                        )
                    }
                }
            )
        }

        if (needsUseCaseSwitch) {
            scope.launch {
                runCatching {
                    controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS)
                }.onFailure {
                    runCatching { controller.setEnabledUseCases(CameraController.IMAGE_CAPTURE) }
                }
                delay(220L)
                runCatching { invokeCapture() }.onFailure { err ->
                    Log.w(TAG, "Deferred booth photo snap failed", err)
                    restoreUseCasesIfNeeded()
                    _hardwareState.value = _hardwareState.value.copy(
                        isCapturingPhoto = false,
                        hardwareError = "Camera snap failed: ${err.message ?: "Retry"}"
                    )
                }
            }
        } else {
            invokeCapture()
        }
    }

    fun startStudioRecording(
        sessionTitle: String,
        qualityPreset: LiveQualityPreset,
        onRecordingSaved: (LocalStudioRecording?) -> Unit = {}
    ): Boolean {
        if (_hardwareState.value.isVideoRecording) return true
        val controller = cameraController ?: run {
            _hardwareState.value = _hardwareState.value.copy(
                hardwareError = "Enable Studio Camera before recording an HD take."
            )
            return false
        }

        if (_hardwareState.value.captureMode == CameraBoothCaptureMode.PHOTO) {
            _hardwareState.value = _hardwareState.value.copy(
                captureMode = CameraBoothCaptureMode.STUDIO_60S
            )
        }
        runCatching {
            controller.setEnabledUseCases(desiredUseCasesFor(_hardwareState.value.captureMode))
        }

        // Release standalone AudioRecord mic meter first so VideoCapture has exclusive mic access.
        stopMicMeter()

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeTitle = sessionTitle
            .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
            .trim('_')
            .take(28)
            .ifBlank { "Booth" }
        val fileName = "SilverScreen_Live_${safeTitle}_$stamp.mp4"

        val activeFilter = _hardwareState.value.activeFilter
        val filterIntensity = _hardwareState.value.filterIntensity
        val needsFilterBake = activeFilter != CameraBoothFilter.NATURAL && filterIntensity > 0.05f
        val maxDurationLimitSec = _hardwareState.value.captureMode.maxDurationSeconds

        val rawTempFile = if (needsFilterBake) {
            File(appContext.cacheDir, "raw_$fileName")
        } else null

        val audioConfig = AudioConfig.create(hasAudioPermission())
        val mainExecutor = ContextCompat.getMainExecutor(appContext)

        val recording = if (rawTempFile != null) {
            val fileOpts = FileOutputOptions.Builder(rawTempFile).build()
            @SuppressLint("MissingPermission")
            val started = controller.startRecording(fileOpts, audioConfig, mainExecutor) { event ->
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
            started
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/SilverScreen Studio")
            }
            val options = androidx.camera.video.MediaStoreOutputOptions.Builder(
                appContext.contentResolver,
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            ).setContentValues(values).build()
            @SuppressLint("MissingPermission")
            val started = controller.startRecording(options, audioConfig, mainExecutor) { event ->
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
            started
        } else {
            val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: File(appContext.filesDir, "studio_takes").also { it.mkdirs() }
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            val options = FileOutputOptions.Builder(outFile).build()
            @SuppressLint("MissingPermission")
            val started = controller.startRecording(options, audioConfig, mainExecutor) { event ->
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
            started
        }

        activeRecording = recording
        return true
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
                val finalizeEvent = event as VideoRecordEvent.Finalize
                activeRecording = null
                if (finalizeEvent.hasError()) {
                    rawTempFile?.delete()
                    _hardwareState.value = _hardwareState.value.copy(
                        isVideoRecording = false,
                        hardwareError = "Recording stopped (error ${finalizeEvent.error})"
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
                    val savedUri = finalizeEvent.outputResults.outputUri.toString()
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

    fun clearStatusBanner() {
        _hardwareState.value = _hardwareState.value.copy(
            lastRecordingMessage = null,
            hardwareError = null
        )
    }

    suspend fun refreshLocalRecordings() {
        val loaded = withContext(Dispatchers.IO) {
            val results = mutableListOf<LocalStudioRecording>()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // 1. Studio 1080p MP4 Video Takes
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
                                createdAtMs = cursor.getLong(dateIdx) * 1000L,
                                isPhoto = false
                            )
                        }
                    }
                }

                // 2. CameraBooth Filtered HD Photos
                runCatching {
                    val imgProj = arrayOf(
                        MediaStore.Images.Media._ID,
                        MediaStore.Images.Media.DISPLAY_NAME,
                        MediaStore.Images.Media.SIZE,
                        MediaStore.Images.Media.DATE_ADDED
                    )
                    appContext.contentResolver.query(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        imgProj,
                        "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?",
                        arrayOf("SilverScreen_Booth_%"),
                        "${MediaStore.Images.Media.DATE_ADDED} DESC"
                    )?.use { cursor ->
                        val idIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                        val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                        val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                        while (cursor.moveToNext()) {
                            val id = cursor.getLong(idIdx)
                            val rawName = cursor.getString(nameIdx).orEmpty()
                            val uri = ContentUris.withAppendedId(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                id
                            )
                            results += LocalStudioRecording(
                                id = "ms_p_$id",
                                title = formatBoothPhotoTitle(rawName),
                                contentUri = uri.toString(),
                                durationMs = 0L,
                                sizeBytes = cursor.getLong(sizeIdx),
                                qualityLabel = "Booth HD",
                                createdAtMs = cursor.getLong(dateIdx) * 1000L,
                                isPhoto = true
                            )
                        }
                    }
                }
            }

            // App-private directories fallback (API < 29 or extra local cache)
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
                            createdAtMs = file.lastModified(),
                            isPhoto = false
                        )
                    }
            }

            val picDirs = listOfNotNull(
                appContext.getExternalFilesDir(Environment.DIRECTORY_PICTURES),
                File(appContext.filesDir, "booth_photos")
            )
            picDirs.filter { it.exists() }.forEach { dir ->
                dir.listFiles()
                    ?.filter { it.isFile && it.name.startsWith("SilverScreen_Booth_") && it.name.endsWith(".jpg") }
                    ?.forEach { file ->
                        results += LocalStudioRecording(
                            id = "file_p_${file.name}",
                            title = formatBoothPhotoTitle(file.name),
                            contentUri = Uri.fromFile(file).toString(),
                            durationMs = 0L,
                            sizeBytes = file.length(),
                            qualityLabel = "Booth HD",
                            createdAtMs = file.lastModified(),
                            isPhoto = true
                        )
                    }
            }

            results.distinctBy { it.contentUri }.sortedByDescending { it.createdAtMs }
        }
        _localRecordings.value = loaded
    }

    fun releaseAll() {
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
        stopMicMeter()
        unbindStudioCamera()
        runCatching { faceDetector?.close() }
        faceDetector = null
    }

    private fun processAndSaveBoothPhoto(
        image: ImageProxy,
        sessionTitle: String,
        filter: CameraBoothFilter,
        intensity: Float,
        lens: CameraEmojiLens,
        trackedFaces: List<TrackedFaceOverlay>,
        previewW: Int,
        previewH: Int,
        mirrorSelfie: Boolean
    ): LocalStudioRecording? = runCatching {
        val buffer: ByteBuffer = image.planes[0].buffer
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        val rawBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null

        val rotationDeg = image.imageInfo.rotationDegrees.toFloat()
        val matrix = Matrix().apply {
            if (rotationDeg != 0f) postRotate(rotationDeg)
            if (mirrorSelfie) postScale(-1f, 1f)
        }
        val oriented = Bitmap.createBitmap(
            rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true
        )
        if (oriented !== rawBitmap) rawBitmap.recycle()

        val outputBitmap = Bitmap.createBitmap(oriented.width, oriented.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outputBitmap)

        // 1. Apply the real 2025 GPU-matched ColorMatrix filter
        val colorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            if (filter != CameraBoothFilter.NATURAL && intensity > 0.01f) {
                colorFilter = ColorMatrixColorFilter(ColorMatrix(filter.buildColorMatrixArray(intensity)))
            }
        }
        canvas.drawBitmap(oriented, 0f, 0f, colorPaint)
        oriented.recycle()

        // 2. Apply subtle cinema vignette matching the filter aesthetic
        val vignetteAlpha = (filter.vignetteAlpha * intensity).coerceIn(0f, 0.5f)
        if (vignetteAlpha > 0.01f) {
            val radius = maxOf(outputBitmap.width, outputBitmap.height) * 0.72f
            val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    outputBitmap.width / 2f,
                    outputBitmap.height / 2f,
                    radius,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.TRANSPARENT,
                        Color.argb((vignetteAlpha * 255).toInt(), 0, 0, 0)
                    ),
                    floatArrayOf(0f, 0.58f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, outputBitmap.width.toFloat(), outputBitmap.height.toFloat(), vignettePaint)
        }

        // 3. Burn in active ML Kit AR Emoji Lens onto the captured HD frame
        if (lens != CameraEmojiLens.NONE) {
            renderEmojiLensOnBitmap(
                canvas = canvas,
                bitmapW = outputBitmap.width.toFloat(),
                bitmapH = outputBitmap.height.toFloat(),
                lens = lens,
                trackedFaces = trackedFaces,
                previewW = previewW,
                previewH = previewH
            )
        }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeTitle = sessionTitle
            .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
            .trim('_')
            .take(20)
            .ifBlank { "Snap" }
        val fileName = "SilverScreen_Booth_${safeTitle}_${filter.id}_$stamp.jpg"

        val savedUri: Uri
        val fileSize: Long
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/SilverScreen Booth")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                outputBitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            savedUri = uri
            fileSize = (outputBitmap.width * outputBitmap.height / 6L).coerceAtLeast(32_768L)
        } else {
            val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                ?: File(appContext.filesDir, "booth_photos").also { it.mkdirs() }
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, fileName)
            outFile.outputStream().use { out ->
                outputBitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            savedUri = Uri.fromFile(outFile)
            fileSize = outFile.length()
        }
        outputBitmap.recycle()

        LocalStudioRecording(
            id = "booth_${System.currentTimeMillis()}",
            title = "${filter.emoji} ${filter.displayName} Snap",
            contentUri = savedUri.toString(),
            durationMs = 0L,
            sizeBytes = fileSize,
            qualityLabel = "${filter.displayName} HD",
            createdAtMs = System.currentTimeMillis(),
            isPhoto = true,
            filterName = filter.displayName
        )
    }.getOrNull()

    private fun renderEmojiLensOnBitmap(
        canvas: Canvas,
        bitmapW: Float,
        bitmapH: Float,
        lens: CameraEmojiLens,
        trackedFaces: List<TrackedFaceOverlay>,
        previewW: Int,
        previewH: Int
    ) {
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
        }
        val sx = if (previewW > 0) bitmapW / previewW.toFloat() else 1f
        val sy = if (previewH > 0) bitmapH / previewH.toFloat() else 1f

        if (trackedFaces.isNotEmpty() && lens.needsFaceTracking) {
            trackedFaces.forEach { face ->
                val cx = face.centerX * sx
                val faceW = face.width * sx
                val topY = face.top * sy
                val bottomY = face.bottom * sy
                canvas.save()
                canvas.rotate(-face.headTiltZ, cx, (topY + bottomY) / 2f)
                when (lens) {
                    CameraEmojiLens.SHADES_COOL -> {
                        val eyeY = if (face.leftEyeY != null && face.rightEyeY != null) {
                            ((face.leftEyeY + face.rightEyeY) / 2f) * sy
                        } else {
                            topY + (bottomY - topY) * 0.36f
                        }
                        textPaint.textSize = (faceW * 0.68f).coerceAtLeast(52f)
                        canvas.drawText("🕶️", cx, eyeY + textPaint.textSize * 0.34f, textPaint)
                    }
                    CameraEmojiLens.ROYAL_CROWN -> {
                        textPaint.textSize = (faceW * 0.56f).coerceAtLeast(48f)
                        canvas.drawText("👑", cx, topY - faceW * 0.08f, textPaint)
                    }
                    CameraEmojiLens.SPARK_SMILE -> {
                        textPaint.textSize = (faceW * 0.34f).coerceAtLeast(36f)
                        canvas.drawText("✨", cx - faceW * 0.48f, topY + faceW * 0.12f, textPaint)
                        canvas.drawText("🌟", cx + faceW * 0.48f, topY + faceW * 0.12f, textPaint)
                        if (face.smilingProbability > 0.5f) {
                            canvas.drawText("💫", cx, topY - faceW * 0.12f, textPaint)
                        }
                    }
                    CameraEmojiLens.HEART_POP -> {
                        textPaint.textSize = (faceW * 0.36f).coerceAtLeast(38f)
                        canvas.drawText("🫶", cx - faceW * 0.45f, topY + faceW * 0.1f, textPaint)
                        canvas.drawText("💖", cx + faceW * 0.45f, topY + faceW * 0.1f, textPaint)
                    }
                    CameraEmojiLens.FIRE_AURA -> {
                        textPaint.textSize = (faceW * 0.38f).coerceAtLeast(40f)
                        canvas.drawText("🔥", cx - faceW * 0.50f, topY + faceW * 0.2f, textPaint)
                        canvas.drawText("🔥", cx + faceW * 0.50f, topY + faceW * 0.2f, textPaint)
                        canvas.drawText("⚡", cx, topY - faceW * 0.10f, textPaint)
                    }
                    CameraEmojiLens.STARSTRUCK -> {
                        textPaint.textSize = (faceW * 0.42f).coerceAtLeast(42f)
                        canvas.drawText("🤩", cx, topY - faceW * 0.08f, textPaint)
                    }
                    CameraEmojiLens.STUDIO_HOST -> {
                        textPaint.textSize = (faceW * 0.36f).coerceAtLeast(38f)
                        canvas.drawText("🎧", cx, topY - faceW * 0.06f, textPaint)
                        canvas.drawText("🎙️", cx + faceW * 0.42f, bottomY - faceW * 0.12f, textPaint)
                    }
                    else -> Unit
                }
                canvas.restore()
            }
        } else if (lens == CameraEmojiLens.PARTY_2025) {
            textPaint.textSize = (bitmapW * 0.11f).coerceAtLeast(64f)
            canvas.drawText("🥳", bitmapW * 0.14f, bitmapH * 0.15f, textPaint)
            canvas.drawText("🎉", bitmapW * 0.86f, bitmapH * 0.15f, textPaint)
            canvas.drawText("✨", bitmapW * 0.14f, bitmapH * 0.85f, textPaint)
            canvas.drawText("🎊", bitmapW * 0.86f, bitmapH * 0.85f, textPaint)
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

    private fun desiredUseCasesFor(mode: CameraBoothCaptureMode): Int = when (mode) {
        CameraBoothCaptureMode.PHOTO ->
            CameraController.IMAGE_CAPTURE or CameraController.IMAGE_ANALYSIS
        CameraBoothCaptureMode.REEL_15S,
        CameraBoothCaptureMode.STUDIO_60S ->
            CameraController.VIDEO_CAPTURE or CameraController.IMAGE_ANALYSIS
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

    private fun mapFaceToOverlay(face: Face): TrackedFaceOverlay {
        val box = face.boundingBox
        val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
        val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
        val mouth = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position
        return TrackedFaceOverlay(
            trackingId = face.trackingId ?: box.hashCode(),
            left = box.left.toFloat(),
            top = box.top.toFloat(),
            right = box.right.toFloat(),
            bottom = box.bottom.toFloat(),
            leftEyeX = leftEye?.x,
            leftEyeY = leftEye?.y,
            rightEyeX = rightEye?.x,
            rightEyeY = rightEye?.y,
            noseX = nose?.x,
            noseY = nose?.y,
            mouthX = mouth?.x,
            mouthY = mouth?.y,
            headTiltZ = face.headEulerAngleZ,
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
        controller: LifecycleCameraController,
        preferFront: Boolean
    ): CameraSelector {
        val primary = if (preferFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        val secondary = if (preferFront) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
        if (!controller.initializationFuture.isDone) return primary
        return when {
            runCatching { controller.hasCamera(primary) }.getOrDefault(true) -> primary
            runCatching { controller.hasCamera(secondary) }.getOrDefault(false) -> secondary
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

    private fun formatBoothPhotoTitle(fileName: String): String {
        return fileName
            .removePrefix("SilverScreen_Booth_")
            .removeSuffix(".jpg")
            .replace('_', ' ')
            .trim()
            .ifBlank { "Booth HD Snap" }
    }

    companion object {
        private const val TAG = "LiveStageMedia"
    }
}
