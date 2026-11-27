package com.example.ui

import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alarm.AlarmAndFileCoordinator
import com.example.alarm.ImportedReportFile
import com.example.data.CareRepository
import com.example.model.CareTab
import com.example.model.CaregiverShareDoc
import com.example.model.CycleEntry
import com.example.model.DayInterval
import com.example.model.DoctorAppointment
import com.example.model.DoctorNote
import com.example.model.FlowIntensity
import com.example.model.FontScaleLevel
import com.example.model.HealthRecordDoc
import com.example.model.HealthStreakStats
import com.example.model.LabReport
import com.example.model.MedLogStatus
import com.example.model.MedicationItem
import com.example.model.MedicationLog
import com.example.model.RecordType
import com.example.model.SosContact
import com.example.model.SubscriptionPlan
import com.example.model.UiState
import com.example.model.VaultConfigDoc
import com.example.security.E2eeCryptoManager
import com.example.util.CareDate
import com.example.util.formatTime12Hour
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

sealed interface VaultLockState {
    data object Checking : VaultLockState
    data class NeedsSyncSecret(val hasCustomPin: Boolean, val errorMessage: String? = null) : VaultLockState
    data object Unlocked : VaultLockState
}

sealed interface CloudSyncStatus {
    data object Idle : CloudSyncStatus
    data class Syncing(val label: String = "Encrypting & backing up to cloud...") : CloudSyncStatus
    data class BackedUp(
        val syncedAtMillis: Long,
        val recordCount: Int,
        val summary: String,
        val eventId: Long
    ) : CloudSyncStatus
    data class Error(val message: String) : CloudSyncStatus
}

data class MissedDoseSmsEvent(
    val phones: List<String>,
    val medName: String,
    val dosage: String,
    val dateIso: String,
    val timeLabel: String
)

data class CareDashboardData(
    val plan: SubscriptionPlan = SubscriptionPlan.TRIAL_3M,
    val trialStartMillis: Long = 0L,
    val trialEndMillis: Long = 0L,
    val founderSlotNumber: Long = 0L,
    val trialClaimedCount: Long = 0L,
    val trialMaxUsers: Long = 10000L,
    val fontScaleLevel: FontScaleLevel = FontScaleLevel.LARGE,
    val biometricEnabled: Boolean = true,
    val hasCustomPin: Boolean = false,
    val recoveryCode: String? = null,
    val dailyReminderHour: Int = 20,
    val dailyReminderMinute: Int = 30,
    val streakStats: HealthStreakStats = HealthStreakStats(),
    val medications: List<MedicationItem> = emptyList(),
    val medicationLogs: List<MedicationLog> = emptyList(),
    val doctorNotes: List<DoctorNote> = emptyList(),
    val sosContacts: List<SosContact> = emptyList(),
    val appointments: List<DoctorAppointment> = emptyList(),
    val labReports: List<LabReport> = emptyList(),
    val cycleEntries: List<CycleEntry> = emptyList(),
    val ownedCaregivers: List<CaregiverShareDoc> = emptyList(),
    val authorizedSeniorShares: List<CaregiverShareDoc> = emptyList()
) {
    val trialDaysRemaining: Int
        get() {
            if (trialEndMillis <= 0L) return 0
            val diff = trialEndMillis - System.currentTimeMillis()
            if (diff <= 0L) return 0
            return ((diff + 86_399_999L) / 86_400_000L).toInt().coerceIn(0, 90)
        }
}

