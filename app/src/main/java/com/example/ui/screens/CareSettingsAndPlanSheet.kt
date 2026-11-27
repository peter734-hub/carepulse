package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.FontScaleLevel
import com.example.model.SubscriptionPlan
import com.example.ui.CareDashboardData
import com.example.ui.CloudSyncStatus
import com.example.ui.components.CloudSyncStatusCard
import com.example.ui.theme.CareIcons
import com.example.ui.theme.StatusTakenBg
import com.example.ui.theme.StatusTakenGreen
import com.example.util.formatTime12Hour

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CareSettingsAndPlanSheet(
    userEmail: String,
    data: CareDashboardData,
    syncStatus: CloudSyncStatus,
    onVerifyCloudSync: () -> Unit,
    onDismiss: () -> Unit,
    onSelectPlan: (SubscriptionPlan) -> Unit,
    onSelectFontScale: (FontScaleLevel) -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onUpdateDailyReminderTime: (Int, Int) -> Unit,
    onSetCustomSyncPin: (String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pinInput by remember { mutableStateOf("") }
    var reminderHour by remember(data.dailyReminderHour) { mutableIntStateOf(data.dailyReminderHour) }
    var reminderMinute by remember(data.dailyReminderMinute) { mutableIntStateOf(data.dailyReminderMinute) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Care Plan & Accessibility",
                        style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() }
                    )
                    if (userEmail.isNotBlank()) {
                        Text(
                            text = userEmail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close settings")
                }
            }

            // 1. Adjustable Font Size
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(CareIcons.FormatSize, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Text Size (Accessibility)", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FontScaleLevel.entries.forEach { level ->
                            FilterChip(
                                selected = data.fontScaleLevel == level,
                                onClick = { onSelectFontScale(level) },
                                label = { Text(level.label) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("font_scale_${level.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // 2. Subscription Plans (3-Month Free Trial for first 10,000 users, ₹500/month, ₹5,000/year)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Subscription Plans",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }
                )

                val remainingSlots = (data.trialMaxUsers - data.trialClaimedCount).coerceAtLeast(0L)
                Surface(
                    color = StatusTakenBg,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trial_banner_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (data.founderSlotNumber > 0L) {
                                "Founding Member #${data.founderSlotNumber} of 10,000 · ${data.trialDaysRemaining} days left in 3-month free trial"
                            } else {
                                "First 10,000 Users Offer: $remainingSlots spots remaining"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = StatusTakenGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "No credit/debit card charges and no bank information required during your 3-month trial.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                val visiblePlans = SubscriptionPlan.entries.filter { plan ->
                    plan != SubscriptionPlan.TRIAL_3M || data.founderSlotNumber > 0L
                }
                visiblePlans.forEach { plan ->
                    val isCurrent = data.plan == plan
                    Card(
                        onClick = { onSelectPlan(plan) },
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(
                            width = if (isCurrent) 2.dp else 1.dp,
                            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                        ),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("plan_card_${plan.code.lowercase()}")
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
                                    text = plan.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = plan.priceLabel,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isCurrent) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            Text(
                                text = plan.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isCurrent) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = StatusTakenGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (plan == SubscriptionPlan.TRIAL_3M) {
                                            "Active · No Card or Bank Details Needed"
                                        } else {
                                            "Active Plan"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = StatusTakenGreen
                                    )
                                }
                            }
                        }
                    }
                }

                if (data.plan.prioritySupport) {
                    Surface(
                        color = StatusTakenBg,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(CareIcons.SupportAgent, contentDescription = null, tint = StatusTakenGreen)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Annual Priority Support Included",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StatusTakenGreen
                                )
                            }
                            Text(
                                text = "Need help setting up pill schedules or syncing a family phone? Contact our dedicated senior care desk.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            OutlinedButton(
                                onClick = {
                                    val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                        this.data = Uri.parse("mailto:support@carepulse.app")
                                        putExtra(Intent.EXTRA_SUBJECT, "CarePulse Annual Priority Support Request")
                                    }
                                    try {
                                        context.startActivity(emailIntent)
                                    } catch (_: Exception) {
                                    }
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Email Priority Care Desk")
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // 3. Daily Regimen Notification Time
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Notifications, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Daily Adherence Check-In", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Reminder Time: ${formatTime12Hour(reminderHour, reminderMinute)}",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { reminderHour = (reminderHour + 23) % 24 }) { Text("-1 Hr") }
                        OutlinedButton(onClick = { reminderHour = (reminderHour + 1) % 24 }) { Text("+1 Hr") }
                        Button(
                            onClick = { onUpdateDailyReminderTime(reminderHour, reminderMinute) },
                            modifier = Modifier.testTag("save_daily_reminder_button")
                        ) {
                            Text("Apply")
                        }
                    }
                }
            }

            // 4. Biometrics & End-to-End Encryption Multi-Device Sync
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(CareIcons.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Security & Encrypted Sync", style = MaterialTheme.typography.titleMedium)
                    }

                    val totalRecords = data.medications.size +
                        data.medicationLogs.size +
                        data.doctorNotes.size +
                        data.sosContacts.size +
                        data.appointments.size +
                        data.labReports.size +
                        data.cycleEntries.size

                    CloudSyncStatusCard(
                        syncStatus = syncStatus,
                        totalBackedUpRecords = totalRecords,
                        onVerifySync = onVerifyCloudSync
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(CareIcons.Fingerprint, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Biometric Unlock on Launch", style = MaterialTheme.typography.bodyLarge)
                        }
                        Switch(
                            checked = data.biometricEnabled,
                            onCheckedChange = onToggleBiometric,
                            modifier = Modifier.testTag("biometric_toggle_switch")
                        )
                    }

                    if (!data.recoveryCode.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Multi-Device Recovery Code",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = data.recoveryCode,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Use this code on another device or set a custom 6-digit Sync PIN below.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pinInput = it },
                        label = {
                            Text(
                                if (data.hasCustomPin) "Change 6-Digit Family Sync PIN"
                                else "Set 6-Digit Family Sync PIN"
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("custom_sync_pin_input")
                    )

                    Button(
                        onClick = {
                            onSetCustomSyncPin(pinInput)
                            pinInput = ""
                        },
                        enabled = pinInput.length == 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_sync_pin_button")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save 6-Digit E2EE Sync PIN")
                    }
                }
            }

            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("settings_sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign Out", style = MaterialTheme.typography.labelLarge)
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
