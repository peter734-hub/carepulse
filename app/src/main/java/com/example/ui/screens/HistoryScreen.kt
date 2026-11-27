package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.model.CareTab
import com.example.model.HealthStreakStats
import com.example.model.MedLogStatus
import com.example.model.MedicationLog
import com.example.ui.components.HealthStreakCard
import com.example.ui.theme.CareIcons
import com.example.ui.theme.SosAccent
import com.example.ui.theme.SosSoftAccent
import com.example.ui.theme.StatusMissedAmber
import com.example.ui.theme.StatusMissedBg
import com.example.ui.theme.StatusTakenBg
import com.example.ui.theme.StatusTakenGreen
import com.example.ui.theme.paletteForTab
import com.example.util.CareDate
import com.example.util.formatEpochDateTime

private enum class HistoryFilter(val label: String) {
    ALL("All"),
    TAKEN("Taken"),
    MISSED("Missed"),
    SKIPPED("Skipped")
}

@Composable
fun HistoryScreen(
    displayedMonth: CareDate,
    streakStats: HealthStreakStats,
    logs: List<MedicationLog>,
    onShiftMonth: (Int) -> Unit,
    onDeleteLog: (String) -> Unit
) {
    val palette = paletteForTab(CareTab.HISTORY)
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    val monthKey = displayedMonth.toMonthKey()

    val monthLogs = remember(logs, monthKey) {
        logs.filter { it.dateIso.startsWith(monthKey) }
    }
    val takenCount = remember(monthLogs) { monthLogs.count { it.status == MedLogStatus.TAKEN } }
    val missedCount = remember(monthLogs) { monthLogs.count { it.status == MedLogStatus.MISSED } }
    val skippedCount = remember(monthLogs) { monthLogs.count { it.status == MedLogStatus.SKIPPED } }
    val totalCount = monthLogs.size
    val adherencePercent = if (totalCount > 0) (takenCount * 100) / totalCount else 0

    val filteredLogs = remember(monthLogs, filter) {
        when (filter) {
            HistoryFilter.ALL -> monthLogs
            HistoryFilter.TAKEN -> monthLogs.filter { it.status == MedLogStatus.TAKEN }
            HistoryFilter.MISSED -> monthLogs.filter { it.status == MedLogStatus.MISSED }
            HistoryFilter.SKIPPED -> monthLogs.filter { it.status == MedLogStatus.SKIPPED }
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
                    text = "Medication History",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Detailed log of doses taken throughout the month",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            HealthStreakCard(stats = streakStats)
        }

        // Month selector & Adherence summary card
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
                        IconButton(onClick = { onShiftMonth(-1) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Previous month")
                        }
                        Text(
                            text = displayedMonth.toMonthTitle(),
                            style = MaterialTheme.typography.titleLarge,
                            color = palette.accent
                        )
                        IconButton(onClick = { onShiftMonth(1) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Next month")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatTile(
                            label = "Adherence",
                            value = if (totalCount > 0) "$adherencePercent%" else "--",
                            bg = palette.softContainer,
                            fg = palette.accent,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "Taken",
                            value = takenCount.toString(),
                            bg = StatusTakenBg,
                            fg = StatusTakenGreen,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "Missed",
                            value = missedCount.toString(),
                            bg = SosSoftAccent,
                            fg = SosAccent,
                            modifier = Modifier.weight(1f)
                        )
                        StatTile(
                            label = "Skipped",
                            value = skippedCount.toString(),
                            bg = StatusMissedBg,
                            fg = StatusMissedAmber,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (totalCount > 0) {
                        LinearProgressIndicator(
                            progress = { takenCount.toFloat() / totalCount.toFloat() },
                            color = palette.accent,
                            trackColor = palette.softContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                        )
                    }
                }
            }
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                HistoryFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filter = option },
                        label = { Text(option.label, style = MaterialTheme.typography.labelLarge) },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("history_filter_${option.name.lowercase()}")
                    )
                }
            }
        }

        if (filteredLogs.isEmpty()) {
            item {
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
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = CareIcons.History,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = "No medication logs for ${displayedMonth.toMonthTitle()}",
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "When you tap 'Mark Taken' or 'Skip' in the Schedule tab, every dose appears here with its exact date and timestamp.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(
                items = filteredLogs,
                key = { it.id },
                contentType = { "history_log_card" }
            ) { log ->
                val (badgeBg, badgeFg, statusIcon) = when (log.status) {
                    MedLogStatus.TAKEN -> Triple(StatusTakenBg, StatusTakenGreen, Icons.Filled.CheckCircle)
                    MedLogStatus.MISSED -> Triple(SosSoftAccent, SosAccent, CareIcons.CancelCircle)
                    MedLogStatus.SKIPPED -> Triple(StatusMissedBg, StatusMissedAmber, CareIcons.RemoveCircle)
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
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
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                color = badgeBg,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = log.status.label,
                                    tint = badgeFg,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = log.medicationName,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "${log.dosage} · Scheduled ${log.scheduledTimeLabel}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "${log.status.label} · ${formatEpochDateTime(log.loggedAtMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = badgeFg
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDeleteLog(log.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete log entry")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(
    label: String,
    value: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, style = MaterialTheme.typography.headlineSmall, color = fg)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = label, style = MaterialTheme.typography.labelMedium, color = fg)
        }
    }
}
