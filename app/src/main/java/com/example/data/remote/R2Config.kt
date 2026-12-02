package com.example.data.remote

import java.net.URI
import java.util.Locale

enum class R2UploadTarget(val folderPrefix: String, val label: String) {
    VIDEO("movies", "Movie Video"),
    POSTER("posters", "Poster Image"),
    BACKDROP("backdrops", "Backdrop Image"),
    APK("releases", "Release APK")
}

data class R2Config(
    val accountIdOrEndpoint: String = "",
    val bucketName: String = "",
    val accessKeyId: String = "",
    val secretAccessKey: String = "",
    val publicBaseUrl: String = ""
) {
    val s3Host: String
        get() = extractS3Host(accountIdOrEndpoint)

    val normalizedBucketName: String
        get() = bucketName.trim().trim('/')

    val normalizedPublicBaseUrl: String
        get() = publicBaseUrl.trim().trimEnd('/')

    val isComplete: Boolean
        get() = s3Host.isNotBlank() &&
            normalizedBucketName.isNotBlank() &&
            accessKeyId.trim().isNotBlank() &&
            secretAccessKey.trim().isNotBlank() &&
            normalizedPublicBaseUrl.startsWith("https://")

    fun buildPublicUrl(objectKey: String): String {
        val encodedPath = objectKey
            .trimStart('/')
            .split('/')
            .filter { it.isNotBlank() }
            .joinToString("/") { segment -> CloudR2Encoding.rfc3986Encode(segment) }
        return "$normalizedPublicBaseUrl/$encodedPath"
    }

    companion object {
        fun extractS3Host(rawInput: String): String {
            val trimmed = rawInput.trim()
            if (trimmed.isBlank()) return ""
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                val host = runCatching { URI(trimmed).host.orEmpty() }.getOrDefault("")
                if (host.contains(".r2.cloudflarestorage.com", ignoreCase = true)) {
                    return host.lowercase(Locale.US)
                }
                return ""
            }
            val clean = trimmed.trimEnd('/').lowercase(Locale.US)
            return if (clean.contains(".r2.cloudflarestorage.com")) {
                clean.substringBefore('/')
            } else if (clean.matches(Regex("^[a-f0-9]{16,64}$"))) {
                "$clean.r2.cloudflarestorage.com"
            } else {
                ""
            }
        }

        fun sanitizeObjectKey(prefix: String, originalFileName: String, fallbackExt: String): String {
            val trimmedName = originalFileName.trim().ifBlank { "media_${System.currentTimeMillis()}.$fallbackExt" }
            val dotIdx = trimmedName.lastIndexOf('.')
            val rawBase = if (dotIdx > 0) trimmedName.substring(0, dotIdx) else trimmedName
            val rawExt = if (dotIdx > 0 && dotIdx < trimmedName.length - 1) {
                trimmedName.substring(dotIdx + 1)
            } else {
                fallbackExt
            }
            val cleanBase = rawBase
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9_-]+"), "_")
                .trim('_')
                .take(48)
                .ifBlank { "upload" }
            val cleanExt = rawExt
                .lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "")
                .take(8)
                .ifBlank { fallbackExt }
            val stamp = (System.currentTimeMillis() / 1000L).toString(36)
            return "${prefix.trim('/')}/${cleanBase}_$stamp.$cleanExt"
        }

        fun suggestTitleFromFileName(fileName: String): String {
            val withoutExt = fileName.substringBeforeLast('.')
            return withoutExt
                .replace(Regex("[_.-]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
                .split(' ')
                .filter { it.isNotBlank() }
                .joinToString(" ") { word ->
                    word.replaceFirstChar { ch ->
                        if (ch.isLowerCase()) ch.titlecase(Locale.US) else ch.toString()
                    }
                }
        }
    }
}

data class R2BucketObject(
    val key: String,
    val sizeBytes: Long,
    val lastModified: String,
    val publicUrl: String
) {
    val fileName: String
        get() = key.substringAfterLast('/')

    val isVideoFile: Boolean
        get() {
            val lower = key.lowercase(Locale.US)
            return lower.endsWith(".mp4") ||
                lower.endsWith(".mkv") ||
                lower.endsWith(".webm") ||
                lower.endsWith(".mov") ||
                lower.endsWith(".m3u8")
        }

    val isAudioFile: Boolean
        get() {
            val lower = key.lowercase(Locale.US)
            return lower.endsWith(".mp3") ||
                lower.endsWith(".m4a") ||
                lower.endsWith(".aac") ||
                lower.endsWith(".ogg") ||
                lower.endsWith(".wav") ||
                lower.endsWith(".flac")
        }

    val isPlayableMediaFile: Boolean
        get() = isVideoFile || isAudioFile

    val formattedSize: String
        get() = formatByteCount(sizeBytes)
}

sealed interface R2UploadState {
    data object Idle : R2UploadState
    data class Preparing(val fileName: String, val target: R2UploadTarget) : R2UploadState
    data class Uploading(
        val fileName: String,
        val target: R2UploadTarget,
        val uploadedBytes: Long,
        val totalBytes: Long,
        val partNumber: Int,
        val totalParts: Int
    ) : R2UploadState {
        val progressFraction: Float
            get() = if (totalBytes > 0L) {
                (uploadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
    }
    data class Completed(
        val publicUrl: String,
        val target: R2UploadTarget,
        val fileName: String
    ) : R2UploadState
    data class Failed(val reason: String, val target: R2UploadTarget) : R2UploadState
}

internal object CloudR2Encoding {
    fun rfc3986Encode(value: String): String {
        val bytes = value.toByteArray(Charsets.UTF_8)
        val out = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val c = b.toInt() and 0xFF
            val isUnreserved = (c in 'A'.code..'Z'.code) ||
                (c in 'a'.code..'z'.code) ||
                (c in '0'.code..'9'.code) ||
                c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code
            if (isUnreserved) {
                out.append(c.toChar())
            } else {
                out.append('%')
                out.append(HEX[(c ushr 4) and 0x0F])
                out.append(HEX[c and 0x0F])
            }
        }
        return out.toString()
    }

    private val HEX = charArrayOf(
        '0', '1', '2', '3', '4', '5', '6', '7',
        '8', '9', 'A', 'B', 'C', 'D', 'E', 'F'
    )
}

fun formatByteCount(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val mb = bytes / (1024.0 * 1024.0)
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", (bytes / 1024.0).coerceAtLeast(1.0))
    }
}