class CareViewModel(
    private val repository: CareRepository,
    private val crypto: E2eeCryptoManager,
    private val currentUserId: String,
    private val currentUserEmail: String,
    private val currentUserDisplayName: String,
    private val coordinator: AlarmAndFileCoordinator
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(CareTab.SCHEDULE)
    val selectedTab: StateFlow<CareTab> = _selectedTab.asStateFlow()

    private val _selectedDate = MutableStateFlow(CareDate.today())
    val selectedDate: StateFlow<CareDate> = _selectedDate.asStateFlow()

    private val _displayedMonth = MutableStateFlow(CareDate.today())
    val displayedMonth: StateFlow<CareDate> = _displayedMonth.asStateFlow()

    private val _vaultLockState = MutableStateFlow<VaultLockState>(VaultLockState.Checking)
    val vaultLockState: StateFlow<VaultLockState> = _vaultLockState.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _missedDoseSmsEvent = MutableStateFlow<MissedDoseSmsEvent?>(null)
    val missedDoseSmsEvent: StateFlow<MissedDoseSmsEvent?> = _missedDoseSmsEvent.asStateFlow()

    private val _cloudSyncStatus = MutableStateFlow<CloudSyncStatus>(CloudSyncStatus.Idle)
    val cloudSyncStatus: StateFlow<CloudSyncStatus> = _cloudSyncStatus.asStateFlow()

    private val masterKeyFlow = MutableStateFlow<ByteArray?>(null)
    private val recoveryCodeFlow = MutableStateFlow<String?>(null)
    private var latestVaultConfig: VaultConfigDoc? = null
    private var latestDashboardData: CareDashboardData? = null
    private var latestRecordCount: Int = 0
    private var syncEventCounter: Long = 0L
    private var isBootstrappingVault = false
    private var lastSyncedSignature: String = ""
    private var lastLowStockNotified: Map<String, Int> = emptyMap()

    private data class CachedDecryptedRecord(
        val cacheSignature: String,
        val domainObject: Any
    )

    private val decryptedRecordCache = ConcurrentHashMap<String, CachedDecryptedRecord>()

    private val vaultConfigFlow = repository.observeVaultConfig(currentUserId)
        .catch { error ->
            unwrapFirestoreOrThrow(error, "vaultConfig")
            emit(null)
        }

    private val rawRecordsFlow = repository.observeHealthRecords(currentUserId)
        .catch { error ->
            unwrapFirestoreOrThrow(error, "healthRecords")
            emit(emptyList())
        }

    private val ownedCaregiversFlow = repository.observeOwnedCaregiverShares(currentUserId)
        .catch { error ->
            Log.w(TAG, "Caregiver owned shares stream error", error)
            emit(emptyList())
        }

    private val authorizedSharesFlow = repository.observeAuthorizedCaregiverShares(currentUserEmail)
        .catch { error ->
            Log.w(TAG, "Caregiver authorized shares stream error", error)
            emit(emptyList())
        }

    private val trialProgramFlow = repository.observeTrialProgram()
        .catch { error ->
            Log.w(TAG, "Trial program stream error", error)
            emit(null)
        }

    private data class CaregiverAndTrialTuple(
        val owned: List<CaregiverShareDoc>,
        val authorized: List<CaregiverShareDoc>,
        val trialProgram: com.example.model.TrialProgramDoc?
    )

    val uiState: StateFlow<UiState<CareDashboardData>> = combine(
        vaultConfigFlow,
        rawRecordsFlow,
        masterKeyFlow,
        recoveryCodeFlow,
        combine(ownedCaregiversFlow, authorizedSharesFlow, trialProgramFlow) { owned, authorized, trial ->
            CaregiverAndTrialTuple(owned, authorized, trial)
        }
    ) { config, rawDocs, masterKey, recoveryCode, extra ->
        latestVaultConfig = config
        val ownedCaregivers = extra.owned
        val authorizedShares = extra.authorized
        val trialProgram = extra.trialProgram
        if (config == null) {
            bootstrapNewVaultIfNeeded()
            return@combine UiState.Loading
        }

        if (masterKey == null) {
            val localKey = crypto.loadLocalMasterKey(currentUserId)
            if (localKey != null) {
                masterKeyFlow.value = localKey
                recoveryCodeFlow.value = crypto.loadLocalRecoveryCode(currentUserId)
                _vaultLockState.value = VaultLockState.Unlocked
                return@combine buildDashboardSuccess(
                    config, rawDocs, localKey, recoveryCodeFlow.value, ownedCaregivers, authorizedShares, trialProgram
                )
            } else {
                _vaultLockState.value = VaultLockState.NeedsSyncSecret(hasCustomPin = config.hasCustomPin)
                return@combine UiState.Success(
                    CareDashboardData(
                        plan = SubscriptionPlan.fromCode(config.planType),
                        trialStartMillis = config.trialStartMillis,
                        trialEndMillis = config.trialEndMillis,
                        founderSlotNumber = config.founderSlotNumber,
                        trialClaimedCount = trialProgram?.claimedCount ?: 0L,
                        trialMaxUsers = trialProgram?.maxUsers ?: 10000L,
                        fontScaleLevel = FontScaleLevel.fromLevel(config.fontScaleLevel.toInt()),
                        biometricEnabled = config.biometricEnabled,
                        hasCustomPin = config.hasCustomPin,
                        dailyReminderHour = config.dailyReminderHour.toInt(),
                        dailyReminderMinute = config.dailyReminderMinute.toInt(),
                        ownedCaregivers = ownedCaregivers,
                        authorizedSeniorShares = authorizedShares
                    )
                )
            }
        }

        _vaultLockState.value = VaultLockState.Unlocked
        buildDashboardSuccess(config, rawDocs, masterKey, recoveryCode, ownedCaregivers, authorizedShares, trialProgram)
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing dashboard", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Failed to sync CarePulse data"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private fun unwrapFirestoreOrThrow(error: Throwable, streamName: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        Log.w(TAG, "Stream error on $streamName", firestoreError ?: error)
        throw error
    }

    private fun bootstrapNewVaultIfNeeded() {
        if (isBootstrappingVault) return
        isBootstrappingVault = true
        viewModelScope.launch {
            try {
                val existing = crypto.loadLocalMasterKey(currentUserId)
                val key = existing ?: crypto.generateRandomMasterKey()
                val recovery = crypto.loadLocalRecoveryCode(currentUserId) ?: crypto.generateRecoveryCode()
                val salt = crypto.generateSalt()
                val wrapped = crypto.wrapMasterKeyWithSecret(key, recovery, salt)
                val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
                crypto.saveLocalMasterKey(currentUserId, key, recovery)

                val result = repository.createVaultConfig(
                    userId = currentUserId,
                    wrappedKey = wrapped,
                    salt = saltB64,
                    hasCustomPin = false,
                    fontScaleLevel = FontScaleLevel.LARGE.level,
                    biometricEnabled = true,
                    dailyReminderHour = 20,
                    dailyReminderMinute = 30
                )
                if (result.isSuccess) {
                    masterKeyFlow.value = key
                    recoveryCodeFlow.value = recovery
                    _vaultLockState.value = VaultLockState.Unlocked
                    coordinator.scheduleDailyRegimen(20, 30)
                    if (result.getOrNull() == SubscriptionPlan.TRIAL_3M) {
                        _statusMessage.value = "3-month free trial activated! No card or bank info needed."
                    }
                } else {
                    _statusMessage.value = "Could not initialize encrypted vault. Check connection."
                }
            } finally {
                isBootstrappingVault = false
            }
        }
    }

    private suspend fun buildDashboardSuccess(
        config: VaultConfigDoc,
        rawDocs: List<HealthRecordDoc>,
        masterKey: ByteArray,
        recoveryCode: String?,
        ownedCaregivers: List<CaregiverShareDoc>,
        authorizedShares: List<CaregiverShareDoc>,
        trialProgram: com.example.model.TrialProgramDoc?
    ): UiState<CareDashboardData> = withContext(Dispatchers.Default) {
        val medications = mutableListOf<MedicationItem>()
        val logs = mutableListOf<MedicationLog>()
        val notes = mutableListOf<DoctorNote>()
        val contacts = mutableListOf<SosContact>()
        val appointments = mutableListOf<DoctorAppointment>()
        val reports = mutableListOf<LabReport>()
        val cycles = mutableListOf<CycleEntry>()

        val keyTag = masterKey.contentHashCode()
        val activeIds = HashSet<String>(rawDocs.size * 2)

        for (doc in rawDocs) {
            val type = RecordType.fromString(doc.recordType) ?: continue
            activeIds.add(doc.id)
            val sig = "$keyTag:${doc.recordType}:${doc.encryptedPayload.length}:${doc.encryptedPayload.hashCode()}"
            val cached = decryptedRecordCache[doc.id]
            val parsed: Any? = if (cached != null && cached.cacheSignature == sig) {
                cached.domainObject
            } else {
                val plainJson = crypto.decryptText(doc.encryptedPayload, masterKey) ?: continue
                val obj: Any? = when (type) {
                    RecordType.MEDICATION -> MedicationItem.fromJson(doc.id, plainJson)
                    RecordType.MED_LOG -> MedicationLog.fromJson(doc.id, plainJson)
                    RecordType.DOCTOR_NOTE -> DoctorNote.fromJson(doc.id, plainJson)
                    RecordType.SOS_CONTACT -> SosContact.fromJson(doc.id, plainJson)
                    RecordType.APPOINTMENT -> DoctorAppointment.fromJson(doc.id, plainJson)
                    RecordType.LAB_REPORT -> LabReport.fromJson(doc.id, plainJson)
                    RecordType.CYCLE_ENTRY -> CycleEntry.fromJson(doc.id, plainJson)
                }
                if (obj != null) {
                    decryptedRecordCache[doc.id] = CachedDecryptedRecord(sig, obj)
                }
                obj
            }

            when (parsed) {
                is MedicationItem -> medications.add(parsed)
                is MedicationLog -> logs.add(parsed)
                is DoctorNote -> notes.add(parsed)
                is SosContact -> contacts.add(parsed)
                is DoctorAppointment -> appointments.add(parsed)
                is LabReport -> reports.add(parsed)
                is CycleEntry -> cycles.add(parsed)
            }
        }

        if (decryptedRecordCache.size > activeIds.size + 32) {
            decryptedRecordCache.keys.retainAll(activeIds)
        }

        val sortedMeds = medications.sortedWith(compareBy({ it.hour }, { it.minute }, { it.name }))
        val sortedLogs = logs.sortedByDescending { it.loggedAtMillis }
        val sortedAppts = appointments.sortedWith(compareBy({ it.dateIso }, { it.hour }, { it.minute }))
        coordinator.syncMedications(sortedMeds)
        coordinator.syncAppointments(sortedAppts)

        // Fire gentle low-stock notification only when a medication newly enters/changes in low-stock state
        val currentLowStockMap = sortedMeds.filter { it.isLowStock }.associate { it.id to it.remainingPills }
        currentLowStockMap.forEach { (id, count) ->
            if (lastLowStockNotified[id] != count) {
                sortedMeds.firstOrNull { it.id == id }?.let { coordinator.notifyLowStock(it) }
            }
        }
        lastLowStockNotified.keys.forEach { prevId ->
            if (prevId !in currentLowStockMap) {
                coordinator.clearLowStockNotification(prevId)
            }
        }
        lastLowStockNotified = currentLowStockMap

        latestRecordCount = rawDocs.size
        if (_cloudSyncStatus.value is CloudSyncStatus.Idle) {
            _cloudSyncStatus.value = CloudSyncStatus.BackedUp(
                syncedAtMillis = System.currentTimeMillis(),
                recordCount = rawDocs.size,
                summary = "Encrypted vault synced across devices",
                eventId = 0L
            )
        }

        val streakStats = computeHealthStreak(sortedMeds, sortedLogs)
        val dashboard = CareDashboardData(
            plan = SubscriptionPlan.fromCode(config.planType),
            trialStartMillis = config.trialStartMillis,
            trialEndMillis = config.trialEndMillis,
            founderSlotNumber = config.founderSlotNumber,
            trialClaimedCount = trialProgram?.claimedCount ?: 0L,
            trialMaxUsers = trialProgram?.maxUsers ?: 10000L,
            fontScaleLevel = FontScaleLevel.fromLevel(config.fontScaleLevel.toInt()),
            biometricEnabled = config.biometricEnabled,
            hasCustomPin = config.hasCustomPin,
            recoveryCode = recoveryCode,
            dailyReminderHour = config.dailyReminderHour.toInt(),
            dailyReminderMinute = config.dailyReminderMinute.toInt(),
            streakStats = streakStats,
            medications = sortedMeds,
            medicationLogs = sortedLogs,
            doctorNotes = notes.sortedByDescending { it.visitDateIso },
            sosContacts = contacts.sortedByDescending { it.primaryContact },
            appointments = sortedAppts,
            labReports = reports.sortedByDescending { it.reportDateIso },
            cycleEntries = cycles.sortedByDescending { it.dateIso },
            ownedCaregivers = ownedCaregivers,
            authorizedSeniorShares = authorizedShares
        )
        latestDashboardData = dashboard
        syncCaregiverSummariesIfNeeded(ownedCaregivers, sortedLogs, sortedAppts)
        UiState.Success(dashboard)
    }

    private fun computeHealthStreak(
        medications: List<MedicationItem>,
        logs: List<MedicationLog>
    ): HealthStreakStats {
        val today = CareDate.today()
        val todayIso = today.toIso()
        val activeToday = medications.filter { med ->
            (med.startDateIso.isBlank() || todayIso >= med.startDateIso) &&
                (med.endDateIso.isBlank() || todayIso <= med.endDateIso)
        }
        val todayLogs = logs.filter { it.dateIso == todayIso }
        val takenTodayIds = todayLogs.filter { it.status == MedLogStatus.TAKEN }
            .map { it.medicationId }
            .toSet()
        val scheduledCount = activeToday.size
        val takenCount = if (scheduledCount > 0) {
            activeToday.count { it.id in takenTodayIds }
        } else {
            todayLogs.count { it.status == MedLogStatus.TAKEN }
        }
        val completedToday = scheduledCount > 0 && takenCount >= scheduledCount

        val logsByDate = logs.groupBy { it.dateIso }
        fun isDaySuccessful(date: CareDate): Boolean {
            val iso = date.toIso()
            val dayLogs = logsByDate[iso].orEmpty()
            val hasTaken = dayLogs.any { it.status == MedLogStatus.TAKEN }
            if (!hasTaken) return false
            val hasMissed = dayLogs.any { it.status == MedLogStatus.MISSED }
            if (hasMissed) return false
            val activeOnDay = medications.filter { med ->
                (med.startDateIso.isBlank() || iso >= med.startDateIso) &&
                    (med.endDateIso.isBlank() || iso <= med.endDateIso)
            }
            if (activeOnDay.isEmpty()) return true
            val takenIds = dayLogs.filter { it.status == MedLogStatus.TAKEN }.map { it.medicationId }.toSet()
            return activeOnDay.all { it.id in takenIds }
        }

        var streak = 0
        var cursor = if (isDaySuccessful(today)) today else today.plusDays(-1)
        for (i in 0 until 365) {
            if (isDaySuccessful(cursor)) {
                streak++
                cursor = cursor.plusDays(-1)
            } else {
                break
            }
        }

        return HealthStreakStats(
            consecutiveDays = streak,
            scheduledToday = scheduledCount,
            takenToday = takenCount,
            regimenCompletedToday = completedToday
        )
    }

    private fun buildHistorySummaryLines(logs: List<MedicationLog>): List<String> {
        return logs.take(40).map { log ->
            "${log.dateIso} · ${log.medicationName} (${log.dosage}) · ${log.status.label} at ${log.scheduledTimeLabel}"
        }
    }

    private fun buildAppointmentSummaryLines(appointments: List<DoctorAppointment>): List<String> {
        return appointments.take(20).map { appt ->
            "${appt.dateIso} ${formatTime12Hour(appt.hour, appt.minute)} · ${appt.doctorName}" +
                (if (appt.clinic.isNotBlank()) " (${appt.clinic})" else "") +
                (if (appt.purpose.isNotBlank()) " — ${appt.purpose}" else "")
        }
    }

    private fun syncCaregiverSummariesIfNeeded(
        ownedCaregivers: List<CaregiverShareDoc>,
        logs: List<MedicationLog>,
        appointments: List<DoctorAppointment>
    ) {
        if (ownedCaregivers.isEmpty()) return
        val historyLines = buildHistorySummaryLines(logs)
        val apptLines = buildAppointmentSummaryLines(appointments)
        val signature = "${ownedCaregivers.size}|${historyLines.hashCode()}|${apptLines.hashCode()}"
        if (signature == lastSyncedSignature) return
        lastSyncedSignature = signature

        val ownerName = currentUserDisplayName.ifBlank { currentUserEmail.substringBefore('@').ifBlank { "Family Member" } }
        viewModelScope.launch {
            ownedCaregivers.forEach { share ->
                repository.syncCaregiverSummary(
                    shareId = share.id,
                    ownerName = ownerName,
                    recentHistory = historyLines,
                    upcomingAppointments = apptLines
                )
            }
        }
    }

    fun selectTab(tab: CareTab) {
        _selectedTab.value = tab
    }

    fun selectDate(date: CareDate) {
        _selectedDate.value = date
        _displayedMonth.value = date
    }

    fun shiftMonth(delta: Int) {
        _displayedMonth.update { it.plusMonths(delta) }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun consumeMissedDoseSmsEvent() {
        _missedDoseSmsEvent.value = null
    }

    fun unlockVaultWithSecret(secret: String) {
        val config = latestVaultConfig ?: return
        viewModelScope.launch {
            val salt = try {
                Base64.decode(config.salt, Base64.NO_WRAP)
            } catch (_: Exception) {
                ByteArray(0)
            }
            val unwrapped = crypto.unwrapMasterKeyWithSecret(config.wrappedKey, secret, salt)
            if (unwrapped != null) {
                val backupToSave = if (config.hasCustomPin) null else secret.trim()
                crypto.saveLocalMasterKey(currentUserId, unwrapped, backupToSave)
                masterKeyFlow.value = unwrapped
                recoveryCodeFlow.value = backupToSave
                _vaultLockState.value = VaultLockState.Unlocked
                _statusMessage.value = "Encrypted vault unlocked"
            } else {
                _vaultLockState.value = VaultLockState.NeedsSyncSecret(
                    hasCustomPin = config.hasCustomPin,
                    errorMessage = "Incorrect PIN or Recovery Code. Please try again."
                )
            }
        }
    }

    fun verifyCloudBackupSync() {
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Verifying encrypted cloud backup...")
            val res = repository.verifyVaultServerSync(currentUserId)
            if (res.isSuccess) {
                markCloudBackupSuccess(
                    summary = "All $latestRecordCount encrypted record(s) confirmed in cloud",
                    expectedCount = latestRecordCount
                )
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Unable to reach cloud backup right now.")
            }
        }
    }

    private fun markCloudBackupSuccess(summary: String, expectedCount: Int = latestRecordCount) {
        syncEventCounter += 1L
        _cloudSyncStatus.value = CloudSyncStatus.BackedUp(
            syncedAtMillis = System.currentTimeMillis(),
            recordCount = expectedCount,
            summary = summary,
            eventId = syncEventCounter
        )
    }

    fun setCustomSyncPin(pin: String) {
        val key = masterKeyFlow.value ?: return
        if (pin.length != 6 || !pin.all { it.isDigit() }) {
            _statusMessage.value = "Please enter a 6-digit numeric Sync PIN."
            return
        }
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Updating encrypted Sync PIN in cloud...")
            val salt = crypto.generateSalt()
            val wrapped = crypto.wrapMasterKeyWithSecret(key, pin, salt)
            val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
            val result = repository.updateKeyWrapping(currentUserId, wrapped, saltB64, hasCustomPin = true)
            if (result.isSuccess) {
                crypto.clearLocalRecoveryCode(currentUserId)
                recoveryCodeFlow.value = null
                markCloudBackupSuccess("Family Sync PIN updated & backed up")
                _statusMessage.value = "6-digit Family Sync PIN activated for multi-device sync."
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Unable to update Sync PIN right now.")
                _statusMessage.value = "Unable to update Sync PIN right now."
            }
        }
    }

    fun updateSubscriptionPlan(plan: SubscriptionPlan) {
        if (plan == SubscriptionPlan.TRIAL_3M && (latestVaultConfig?.founderSlotNumber ?: 0L) <= 0L) {
            _statusMessage.value = "The 3-month free trial is reserved for the first 10,000 members."
            return
        }
        viewModelScope.launch {
            val res = repository.updatePreferences(userId = currentUserId, plan = plan)
            _statusMessage.value = if (res.isSuccess) {
                when (plan) {
                    SubscriptionPlan.TRIAL_3M -> "Switched back to your 3-Month Free Trial (no card required)."
                    SubscriptionPlan.ANNUAL_5000 -> "Switched to Annual Plan (₹5,000/year) with Priority Support."
                    SubscriptionPlan.MONTHLY_500 -> "Switched to Monthly Plan (₹500/month)."
                }
            } else {
                "Failed to update subscription plan."
            }
        }
    }

    fun updateFontScale(level: FontScaleLevel) {
        viewModelScope.launch {
            repository.updatePreferences(userId = currentUserId, fontScaleLevel = level.level)
        }
    }

    fun updateBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updatePreferences(userId = currentUserId, biometricEnabled = enabled)
        }
    }

    fun updateDailyReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            val res = repository.updatePreferences(
                userId = currentUserId,
                dailyReminderHour = hour,
                dailyReminderMinute = minute
            )
            if (res.isSuccess) {
                coordinator.scheduleDailyRegimen(hour, minute)
                _statusMessage.value = "Daily adherence reminder set for ${formatTime12Hour(hour, minute)}."
            }
        }
    }

    fun saveMedication(
        existingId: String?,
        name: String,
        dosage: String,
        instructions: String,
        interval: DayInterval,
        hour: Int,
        minute: Int,
        alarmEnabled: Boolean,
        startDateIso: String,
        endDateIso: String,
        remainingPills: Int = 30,
        pillsPerDose: Int = 1,
        lowStockThreshold: Int = 5
    ) {
        val key = masterKeyFlow.value ?: return
        if (name.isBlank() || dosage.isBlank()) {
            _statusMessage.value = "Please enter medication name and dosage."
            return
        }
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Encrypting & backing up ${name.trim()}...")
            val item = MedicationItem(
                id = existingId.orEmpty(),
                name = name.trim(),
                dosage = dosage.trim(),
                instructions = instructions.trim(),
                interval = interval,
                hour = hour.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
                alarmEnabled = alarmEnabled,
                startDateIso = startDateIso,
                endDateIso = endDateIso,
                remainingPills = remainingPills.coerceAtLeast(0),
                pillsPerDose = pillsPerDose.coerceIn(1, 20),
                lowStockThreshold = lowStockThreshold.coerceIn(0, 100)
            )
            val encrypted = withContext(Dispatchers.Default) {
                crypto.encryptText(item.toJson(), key)
            }
            val res = repository.upsertHealthRecord(
                userId = currentUserId,
                recordId = existingId,
                recordType = RecordType.MEDICATION,
                dateKey = startDateIso,
                encryptedPayload = encrypted
            )
            if (res.isSuccess) {
                val savedId = res.getOrNull() ?: existingId.orEmpty()
                val savedItem = item.copy(id = savedId)
                if (savedItem.isLowStock) {
                    coordinator.notifyLowStock(savedItem)
                } else if (savedId.isNotBlank()) {
                    coordinator.clearLowStockNotification(savedId)
                }
                val expected = if (existingId.isNullOrBlank()) latestRecordCount + 1 else latestRecordCount
                markCloudBackupSuccess("${item.name} schedule backed up to cloud", expected)
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Failed to back up medication.")
                _statusMessage.value = "Failed to save medication."
            }
        }
    }

    fun refillMedication(med: MedicationItem, addedPills: Int) {
        val key = masterKeyFlow.value ?: return
        if (med.id.isBlank() || addedPills <= 0) return
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Updating ${med.name} pill count...")
            val updatedCount = (med.remainingPills + addedPills).coerceAtMost(9999)
            val updatedMed = med.copy(remainingPills = updatedCount)
            val encrypted = withContext(Dispatchers.Default) {
                crypto.encryptText(updatedMed.toJson(), key)
            }
            val res = repository.upsertHealthRecord(
                userId = currentUserId,
                recordId = med.id,
                recordType = RecordType.MEDICATION,
                dateKey = med.startDateIso,
                encryptedPayload = encrypted
            )
            if (res.isSuccess) {
                if (!updatedMed.isLowStock) {
                    coordinator.clearLowStockNotification(med.id)
                } else {
                    coordinator.notifyLowStock(updatedMed)
                }
                markCloudBackupSuccess("${med.name} refilled to $updatedCount pills", latestRecordCount)
                _statusMessage.value = "${med.name} refilled (+$addedPills). $updatedCount pills remaining."
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Could not update pill count.")
                _statusMessage.value = "Failed to refill medication."
            }
        }
    }

    fun deleteRecord(recordId: String) {
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Updating cloud backup...")
            val res = repository.deleteHealthRecord(currentUserId, recordId)
            if (res.isSuccess) {
                coordinator.clearLowStockNotification(recordId)
                markCloudBackupSuccess("Cloud backup updated", (latestRecordCount - 1).coerceAtLeast(0))
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Could not update cloud backup.")
                _statusMessage.value = "Could not delete record. Please try again."
            }
        }
    }

    fun logMedicationDose(med: MedicationItem, dateIso: String, status: MedLogStatus) {
        val key = masterKeyFlow.value ?: return
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Backing up dose log for ${med.name}...")
            val timeLabel = formatTime12Hour(med.hour, med.minute)
            val log = MedicationLog(
                id = "",
                medicationId = med.id,
                medicationName = med.name,
                dosage = med.dosage,
                dateIso = dateIso,
                scheduledTimeLabel = timeLabel,
                status = status,
                loggedAtMillis = System.currentTimeMillis()
            )
            val encryptedLog = withContext(Dispatchers.Default) {
                crypto.encryptText(log.toJson(), key)
            }
            val res = repository.upsertHealthRecord(
                userId = currentUserId,
                recordId = null,
                recordType = RecordType.MED_LOG,
                dateKey = dateIso,
                encryptedPayload = encryptedLog
            )
            if (res.isSuccess) {
                var backupSummary = "${med.name} (${status.label}) backed up to cloud"
                if (status == MedLogStatus.TAKEN && med.id.isNotBlank()) {
                    val updatedRemaining = (med.remainingPills - med.pillsPerDose).coerceAtLeast(0)
                    val updatedMed = med.copy(remainingPills = updatedRemaining)
                    val encryptedMed = withContext(Dispatchers.Default) {
                        crypto.encryptText(updatedMed.toJson(), key)
                    }
                    val stockRes = repository.upsertHealthRecord(
                        userId = currentUserId,
                        recordId = med.id,
                        recordType = RecordType.MEDICATION,
                        dateKey = med.startDateIso,
                        encryptedPayload = encryptedMed
                    )
                    if (stockRes.isSuccess && updatedMed.isLowStock) {
                        coordinator.notifyLowStock(updatedMed)
                        backupSummary = "${med.name} logged · Low stock ($updatedRemaining pills left)"
                        _statusMessage.value = "Low stock reminder: ${med.name} has $updatedRemaining pill(s) left."
                    }
                }
                markCloudBackupSuccess(backupSummary, latestRecordCount + 1)
                if (status == MedLogStatus.MISSED) {
                    val alertPhones = latestDashboardData?.ownedCaregivers
                        ?.filter { it.autoSmsOnMissed && it.caregiverPhone.isNotBlank() }
                        ?.map { it.caregiverPhone.trim() }
                        .orEmpty()
                    if (alertPhones.isNotEmpty()) {
                        _missedDoseSmsEvent.value = MissedDoseSmsEvent(
                            phones = alertPhones,
                            medName = med.name,
                            dosage = med.dosage,
                            dateIso = dateIso,
                            timeLabel = timeLabel
                        )
                    }
                }
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Failed to back up medication log.")
                _statusMessage.value = "Failed to save medication log."
            }
        }
    }

    fun testRingAlert(med: MedicationItem?) {
        coordinator.launchTestRingAlert(
            medName = med?.name ?: "Morning Blood Pressure Pill",
            dosage = med?.dosage ?: "1 Tablet · 5 mg",
            timeLabel = med?.let { formatTime12Hour(it.hour, it.minute) } ?: "8:00 AM"
        )
    }

    fun saveDoctorNote(
        existingId: String?,
        doctorName: String,
        specialty: String,
        visitDateIso: String,
        summary: String,
        instructions: String
    ) {
        val key = masterKeyFlow.value ?: return
        if (doctorName.isBlank() || summary.isBlank()) {
            _statusMessage.value = "Please enter doctor name and visit notes."
            return
        }
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Encrypting & backing up doctor note...")
            val note = DoctorNote(
                id = existingId.orEmpty(),
                doctorName = doctorName.trim(),
                specialty = specialty.trim(),
                visitDateIso = visitDateIso.trim(),
                summary = summary.trim(),
                instructions = instructions.trim()
            )
            val encrypted = crypto.encryptText(note.toJson(), key)
            val res = repository.upsertHealthRecord(
                userId = currentUserId,
                recordId = existingId,
                recordType = RecordType.DOCTOR_NOTE,
                dateKey = visitDateIso.trim(),
                encryptedPayload = encrypted
            )
            if (res.isSuccess) {
                val expected = if (existingId.isNullOrBlank()) latestRecordCount + 1 else latestRecordCount
                markCloudBackupSuccess("Doctor note backed up safely", expected)
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Failed to back up doctor note.")
                _statusMessage.value = "Failed to save note."
            }
        }
    }

    fun saveSosContact(
        existingId: String?,
        name: String,
        relationship: String,
        phoneNumber: String,
        primaryContact: Boolean
    ) {
        val key = masterKeyFlow.value ?: return
        if (name.isBlank() || phoneNumber.isBlank()) {
            _statusMessage.value = "Please enter family member name and phone number."
            return
        }
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Backing up emergency contact...")
            val contact = SosContact(
                id = existingId.orEmpty(),
                name = name.trim(),
                relationship = relationship.trim(),
                phoneNumber = phoneNumber.trim(),
                primaryContact = primaryContact
            )
            val encrypted = crypto.encryptText(contact.toJson(), key)
            val res = repository.upsertHealthRecord(
                userId = currentUserId,
                recordId = existingId,
                recordType = RecordType.SOS_CONTACT,
                dateKey = "",
                encryptedPayload = encrypted
            )
            if (res.isSuccess) {
                val expected = if (existingId.isNullOrBlank()) latestRecordCount + 1 else latestRecordCount
                markCloudBackupSuccess("SOS contact backed up to cloud", expected)
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Failed to back up SOS contact.")
                _statusMessage.value = "Failed to save contact."
            }
        }
    }

    fun saveAppointment(
        existingId: String?,
        doctorName: String,
        clinic: String,
        dateIso: String,
        hour: Int,
        minute: Int,
        purpose: String,
        alertEnabled: Boolean
    ) {
        val key = masterKeyFlow.value ?: return
        if (doctorName.isBlank() || dateIso.isBlank()) {
            _statusMessage.value = "Please enter doctor name and appointment date."
            return
        }
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Backing up doctor appointment...")
            val appt = DoctorAppointment(
                id = existingId.orEmpty(),
                doctorName = doctorName.trim(),
                clinic = clinic.trim(),
                dateIso = dateIso.trim(),
                hour = hour.coerceIn(0, 23),
                minute = minute.coerceIn(0, 59),
                purpose = purpose.trim(),
                alertEnabled = alertEnabled
            )
            val encrypted = crypto.encryptText(appt.toJson(), key)
            val res = repository.upsertHealthRecord(
                userId = currentUserId,
                recordId = existingId,
                recordType = RecordType.APPOINTMENT,
                dateKey = dateIso.trim(),
                encryptedPayload = encrypted
            )
            if (res.isSuccess) {
                val expected = if (existingId.isNullOrBlank()) latestRecordCount + 1 else latestRecordCount
                markCloudBackupSuccess("Doctor appointment backed up to cloud", expected)
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Failed to back up appointment.")
                _statusMessage.value = "Failed to save appointment."
            }
        }
    }

    suspend fun preparePickedReport(uri: Uri): ImportedReportFile? = coordinator.importReportUri(uri)

    fun saveLabReport(
        title: String,
        labName: String,
        reportDateIso: String,
        notes: String,
        importedFile: ImportedReportFile?
    ) {
        val key = masterKeyFlow.value ?: return
        if (title.isBlank()) {
            _statusMessage.value = "Please enter a report title."
            return
        }
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Encrypting & backing up lab report...")
            val report = LabReport(
                id = "",
                title = title.trim(),
                labName = labName.trim(),
                reportDateIso = reportDateIso.trim(),
                notes = notes.trim(),
                mimeType = importedFile?.mimeType ?: "text/plain",
                localFileName = importedFile?.localFileName ?: "",
                thumbnailBase64 = importedFile?.thumbnailBase64 ?: ""
            )
            val encrypted = crypto.encryptText(report.toJson(), key)
            val res = repository.upsertHealthRecord(
                userId = currentUserId,
                recordId = null,
                recordType = RecordType.LAB_REPORT,
                dateKey = reportDateIso.trim(),
                encryptedPayload = encrypted
            )
            if (res.isSuccess) {
                markCloudBackupSuccess("Lab report encrypted & backed up", latestRecordCount + 1)
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Failed to back up lab report.")
                _statusMessage.value = "Failed to upload report."
            }
        }
    }

    fun saveCycleEntry(
        existingId: String?,
        dateIso: String,
        flow: FlowIntensity,
        symptoms: List<String>,
        notes: String
    ) {
        val key = masterKeyFlow.value ?: return
        viewModelScope.launch {
            _cloudSyncStatus.value = CloudSyncStatus.Syncing("Backing up cycle entry...")
            val entry = CycleEntry(
                id = existingId.orEmpty(),
                dateIso = dateIso,
                flow = flow,
                symptoms = symptoms,
                notes = notes.trim()
            )
            val encrypted = crypto.encryptText(entry.toJson(), key)
            val res = repository.upsertHealthRecord(
                userId = currentUserId,
                recordId = existingId,
                recordType = RecordType.CYCLE_ENTRY,
                dateKey = dateIso,
                encryptedPayload = encrypted
            )
            if (res.isSuccess) {
                val expected = if (existingId.isNullOrBlank()) latestRecordCount + 1 else latestRecordCount
                markCloudBackupSuccess("Wellness entry backed up safely", expected)
            } else {
                _cloudSyncStatus.value = CloudSyncStatus.Error("Failed to back up cycle entry.")
                _statusMessage.value = "Failed to save entry."
            }
        }
    }

    fun addCaregiverShare(
        caregiverName: String,
        caregiverEmail: String,
        caregiverPhone: String,
        autoSmsOnMissed: Boolean
    ) {
        if (caregiverName.isBlank() || caregiverEmail.isBlank()) {
            _statusMessage.value = "Please enter caregiver name and Google email."
            return
        }
        viewModelScope.launch {
            val ownerName = currentUserDisplayName.ifBlank {
                currentUserEmail.substringBefore('@').ifBlank { "Family Member" }
            }
            val data = latestDashboardData
            val historyLines = buildHistorySummaryLines(data?.medicationLogs.orEmpty())
            val apptLines = buildAppointmentSummaryLines(data?.appointments.orEmpty())
            val res = repository.createCaregiverShare(
                userId = currentUserId,
                ownerName = ownerName,
                caregiverEmail = caregiverEmail,
                caregiverName = caregiverName,
                caregiverPhone = caregiverPhone,
                autoSmsOnMissed = autoSmsOnMissed,
                recentHistory = historyLines,
                upcomingAppointments = apptLines
            )
            _statusMessage.value = if (res.isSuccess) {
                "Authorized caregiver $caregiverName added."
            } else {
                "Could not add caregiver. Check email format."
            }
        }
    }

    fun toggleCaregiverMissedSms(share: CaregiverShareDoc, enabled: Boolean) {
        viewModelScope.launch {
            val res = repository.updateCaregiverShareSettings(
                shareId = share.id,
                caregiverName = share.caregiverName,
                caregiverPhone = share.caregiverPhone,
                autoSmsOnMissed = enabled
            )
            if (res.isSuccess) {
                _statusMessage.value = if (enabled) {
                    "Missed-dose SMS alert enabled for ${share.caregiverName}."
                } else {
                    "Missed-dose SMS alert turned off for ${share.caregiverName}."
                }
            }
        }
    }

    fun deleteCaregiverShare(shareId: String) {
        viewModelScope.launch {
            val res = repository.deleteCaregiverShare(shareId)
            if (res.isSuccess) {
                _statusMessage.value = "Caregiver access removed."
            }
        }
    }

    private companion object {
        const val TAG = "CareViewModel"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
