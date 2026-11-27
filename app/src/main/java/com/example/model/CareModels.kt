package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class CareTab(val label: String) {
    SCHEDULE("Schedule"),
    HISTORY("History"),
    DOCTOR_NOTES("Doctor Notes"),
    SOS("SOS"),
    REPORTS("Labs & Visits"),
    WOMENS_CARE("Women's Care")
}

enum class SubscriptionPlan(
    val code: String,
    val title: String,
    val priceLabel: String,
    val subtitle: String,
    val prioritySupport: Boolean
) {
    TRIAL_3M(
        code = "TRIAL_3M",
        title = "3-Month Free Trial",
        priceLabel = "₹0 · 3 Months",
        subtitle = "First 10,000 users: full simplified UI, alarms & E2EE sync with no card charges or bank info needed",
        prioritySupport = false
    ),
    MONTHLY_500(
        code = "MONTHLY_500",
        title = "Monthly Care Plan",
        priceLabel = "₹500 / month",
        subtitle = "Simplified senior interface, large adjustable text, pill alarms, E2EE sync & SOS",
        prioritySupport = false
    ),
    ANNUAL_5000(
        code = "ANNUAL_5000",
        title = "Annual Care Plan",
        priceLabel = "₹5,000 / year",
        subtitle = "Save ₹1,000/yr + 24/7 Priority Family & Caregiver Support included",
        prioritySupport = true
    );

    companion object {
        fun fromCode(raw: String): SubscriptionPlan =
            entries.firstOrNull { it.name == raw || it.code == raw } ?: TRIAL_3M
    }
}

enum class FontScaleLevel(val level: Int, val label: String, val multiplier: Float) {
    STANDARD(0, "Standard", 1.0f),
    LARGE(1, "Large", 1.2f),
    EXTRA_LARGE(2, "Extra Large", 1.4f);

    companion object {
        fun fromLevel(level: Int): FontScaleLevel =
            entries.firstOrNull { it.level == level } ?: LARGE
    }
}

enum class RecordType {
    MEDICATION,
    MED_LOG,
    DOCTOR_NOTE,
    SOS_CONTACT,
    APPOINTMENT,
    LAB_REPORT,
    CYCLE_ENTRY;

    companion object {
        fun fromString(raw: String): RecordType? = entries.firstOrNull { it.name == raw }
    }
}

// --- FIRESTORE WIRE MODELS (STRICT CODE-TO-RULES PARITY) ---

