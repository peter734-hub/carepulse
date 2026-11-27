package com.example.ui.screens

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.alarm.ImportedReportFile
import com.example.model.CareTab
import com.example.model.DoctorAppointment
import com.example.model.LabReport
import com.example.ui.theme.CareIcons
import com.example.ui.theme.paletteForTab
import com.example.util.CareDate
import com.example.util.formatTime12Hour
import kotlinx.coroutines.launch

@Composable
fun ReportsScreen(
    reports: List<LabReport>,
    appointments: List<DoctorAppointment>,
    onPreparePickedFile: suspend (Uri) -> ImportedReportFile?,
    onSaveReport: (String, String, String, String, ImportedReportFile?) -> Unit,
    onDeleteReport: (String) -> Unit,
    onSaveAppointment: (
        existingId: String?,
        doctorName: String,
        clinic: String,
        dateIso: String,
        hour: Int,
        minute: Int,
        purpose: String,
        alertEnabled: Boolean
    ) -> Unit,
    onDeleteAppointment: (String) -> Unit
) {
    val palette = paletteForTab(CareTab.REPORTS)
    val scope = rememberCoroutineScope()
    val today = remember { CareDate.today() }

    var pendingImportedFile by remember { mutableStateOf<ImportedReportFile?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showAppointmentDialog by remember { mutableStateOf(false) }
    var previewReport by remember { mutableStateOf<LabReport?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = onPreparePickedFile(uri)
                if (imported != null) {
                    pendingImportedFile = imported
                    showReportDialog = true
                }
            }
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val imported = onPreparePickedFile(uri)
                if (imported != null) {
                    pendingImportedFile = imported
                    showReportDialog = true
                }
            }
        }
    }

    val upcomingAppointments = remember(appointments, today) {
        val todayIso = today.toIso()
        appointments.filter { it.dateIso >= todayIso }.sortedBy { it.dateIso }
    }
    val nextAppointment = upcomingAppointments.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Lab Reports & Visits",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Upload lab results and get alerts for your next doctor visit",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Next Doctor Appointment Alert Banner
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = palette.card),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = CareIcons.EventAvailable,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Next Doctor Visit Alert",
                                style = MaterialTheme.typography.titleLarge,
                                color = palette.accent
                            )
                        }
                        Button(
                            onClick = { showAppointmentDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_appointment_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Schedule")
                        }
                    }

                    if (nextAppointment == null) {
                        Surface(
                            color = palette.softContainer,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No upcoming appointment scheduled. Tap 'Schedule' to set a date and get automatic visit reminders.",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    } else {
                        val apptDate = CareDate.parseOrNull(nextAppointment.dateIso)
                        val daysLeft = apptDate?.let { today.daysUntil(it) }
                        val countdownText = when {
                            daysLeft == null -> nextAppointment.dateIso
                            daysLeft == 0 -> "Today!"
                            daysLeft == 1 -> "Tomorrow"
                            else -> "In $daysLeft days"
                        }

                        Surface(
                            color = palette.softContainer,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = countdownText,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = palette.accent
                                    )
                                    if (nextAppointment.alertEnabled) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = CareIcons.NotificationsActive,
                                                contentDescription = "Appointment alert active",
                                                tint = palette.accent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Alert On",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = palette.accent
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = nextAppointment.doctorName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${nextAppointment.dateIso} · ${formatTime12Hour(nextAppointment.hour, nextAppointment.minute)}",
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                if (nextAppointment.clinic.isNotBlank() || nextAppointment.purpose.isNotBlank()) {
                                    Text(
                                        text = listOf(nextAppointment.clinic, nextAppointment.purpose)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" · "),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (appointments.isNotEmpty()) {
                        appointments.forEach { appt ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DateRange,
                                        contentDescription = null,
                                        tint = palette.accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "${appt.dateIso} · ${appt.doctorName}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteAppointment(appt.id) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete appointment")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Upload Lab Results & Reports Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Upload Lab Results & Medical Reports",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "Choose a clear photo of your lab sheet or pick a PDF document. Stored encrypted.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("pick_report_photo_button")
                        ) {
                            Icon(CareIcons.PhotoLibrary, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Photo", style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = {
                                documentPicker.launch(arrayOf("application/pdf", "image/*"))
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .testTag("pick_report_doc_button")
                        ) {
                            Icon(CareIcons.UploadFile, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("PDF / File", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        if (reports.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = CareIcons.Science,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "No lab reports uploaded yet",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Tap 'Photo' or 'PDF / File' above to save blood tests, ECGs, or X-rays safely.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(
                items = reports,
                key = { it.id },
                contentType = { "lab_report_card" }
            ) { report ->
                LabReportCard(
                    report = report,
                    accent = palette.accent,
                    softAccent = palette.softContainer,
                    onClick = { previewReport = report },
                    onDelete = { onDeleteReport(report.id) }
                )
            }
        }
    }

    if (showReportDialog) {
        SaveReportDialog(
            importedFile = pendingImportedFile,
            onDismiss = {
                showReportDialog = false
                pendingImportedFile = null
            },
            onConfirm = { title, labName, dateIso, notes ->
                onSaveReport(title, labName, dateIso, notes, pendingImportedFile)
                showReportDialog = false
                pendingImportedFile = null
            }
        )
    }

    if (showAppointmentDialog) {
        AddAppointmentDialog(
            onDismiss = { showAppointmentDialog = false },
            onConfirm = { doc, clinic, dateIso, hour, minute, purpose, alert ->
                onSaveAppointment(null, doc, clinic, dateIso, hour, minute, purpose, alert)
                showAppointmentDialog = false
            }
        )
    }

    previewReport?.let { rep ->
        ReportPreviewDialog(
            report = rep,
            onDismiss = { previewReport = null }
        )
    }
}

@Composable
private fun LabReportCard(
    report: LabReport,
    accent: Color,
    softAccent: Color,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    val thumbBitmap = remember(report.thumbnailBase64) {
        if (report.thumbnailBase64.isNotBlank()) {
            try {
                val bytes = Base64.decode(report.thumbnailBase64, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        } else null
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (thumbBitmap != null) {
                Image(
                    bitmap = thumbBitmap,
                    contentDescription = "${report.title} thumbnail",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .background(softAccent, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = CareIcons.Description,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(text = report.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = listOf(report.labName, report.reportDateIso).filter { it.isNotBlank() }.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (report.notes.isNotBlank()) {
                    Text(
                        text = report.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete report")
            }
        }
    }
}

@Composable
private fun ReportPreviewDialog(
    report: LabReport,
    onDismiss: () -> Unit
) {
    val thumbBitmap = remember(report.thumbnailBase64) {
        if (report.thumbnailBase64.isNotBlank()) {
            try {
                val bytes = Base64.decode(report.thumbnailBase64, Base64.NO_WRAP)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        } else null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(report.title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (thumbBitmap != null) {
                    Image(
                        bitmap = thumbBitmap,
                        contentDescription = report.title,
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
                Text("Date: ${report.reportDateIso}", style = MaterialTheme.typography.bodyLarge)
                if (report.labName.isNotBlank()) {
                    Text("Lab / Clinic: ${report.labName}", style = MaterialTheme.typography.bodyLarge)
                }
                if (report.notes.isNotBlank()) {
                    Text("Notes: ${report.notes}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
private fun SaveReportDialog(
    importedFile: ImportedReportFile?,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String) -> Unit
) {
    var title by remember { mutableStateOf(importedFile?.suggestedTitle ?: "") }
    var labName by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(CareDate.today().toIso()) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Save Medical Report", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Report Title (e.g. Blood Sugar Fasting)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("report_title_input")
                )
                OutlinedTextField(
                    value = labName,
                    onValueChange = { labName = it },
                    label = { Text("Lab or Hospital Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it },
                    label = { Text("Test Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Key Results / Notes") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, labName, dateIso, notes) },
                modifier = Modifier.testTag("save_report_confirm")
            ) {
                Text("Save Report")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun AddAppointmentDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Int, Int, String, Boolean) -> Unit
) {
    var doctorName by remember { mutableStateOf("") }
    var clinic by remember { mutableStateOf("") }
    var dateIso by remember { mutableStateOf(CareDate.today().plusDays(7).toIso()) }
    var hour by remember { mutableIntStateOf(10) }
    var minute by remember { mutableIntStateOf(30) }
    var purpose by remember { mutableStateOf("") }
    var alertEnabled by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Doctor Visit", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = doctorName,
                    onValueChange = { doctorName = it },
                    label = { Text("Doctor Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("appt_doctor_input")
                )
                OutlinedTextField(
                    value = clinic,
                    onValueChange = { clinic = it },
                    label = { Text("Hospital / Clinic") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = { dateIso = it },
                    label = { Text("Visit Date (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Time: ${formatTime12Hour(hour, minute)}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { hour = (hour + 23) % 24 }) { Text("-1 Hr") }
                            OutlinedButton(onClick = { hour = (hour + 1) % 24 }) { Text("+1 Hr") }
                            OutlinedButton(onClick = { minute = (minute + 15) % 60 }) { Text("+15m") }
                        }
                    }
                }
                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = { Text("Reason for Visit (e.g. Lab review)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Send Visit Reminder Alert", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = alertEnabled, onCheckedChange = { alertEnabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(doctorName, clinic, dateIso, hour, minute, purpose, alertEnabled) },
                modifier = Modifier.testTag("save_appt_confirm")
            ) {
                Text("Save Visit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
