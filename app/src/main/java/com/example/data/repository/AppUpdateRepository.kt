package com.example.data.repository

import android.util.Log
import com.example.model.AppUpdateInfo
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class AppUpdateRepository(
    private val firestore: FirebaseFirestore
) {
    private val updateDoc = firestore.collection(COLLECTION_APP_CONFIG).document(DOC_VERSION_UPDATES)

    fun observeUpdateInfo(): Flow<AppUpdateInfo?> = callbackFlow {
        val registration = updateDoc.addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w(TAG, "observeUpdateInfo failed: ${error.message}")
                trySend(null)
                return@addSnapshotListener
            }
            if (snapshot != null && snapshot.exists()) {
                val info = runCatching { snapshot.toObject(AppUpdateInfo::class.java) }.getOrNull()
                trySend(info)
            } else {
                trySend(null)
            }
        }
        awaitClose { registration.remove() }
    }

    suspend fun getUpdateInfo(): AppUpdateInfo? {
        return runCatching {
            val snapshot = updateDoc.get().await()
            if (snapshot.exists()) snapshot.toObject(AppUpdateInfo::class.java) else null
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }.getOrNull()
    }

    suspend fun publishUpdate(
        latestVersionCode: Long,
        latestVersionName: String,
        updateUrl: String,
        changelog: String,
        isMandatory: Boolean,
        apkSha256: String = ""
    ): Result<Unit> {
        val payload = AppUpdateInfo.createPayload(
            latestVersionCode = latestVersionCode,
            latestVersionName = latestVersionName,
            updateUrl = updateUrl,
            changelog = changelog,
            isMandatory = isMandatory,
            apkSha256 = apkSha256
        )
        return runCatching {
            updateDoc.set(payload).await()
            Unit
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }
    }

    companion object {
        const val COLLECTION_APP_CONFIG = "appConfig"
        const val DOC_VERSION_UPDATES = "versionUpdates"
        private const val TAG = "AppUpdateRepo"
    }
}
