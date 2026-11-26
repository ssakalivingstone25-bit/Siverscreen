package com.example.data.remote

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

data class InspectedApkInfo(
    val fileName: String,
    val packageName: String,
    val versionCode: Long,
    val versionName: String,
    val isDebuggable: Boolean,
    val fileSizeBytes: Long,
    val sha256: String,
    val matchesInstalledAppId: Boolean
)

object ApkMetadataInspector {
    private const val TAG = "ApkMetadataInspector"

    suspend fun inspectPickedApk(context: Context, uri: Uri): InspectedApkInfo? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val displayName = resolveDisplayName(context, uri)
        val tempFile = File(context.cacheDir, "inspect_release_${System.currentTimeMillis()}.apk")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            resolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        totalBytes += read
                    }
                    output.flush()
                }
            } ?: return@withContext null

            val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
            val pkgInfo = context.packageManager.getPackageArchiveInfo(tempFile.absolutePath, 0)
                ?: return@withContext null
            val appFlags = pkgInfo.applicationInfo?.flags ?: 0
            val pkgName = pkgInfo.packageName.orEmpty()
            val vCode = PackageInfoCompat.getLongVersionCode(pkgInfo).coerceAtLeast(1L)
            val vName = pkgInfo.versionName?.takeIf { it.isNotBlank() } ?: "1.0"

            InspectedApkInfo(
                fileName = displayName,
                packageName = pkgName,
                versionCode = vCode,
                versionName = vName,
                isDebuggable = (appFlags and ApplicationInfo.FLAG_DEBUGGABLE) != 0,
                fileSizeBytes = totalBytes,
                sha256 = sha256,
                matchesInstalledAppId = pkgName.equals(context.packageName, ignoreCase = true)
            )
        } catch (err: Exception) {
            Log.w(TAG, "Failed to inspect picked APK metadata", err)
            null
        } finally {
            runCatching { tempFile.delete() }
        }
    }

    suspend fun computeInstalledApkSha256(context: Context): String = withContext(Dispatchers.IO) {
        val sourcePath = context.applicationInfo?.sourceDir ?: return@withContext ""
        val apkFile = File(sourcePath)
        computeFileSha256(apkFile)
    }

    fun computeFileSha256(file: File): String {
        if (!file.exists() || !file.isFile || !file.canRead()) return ""
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "release.apk"
    }
}
