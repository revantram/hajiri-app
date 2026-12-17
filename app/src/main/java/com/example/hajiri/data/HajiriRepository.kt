package com.example.hajiri.data

import android.content.Context
import com.example.hajiri.R
import com.example.hajiri.model.AdvanceRecord
import com.example.hajiri.model.AppThemeStyle
import com.example.hajiri.model.AttendanceFirestoreDto
import com.example.hajiri.model.AttendanceRecord
import com.example.hajiri.model.AttendanceStatus
import com.example.hajiri.model.ExpenseCategory
import com.example.hajiri.model.ExpenseRecord
import com.example.hajiri.model.OvertimeRecord
import com.example.hajiri.model.TransactionRecord
import com.example.hajiri.model.TransactionType
import com.example.hajiri.model.UserProfile
import com.example.hajiri.model.UserSettings
import com.example.hajiri.model.WageMode
import com.example.hajiri.model.WorkSite
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlin.coroutines.cancellation.CancellationException

class HajiriRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        Firebase.auth
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    /**
     * Checks whether an attendance record exists for [dateKey] (yyyy-MM-dd) for [userId].
     * Tries default (server/cache) first and gracefully falls back to local Firestore cache when offline.
     */
    suspend fun hasAttendanceForDate(userId: String, dateKey: String): Boolean {
        val docRef = userDoc(userId).collection("attendance").document(dateKey)
        return try {
            docRef.get().await().exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            try {
                docRef.get(Source.CACHE).await().exists()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                false
            }
        }
    }

    fun observeProfile(userId: String): Flow<UserProfile?> {
        val docRef = userDoc(userId)
        return docRef.snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(
                    UserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.GET, docRef.path)
                throw error
            }
    }

    fun observeAttendance(userId: String): Flow<Map<String, AttendanceRecord>> {
        val colRef = userDoc(userId).collection("attendance")
        return colRef.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    AttendanceFirestoreDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).associate { dto ->
                    dto.id to AttendanceRecord(
                        status = AttendanceStatus.fromId(dto.status) ?: AttendanceStatus.PRESENT,
                        note = dto.note,
                        siteId = dto.siteId,
                        createdAt = dto.createdAt,
                        updatedAt = dto.updatedAt
                    )
                }
            }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.LIST, colRef.path)
                throw error
            }
    }

    fun observeOvertimeRecords(userId: String): Flow<Map<String, OvertimeRecord>> {
        val colRef = userDoc(userId).collection("overtime")
        return colRef.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    OvertimeRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).associateBy { it.dateKey }
            }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.LIST, colRef.path)
                throw error
            }
    }

    fun observeOvertime(userId: String): Flow<Map<String, Float>> {
        return observeOvertimeRecords(userId).map { map ->
            map.mapValues { it.value.hours.toFloat() }
        }
    }

    fun observeAdvances(userId: String): Flow<List<AdvanceRecord>> {
        val colRef = userDoc(userId).collection("advances")
        return colRef.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    AdvanceRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<AdvanceRecord> { it.dateKey }
                        .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                )
            }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.LIST, colRef.path)
                throw error
            }
    }

    fun observeExpenses(userId: String): Flow<List<ExpenseRecord>> {
        val colRef = userDoc(userId).collection("expenses")
        return colRef.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ExpenseRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<ExpenseRecord> { it.dateKey }
                        .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                )
            }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.LIST, colRef.path)
                throw error
            }
    }

    fun observeTransactions(userId: String): Flow<List<TransactionRecord>> {
        val colRef = userDoc(userId).collection("transactions")
        return colRef.snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    TransactionRecord::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedWith(
                    compareByDescending<TransactionRecord> { it.dateKey }
                        .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                )
            }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.LIST, colRef.path)
                throw error
            }
    }

    fun observeSettings(userId: String): Flow<UserSettings> {
        val docRef = userDoc(userId).collection("settings").document(SETTINGS_DOC_ID)
        return docRef.snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) UserSettings()
                else snapshot.toObject(
                    UserSettings::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserSettings()
            }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.GET, docRef.path)
                throw error
            }
    }

    fun observeHasPendingWrites(userId: String): Flow<Boolean> {
        val attFlow = userDoc(userId).collection("attendance")
            .snapshots(MetadataChanges.INCLUDE)
            .map { it.metadata.hasPendingWrites() }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.LIST, "users/$userId/attendance")
                emit(false)
            }
        val settFlow = userDoc(userId).collection("settings").document(SETTINGS_DOC_ID)
            .snapshots(MetadataChanges.INCLUDE)
            .map { it.metadata.hasPendingWrites() }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.GET, "users/$userId/settings/$SETTINGS_DOC_ID")
                emit(false)
            }
        val advFlow = userDoc(userId).collection("advances")
            .snapshots(MetadataChanges.INCLUDE)
            .map { it.metadata.hasPendingWrites() }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.LIST, "users/$userId/advances")
                emit(false)
            }
        val otFlow = userDoc(userId).collection("overtime")
            .snapshots(MetadataChanges.INCLUDE)
            .map { it.metadata.hasPendingWrites() }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.LIST, "users/$userId/overtime")
                emit(false)
            }
        val expFlow = userDoc(userId).collection("expenses")
            .snapshots(MetadataChanges.INCLUDE)
            .map { it.metadata.hasPendingWrites() }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.LIST, "users/$userId/expenses")
                emit(false)
            }
        val txFlow = userDoc(userId).collection("transactions")
            .snapshots(MetadataChanges.INCLUDE)
            .map { it.metadata.hasPendingWrites() }
            .catch { error ->
                logFlowFirestoreErrorIfSignedIn(error, userId, OperationType.LIST, "users/$userId/transactions")
                emit(false)
            }
        val basePendingFlow = combine(attFlow, settFlow, advFlow, otFlow, expFlow) { attPending, settPending, advPending, otPending, expPending ->
            attPending || settPending || advPending || otPending || expPending
        }
        return combine(basePendingFlow, txFlow) { basePending, txPending ->
            basePending || txPending
        }
    }

    suspend fun ensureUserProfile(name: String, email: String, phone: String? = null) {
        val uid = requireUserId()
        val docRef = userDoc(uid)
        val cleanName = name.ifBlank { "हाजिरी यूजर" }.take(100)
        val cleanEmail = email.take(150)
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "name" to cleanName,
                    "email" to cleanEmail,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!phone.isNullOrBlank()) {
                    payload["phone"] = phone.trim().take(20)
                }
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                val existingName = snap.getString("name").orEmpty()
                if (existingName.isBlank() && cleanName.isNotBlank()) {
                    updates["name"] = cleanName
                }
                if (cleanEmail.isNotBlank() && snap.getString("email").orEmpty() != cleanEmail) {
                    updates["email"] = cleanEmail
                }
                if (!phone.isNullOrBlank()) {
                    updates["phone"] = phone.trim().take(20)
                }
                if (updates.size > 1) {
                    docRef.update(updates).await()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun updateProfileDetails(name: String, phone: String) {
        val uid = requireUserId()
        val docRef = userDoc(uid)
        val cleanName = name.trim().ifBlank { "हाजिरी यूजर" }.take(100)
        val cleanPhone = phone.trim().take(20)
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "email" to (auth.currentUser?.email ?: "").take(150),
                        "phone" to cleanPhone,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "phone" to cleanPhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun setAttendance(
        dateKey: String,
        status: AttendanceStatus,
        note: String? = null,
        siteId: String? = null
    ) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("attendance").document(dateKey)
        val cleanSiteId = siteId?.trim()?.take(64).orEmpty()
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "status" to status.id,
                    "note" to (note ?: "").trim().take(500),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanSiteId.isNotBlank()) payload["siteId"] = cleanSiteId
                docRef.set(payload).await()
            } else {
                val resolvedNote = (note ?: snap.getString("note") ?: "").trim().take(500)
                val updates = mutableMapOf<String, Any>(
                    "status" to status.id,
                    "note" to resolvedNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanSiteId.isNotBlank()) updates["siteId"] = cleanSiteId
                docRef.update(updates).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun removeAttendance(dateKey: String) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("attendance").document(dateKey)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    suspend fun toggleOrCycleAttendance(dateKey: String): AttendanceStatus? {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("attendance").document(dateKey)
        val statuses = listOf(
            AttendanceStatus.PRESENT,
            AttendanceStatus.ABSENT,
            AttendanceStatus.HALF,
            AttendanceStatus.LEAVE
        )
        return try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "status" to AttendanceStatus.PRESENT.id,
                        "note" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                AttendanceStatus.PRESENT
            } else {
                val curStatus = AttendanceStatus.fromId(snap.getString("status"))
                val curIdx = if (curStatus != null) statuses.indexOf(curStatus) else -1
                if (curIdx == statuses.lastIndex) {
                    docRef.delete().await()
                    null
                } else {
                    val next = statuses[(curIdx + 1).coerceIn(0, statuses.lastIndex)]
                    docRef.update(
                        mapOf(
                            "status" to next.id,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    next
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun saveNote(dateKey: String, note: String) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("attendance").document(dateKey)
        val cleanNote = note.trim().take(500)
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "status" to AttendanceStatus.PRESENT.id,
                        "note" to cleanNote,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "note" to cleanNote,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun addOvertime(dateKey: String, hours: Float, siteId: String? = null) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("overtime").document(dateKey)
        val cleanSiteId = siteId?.trim()?.take(64).orEmpty()
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val capped = hours.toDouble().coerceIn(0.01, 24.0)
                val payload = mutableMapOf<String, Any>(
                    "hours" to capped,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanSiteId.isNotBlank()) payload["siteId"] = cleanSiteId
                docRef.set(payload).await()
            } else {
                val prev = snap.getDouble("hours") ?: 0.0
                val capped = (prev + hours.toDouble()).coerceIn(0.01, 24.0)
                val updates = mutableMapOf<String, Any>(
                    "hours" to capped,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanSiteId.isNotBlank()) updates["siteId"] = cleanSiteId
                docRef.update(updates).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun setOvertime(dateKey: String, hours: Float, siteId: String? = null) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("overtime").document(dateKey)
        val cleanSiteId = siteId?.trim()?.take(64).orEmpty()
        try {
            if (hours <= 0f) {
                val snap = docRef.get().await()
                if (snap.exists()) {
                    docRef.delete().await()
                }
                return
            }
            val capped = hours.toDouble().coerceIn(0.01, 24.0)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "hours" to capped,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanSiteId.isNotBlank()) payload["siteId"] = cleanSiteId
                docRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "hours" to capped,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanSiteId.isNotBlank()) updates["siteId"] = cleanSiteId
                docRef.update(updates).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun addAdvance(
        amount: Double,
        reason: String,
        dateKey: String,
        siteId: String? = null
    ): String {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("advances").document()
        val cleanSiteId = siteId?.trim()?.take(64).orEmpty()
        try {
            val payload = mutableMapOf<String, Any>(
                "amount" to amount.coerceIn(0.01, 10000000.0),
                "reason" to reason.trim().take(200),
                "dateKey" to dateKey,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanSiteId.isNotBlank()) payload["siteId"] = cleanSiteId
            docRef.set(payload).await()
            return docRef.id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun deleteAdvance(id: String) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("advances").document(id)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    suspend fun addExpense(
        amount: Double,
        category: ExpenseCategory,
        note: String,
        dateKey: String,
        siteId: String? = null
    ): String {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("expenses").document()
        val cleanSiteId = siteId?.trim()?.take(64).orEmpty()
        try {
            val payload = mutableMapOf<String, Any>(
                "amount" to amount.coerceIn(0.01, 10000000.0),
                "category" to category.id,
                "note" to note.trim().take(200),
                "dateKey" to dateKey,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanSiteId.isNotBlank()) payload["siteId"] = cleanSiteId
            docRef.set(payload).await()
            return docRef.id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun updateExpense(
        id: String,
        amount: Double,
        category: ExpenseCategory,
        note: String,
        dateKey: String,
        siteId: String? = null
    ) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("expenses").document(id)
        val cleanSiteId = siteId?.trim()?.take(64).orEmpty()
        try {
            val updates = mutableMapOf<String, Any>(
                "amount" to amount.coerceIn(0.01, 10000000.0),
                "category" to category.id,
                "note" to note.trim().take(200),
                "dateKey" to dateKey,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanSiteId.isNotBlank()) updates["siteId"] = cleanSiteId
            docRef.update(updates).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun deleteExpense(id: String) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("expenses").document(id)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    suspend fun addTransaction(
        personName: String,
        amount: Double,
        type: TransactionType,
        dateKey: String,
        note: String
    ): String {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("transactions").document()
        val cleanName = personName.trim().take(100)
        require(cleanName.isNotEmpty()) { "Person name must not be blank" }
        try {
            val payload = mapOf<String, Any>(
                "personName" to cleanName,
                "amount" to amount.coerceIn(0.01, 10000000.0),
                "type" to type.id,
                "dateKey" to dateKey,
                "note" to note.trim().take(250),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            return docRef.id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            throw e
        }
    }

    suspend fun updateTransaction(
        id: String,
        personName: String,
        amount: Double,
        type: TransactionType,
        dateKey: String,
        note: String
    ) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("transactions").document(id)
        val cleanName = personName.trim().take(100)
        require(cleanName.isNotEmpty()) { "Person name must not be blank" }
        try {
            val updates = mapOf<String, Any>(
                "personName" to cleanName,
                "amount" to amount.coerceIn(0.01, 10000000.0),
                "type" to type.id,
                "dateKey" to dateKey,
                "note" to note.trim().take(250),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            throw e
        }
    }

    suspend fun deleteTransaction(id: String) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("transactions").document(id)
        try {
            docRef.delete().await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            throw e
        }
    }

    suspend fun saveSettings(
        salary: Double,
        dailyWage: Double,
        wageMode: String,
        otRate: Double,
        workDays: Int,
        themeStyle: String = AppThemeStyle.LIQUID_LIGHT.id
    ) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("settings").document(SETTINGS_DOC_ID)
        val cleanSalary = salary.coerceIn(0.0, 100000000.0)
        val cleanDailyWage = dailyWage.coerceIn(0.0, 10000000.0)
        val cleanWageMode = com.example.hajiri.model.WageMode.fromId(wageMode).id
        val cleanOtRate = otRate.coerceIn(0.0, 1000000.0)
        val cleanWorkDays = workDays.coerceIn(1, 31)
        val cleanTheme = com.example.hajiri.model.AppThemeStyle.fromId(themeStyle).id
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "salary" to cleanSalary,
                        "dailyWage" to cleanDailyWage,
                        "wageMode" to cleanWageMode,
                        "otRate" to cleanOtRate,
                        "workDays" to cleanWorkDays,
                        "themeStyle" to cleanTheme,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "salary" to cleanSalary,
                        "dailyWage" to cleanDailyWage,
                        "wageMode" to cleanWageMode,
                        "otRate" to cleanOtRate,
                        "workDays" to cleanWorkDays,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun saveThemeStyle(themeStyle: com.example.hajiri.model.AppThemeStyle) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("settings").document(SETTINGS_DOC_ID)
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "salary" to 0.0,
                        "dailyWage" to 0.0,
                        "wageMode" to com.example.hajiri.model.WageMode.MONTHLY.id,
                        "otRate" to 50.0,
                        "workDays" to 26,
                        "themeStyle" to themeStyle.id,
                        "settledMonths" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "themeStyle" to themeStyle.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun setMonthSettled(monthKey: String, isSettled: Boolean) {
        setMonthPayment(monthKey = monthKey, paidAmount = null, isSettled = isSettled)
    }

    suspend fun setMonthPayment(
        monthKey: String,
        paidAmount: Double?,
        isSettled: Boolean
    ) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("settings").document(SETTINGS_DOC_ID)
        val cleanMonth = monthKey.trim().take(7)
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val initialList = if (isSettled && cleanMonth.isNotBlank()) listOf(cleanMonth) else emptyList()
                val initialMap = if (paidAmount != null && paidAmount > 0.0 && cleanMonth.isNotBlank()) {
                    mapOf(cleanMonth to paidAmount.coerceIn(0.0, 100000000.0))
                } else emptyMap()
                docRef.set(
                    mapOf(
                        "salary" to 0.0,
                        "dailyWage" to 0.0,
                        "wageMode" to WageMode.MONTHLY.id,
                        "otRate" to 50.0,
                        "workDays" to 26,
                        "themeStyle" to AppThemeStyle.LIQUID_LIGHT.id,
                        "settledMonths" to initialList,
                        "monthPayments" to initialMap,
                        "activeSiteId" to "default",
                        "sites" to emptyList<Map<String, Any>>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val existingList = (snap.get("settledMonths") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.toMutableSet()
                    ?: mutableSetOf()
                val existingPayments = (snap.get("monthPayments") as? Map<*, *>)
                    ?.entries
                    ?.mapNotNull { (k, v) ->
                        val key = k as? String
                        val num = (v as? Number)?.toDouble()
                        if (key != null && num != null) key to num else null
                    }
                    ?.toMap()
                    ?.toMutableMap()
                    ?: mutableMapOf()

                if (cleanMonth.isNotBlank()) {
                    // Clear stale per-site settlement overrides for this month when setting whole month
                    existingList.removeAll { it == cleanMonth || it.startsWith("$cleanMonth@") }
                    val sitePayKeysToRemove = existingPayments.keys.filter { it.startsWith("$cleanMonth@") }
                    sitePayKeysToRemove.forEach { existingPayments.remove(it) }

                    if (isSettled) {
                        existingList.add(cleanMonth)
                    }

                    if (paidAmount == null) {
                        if (!isSettled) existingPayments.remove(cleanMonth)
                    } else if (paidAmount <= 0.0) {
                        existingPayments.remove(cleanMonth)
                    } else {
                        existingPayments[cleanMonth] = paidAmount.coerceIn(0.0, 100000000.0)
                    }
                }
                val trimmedPayments = existingPayments.entries
                    .sortedBy { it.key }
                    .takeLast(120)
                    .associate { it.key to it.value }

                docRef.update(
                    mapOf(
                        "settledMonths" to existingList.sorted().takeLast(120),
                        "monthPayments" to trimmedPayments,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun setPreviousMonthSitePending(
        monthKey: String,
        siteId: String,
        pendingAmount: Double
    ) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("settings").document(SETTINGS_DOC_ID)
        val cleanMonth = monthKey.trim().take(7)
        val cleanSite = siteId.trim().ifBlank { "default" }.take(64)
        if (cleanMonth.isBlank()) return
        val dueKey = "due@$cleanMonth@$cleanSite"
        val sitePayKey = "$cleanMonth@$cleanSite"
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val initialMap = if (pendingAmount > 0.0) {
                    mapOf(dueKey to pendingAmount.coerceIn(0.0, 100000000.0))
                } else emptyMap()
                docRef.set(
                    mapOf(
                        "salary" to 0.0,
                        "dailyWage" to 0.0,
                        "wageMode" to WageMode.MONTHLY.id,
                        "otRate" to 50.0,
                        "workDays" to 26,
                        "themeStyle" to AppThemeStyle.LIQUID_LIGHT.id,
                        "settledMonths" to emptyList<String>(),
                        "monthPayments" to initialMap,
                        "activeSiteId" to "default",
                        "sites" to emptyList<Map<String, Any>>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val existingList = (snap.get("settledMonths") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.toMutableSet()
                    ?: mutableSetOf()
                val existingPayments = (snap.get("monthPayments") as? Map<*, *>)
                    ?.entries
                    ?.mapNotNull { (k, v) ->
                        val key = k as? String
                        val num = (v as? Number)?.toDouble()
                        if (key != null && num != null) key to num else null
                    }
                    ?.toMap()
                    ?.toMutableMap()
                    ?: mutableMapOf()

                if (pendingAmount > 0.0) {
                    existingPayments[dueKey] = pendingAmount.coerceIn(0.0, 100000000.0)
                    existingList.remove(cleanMonth)
                    existingList.remove(sitePayKey)
                    existingPayments.remove(sitePayKey)
                } else {
                    existingPayments.remove(dueKey)
                    existingList.remove(sitePayKey)
                    existingPayments.remove(sitePayKey)
                }

                val trimmedPayments = existingPayments.entries
                    .sortedBy { it.key }
                    .takeLast(120)
                    .associate { it.key to it.value }

                docRef.update(
                    mapOf(
                        "settledMonths" to existingList.sorted().takeLast(120),
                        "monthPayments" to trimmedPayments,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun setPreviousMonthSitePayment(
        monthKey: String,
        siteId: String,
        paidAmount: Double?,
        isSettled: Boolean
    ) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("settings").document(SETTINGS_DOC_ID)
        val cleanMonth = monthKey.trim().take(7)
        val cleanSite = siteId.trim().ifBlank { "default" }.take(64)
        if (cleanMonth.isBlank()) return
        val sitePayKey = "$cleanMonth@$cleanSite"
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val initialList = if (isSettled) listOf(sitePayKey) else emptyList()
                val initialMap = if (paidAmount != null && paidAmount > 0.0) {
                    mapOf(sitePayKey to paidAmount.coerceIn(0.0, 100000000.0))
                } else emptyMap()
                docRef.set(
                    mapOf(
                        "salary" to 0.0,
                        "dailyWage" to 0.0,
                        "wageMode" to WageMode.MONTHLY.id,
                        "otRate" to 50.0,
                        "workDays" to 26,
                        "themeStyle" to AppThemeStyle.LIQUID_LIGHT.id,
                        "settledMonths" to initialList,
                        "monthPayments" to initialMap,
                        "activeSiteId" to "default",
                        "sites" to emptyList<Map<String, Any>>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val existingList = (snap.get("settledMonths") as? List<*>)
                    ?.mapNotNull { it as? String }
                    ?.toMutableSet()
                    ?: mutableSetOf()
                val existingPayments = (snap.get("monthPayments") as? Map<*, *>)
                    ?.entries
                    ?.mapNotNull { (k, v) ->
                        val key = k as? String
                        val num = (v as? Number)?.toDouble()
                        if (key != null && num != null) key to num else null
                    }
                    ?.toMap()
                    ?.toMutableMap()
                    ?: mutableMapOf()

                // Switch this month from month-wide override to per-site tracking
                existingList.remove(cleanMonth)
                existingPayments.remove(cleanMonth)

                if (isSettled) {
                    existingList.add(sitePayKey)
                } else {
                    existingList.remove(sitePayKey)
                }

                if (paidAmount == null) {
                    if (!isSettled) existingPayments.remove(sitePayKey)
                } else if (paidAmount <= 0.0) {
                    existingPayments.remove(sitePayKey)
                } else {
                    existingPayments[sitePayKey] = paidAmount.coerceIn(0.0, 100000000.0)
                }

                val trimmedPayments = existingPayments.entries
                    .sortedBy { it.key }
                    .takeLast(120)
                    .associate { it.key to it.value }

                docRef.update(
                    mapOf(
                        "settledMonths" to existingList.sorted().takeLast(120),
                        "monthPayments" to trimmedPayments,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun saveSitesAndActiveSite(
        sites: List<WorkSite>,
        activeSiteId: String
    ) {
        val uid = requireUserId()
        val docRef = userDoc(uid).collection("settings").document(SETTINGS_DOC_ID)
        val cleanSites = sites.take(30).map { site ->
            WorkSite(
                id = site.id.trim().ifBlank { "default" }.take(64),
                name = site.name.trim().ifBlank { "मुख्य काम" }.take(80),
                wageMode = WageMode.fromId(site.wageMode).id,
                salary = site.salary.coerceIn(0.0, 100000000.0),
                dailyWage = site.dailyWage.coerceIn(0.0, 10000000.0),
                otRate = site.otRate.coerceIn(0.0, 1000000.0),
                workDays = site.workDays.coerceIn(1, 31)
            )
        }
        val selected = cleanSites.firstOrNull { it.id == activeSiteId }
            ?: cleanSites.firstOrNull()
            ?: WorkSite()
        val serializedSites = cleanSites.map { s ->
            mapOf(
                "id" to s.id,
                "name" to s.name,
                "wageMode" to s.wageMode,
                "salary" to s.salary,
                "dailyWage" to s.dailyWage,
                "otRate" to s.otRate,
                "workDays" to s.workDays
            )
        }
        try {
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "salary" to selected.salary,
                        "dailyWage" to selected.dailyWage,
                        "wageMode" to selected.wageMode,
                        "otRate" to selected.otRate,
                        "workDays" to selected.workDays,
                        "themeStyle" to AppThemeStyle.LIQUID_LIGHT.id,
                        "settledMonths" to emptyList<String>(),
                        "monthPayments" to emptyMap<String, Double>(),
                        "activeSiteId" to selected.id,
                        "sites" to serializedSites,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "salary" to selected.salary,
                        "dailyWage" to selected.dailyWage,
                        "wageMode" to selected.wageMode,
                        "otRate" to selected.otRate,
                        "workDays" to selected.workDays,
                        "activeSiteId" to selected.id,
                        "sites" to serializedSites,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            throw e
        }
    }

    suspend fun clearMonth(monthKey: String) {
        val uid = requireUserId()
        val userRef = userDoc(uid)
        try {
            val attDocs = userRef.collection("attendance").get().await()
                .documents.filter { it.id.startsWith(monthKey) }
            val otDocs = userRef.collection("overtime").get().await()
                .documents.filter { it.id.startsWith(monthKey) }
            val advDocs = userRef.collection("advances").get().await()
                .documents.filter { (it.getString("dateKey") ?: "").startsWith(monthKey) }
            val expDocs = userRef.collection("expenses").get().await()
                .documents.filter { (it.getString("dateKey") ?: "").startsWith(monthKey) }

            deleteRefsInBatches((attDocs + otDocs + advDocs + expDocs).map { it.reference })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "${userRef.path}/*")
            throw e
        }
    }

    suspend fun clearAllData() {
        val uid = requireUserId()
        val userRef = userDoc(uid)
        try {
            val attDocs = userRef.collection("attendance").get().await().documents
            val otDocs = userRef.collection("overtime").get().await().documents
            val advDocs = userRef.collection("advances").get().await().documents
            val expDocs = userRef.collection("expenses").get().await().documents
            val txDocs = userRef.collection("transactions").get().await().documents
            deleteRefsInBatches((attDocs + otDocs + advDocs + expDocs + txDocs).map { it.reference })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "${userRef.path}/*")
            throw e
        }
    }

    private suspend fun deleteRefsInBatches(refs: List<com.google.firebase.firestore.DocumentReference>) {
        if (refs.isEmpty()) return
        refs.chunked(450).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.delete(it) }
            batch.commit().await()
        }
    }

    suspend fun restoreBackupData(
        newSettings: UserSettings,
        newAttendance: Map<String, AttendanceRecord>,
        newOvertime: Map<String, OvertimeRecord>,
        newAdvances: List<AdvanceRecord>,
        newExpenses: List<ExpenseRecord>,
        newTransactions: List<TransactionRecord>
    ) {
        val uid = requireUserId()
        val userRef = userDoc(uid)
        try {
            saveSitesAndActiveSite(newSettings.sites.ifEmpty {
                listOf(
                    WorkSite(
                        id = "default",
                        name = "मुख्य काम",
                        wageMode = newSettings.wageMode,
                        salary = newSettings.salary,
                        dailyWage = newSettings.dailyWage,
                        otRate = newSettings.otRate,
                        workDays = newSettings.workDays
                    )
                )
            }, newSettings.activeSiteId)
            saveThemeStyle(AppThemeStyle.fromId(newSettings.themeStyle))

            // Restore month settlements & payments
            val settingsRef = userRef.collection("settings").document(SETTINGS_DOC_ID)
            val cleanSettled = newSettings.settledMonths.distinct().takeLast(120)
            val cleanPayments = newSettings.monthPayments.entries
                .filter { it.value > 0.0 }
                .sortedBy { it.key }
                .takeLast(120)
                .associate { it.key to it.value.coerceIn(0.0, 100000000.0) }
            settingsRef.update(
                mapOf(
                    "settledMonths" to cleanSettled,
                    "monthPayments" to cleanPayments,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            newAttendance.forEach { (dateKey, rec) ->
                if (Regex("""^\d{4}-\d{2}-\d{2}$""").matches(dateKey)) {
                    setAttendance(dateKey, rec.status, rec.note, rec.siteId)
                }
            }
            newOvertime.forEach { (dateKey, rec) ->
                if (Regex("""^\d{4}-\d{2}-\d{2}$""").matches(dateKey) && rec.hours > 0.0) {
                    setOvertime(dateKey, rec.hours.toFloat(), rec.siteId)
                }
            }
            newAdvances.forEach { adv ->
                if (adv.amount > 0.0 && Regex("""^\d{4}-\d{2}-\d{2}$""").matches(adv.dateKey)) {
                    val safeId = adv.id.takeIf { Regex("""^[a-zA-Z0-9_\-]+$""").matches(it) }
                    val docRef = if (safeId != null) {
                        userRef.collection("advances").document(safeId)
                    } else {
                        userRef.collection("advances").document()
                    }
                    val snap = docRef.get().await()
                    val cleanSite = adv.siteId.trim().take(64)
                    if (!snap.exists()) {
                        val payload = mutableMapOf<String, Any>(
                            "amount" to adv.amount.coerceIn(0.01, 10000000.0),
                            "reason" to adv.reason.trim().take(200),
                            "dateKey" to adv.dateKey,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (cleanSite.isNotBlank()) payload["siteId"] = cleanSite
                        docRef.set(payload).await()
                    } else {
                        val updates = mutableMapOf<String, Any>(
                            "amount" to adv.amount.coerceIn(0.01, 10000000.0),
                            "reason" to adv.reason.trim().take(200),
                            "dateKey" to adv.dateKey,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (cleanSite.isNotBlank()) updates["siteId"] = cleanSite
                        docRef.update(updates).await()
                    }
                }
            }
            newExpenses.forEach { exp ->
                if (exp.amount > 0.0 && Regex("""^\d{4}-\d{2}-\d{2}$""").matches(exp.dateKey)) {
                    val safeId = exp.id.takeIf { Regex("""^[a-zA-Z0-9_\-]+$""").matches(it) }
                    val docRef = if (safeId != null) {
                        userRef.collection("expenses").document(safeId)
                    } else {
                        userRef.collection("expenses").document()
                    }
                    val snap = docRef.get().await()
                    val cat = ExpenseCategory.fromId(exp.category).id
                    val cleanSite = exp.siteId.trim().take(64)
                    if (!snap.exists()) {
                        val payload = mutableMapOf<String, Any>(
                            "amount" to exp.amount.coerceIn(0.01, 10000000.0),
                            "category" to cat,
                            "note" to exp.note.trim().take(200),
                            "dateKey" to exp.dateKey,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (cleanSite.isNotBlank()) payload["siteId"] = cleanSite
                        docRef.set(payload).await()
                    } else {
                        val updates = mutableMapOf<String, Any>(
                            "amount" to exp.amount.coerceIn(0.01, 10000000.0),
                            "category" to cat,
                            "note" to exp.note.trim().take(200),
                            "dateKey" to exp.dateKey,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        if (cleanSite.isNotBlank()) updates["siteId"] = cleanSite
                        docRef.update(updates).await()
                    }
                }
            }
            newTransactions.forEach { tx ->
                if (tx.personName.isNotBlank() && tx.amount > 0.0 && Regex("""^\d{4}-\d{2}-\d{2}$""").matches(tx.dateKey)) {
                    val safeId = tx.id.takeIf { Regex("""^[a-zA-Z0-9_\-]+$""").matches(it) }
                    val docRef = if (safeId != null) {
                        userRef.collection("transactions").document(safeId)
                    } else {
                        userRef.collection("transactions").document()
                    }
                    val snap = docRef.get().await()
                    val txType = TransactionType.fromId(tx.type).id
                    if (!snap.exists()) {
                        docRef.set(
                            mapOf(
                                "personName" to tx.personName.trim().take(100),
                                "amount" to tx.amount.coerceIn(0.01, 10000000.0),
                                "type" to txType,
                                "dateKey" to tx.dateKey,
                                "note" to tx.note.trim().take(250),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        docRef.update(
                            mapOf(
                                "personName" to tx.personName.trim().take(100),
                                "amount" to tx.amount.coerceIn(0.01, 10000000.0),
                                "type" to txType,
                                "dateKey" to tx.dateKey,
                                "note" to tx.note.trim().take(250),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userRef.path)
            throw e
        }
    }

    private fun logFlowFirestoreErrorIfSignedIn(
        error: Throwable,
        userId: String,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == userId) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }

    companion object {
        const val SETTINGS_DOC_ID = "default"
    }
}
