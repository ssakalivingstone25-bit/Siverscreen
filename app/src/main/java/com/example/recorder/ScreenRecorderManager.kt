package com.example.recorder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.effect.Crop
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object ScreenRecorderManager {
    private const val TAG = "ScreenRecorderManager"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val _status = MutableStateFlow<ScreenRecorderState>(ScreenRecorderState.Idle)
    val status: StateFlow<ScreenRecorderState> = _status.asStateFlow()

    private val _isLauncherOpen = MutableStateFlow(false)
    val isLauncherOpen: StateFlow<Boolean> = _isLauncherOpen.asStateFlow()

    private val _isRegionSelectorOpen = MutableStateFlow(false)
    val isRegionSelectorOpen: StateFlow<Boolean> = _isRegionSelectorOpen.asStateFlow()

    private val _selectedRegionRect = MutableStateFlow<NormalizedCropRect?>(null)
    val selectedRegionRect: StateFlow<NormalizedCropRect?> = _selectedRegionRect.asStateFlow()

    private val _activeConfig = MutableStateFlow(ScreenRecordingConfig())
    val activeConfig: StateFlow<ScreenRecordingConfig> = _activeConfig.asStateFlow()

    fun openLauncher() {
        _isLauncherOpen.value = true
    }

    fun closeLauncher() {
        _isLauncherOpen.value = false
    }

    fun openRegionSelector() {
        _isLauncherOpen.value = false
        _isRegionSelectorOpen.value = true
    }

    fun closeRegionSelector() {
        _isRegionSelectorOpen.value = false
    }

    fun setRegionRect(rect: NormalizedCropRect?) {
        _selectedRegionRect.value = rect
    }

    fun updateConfig(config: ScreenRecordingConfig) {
        _activeConfig.value = config
    }

    fun startServiceRecording(
        context: Context,
        resultCode: Int,
        projectionData: Intent,
        config: ScreenRecordingConfig
    ) {
        _activeConfig.value = config
        ScreenRecorderService.start(context, resultCode, projectionData, config)
    }

    fun stopRecording(context: Context) {
        ScreenRecorderService.stop(context)
    }

    fun cancelRecording(context: Context) {
        ScreenRecorderService.stop(context)
        _status.value = ScreenRecorderState.Idle
    }

    fun dismissCompleted() {
        _status.value = ScreenRecorderState.Idle
    }

    fun dismissError() {
        if (_status.value is ScreenRecorderState.Failed) {
            _status.value = ScreenRecorderState.Idle
        }
    }

    internal fun onServiceStarted(config: ScreenRecordingConfig) {
        _isLauncherOpen.value = false
        _isRegionSelectorOpen.value = false
        _status.value = ScreenRecorderState.Recording(
            durationSeconds = 0,
            config = config
        )
    }

    internal fun onServiceTick(durationSeconds: Int) {
        val current = _status.value
        if (current is ScreenRecorderState.Recording) {
            _status.value = current.copy(durationSeconds = durationSeconds)
        }
    }

    internal fun onServiceError(reason: String) {
        Log.e(TAG, "Service error: $reason")
        _status.value = ScreenRecorderState.Failed(reason)
    }

    internal fun onServiceFinished(
        context: Context,
        rawFile: File,
        config: ScreenRecordingConfig,
        durationSeconds: Int,
        displayWidth: Int,
        displayHeight: Int
    ) {
        val cropRect = config.cropRect
        if (config.mode == ScreenRecordMode.REGION && cropRect != null) {
            _status.value = ScreenRecorderState.Processing("Cropping selected screen region...")
            processRegionCropWithTransformer(
                context = context,
                rawFile = rawFile,
                cropRect = cropRect,
                durationSeconds = durationSeconds,
                displayWidth = displayWidth,
                displayHeight = displayHeight
            )
        } else {
            finalizeAndSaveRecording(
                context = context,
                videoFile = rawFile,
                cleanupSourceFile = true,
                durationSeconds = durationSeconds,
                width = displayWidth,
                height = displayHeight,
                isCropped = false
            )
        }
    }

    private fun processRegionCropWithTransformer(
        context: Context,
        rawFile: File,
        cropRect: NormalizedCropRect,
        durationSeconds: Int,
        displayWidth: Int,
        displayHeight: Int
    ) {
        scope.launch(Dispatchers.Main) {
            try {
                val ndc = cropRect.toMedia3NdcBounds()
                val cropEffect = Crop(ndc.left, ndc.right, ndc.bottom, ndc.top)
                val editedMediaItem = EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(rawFile)))
                    .setEffects(Effects(emptyList(), listOf(cropEffect)))
                    .build()

                val outputDir = File(context.cacheDir, "cropped_clips")
                if (!outputDir.exists()) outputDir.mkdirs()
                val croppedFile = File(outputDir, "silverscreen_crop_${System.currentTimeMillis()}.mp4")

                val targetWidth = ((displayWidth * cropRect.widthRatio).toInt() / 2) * 2
                val targetHeight = ((displayHeight * cropRect.heightRatio).toInt() / 2) * 2

                val transformer = Transformer.Builder(context)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            Log.i(TAG, "Crop transformer completed successfully")
                            finalizeAndSaveRecording(
                                context = context,
                                videoFile = croppedFile,
                                cleanupSourceFile = true,
                                durationSeconds = durationSeconds,
                                width = targetWidth.coerceAtLeast(100),
                                height = targetHeight.coerceAtLeast(100),
                                isCropped = true
                            )
                            runCatching { rawFile.delete() }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            Log.w(TAG, "Crop transformer failed, falling back to raw recording", exportException)
                            finalizeAndSaveRecording(
                                context = context,
                                videoFile = rawFile,
                                cleanupSourceFile = true,
                                durationSeconds = durationSeconds,
                                width = displayWidth,
                                height = displayHeight,
                                isCropped = false
                            )
                        }
                    })
                    .build()

                transformer.start(editedMediaItem, croppedFile.absolutePath)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start crop transformer, saving raw file", e)
                finalizeAndSaveRecording(
                    context = context,
                    videoFile = rawFile,
                    cleanupSourceFile = true,
                    durationSeconds = durationSeconds,
                    width = displayWidth,
                    height = displayHeight,
                    isCropped = false
                )
            }
        }
    }

    private fun finalizeAndSaveRecording(
        context: Context,
        videoFile: File,
        cleanupSourceFile: Boolean,
        durationSeconds: Int,
        width: Int,
        height: Int,
        isCropped: Boolean
    ) {
        scope.launch(Dispatchers.IO) {
            try {
                val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val modeTitle = if (isCropped) "Area_Clip" else "Screen_Record"
                val displayTitle = "SilverScreen_${modeTitle}_$timeStamp"

                val internalRecordingsDir = File(context.filesDir, "screen_recordings")
                if (!internalRecordingsDir.exists()) internalRecordingsDir.mkdirs()
                val persistentFile = File(internalRecordingsDir, "$displayTitle.mp4")

                FileInputStream(videoFile).use { input ->
                    FileOutputStream(persistentFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (cleanupSourceFile) {
                    runCatching { videoFile.delete() }
                }

                val mediaStoreUri = ScreenRecordingStore.saveToMediaStore(context, persistentFile, displayTitle)
                val finalUriString = mediaStoreUri?.toString() ?: Uri.fromFile(persistentFile).toString()

                val item = ScreenRecordingItem(
                    id = UUID.randomUUID().toString(),
                    title = displayTitle,
                    fileUriString = finalUriString,
                    absoluteFilePath = persistentFile.absolutePath,
                    durationSeconds = durationSeconds,
                    width = width,
                    height = height,
                    fileSizeBytes = persistentFile.length(),
                    recordedAtMillis = System.currentTimeMillis(),
                    isCroppedRegion = isCropped
                )

                ScreenRecordingStore.initialize(context)
                ScreenRecordingStore.addRecording(item)

                launch(Dispatchers.Main) {
                    _status.value = ScreenRecorderState.Completed(item)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Error finalizing recording", e)
                launch(Dispatchers.Main) {
                    _status.value = ScreenRecorderState.Failed("Error saving video file: ${e.message ?: "Unknown error"}")
                }
            }
        }
    }
}
