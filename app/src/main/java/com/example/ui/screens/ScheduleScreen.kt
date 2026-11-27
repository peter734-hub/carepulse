package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.CareTab
import com.example.model.DayInterval
import com.example.model.HealthStreakStats
import com.example.model.MedLogStatus
import com.example.model.MedicationItem
import com.example.model.MedicationLog
import com.example.ui.components.HealthStreakCard
import com.example.ui.theme.CareIcons
import com.example.ui.theme.StatusMissedAmber
import com.example.ui.theme.StatusMissedBg
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingBlue
import com.example.ui.theme.StatusTakenBg
import com.example.ui.theme.StatusTakenGreen
import com.example.ui.theme.paletteForTab
import com.example.util.CareDate
import com.example.util.formatTime12Hour

@Composable
fun ScheduleScreen(
    displayedMonth: CareDate,
    selectedDate: CareDate,
    streakStats: HealthStreakStats,
    medications: List<MedicationItem>,
    logs: List<MedicationLog>,
    onShiftMonth: (Int) -> Unit,
    onSelectDate: (CareDate) -> Unit,
    onSaveMedication: (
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
        remainingPills: Int,
        pillsPerDose: Int,
        lowStockThreshold: Int
    ) -> Unit,
    onRefillMedication: (MedicationItem, Int) -> Unit,
    onDeleteMedication: (String) -> Unit,
    onLogDose: (MedicationItem, String, MedLogStatus) -> Unit,
    onTestRingAlert: (MedicationItem?) -> Unit
) {
    val palette = paletteForTab(CareTab.SCHEDULE)
    var editingMed by remember { mutableStateOf<MedicationItem?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var refillTargetMed by remember { mutableStateOf<MedicationItem?>(null) }

    val selectedIso = selectedDate.toIso()
    val activeMedsForDay = remember(medications, selectedIso) {
        medications.filter { med ->
            (med.startDateIso.isBlank() || selectedIso >= med.startDateIso) &&
                (med.endDateIso.isBlank() || selectedIso <= med.endDateIso)
        }
    }
    val lowStockMeds = remember(medications) {
        medications.filter { it.isLowStock }
    }
    val logsForDayByMed = remember(logs, selectedIso) {
        val map = HashMap<String, MedicationLog>()
        for (log in logs) {
            if (log.dateIso == selectedIso && !map.containsKey(log.medicationId)) {
                map[log.medicationId] = log
            }
        }
        map
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Monthly Pill Timetable",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = "Tap any day to see intervals and ring alerts",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        editingMed = null
                        showAddDialog = true
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("add_medication_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Pill", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Gentle Low Stock Refill Banner when any medicine needs a refill
        if (lowStockMeds.isNotEmpty()) {
            item(key = "low_stock_banner", contentType = "low_stock_banner") {
                LowStockRefillBanner(
                    lowStockMeds = lowStockMeds,
                    onQuickRefill = { med -> onRefillMedication(med, 30) },
                    onOpenRefillDialog = { med -> refillTargetMed = med }
                )
            }
        }

        // Health Streak Progress Ring & Celebratory Card
        item(key = "health_streak", contentType = "health_streak") {
            HealthStreakCard(stats = streakStats)
        }

        // Full-Month Calendar Card
        item(key = "calendar", contentType = "calendar") {
            MonthlyTimetableCalendar(
                displayedMonth = displayedMonth,
                selectedDate = selectedDate,
                medications = medications,
                logs = logs,
                accentColor = palette.accent,
                softContainer = palette.softContainer,
                onShiftMonth = onShiftMonth,
                onSelectDate = onSelectDate
            )
        }

        // Test Ringing Alert Banner
        item(key = "day_summary", contentType = "day_summary") {
            Card(
                colors = CardDefaults.cardColors(containerColor = palette.softContainer),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Day: ${selectedDate.toDisplayDate()}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${activeMedsForDay.size} scheduled medication(s)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = { onTestRingAlert(activeMedsForDay.firstOrNull()) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("test_ring_alert_button")
                    ) {
                        Icon(
                            imageVector = CareIcons.NotificationsActive,
                            contentDescription = "Test ringing alarm",
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Test Ring", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        if (activeMedsForDay.isEmpty()) {
            item(key = "empty_day", contentType = "empty_day") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = palette.card),
                    shape = RoundedCornerShape(22.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = CareIcons.Medication,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(52.dp)
                        )
                        Text(
                            text = "No pills scheduled for ${selectedDate.toShortDate()}",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Tap 'Add Pill' above to set your morning, afternoon, evening, or bedtime schedule with automatic ringing reminders.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            DayInterval.entries.forEach { interval ->
                val medsInInterval = activeMedsForDay.filter { it.interval == interval }
                if (medsInInterval.isNotEmpty()) {
                    item(key = "header_${interval.name}", contentType = "interval_header") {
                        Text(
                            text = "${interval.label} Doses",
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.accent,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .semantics { heading() }
                        )
                    }
                    items(
                        items = medsInInterval,
                        key = { it.id },
                        contentType = { "medication_card" }
                    ) { med ->
                        val latestLog = logsForDayByMed[med.id]
                        MedicationScheduleCard(
                            med = med,
                            loggedStatus = latestLog?.status,
                            accentColor = palette.accent,
                            softAccent = palette.softContainer,
                            onMarkTaken = { onLogDose(med, selectedIso, MedLogStatus.TAKEN) },
                            onMarkMissed = { onLogDose(med, selectedIso, MedLogStatus.MISSED) },
                            onMarkSkipped = { onLogDose(med, selectedIso, MedLogStatus.SKIPPED) },
                            onRefill = { refillTargetMed = med },
                            onEdit = {
                                editingMed = med
                                showAddDialog = true
                            },
                            onDelete = { onDeleteMedication(med.id) }
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        MedicationEditDialog(
            initial = editingMed,
            defaultDate = selectedDate,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, dosage, instr, interval, hour, minute, alarm, startIso, endIso, remaining, perDose, threshold ->
                onSaveMedication(
                    editingMed?.id,
                    name,
                    dosage,
                    instr,
                    interval,
                    hour,
                    minute,
                    alarm,
                    startIso,
                    endIso,
                    remaining,
                    perDose,
                    threshold
                )
                showAddDialog = false
            }
        )
    }

    refillTargetMed?.let { medToRefill ->
        RefillMedicationDialog(
            med = medToRefill,
            onDismiss = { refillTargetMed = null },
            onConfirmRefill = { addedPills ->
                onRefillMedication(medToRefill, addedPills)
                refillTargetMed = null
            }
        )
    }
}

@Composable
private fun LowStockRefillBanner(
    lowStockMeds: List<MedicationItem>,
    onQuickRefill: (MedicationItem) -> Unit,
    onOpenRefillDialog: (MedicationItem) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = StatusMissedBg),
        border = BorderStroke(1.5.dp, StatusMissedAmber.copy(alpha = 0.45f)),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("low_stock_banner")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Warning,
                    contentDescription = "Low pill stock warning",
                    tint = StatusMissedAmber,
                    modifier = Modifier.size(26.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Gentle Refill Reminder",
                        style = MaterialTheme.typography.titleMedium,
                        color = StatusMissedAmber,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${lowStockMeds.size} medication(s) running low based on your schedule",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            lowStockMeds.forEach { med ->
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpenRefillDialog(med) }
                        ) {
                            Text(
                                text = med.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${med.remainingPills} pill(s) left (~${med.estimatedDosesLeft} doses)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = StatusMissedAmber
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { onQuickRefill(med) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StatusMissedAmber),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("quick_refill_${med.id}")
                        ) {
                            Text("+30 Refill", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyTimetableCalendar(
    displayedMonth: CareDate,
    selectedDate: CareDate,
    medications: List<MedicationItem>,
    logs: List<MedicationLog>,
    accentColor: Color,
    softContainer: Color,
    onShiftMonth: (Int) -> Unit,
    onSelectDate: (CareDate) -> Unit
) {
    val today = remember { CareDate.today() }
    val daysInMonth = displayedMonth.daysInMonth()
    val offset = displayedMonth.firstDayOfWeekOffset()
    val totalCells = offset + daysInMonth
    val rows = (totalCells + 6) / 7
    val weekdayLabels = remember { listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa") }

    // Precompute O(1) dot colors & scheduled counts once per month/schedule/log change
    val monthDayMeta = remember(displayedMonth, medications, logs) {
        val monthKey = displayedMonth.toMonthKey()
        val logsByIso = logs.asSequence()
            .filter { it.dateIso.startsWith(monthKey) }
            .groupBy { it.dateIso }

        val map = HashMap<Int, Pair<Int, Color?>>(daysInMonth)
        for (dayNum in 1..daysInMonth) {
            val cellIso = CareDate(displayedMonth.year, displayedMonth.month, dayNum).toIso()
            val scheduledCount = medications.count { med ->
                (med.startDateIso.isBlank() || cellIso >= med.startDateIso) &&
                    (med.endDateIso.isBlank() || cellIso <= med.endDateIso)
            }
            val dayLogs = logsByIso[cellIso].orEmpty()
            var takenCount = 0
            var missedOrSkippedCount = 0
            for (log in dayLogs) {
                when (log.status) {
                    MedLogStatus.TAKEN -> takenCount++
                    MedLogStatus.MISSED, MedLogStatus.SKIPPED -> missedOrSkippedCount++
                }
            }
            val dotColor = when {
                scheduledCount == 0 -> null
                takenCount >= scheduledCount -> StatusTakenGreen
                missedOrSkippedCount > 0 -> StatusMissedAmber
                else -> StatusPendingBlue
            }
            map[dayNum] = scheduledCount to dotColor
        }
        map
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onShiftMonth(-1) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("calendar_prev_month")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "Previous month",
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = displayedMonth.toMonthTitle(),
                    style = MaterialTheme.typography.titleLarge,
                    color = accentColor
                )
                IconButton(
                    onClick = { onShiftMonth(1) },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("calendar_next_month")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Next month",
                        modifier = Modifier.size(30.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayLabels.forEach { dayName ->
                    Text(
                        text = dayName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            for (r in 0 until rows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (c in 0 until 7) {
                        val cellIndex = r * 7 + c
                        val dayNum = cellIndex - offset + 1
                        if (dayNum < 1 || dayNum > daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val cellDate = CareDate(displayedMonth.year, displayedMonth.month, dayNum)
                            val isSelected = cellDate == selectedDate
                            val isToday = cellDate == today
                            val (scheduledCount, dotColor) = monthDayMeta[dayNum] ?: (0 to null)

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        when {
                                            isSelected -> accentColor
                                            isToday -> softContainer
                                            else -> Color.Transparent
                                        }
                                    )
                                    .then(
                                        if (isToday && !isSelected) {
                                            Modifier.border(1.5.dp, accentColor, RoundedCornerShape(14.dp))
                                        } else Modifier
                                    )
                                    .clickable { onSelectDate(cellDate) }
                                    .semantics {
                                        contentDescription = "Day $dayNum ${displayedMonth.toMonthTitle()}, $scheduledCount medications"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (dotColor != null) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(
                                                    if (isSelected) Color.White else dotColor,
                                                    CircleShape
                                                )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MedicationScheduleCard(
    med: MedicationItem,
    loggedStatus: MedLogStatus?,
    accentColor: Color,
    softAccent: Color,
    onMarkTaken: () -> Unit,
    onMarkMissed: () -> Unit,
    onMarkSkipped: () -> Unit,
    onRefill: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("medication_card_${med.id}")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            color = softAccent,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = CareIcons.Alarm,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = formatTime12Hour(med.hour, med.minute),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = accentColor
                                )
                            }
                        }
                        if (med.alarmEnabled) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Ring On",
                                style = MaterialTheme.typography.labelMedium,
                                color = StatusTakenGreen
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = med.name,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = med.dosage,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (med.instructions.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = med.instructions,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit ${med.name}")
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete ${med.name}")
                    }
                }
            }

            // Remaining Pill Stock & Quick Refill Row
            Surface(
                color = if (med.isLowStock) StatusMissedBg else softAccent.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = CareIcons.Inventory,
                            contentDescription = null,
                            tint = if (med.isLowStock) StatusMissedAmber else accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (med.isLowStock) {
                                "Low Stock: ${med.remainingPills} left (~${med.estimatedDosesLeft} doses)"
                            } else {
                                "${med.remainingPills} pills left · ~${med.estimatedDosesLeft} doses"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = if (med.isLowStock) StatusMissedAmber else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onRefill,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("card_refill_button_${med.id}")
                    ) {
                        Text(
                            text = "Refill",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (med.isLowStock) StatusMissedAmber else accentColor
                        )
                    }
                }
            }

            if (loggedStatus != null) {
                val (bg, fg, label) = when (loggedStatus) {
                    MedLogStatus.TAKEN -> Triple(StatusTakenBg, StatusTakenGreen, "Taken today")
                    MedLogStatus.MISSED -> Triple(StatusMissedBg, StatusMissedAmber, "Missed today")
                    MedLogStatus.SKIPPED -> Triple(StatusMissedBg, StatusMissedAmber, "Skipped today")
                }
                Surface(
                    color = bg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (loggedStatus == MedLogStatus.TAKEN) Icons.Filled.Check else Icons.Filled.Close,
                            contentDescription = null,
                            tint = fg
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            color = fg
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onMarkTaken,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = StatusTakenGreen),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(54.dp)
                            .testTag("take_med_button_${med.id}")
                    ) {
                        Icon(Icons.Filled.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Taken", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onMarkMissed,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusMissedAmber),
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .testTag("miss_med_button_${med.id}")
                    ) {
                        Text("Missed", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onMarkSkipped,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(54.dp)
                            .testTag("skip_med_button_${med.id}")
                    ) {
                        Text("Skip", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun RefillMedicationDialog(
    med: MedicationItem,
    onDismiss: () -> Unit,
    onConfirmRefill: (Int) -> Unit
) {
    var addedPillsText by remember { mutableStateOf("30") }
    val parsedPills = addedPillsText.toIntOrNull()?.coerceIn(1, 999) ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Refill ${med.name}",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Current stock: ${med.remainingPills} pill(s) (${med.pillsPerDose} pill per dose).",
                    style = MaterialTheme.typography.bodyLarge
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(15, 30, 60).forEach { preset ->
                        FilterChip(
                            selected = parsedPills == preset,
                            onClick = { addedPillsText = preset.toString() },
                            label = { Text("+$preset") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = addedPillsText,
                    onValueChange = { input ->
                        if (input.length <= 3 && input.all(Char::isDigit)) {
                            addedPillsText = input
                        }
                    },
                    label = { Text("Pills Added to Supply") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("refill_pills_input")
                )
                if (parsedPills > 0) {
                    Text(
                        text = "New total after refill: ${med.remainingPills + parsedPills} pills",
                        style = MaterialTheme.typography.titleSmall,
                        color = StatusTakenGreen
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (parsedPills > 0) onConfirmRefill(parsedPills) },
                enabled = parsedPills > 0,
                modifier = Modifier.testTag("confirm_refill_button")
            ) {
                Text("Add Pills", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun MedicationEditDialog(
    initial: MedicationItem?,
    defaultDate: CareDate,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        dosage: String,
        instructions: String,
        interval: DayInterval,
        hour: Int,
        minute: Int,
        alarmEnabled: Boolean,
        startDateIso: String,
        endDateIso: String,
        remainingPills: Int,
        pillsPerDose: Int,
        lowStockThreshold: Int
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var dosage by remember { mutableStateOf(initial?.dosage ?: "") }
    var instructions by remember { mutableStateOf(initial?.instructions ?: "") }
    var interval by remember { mutableStateOf(initial?.interval ?: DayInterval.MORNING) }
    var hour by remember { mutableIntStateOf(initial?.hour ?: interval.defaultHour) }
    var minute by remember { mutableIntStateOf(initial?.minute ?: interval.defaultMinute) }
    var alarmEnabled by remember { mutableStateOf(initial?.alarmEnabled ?: true) }
    var remainingPills by remember { mutableIntStateOf(initial?.remainingPills ?: 30) }
    var pillsPerDose by remember { mutableIntStateOf(initial?.pillsPerDose ?: 1) }
    var lowStockThreshold by remember { mutableIntStateOf(initial?.lowStockThreshold ?: 5) }
    val monthStart = CareDate(defaultDate.year, defaultDate.month, 1).toIso()
    val monthEnd = CareDate(defaultDate.year, defaultDate.month, defaultDate.daysInMonth()).toIso()
    var fullMonth by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial == null) "Add Medication" else "Edit Medication",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Medicine Name (e.g. Metformin)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("med_name_input")
                )
                OutlinedTextField(
                    value = dosage,
                    onValueChange = { dosage = it },
                    label = { Text("Dosage (e.g. 1 Tablet · 500 mg)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("med_dosage_input")
                )
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text("Instructions (e.g. After breakfast)") },
                    modifier = Modifier.fillMaxWidth().testTag("med_instructions_input")
                )

                Text("Time Interval", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DayInterval.entries.take(2).forEach { opt ->
                        FilterChip(
                            selected = interval == opt,
                            onClick = {
                                interval = opt
                                if (initial == null) {
                                    hour = opt.defaultHour
                                    minute = opt.defaultMinute
                                }
                            },
                            label = { Text(opt.label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DayInterval.entries.drop(2).forEach { opt ->
                        FilterChip(
                            selected = interval == opt,
                            onClick = {
                                interval = opt
                                if (initial == null) {
                                    hour = opt.defaultHour
                                    minute = opt.defaultMinute
                                }
                            },
                            label = { Text(opt.label) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Senior-friendly simple Hour/Minute stepper
                Surface(
                    color = StatusPendingBg,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Alert Time: ${formatTime12Hour(hour, minute)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = StatusPendingBlue
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = { hour = (hour + 23) % 24 }) { Text("-1 Hr") }
                            OutlinedButton(onClick = { hour = (hour + 1) % 24 }) { Text("+1 Hr") }
                            OutlinedButton(onClick = { minute = (minute + 15) % 60 }) { Text("+15m") }
                        }
                    }
                }

                // Pill Stock & Low-Stock Refill Reminder Steppers
                Surface(
                    color = StatusMissedBg.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Pill Supply: $remainingPills pills",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { remainingPills = (remainingPills - 5).coerceAtLeast(0) },
                                modifier = Modifier.weight(1f)
                            ) { Text("-5") }
                            OutlinedButton(
                                onClick = { remainingPills = (remainingPills + 5).coerceAtMost(999) },
                                modifier = Modifier.weight(1f)
                            ) { Text("+5") }
                            OutlinedButton(
                                onClick = { remainingPills = (remainingPills + 30).coerceAtMost(999) },
                                modifier = Modifier.weight(1f)
                            ) { Text("+30") }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Pills per dose: $pillsPerDose", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { pillsPerDose = (pillsPerDose - 1).coerceAtLeast(1) }) { Text("-") }
                                OutlinedButton(onClick = { pillsPerDose = (pillsPerDose + 1).coerceAtMost(10) }) { Text("+") }
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Low-stock alert at: <= $lowStockThreshold", style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(onClick = { lowStockThreshold = (lowStockThreshold - 1).coerceAtLeast(1) }) { Text("-") }
                                OutlinedButton(onClick = { lowStockThreshold = (lowStockThreshold + 1).coerceAtMost(30) }) { Text("+") }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ring Phone at Dose Time", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = alarmEnabled, onCheckedChange = { alarmEnabled = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Schedule for Full Month", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = fullMonth, onCheckedChange = { fullMonth = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val startIso = if (fullMonth) monthStart else defaultDate.toIso()
                    val endIso = if (fullMonth) monthEnd else defaultDate.toIso()
                    onConfirm(
                        name,
                        dosage,
                        instructions,
                        interval,
                        hour,
                        minute,
                        alarmEnabled,
                        startIso,
                        endIso,
                        remainingPills,
                        pillsPerDose,
                        lowStockThreshold
                    )
                },
                modifier = Modifier.testTag("save_medication_confirm")
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
