package com.example.data

import android.content.Context
import android.util.Log
import com.example.R
import com.example.model.HealthRecordDoc
import com.example.model.RecordType
import com.example.model.SubscriptionPlan
import com.example.model.VaultConfigDoc
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseAuth.getInstance()
    val currentUser = auth.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

class CareRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUid != null) {
            check(uid == expectedUid) { "Signed-in user changed; refusing cross-user access." }
        }
        return uid
    }

    fun observeVaultConfig(userId: String): Flow<VaultConfigDoc?> = flow {
        val uid = requireUserId(userId)
        val docRef = db.collection("users").document(uid).collection("vault").document("config")
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        VaultConfigDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeHealthRecords(userId: String): Flow<List<HealthRecordDoc>> = flow {
        val uid = requireUserId(userId)
        val colRef = db.collection("users").document(uid).collection("health_records")
        emitAll(
            colRef.snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        HealthRecordDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeTrialProgram(): Flow<com.example.model.TrialProgramDoc?> = flow {
        val uid = requireUserId()
        val docRef = db.collection("trial_program").document("founders_10000")
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        com.example.model.TrialProgramDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun createVaultConfig(
        userId: String,
        wrappedKey: String,
        salt: String,
        hasCustomPin: Boolean,
        fontScaleLevel: Int,
        biometricEnabled: Boolean,
        dailyReminderHour: Int,
        dailyReminderMinute: Int
    ): Result<SubscriptionPlan> {
        var docPath = "users/$userId/vault/config"
        return try {
            val uid = requireUserId(userId)
            require(wrappedKey.length <= 1024) { "Wrapped key exceeds rule limit" }
            require(salt.length <= 128) { "Salt exceeds rule limit" }
            val vaultRef = db.collection("users").document(uid).collection("vault").document("config")
            val trialMetaRef = db.collection("trial_program").document("founders_10000")
            docPath = vaultRef.path

            val assignedPlan = db.runTransaction { transaction ->
                val metaSnap = transaction.get(trialMetaRef)
                val nowMillis = System.currentTimeMillis()
                val trialDurationMillis = 90L * 24L * 60L * 60L * 1000L

                val (plan, trialStart, trialEnd, slotNumber) = if (!metaSnap.exists()) {
                    transaction.set(
                        trialMetaRef,
                        mapOf(
                            "claimedCount" to 1L,
                            "maxUsers" to 10000L,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    TrialAllocation(SubscriptionPlan.TRIAL_3M, nowMillis, nowMillis + trialDurationMillis, 1L)
                } else {
                    val currentClaimed = metaSnap.getLong("claimedCount") ?: 10000L
                    if (currentClaimed < 10000L) {
                        val nextSlot = currentClaimed + 1L
                        transaction.update(
                            trialMetaRef,
                            mapOf(
                                "claimedCount" to nextSlot,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        TrialAllocation(SubscriptionPlan.TRIAL_3M, nowMillis, nowMillis + trialDurationMillis, nextSlot)
                    } else {
                        TrialAllocation(SubscriptionPlan.MONTHLY_500, 0L, 0L, 0L)
                    }
                }

                val payload = mapOf(
                    "userId" to uid,
                    "wrappedKey" to wrappedKey,
                    "salt" to salt,
                    "hasCustomPin" to hasCustomPin,
                    "planType" to plan.code,
                    "trialStartMillis" to trialStart,
                    "trialEndMillis" to trialEnd,
                    "founderSlotNumber" to slotNumber,
                    "fontScaleLevel" to fontScaleLevel.coerceIn(0, 2),
                    "biometricEnabled" to biometricEnabled,
                    "dailyReminderHour" to dailyReminderHour.coerceIn(0, 23),
                    "dailyReminderMinute" to dailyReminderMinute.coerceIn(0, 59),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                transaction.set(vaultRef, payload)
                plan
            }.await()

            Result.success(assignedPlan)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    private data class TrialAllocation(
        val plan: SubscriptionPlan,
        val trialStartMillis: Long,
        val trialEndMillis: Long,
        val founderSlotNumber: Long
    )

    suspend fun updatePreferences(
        userId: String,
        plan: SubscriptionPlan? = null,
        fontScaleLevel: Int? = null,
        biometricEnabled: Boolean? = null,
        dailyReminderHour: Int? = null,
        dailyReminderMinute: Int? = null
    ): Result<Unit> {
        var docPath = "users/$userId/vault/config"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("vault").document("config")
            docPath = docRef.path
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (plan != null) updates["planType"] = plan.code
            if (fontScaleLevel != null) updates["fontScaleLevel"] = fontScaleLevel.coerceIn(0, 2)
            if (biometricEnabled != null) updates["biometricEnabled"] = biometricEnabled
            if (dailyReminderHour != null) updates["dailyReminderHour"] = dailyReminderHour.coerceIn(0, 23)
            if (dailyReminderMinute != null) updates["dailyReminderMinute"] = dailyReminderMinute.coerceIn(0, 59)
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun verifyVaultServerSync(userId: String): Result<Unit> {
        var docPath = "users/$userId/vault/config"
        return try {
            val uid = requireUserId(userId)
            val docRef = db.collection("users").document(uid).collection("vault").document("config")
            docPath = docRef.path
            docRef.update("updatedAt", FieldValue.serverTimestamp()).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateKeyWrapping(
        userId: String,
        wrappedKey: String,
        salt: String,
        hasCustomPin: Boolean
    ): Result<Unit> {
        var docPath = "users/$userId/vault/config"
        return try {
            val uid = requireUserId(userId)
            require(wrappedKey.length <= 1024 && salt.length <= 128)
            val docRef = db.collection("users").document(uid).collection("vault").document("config")
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "wrappedKey" to wrappedKey,
                    "salt" to salt,
                    "hasCustomPin" to hasCustomPin,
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

    suspend fun upsertHealthRecord(
        userId: String,
        recordId: String?,
        recordType: RecordType,
        dateKey: String,
        encryptedPayload: String
    ): Result<String> {
        var docPath = "users/$userId/health_records"
        return try {
            val uid = requireUserId(userId)
            val safeDateKey = dateKey.take(32)
            require(encryptedPayload.isNotEmpty() && encryptedPayload.length <= 150000) {
                "Encrypted payload size out of bounds"
            }
            val colRef = db.collection("users").document(uid).collection("health_records")
            if (recordId.isNullOrBlank()) {
                val docRef = colRef.document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "recordType" to recordType.name,
                    "dateKey" to safeDateKey,
                    "encryptedPayload" to encryptedPayload,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                require(ID_REGEX.matches(recordId) && recordId.length <= 128) { "Invalid record ID" }
                val docRef = colRef.document(recordId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "dateKey" to safeDateKey,
                        "encryptedPayload" to encryptedPayload,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(recordId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (recordId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHealthRecord(userId: String, recordId: String): Result<Unit> {
        var docPath = "users/$userId/health_records/$recordId"
        return try {
            val uid = requireUserId(userId)
            require(recordId.isNotBlank() && ID_REGEX.matches(recordId)) { "Invalid record ID" }
            val docRef = db.collection("users").document(uid).collection("health_records").document(recordId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeOwnedCaregiverShares(userId: String): Flow<List<com.example.model.CaregiverShareDoc>> = flow {
        val uid = requireUserId(userId)
        val colRef = db.collection("caregiver_shares")
        emitAll(
            colRef.whereEqualTo("ownerUid", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        com.example.model.CaregiverShareDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeAuthorizedCaregiverShares(userEmail: String?): Flow<List<com.example.model.CaregiverShareDoc>> = flow {
        val uid = requireUserId()
        val email = userEmail?.trim()?.lowercase().orEmpty()
        if (email.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val colRef = db.collection("caregiver_shares")
        emitAll(
            colRef.whereEqualTo("caregiverEmail", email)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        com.example.model.CaregiverShareDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, colRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun createCaregiverShare(
        userId: String,
        ownerName: String,
        caregiverEmail: String,
        caregiverName: String,
        caregiverPhone: String,
        autoSmsOnMissed: Boolean,
        recentHistory: List<String>,
        upcomingAppointments: List<String>
    ): Result<Unit> {
        var docPath = "caregiver_shares"
        return try {
            val uid = requireUserId(userId)
            val cleanEmail = caregiverEmail.trim().lowercase()
            require(cleanEmail.length in 3..120) { "Invalid caregiver email" }
            require(caregiverName.trim().length in 1..80) { "Invalid caregiver name" }
            val docRef = db.collection("caregiver_shares").document()
            docPath = docRef.path
            val payload = mapOf(
                "ownerUid" to uid,
                "ownerName" to ownerName.trim().take(100),
                "caregiverEmail" to cleanEmail,
                "caregiverName" to caregiverName.trim().take(80),
                "caregiverPhone" to caregiverPhone.trim().take(30),
                "autoSmsOnMissed" to autoSmsOnMissed,
                "recentHistory" to recentHistory.take(60),
                "upcomingAppointments" to upcomingAppointments.take(30),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateCaregiverShareSettings(
        shareId: String,
        caregiverName: String,
        caregiverPhone: String,
        autoSmsOnMissed: Boolean
    ): Result<Unit> {
        var docPath = "caregiver_shares/$shareId"
        return try {
            requireUserId()
            require(shareId.isNotBlank() && ID_REGEX.matches(shareId)) { "Invalid share ID" }
            val docRef = db.collection("caregiver_shares").document(shareId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "caregiverName" to caregiverName.trim().take(80),
                    "caregiverPhone" to caregiverPhone.trim().take(30),
                    "autoSmsOnMissed" to autoSmsOnMissed,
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

    suspend fun syncCaregiverSummary(
        shareId: String,
        ownerName: String,
        recentHistory: List<String>,
        upcomingAppointments: List<String>
    ): Result<Unit> {
        var docPath = "caregiver_shares/$shareId"
        return try {
            requireUserId()
            require(shareId.isNotBlank() && ID_REGEX.matches(shareId)) { "Invalid share ID" }
            val docRef = db.collection("caregiver_shares").document(shareId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "ownerName" to ownerName.trim().take(100),
                    "recentHistory" to recentHistory.take(60),
                    "upcomingAppointments" to upcomingAppointments.take(30),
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

    suspend fun deleteCaregiverShare(shareId: String): Result<Unit> {
        var docPath = "caregiver_shares/$shareId"
        return try {
            requireUserId()
            require(shareId.isNotBlank() && ID_REGEX.matches(shareId)) { "Invalid share ID" }
            val docRef = db.collection("caregiver_shares").document(shareId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private companion object {
        val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