@Keep
@IgnoreExtraProperties
data class VaultConfigDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val wrappedKey: String = "",
    val salt: String = "",
    val hasCustomPin: Boolean = false,
    val planType: String = SubscriptionPlan.TRIAL_3M.code,
    val trialStartMillis: Long = 0L,
    val trialEndMillis: Long = 0L,
    val founderSlotNumber: Long = 0L,
    val fontScaleLevel: Long = 1L,
    val biometricEnabled: Boolean = true,
    val dailyReminderHour: Long = 20L,
    val dailyReminderMinute: Long = 30L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TrialProgramDoc(
    @DocumentId val id: String = "",
    val claimedCount: Long = 0L,
    val maxUsers: Long = 10000L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HealthRecordDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val recordType: String = "",
    val dateKey: String = "",
    val encryptedPayload: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// --- CLIENT-SIDE DECRYPTED DOMAIN MODELS ---

enum class DayInterval(val label: String, val defaultHour: Int, val defaultMinute: Int) {
    MORNING("Morning", 8, 0),
    AFTERNOON("Afternoon", 13, 0),
    EVENING("Evening", 18, 0),
    BEDTIME("Bedtime", 21, 30);

    companion object {
        fun fromString(raw: String): DayInterval =
            entries.firstOrNull { it.name == raw } ?: MORNING
    }
}

data class MedicationItem(
    val id: String,
    val name: String,
    val dosage: String,
    val instructions: String,
    val interval: DayInterval,
    val hour: Int,
    val minute: Int,
    val alarmEnabled: Boolean,
    val startDateIso: String,
    val endDateIso: String,
    val remainingPills: Int = 30,
    val pillsPerDose: Int = 1,
    val lowStockThreshold: Int = 5
) {
    val isLowStock: Boolean
        get() = remainingPills <= lowStockThreshold

    val estimatedDosesLeft: Int
        get() = if (pillsPerDose > 0) remainingPills / pillsPerDose else remainingPills

    fun toJson(): String = JSONObject().apply {
        put("name", name)
        put("dosage", dosage)
        put("instructions", instructions)
        put("interval", interval.name)
        put("hour", hour)
        put("minute", minute)
        put("alarmEnabled", alarmEnabled)
        put("startDateIso", startDateIso)
        put("endDateIso", endDateIso)
        put("remainingPills", remainingPills)
        put("pillsPerDose", pillsPerDose)
        put("lowStockThreshold", lowStockThreshold)
    }.toString()

    companion object {
        fun fromJson(id: String, raw: String): MedicationItem? = try {
            val obj = JSONObject(raw)
            MedicationItem(
                id = id,
                name = obj.optString("name", ""),
                dosage = obj.optString("dosage", ""),
                instructions = obj.optString("instructions", ""),
                interval = DayInterval.fromString(obj.optString("interval", "MORNING")),
                hour = obj.optInt("hour", 8).coerceIn(0, 23),
                minute = obj.optInt("minute", 0).coerceIn(0, 59),
                alarmEnabled = obj.optBoolean("alarmEnabled", true),
                startDateIso = obj.optString("startDateIso", ""),
                endDateIso = obj.optString("endDateIso", ""),
                remainingPills = obj.optInt("remainingPills", 30).coerceAtLeast(0),
                pillsPerDose = obj.optInt("pillsPerDose", 1).coerceIn(1, 20),
                lowStockThreshold = obj.optInt("lowStockThreshold", 5).coerceIn(0, 100)
            )
        } catch (_: Exception) {
            null
        }
    }
}

@Keep
@IgnoreExtraProperties
data class CaregiverShareDoc(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val caregiverEmail: String = "",
    val caregiverName: String = "",
    val caregiverPhone: String = "",
    val autoSmsOnMissed: Boolean = false,
    val recentHistory: List<String> = emptyList(),
    val upcomingAppointments: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class HealthStreakStats(
    val consecutiveDays: Int = 0,
    val scheduledToday: Int = 0,
    val takenToday: Int = 0,
    val regimenCompletedToday: Boolean = false
) {
    val todayProgress: Float
        get() = if (scheduledToday <= 0) 0f else (takenToday.toFloat() / scheduledToday.toFloat()).coerceIn(0f, 1f)
}

enum class MedLogStatus(val label: String) {
    TAKEN("Taken"),
    MISSED("Missed"),
    SKIPPED("Skipped");

    companion object {
        fun fromString(raw: String): MedLogStatus =
            entries.firstOrNull { it.name == raw } ?: TAKEN
    }
}

data class MedicationLog(
    val id: String,
    val medicationId: String,
    val medicationName: String,
    val dosage: String,
    val dateIso: String,
    val scheduledTimeLabel: String,
    val status: MedLogStatus,
    val loggedAtMillis: Long
) {
    fun toJson(): String = JSONObject().apply {
        put("medicationId", medicationId)
        put("medicationName", medicationName)
        put("dosage", dosage)
        put("dateIso", dateIso)
        put("scheduledTimeLabel", scheduledTimeLabel)
        put("status", status.name)
        put("loggedAtMillis", loggedAtMillis)
    }.toString()

    companion object {
        fun fromJson(id: String, raw: String): MedicationLog? = try {
            val obj = JSONObject(raw)
            MedicationLog(
                id = id,
                medicationId = obj.optString("medicationId", ""),
                medicationName = obj.optString("medicationName", ""),
                dosage = obj.optString("dosage", ""),
                dateIso = obj.optString("dateIso", ""),
                scheduledTimeLabel = obj.optString("scheduledTimeLabel", ""),
                status = MedLogStatus.fromString(obj.optString("status", "TAKEN")),
                loggedAtMillis = obj.optLong("loggedAtMillis", 0L)
            )
        } catch (_: Exception) {
            null
        }
    }
}

data class DoctorNote(
    val id: String,
    val doctorName: String,
    val specialty: String,
    val visitDateIso: String,
    val summary: String,
    val instructions: String
) {
    fun toJson(): String = JSONObject().apply {
        put("doctorName", doctorName)
        put("specialty", specialty)
        put("visitDateIso", visitDateIso)
        put("summary", summary)
        put("instructions", instructions)
    }.toString()

    companion object {
        fun fromJson(id: String, raw: String): DoctorNote? = try {
            val obj = JSONObject(raw)
            DoctorNote(
                id = id,
                doctorName = obj.optString("doctorName", ""),
                specialty = obj.optString("specialty", ""),
                visitDateIso = obj.optString("visitDateIso", ""),
                summary = obj.optString("summary", ""),
                instructions = obj.optString("instructions", "")
            )
        } catch (_: Exception) {
            null
        }
    }
}

data class SosContact(
    val id: String,
    val name: String,
    val relationship: String,
    val phoneNumber: String,
    val primaryContact: Boolean
) {
    fun toJson(): String = JSONObject().apply {
        put("name", name)
        put("relationship", relationship)
        put("phoneNumber", phoneNumber)
        put("primaryContact", primaryContact)
    }.toString()

    companion object {
        fun fromJson(id: String, raw: String): SosContact? = try {
            val obj = JSONObject(raw)
            SosContact(
                id = id,
                name = obj.optString("name", ""),
                relationship = obj.optString("relationship", ""),
                phoneNumber = obj.optString("phoneNumber", ""),
                primaryContact = obj.optBoolean("primaryContact", false)
            )
        } catch (_: Exception) {
            null
        }
    }
}

data class DoctorAppointment(
    val id: String,
    val doctorName: String,
    val clinic: String,
    val dateIso: String,
    val hour: Int,
    val minute: Int,
    val purpose: String,
    val alertEnabled: Boolean
) {
    fun toJson(): String = JSONObject().apply {
        put("doctorName", doctorName)
        put("clinic", clinic)
        put("dateIso", dateIso)
        put("hour", hour)
        put("minute", minute)
        put("purpose", purpose)
        put("alertEnabled", alertEnabled)
    }.toString()

    companion object {
        fun fromJson(id: String, raw: String): DoctorAppointment? = try {
            val obj = JSONObject(raw)
            DoctorAppointment(
                id = id,
                doctorName = obj.optString("doctorName", ""),
                clinic = obj.optString("clinic", ""),
                dateIso = obj.optString("dateIso", ""),
                hour = obj.optInt("hour", 10).coerceIn(0, 23),
                minute = obj.optInt("minute", 0).coerceIn(0, 59),
                purpose = obj.optString("purpose", ""),
                alertEnabled = obj.optBoolean("alertEnabled", true)
            )
        } catch (_: Exception) {
            null
        }
    }
}

data class LabReport(
    val id: String,
    val title: String,
    val labName: String,
    val reportDateIso: String,
    val notes: String,
    val mimeType: String,
    val localFileName: String,
    val thumbnailBase64: String
) {
    fun toJson(): String = JSONObject().apply {
        put("title", title)
        put("labName", labName)
        put("reportDateIso", reportDateIso)
        put("notes", notes)
        put("mimeType", mimeType)
        put("localFileName", localFileName)
        put("thumbnailBase64", thumbnailBase64)
    }.toString()

    companion object {
        fun fromJson(id: String, raw: String): LabReport? = try {
            val obj = JSONObject(raw)
            LabReport(
                id = id,
                title = obj.optString("title", ""),
                labName = obj.optString("labName", ""),
                reportDateIso = obj.optString("reportDateIso", ""),
                notes = obj.optString("notes", ""),
                mimeType = obj.optString("mimeType", "image/jpeg"),
                localFileName = obj.optString("localFileName", ""),
                thumbnailBase64 = obj.optString("thumbnailBase64", "")
            )
        } catch (_: Exception) {
            null
        }
    }
}

enum class FlowIntensity(val label: String) {
    NONE("None"),
    LIGHT("Light"),
    MEDIUM("Medium"),
    HEAVY("Heavy");

    companion object {
        fun fromString(raw: String): FlowIntensity =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

data class CycleEntry(
    val id: String,
    val dateIso: String,
    val flow: FlowIntensity,
    val symptoms: List<String>,
    val notes: String
) {
    fun toJson(): String = JSONObject().apply {
        put("dateIso", dateIso)
        put("flow", flow.name)
        put("symptoms", JSONArray(symptoms))
        put("notes", notes)
    }.toString()

    companion object {
        fun fromJson(id: String, raw: String): CycleEntry? = try {
            val obj = JSONObject(raw)
            val arr = obj.optJSONArray("symptoms")
            val symptomList = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        add(arr.optString(i, ""))
                    }
                }
            }.filter { it.isNotBlank() }
            CycleEntry(
                id = id,
                dateIso = obj.optString("dateIso", ""),
                flow = FlowIntensity.fromString(obj.optString("flow", "NONE")),
                symptoms = symptomList,
                notes = obj.optString("notes", "")
            )
        } catch (_: Exception) {
            null
        }
    }
}
