package com.example.recorder

import android.net.Uri

data class NormalizedCropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    init {
        require(left in 0f..1f && right in 0f..1f && left < right) {
            "NormalizedCropRect: invalid horizontal bounds (left=$left, right=$right)"
        }
        require(top in 0f..1f && bottom in 0f..1f && top < bottom) {
            "NormalizedCropRect: invalid vertical bounds (top=$top, bottom=$bottom)"
        }
    }

    val widthRatio: Float get() = (right - left).coerceIn(0.01f, 1f)
    val heightRatio: Float get() = (bottom - top).coerceIn(0.01f, 1f)

    fun toMedia3NdcBounds(): NdcBounds {
        val ndcLeft = (left * 2f) - 1f
        val ndcRight = (right * 2f) - 1f
        val ndcBottom = ((1f - bottom) * 2f) - 1f
        val ndcTop = ((1f - top) * 2f) - 1f
        return NdcBounds(
            left = ndcLeft.coerceIn(-1f, 0.98f),
            right = ndcRight.coerceIn(ndcLeft + 0.02f, 1f),
            bottom = ndcBottom.coerceIn(-1f, 0.98f),
            top = ndcTop.coerceIn(ndcBottom + 0.02f, 1f)
        )
    }
}

data class NdcBounds(
    val left: Float,
    val right: Float,
    val bottom: Float,
    val top: Float
)

enum class ScreenRecordMode {
    FULL_SCREEN,
    REGION
}

enum class ScreenRecordAudioSource {
    MIC_AND_DEVICE,
    MUTED
}

data class ScreenRecordingConfig(
    val mode: ScreenRecordMode = ScreenRecordMode.FULL_SCREEN,
    val audioSource: ScreenRecordAudioSource = ScreenRecordAudioSource.MIC_AND_DEVICE,
    val cropRect: NormalizedCropRect? = null,
    val targetFps: Int = 30,
    val targetBitrate: Int = 4_500_000
)

data class ScreenRecordingItem(
    val id: String,
    val title: String,
    val fileUriString: String,
    val absoluteFilePath: String,
    val durationSeconds: Int,
    val width: Int,
    val height: Int,
    val fileSizeBytes: Long,
    val recordedAtMillis: Long,
    val isCroppedRegion: Boolean
) {
    val fileUri: Uri get() = Uri.parse(fileUriString)

    val formattedDuration: String
        get() {
            val m = durationSeconds / 60
            val s = durationSeconds % 60
            return "%02d:%02d".format(m, s)
        }

    val formattedSize: String
        get() {
            val mb = fileSizeBytes / (1024.0 * 1024.0)
            return if (mb >= 1.0) {
                "%.1f MB".format(mb)
            } else {
                "${(fileSizeBytes / 1024).coerceAtLeast(1L)} KB"
            }
        }
}

sealed class ScreenRecorderState {
    object Idle : ScreenRecorderState()

    data class Recording(
        val durationSeconds: Int,
        val config: ScreenRecordingConfig
    ) : ScreenRecorderState()

    data class Processing(
        val message: String = "Cropping selected screen region..."
    ) : ScreenRecorderState()

    data class Completed(
        val item: ScreenRecordingItem
    ) : ScreenRecorderState()

    data class Failed(
        val reason: String
    ) : ScreenRecorderState()
}
