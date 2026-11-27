package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.CareTab
import com.example.model.CycleEntry
import com.example.model.FlowIntensity
import com.example.ui.theme.paletteForTab
import com.example.util.CareDate

private val COMMON_SYMPTOMS = listOf(
    "Cramps",
    "Fatigue",
    "Hot Flashes",
    "Headache",
    "Mood Changes",
    "Bloating",
    "Joint Ache",
    "Sleep Disruption"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WomensCareScreen(
    displayedMonth: CareDate,
    selectedDate: CareDate,
    entries: List<CycleEntry>,
    onShiftMonth: (Int) -> Unit,
    onSelectDate: (CareDate) -> Unit,
    onSaveEntry: (
        existingId: String?,
        dateIso: String,
        flow: FlowIntensity,
        symptoms: List<String>,
        notes: String
    ) -> Unit,
    onDeleteEntry: (String) -> Unit
) {
    val palette = paletteForTab(CareTab.WOMENS_CARE)
    val today = remember { CareDate.today() }
    val selectedIso = selectedDate.toIso()
    val existingForDay = remember(entries, selectedIso) {
        entries.firstOrNull { it.dateIso == selectedIso }
    }

    var selectedFlow by remember(selectedIso, existingForDay) {
        mutableStateOf(existingForDay?.flow ?: FlowIntensity.NONE)
    }
    var selectedSymptoms by remember(selectedIso, existingForDay) {
        mutableStateOf(existingForDay?.symptoms?.toSet() ?: emptySet())
    }
    var notesText by remember(selectedIso, existingForDay) {
        mutableStateOf(existingForDay?.notes ?: "")
    }

    LaunchedEffect(existingForDay) {
        if (existingForDay != null) {
            selectedFlow = existingForDay.flow
            selectedSymptoms = existingForDay.symptoms.toSet()
            notesText = existingForDay.notes
        }
    }

    // Derive last menstrual period summary from logged flow days
    val flowDates = remember(entries) {
        entries.filter { it.flow != FlowIntensity.NONE }
            .mapNotNull { CareDate.parseOrNull(it.dateIso) }
            .sortedDescending()
    }
    val lastCycleStart = remember(flowDates) {
        if (flowDates.isEmpty()) null
        else {
            // Walk backwards from most recent flow day while consecutive (< 3 days gap)
            var start = flowDates.first()
            for (d in flowDates.drop(1)) {
                val gap = d.daysUntil(start)
                if (gap in 1..2) {
                    start = d
                } else {
                    break
                }
            }
            start
        }
    }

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
                    text = "Women's Care & Cycle",
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.accent,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Last menstrual cycle summary & easy-to-read symptom calendar",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Last Cycle Summary Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = palette.card),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .background(palette.softContainer, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Last Menstrual Cycle Data",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.accent
                        )
                        if (lastCycleStart != null) {
                            val daysAgo = lastCycleStart.daysUntil(today)
                            Text(
                                text = "Last cycle started: ${lastCycleStart.toDisplayDate()} ($daysAgo days ago)",
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = "Total logged days: ${entries.size} · Next expected ~${lastCycleStart.plusDays(28).toShortDate()}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "No cycle days logged yet. Tap any calendar day below to record flow or symptoms.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Easy-to-Read Cycle Calendar
        item {
            WomensCycleCalendar(
                displayedMonth = displayedMonth,
                selectedDate = selectedDate,
                entries = entries,
                accentColor = palette.accent,
                softContainer = palette.softContainer,
                onShiftMonth = onShiftMonth,
                onSelectDate = onSelectDate
            )
        }

        // Selected Day Flow & Symptom Logger
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        text = "Log for ${selectedDate.toDisplayDate()}",
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.accent
                    )

                    Text("Menstrual Flow", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FlowIntensity.entries.forEach { flowOpt ->
                            FilterChip(
                                selected = selectedFlow == flowOpt,
                                onClick = { selectedFlow = flowOpt },
                                label = { Text(flowOpt.label) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            )
                        }
                    }

                    Text("Symptoms & Comfort", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        COMMON_SYMPTOMS.forEach { sym ->
                            val isSelected = sym in selectedSymptoms
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    selectedSymptoms = if (isSelected) {
                                        selectedSymptoms - sym
                                    } else {
                                        selectedSymptoms + sym
                                    }
                                },
                                label = { Text(sym, style = MaterialTheme.typography.labelLarge) },
                                modifier = Modifier.height(48.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { notesText = it },
                        label = { Text("Notes (optional)") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onSaveEntry(
                                existingForDay?.id,
                                selectedIso,
                                selectedFlow,
                                selectedSymptoms.toList(),
                                notesText
                            )
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .testTag("save_cycle_entry_button")
                    ) {
                        Text(
                            text = if (existingForDay == null) "Save Day Log" else "Update Day Log",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        if (entries.isNotEmpty()) {
            item {
                Text(
                    text = "Recent Logged Days",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }
                )
            }
            items(
                items = entries.take(15),
                key = { it.id },
                contentType = { "cycle_entry_card" }
            ) { entry ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${entry.dateIso} · Flow: ${entry.flow.label}",
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.accent
                            )
                            if (entry.symptoms.isNotEmpty()) {
                                Text(
                                    text = "Symptoms: ${entry.symptoms.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            if (entry.notes.isNotBlank()) {
                                Text(
                                    text = entry.notes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteEntry(entry.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete entry")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WomensCycleCalendar(
    displayedMonth: CareDate,
    selectedDate: CareDate,
    entries: List<CycleEntry>,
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
    val weekdayLabels = listOf("Su", "Mo", "Tu", "We", "Th", "Fr", "Sa")
    val entryMap = remember(entries) { entries.associateBy { it.dateIso } }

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
                IconButton(onClick = { onShiftMonth(-1) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                }
                Text(
                    text = displayedMonth.toMonthTitle(),
                    style = MaterialTheme.typography.titleLarge,
                    color = accentColor
                )
                IconButton(onClick = { onShiftMonth(1) }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayLabels.forEach { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            for (r in 0 until rows) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (c in 0 until 7) {
                        val dayNum = (r * 7 + c) - offset + 1
                        if (dayNum < 1 || dayNum > daysInMonth) {
                            Spacer(modifier = Modifier.weight(1f).aspectRatio(1f))
                        } else {
                            val cellDate = CareDate(displayedMonth.year, displayedMonth.month, dayNum)
                            val entry = entryMap[cellDate.toIso()]
                            val hasFlow = entry != null && entry.flow != FlowIntensity.NONE
                            val hasSymptoms = entry != null && entry.symptoms.isNotEmpty()
                            val isSelected = cellDate == selectedDate
                            val isToday = cellDate == today

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        when {
                                            isSelected -> accentColor
                                            hasFlow -> softContainer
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
                                        contentDescription = "Cycle calendar day $dayNum"
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = dayNum.toString(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (hasFlow || hasSymptoms) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .background(
                                                    if (isSelected) Color.White else accentColor,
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
