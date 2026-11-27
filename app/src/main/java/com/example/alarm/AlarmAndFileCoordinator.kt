package com.example.alarm

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.model.DoctorAppointment
import com.example.model.MedicationItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

data class ImportedReportFile(
    val localFileName: String,
    val mimeType: String,
    val thumbnailBase64: String,
    val suggestedTitle: String
)

class AlarmAndFileCoordinator(private val appContext: Context) {

    @Volatile
    private var lastMedSyncSignature: String = ""

    @Volatile
    private var lastApptSyncSignature: String = ""

    fun syncMedications(medications: List<MedicationItem>) {
        val sig = medications.filter { it.alarmEnabled }
            .joinToString("|") { "${it.id}:${it.hour}:${it.minute}:${it.name}:${it.dosage}" }
        if (sig == lastMedSyncSignature) return
        lastMedSyncSignature = sig
        MedicationAlarmScheduler.syncMedicationAlarms(appContext, medications)
    }

    fun syncAppointments(appointments: List<DoctorAppointment>) {
        val sig = appointments.filter { it.alertEnabled }
            .joinToString("|") { "${it.id}:${it.dateIso}:${it.hour}:${it.minute}:${it.doctorName}" }
        if (sig == lastApptSyncSignature) return
        lastApptSyncSignature = sig
        MedicationAlarmScheduler.syncAppointmentAlerts(appContext, appointments)
    }

    fun scheduleDailyRegimen(hour: Int, minute: Int) {
        MedicationAlarmScheduler.scheduleDailyRegimenNotification(appContext, hour, minute)
    }

    fun notifyLowStock(med: MedicationItem) {
        if (med.isLowStock) {
            MedicationAlarmScheduler.showGentleLowStockNotification(
                context = appContext,
                medId = med.id.ifBlank { med.name },
                medName = med.name,
                remainingPills = med.remainingPills,
                dosesLeft = med.estimatedDosesLeft
            )
        }
    }

    fun clearLowStockNotification(medId: String) {
        MedicationAlarmScheduler.cancelLowStockNotification(appContext, medId)
    }

    fun launchTestRingAlert(medName: String, dosage: String, timeLabel: String) {
        val intent = Intent(appContext, MedicationRingActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MedicationAlarmScheduler.EXTRA_MED_NAME, medName)
            putExtra(MedicationAlarmScheduler.EXTRA_MED_DOSAGE, dosage)
            putExtra(MedicationAlarmScheduler.EXTRA_MED_TIME, timeLabel)
            putExtra(MedicationAlarmScheduler.EXTRA_REQUEST_CODE, 7777)
        }
        appContext.startActivity(intent)
    }

    suspend fun importReportUri(uri: Uri): ImportedReportFile? = withContext(Dispatchers.IO) {
        try {
            val resolver = appContext.contentResolver
            val mimeType = resolver.getType(uri) ?: "application/octet-stream"
            var displayName = "Medical_Report"
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        displayName = cursor.getString(idx) ?: displayName
                    }
                }
            }

            val reportsDir = File(appContext.filesDir, "reports").apply { mkdirs() }
            val safeExt = when {
                mimeType.contains("pdf") -> "pdf"
                mimeType.contains("png") -> "png"
                else -> "jpg"
            }
            val fileName = "rep_${UUID.randomUUID().toString().take(12)}.$safeExt"
            val destFile = File(reportsDir, fileName)
            resolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            val thumbBase64 = if (mimeType.startsWith("image/")) {
                createCompactThumbnailBase64(destFile)
            } else {
                ""
            }

            val title = displayName.substringBeforeLast('.').ifBlank { "Lab Report" }
            ImportedReportFile(
                localFileName = fileName,
                mimeType = mimeType,
                thumbnailBase64 = thumbBase64,
                suggestedTitle = title
            )
        } catch (_: Exception) {
            null
        }
    }

    fun getReportFile(localFileName: String): File? {
        if (localFileName.isBlank() || localFileName.contains("..") || localFileName.contains("/")) return null
        val file = File(File(appContext.filesDir, "reports"), localFileName)
        return if (file.exists()) file else null
    }

    private fun createCompactThumbnailBase64(file: File): String {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            var sample = 1
            while (boundsOpts.outWidth / sample > 480 || boundsOpts.outHeight / sample > 480) {
                sample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return ""
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 68, out)
            bmp.recycle()
            val bytes = out.toByteArray()
            if (bytes.size > 48_000) "" else Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Exception) {
            ""
        }
    }
}
