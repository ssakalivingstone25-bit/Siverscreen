package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.local.TrialDecision
import com.example.data.local.TrialDecisionStore
import com.example.model.MembershipPassIntent
import com.example.model.MembershipStatusDocument
import com.example.model.MobileMoneyNetwork
import com.example.model.TrialEntitlementCalculator
import com.example.model.TrialEntitlementState
import com.example.model.UgandaPassPlan
import com.example.model.UgandaPhoneValidator
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class MembershipRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private val clockPrefs = appContext.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )
    private val decisionStore = TrialDecisionStore(appContext)

    fun observeMembership(
        userId: String,
        isCuratorAdmin: Boolean
    ): Flow<TrialEntitlementState> = flow {
        if (userId.isBlank()) {
            emit(TrialEntitlementState.Guest)
            return@flow
        }
        if (isCuratorAdmin) {
            emit(TrialEntitlementState.CuratorUnlimited)
            return@flow
        }

        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != userId) {
            emit(TrialEntitlementState.Guest)
            return@flow
        }

        emit(TrialEntitlementState.Loading)

        val docRef = db.collection("users")
            .document(userId)
            .collection("membership")
            .document(MembershipStatusDocument.DOC_ID_STATUS)
        val docPath = docRef.path

        emitAll(
            combine(
                docRef.snapshots(MetadataChanges.INCLUDE),
                TrialDecisionStore.decisionUpdateTick
            ) { snapshot, _ ->
                val activeUserId = auth.currentUser?.uid
                if (activeUserId.isNullOrBlank() || activeUserId != userId) {
                    return@combine TrialEntitlementState.Guest
                }

                val userDecision = decisionStore.getDecision(userId)

                val doc = if (snapshot.exists()) {
                    runCatching {
                        snapshot.toObject(
                            MembershipStatusDocument::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    }.onFailure { err ->
                        Log.w(TAG, "Failed to parse membership status doc", err)
                    }.getOrNull()
                } else {
                    null
                }

                val nowMillis = resolveMonotonicNowMillis(
                    userId = userId,
                    serverTimestamps = listOfNotNull(
                        doc?.trialStartedAt?.toDate()?.time,
                        doc?.updatedAt?.toDate()?.time
                    )
                )

                TrialEntitlementCalculator.evaluate(
                    doc = doc,
                    isCuratorAdmin = false,
                    isSignedIn = true,
                    trialDecision = userDecision,
                    nowMillis = nowMillis
                )
            }.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                handleFirestoreError(firestoreError ?: error, OperationType.GET, docPath)
                emit(
                    TrialEntitlementState.Error(
                        firestoreError?.localizedMessage
                            ?: error.localizedMessage
                            ?: "Unable to verify membership status right now."
                    )
                )
            }
        )
    }

    /**
     * Called when the user explicitly accepts the 7-day free trial from the prompt.
     */
    suspend fun acceptFreeTrial(userId: String): Result<Unit> {
        if (userId.isBlank()) {
            return Result.failure(IllegalStateException("Please sign in with Google first."))
        }
        val activeUid = auth.currentUser?.uid
        if (activeUid.isNullOrBlank() || activeUid != userId) {
            return Result.failure(IllegalStateException("Please sign in with Google first."))
        }
        val docRef = db.collection("users")
            .document(userId)
            .collection("membership")
            .document(MembershipStatusDocument.DOC_ID_STATUS)
        val docPath = docRef.path

        return try {
            val serverSnap = runCatching { docRef.get(Source.SERVER).await() }.getOrNull()
            val resolvedSnap = serverSnap ?: runCatching { docRef.get().await() }.getOrNull()
            if (resolvedSnap == null || !resolvedSnap.exists()) {
                docRef.set(MembershipStatusDocument.createTrialPayload(userId)).await()
            }
            decisionStore.setDecision(userId, TrialDecision.ACCEPTED_TRIAL)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Called when the user chooses the Free Ad-Supported tier instead of the trial.
     */
    fun declineFreeTrial(userId: String) {
        if (userId.isNotBlank()) {
            decisionStore.setDecision(userId, TrialDecision.DECLINED_AD_SUPPORTED)
        }
    }

    fun observeLatestPassIntent(userId: String): Flow<MembershipPassIntent?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != userId) {
            emit(null)
            return@flow
        }

        val colRef = db.collection("users")
            .document(userId)
            .collection(COLLECTION_PASS_REQUESTS)
        val colPath = colRef.path

        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.documents
                        .mapNotNull { doc ->
                            runCatching {
                                doc.toObject(
                                    MembershipPassIntent::class.java,
                                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                                )
                            }.getOrNull()
                        }
                        .filter { it.status == MembershipPassIntent.STATUS_PENDING_GATEWAY }
                        .maxByOrNull { it.createdAt?.toDate()?.time ?: 0L }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, colPath)
                    emit(null)
                }
        )
    }

    suspend fun submitPassIntent(
        plan: UgandaPassPlan,
        network: MobileMoneyNetwork,
        rawPhoneNumber: String
    ): Result<MembershipPassIntent> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Please sign in with Google to reserve a Mobile Money pass."))
        val normalizedPhone = UgandaPhoneValidator.normalizeOrNull(rawPhoneNumber)
            ?: return Result.failure(IllegalArgumentException("Enter a valid Ugandan phone number (e.g. 0772 123 456)."))

        val requestId = "req_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(6)}"
        val docRef = db.collection("users")
            .document(uid)
            .collection(COLLECTION_PASS_REQUESTS)
            .document(requestId)
        val docPath = docRef.path

        return try {
            val payload = MembershipPassIntent.createPayload(
                userId = uid,
                plan = plan,
                network = network,
                normalizedPhone = normalizedPhone
            )
            docRef.set(payload).await()
            Result.success(
                MembershipPassIntent(
                    id = requestId,
                    userId = uid,
                    planCode = plan.code,
                    planLabel = plan.title,
                    amountUgx = plan.priceUgx.toLong(),
                    network = network.code,
                    phoneNumber = normalizedPhone,
                    status = MembershipPassIntent.STATUS_PENDING_GATEWAY
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun cancelPassIntent(requestId: String): Result<Unit> {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("Please sign in with Google first."))
        if (requestId.isBlank() || !ID_REGEX.matches(requestId)) {
            return Result.failure(IllegalArgumentException("Invalid pass request ID."))
        }

        val docRef = db.collection("users")
            .document(uid)
            .collection(COLLECTION_PASS_REQUESTS)
            .document(requestId)
        val docPath = docRef.path

        return try {
            docRef.update(
                mapOf(
                    "status" to MembershipPassIntent.STATUS_CANCELLED,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private fun resolveMonotonicNowMillis(
        userId: String,
        serverTimestamps: List<Long>
    ): Long {
        val key = "max_seen_ms_$userId"
        val storedMax = clockPrefs.getLong(key, 0L)
        val systemNow = System.currentTimeMillis()
        val serverMax = serverTimestamps.maxOrNull() ?: 0L
        val resolvedNow = maxOf(systemNow, storedMax, serverMax)
        if (resolvedNow > storedMax) {
            clockPrefs.edit().putLong(key, resolvedNow).apply()
        }
        return resolvedNow
    }

    private companion object {
        const val TAG = "MembershipRepo"
        const val PREFS_NAME = "silverscreen_membership_clock"
        const val COLLECTION_PASS_REQUESTS = "passRequests"
        val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
