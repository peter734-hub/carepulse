package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.alarm.AlarmAndFileCoordinator
import com.example.alarm.MedicationAlarmScheduler
import com.example.auth.BiometricAvailability
import com.example.auth.checkBiometricAvailability
import com.example.auth.showBiometricUnlockPrompt
import com.example.auth.signOutCarePulse
import com.example.data.CareRepository
import com.example.model.CareTab
import com.example.model.FontScaleLevel
import com.example.model.SubscriptionPlan
import com.example.model.UiState
import com.example.security.E2eeCryptoManager
import com.example.ui.CareDashboardData
import com.example.ui.CareViewModel
import com.example.ui.CloudSyncStatus
import com.example.ui.VaultLockState
import com.example.ui.components.CloudBackupConfirmationBanner
import com.example.ui.components.TopBarSyncPill
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BiometricLockScreen
import com.example.ui.screens.CareSettingsAndPlanSheet
import com.example.ui.screens.DoctorNotesScreen
import com.example.ui.screens.FamilyCaregiverSheet
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.ScheduleScreen
import com.example.ui.screens.SosScreen
import com.example.ui.screens.SyncPinUnlockScreen
import com.example.ui.screens.WomensCareScreen
import com.example.ui.theme.CareIcons
import com.example.ui.theme.CarePulseTheme
import com.example.ui.theme.paletteForTab
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MedicationAlarmScheduler.ensureNotificationChannels(this)

        setContent {
            val context = LocalContext.current
            val scope = rememberCoroutineScope()
            val credentialManager = remember(context) { CredentialManager.create(context) }

            var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            // Ask for Android 13+ notification permission cleanly once
            val notificationPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) { }

            LaunchedEffect(currentUser?.uid) {
                if (currentUser != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            val user = currentUser
            if (user == null) {
                CarePulseTheme(fontScaleMultiplier = FontScaleLevel.LARGE.multiplier) {
                    AuthScreen(
                        onAuthSuccess = { currentUser = Firebase.auth.currentUser }
                    )
                }
            } else {
                key(user.uid) {
                    val appContext = context.applicationContext
                    val viewModel: CareViewModel = viewModel(
                        key = user.uid,
                        factory = viewModelFactory {
                            initializer {
                                CareViewModel(
                                    repository = CareRepository(appContext),
                                    crypto = E2eeCryptoManager(appContext),
                                    currentUserId = user.uid,
                                    currentUserEmail = user.email.orEmpty(),
                                    currentUserDisplayName = user.displayName.orEmpty(),
                                    coordinator = AlarmAndFileCoordinator(appContext)
                                )
                            }
                        }
                    )

                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    val vaultLockState by viewModel.vaultLockState.collectAsStateWithLifecycle()
                    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
                    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
                    val displayedMonth by viewModel.displayedMonth.collectAsStateWithLifecycle()
                    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
                    val missedDoseSmsEvent by viewModel.missedDoseSmsEvent.collectAsStateWithLifecycle()
                    val cloudSyncStatus by viewModel.cloudSyncStatus.collectAsStateWithLifecycle()

                    val dashboard = (uiState as? UiState.Success)?.data
                    val fontScale = dashboard?.fontScaleLevel ?: FontScaleLevel.LARGE
                    val biometricEnabled = dashboard?.biometricEnabled ?: true

                    var biometricUnlocked by remember(user.uid) { mutableStateOf(false) }
                    var biometricError by remember(user.uid) { mutableStateOf<String?>(null) }

                    val triggerSignOut: () -> Unit = {
                        signOutCarePulse(
                            credentialManager = credentialManager,
                            scope = scope,
                            onSignOutComplete = { currentUser = null }
                        )
                    }

                    LaunchedEffect(missedDoseSmsEvent) {
                        val event = missedDoseSmsEvent ?: return@LaunchedEffect
                        val recipients = event.phones.joinToString(";")
                        val body = "CarePulse Alert: ${event.medName} (${event.dosage}) scheduled for ${event.dateIso} at ${event.timeLabel} was marked as MISSED. Please check in."
                        val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
                            data = Uri.parse("smsto:$recipients")
                            putExtra("sms_body", body)
                        }
                        try {
                            context.startActivity(smsIntent)
                        } catch (_: Exception) {
                            Toast.makeText(
                                context,
                                "No SMS app found to send missed-dose alert.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        viewModel.consumeMissedDoseSmsEvent()
                    }

                    CarePulseTheme(fontScaleMultiplier = fontScale.multiplier) {
                        when (val lockState = vaultLockState) {
                            is VaultLockState.NeedsSyncSecret -> {
                                SyncPinUnlockScreen(
                                    hasCustomPin = lockState.hasCustomPin,
                                    errorMessage = lockState.errorMessage,
                                    onUnlockWithSecret = { viewModel.unlockVaultWithSecret(it) },
                                    onSignOut = triggerSignOut
                                )
                            }

                            VaultLockState.Checking, VaultLockState.Unlocked -> {
                                val availability = remember(context) { checkBiometricAvailability(context) }
                                if (dashboard != null && biometricEnabled && !biometricUnlocked) {
                                    BiometricLockScreen(
                                        userEmail = user.email.orEmpty(),
                                        biometricAvailable = availability == BiometricAvailability.AVAILABLE,
                                        errorText = biometricError,
                                        onRequestBiometric = {
                                            biometricError = null
                                            showBiometricUnlockPrompt(
                                                activity = this@MainActivity,
                                                onSuccess = { biometricUnlocked = true },
                                                onError = { err -> biometricError = err }
                                            )
                                        },
                                        onContinueFallback = { biometricUnlocked = true },
                                        onSignOut = triggerSignOut
                                    )
                                } else {
                                    CarePulseMainScaffold(
                                        userEmail = user.email.orEmpty(),
                                        uiState = uiState,
                                        cloudSyncStatus = cloudSyncStatus,
                                        selectedTab = selectedTab,
                                        selectedDate = selectedDate,
                                        displayedMonth = displayedMonth,
                                        statusMessage = statusMessage,
                                        viewModel = viewModel,
                                        onClearStatus = { viewModel.clearStatusMessage() },
                                        onSignOut = triggerSignOut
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

@Composable
private fun CarePulseMainScaffold(
    userEmail: String,
    uiState: UiState<CareDashboardData>,
    cloudSyncStatus: CloudSyncStatus,
    selectedTab: CareTab,
    selectedDate: com.example.util.CareDate,
    displayedMonth: com.example.util.CareDate,
    statusMessage: String?,
    viewModel: CareViewModel,
    onClearStatus: () -> Unit,
    onSignOut: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showCaregiverSheet by remember { mutableStateOf(false) }
    var showSyncConfirmationBanner by remember { mutableStateOf(false) }
    val activePalette = paletteForTab(selectedTab)

    LaunchedEffect(cloudSyncStatus) {
        when (cloudSyncStatus) {
            is CloudSyncStatus.Syncing -> {
                showSyncConfirmationBanner = true
            }
            is CloudSyncStatus.BackedUp -> {
                if (cloudSyncStatus.eventId > 0L) {
                    showSyncConfirmationBanner = true
                    delay(4500L)
                    showSyncConfirmationBanner = false
                }
            }
            is CloudSyncStatus.Error -> {
                showSyncConfirmationBanner = true
            }
            CloudSyncStatus.Idle -> {
                showSyncConfirmationBanner = false
            }
        }
    }

    LaunchedEffect(statusMessage) {
        if (!statusMessage.isNullOrBlank()) {
            snackbarHostState.showSnackbar(statusMessage)
            onClearStatus()
        }
    }

    val dashboard = (uiState as? UiState.Success)?.data

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        containerColor = activePalette.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                shadowElevation = 2.dp
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_carepulse_logo),
                                contentDescription = "CarePulse logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Column {
                                Text(
                                    text = "CarePulse",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                if (dashboard != null) {
                                    val badgeText = when (dashboard.plan) {
                                        SubscriptionPlan.TRIAL_3M -> "Free Trial · ${dashboard.trialDaysRemaining}d left (No Card)"
                                        SubscriptionPlan.MONTHLY_500 -> "Monthly Plan · ₹500/mo"
                                        SubscriptionPlan.ANNUAL_5000 -> "Annual Priority · ₹5,000/yr"
                                    }
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (dashboard != null) {
                                TopBarSyncPill(
                                    syncStatus = cloudSyncStatus,
                                    onClick = { showSettingsSheet = true }
                                )
                            }
                            IconButton(
                                onClick = { showCaregiverSheet = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("open_caregiver_button")
                            ) {
                                Icon(
                                    imageVector = CareIcons.Diversity,
                                    contentDescription = "Family Caregiver View",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = { showSettingsSheet = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("open_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Settings,
                                    contentDescription = "Care Plan & Text Size Settings",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                }
            }
        },
        bottomBar = {
            BoxWithConstraints {
                if (maxWidth < 600.dp) {
                    CareTabStripBar(
                        selectedTab = selectedTab,
                        onSelectTab = { viewModel.selectTab(it) }
                    )
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val useRail = maxWidth >= 600.dp
            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))
                        CareTab.entries.forEach { tab ->
                            val tabPalette = paletteForTab(tab)
                            NavigationRailItem(
                                selected = selectedTab == tab,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = iconForTab(tab),
                                        contentDescription = tab.label,
                                        tint = if (selectedTab == tab) tabPalette.accent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("tab_rail_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        CloudBackupConfirmationBanner(
                            visible = showSyncConfirmationBanner,
                            syncStatus = cloudSyncStatus,
                            onDismiss = { showSyncConfirmationBanner = false }
                        )
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        when (uiState) {
                            UiState.Loading -> {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator()
                                        Text(
                                            text = "Unlocking encrypted CarePulse vault...",
                                            style = MaterialTheme.typography.bodyLarge
                                        )
                                    }
                                }
                            }

                            is UiState.Error -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = uiState.message,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        Button(onClick = onSignOut) {
                                            Text("Sign Out & Retry")
                                        }
                                    }
                                }
                            }

                            is UiState.Success -> {
                                val data = uiState.data
                                Crossfade(
                                    targetState = selectedTab,
                                    animationSpec = tween(durationMillis = 140),
                                    label = "care_tab_crossfade"
                                ) { activeTab ->
                                    when (activeTab) {
                                        CareTab.SCHEDULE -> ScheduleScreen(
                                            displayedMonth = displayedMonth,
                                            selectedDate = selectedDate,
                                            streakStats = data.streakStats,
                                            medications = data.medications,
                                            logs = data.medicationLogs,
                                            onShiftMonth = { viewModel.shiftMonth(it) },
                                            onSelectDate = { viewModel.selectDate(it) },
                                            onSaveMedication = { id, name, dosage, instr, interval, h, m, alarm, sIso, eIso, rem, perDose, thresh ->
                                                viewModel.saveMedication(id, name, dosage, instr, interval, h, m, alarm, sIso, eIso, rem, perDose, thresh)
                                            },
                                            onRefillMedication = { med, addedPills ->
                                                viewModel.refillMedication(med, addedPills)
                                            },
                                            onDeleteMedication = { viewModel.deleteRecord(it) },
                                            onLogDose = { med, dateIso, status ->
                                                viewModel.logMedicationDose(med, dateIso, status)
                                            },
                                            onTestRingAlert = { viewModel.testRingAlert(it) }
                                        )

                                        CareTab.HISTORY -> HistoryScreen(
                                            displayedMonth = displayedMonth,
                                            streakStats = data.streakStats,
                                            logs = data.medicationLogs,
                                            onShiftMonth = { viewModel.shiftMonth(it) },
                                            onDeleteLog = { viewModel.deleteRecord(it) }
                                        )

                                        CareTab.DOCTOR_NOTES -> DoctorNotesScreen(
                                            notes = data.doctorNotes,
                                            onSaveNote = { id, doc, spec, dateIso, summary, instr ->
                                                viewModel.saveDoctorNote(id, doc, spec, dateIso, summary, instr)
                                            },
                                            onDeleteNote = { viewModel.deleteRecord(it) }
                                        )

                                        CareTab.SOS -> SosScreen(
                                            contacts = data.sosContacts,
                                            onSaveContact = { id, name, rel, phone, primary ->
                                                viewModel.saveSosContact(id, name, rel, phone, primary)
                                            },
                                            onDeleteContact = { viewModel.deleteRecord(it) }
                                        )

                                        CareTab.REPORTS -> ReportsScreen(
                                            reports = data.labReports,
                                            appointments = data.appointments,
                                            onPreparePickedFile = { uri -> viewModel.preparePickedReport(uri) },
                                            onSaveReport = { title, lab, dateIso, notes, file ->
                                                viewModel.saveLabReport(title, lab, dateIso, notes, file)
                                            },
                                            onDeleteReport = { viewModel.deleteRecord(it) },
                                            onSaveAppointment = { id, doc, clinic, dateIso, h, m, purpose, alert ->
                                                viewModel.saveAppointment(id, doc, clinic, dateIso, h, m, purpose, alert)
                                            },
                                            onDeleteAppointment = { viewModel.deleteRecord(it) }
                                        )

                                        CareTab.WOMENS_CARE -> WomensCareScreen(
                                            displayedMonth = displayedMonth,
                                            selectedDate = selectedDate,
                                            entries = data.cycleEntries,
                                            onShiftMonth = { viewModel.shiftMonth(it) },
                                            onSelectDate = { viewModel.selectDate(it) },
                                            onSaveEntry = { id, dateIso, flow, symptoms, notes ->
                                                viewModel.saveCycleEntry(id, dateIso, flow, symptoms, notes)
                                            },
                                            onDeleteEntry = { viewModel.deleteRecord(it) }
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

    if (showSettingsSheet && dashboard != null) {
        CareSettingsAndPlanSheet(
            userEmail = userEmail,
            data = dashboard,
            syncStatus = cloudSyncStatus,
            onVerifyCloudSync = { viewModel.verifyCloudBackupSync() },
            onDismiss = { showSettingsSheet = false },
            onSelectPlan = { viewModel.updateSubscriptionPlan(it) },
            onSelectFontScale = { viewModel.updateFontScale(it) },
            onToggleBiometric = { viewModel.updateBiometricEnabled(it) },
            onUpdateDailyReminderTime = { h, m -> viewModel.updateDailyReminderTime(h, m) },
            onSetCustomSyncPin = { viewModel.setCustomSyncPin(it) },
            onSignOut = {
                showSettingsSheet = false
                onSignOut()
            }
        )
    }

    if (showCaregiverSheet && dashboard != null) {
        FamilyCaregiverSheet(
            ownedCaregivers = dashboard.ownedCaregivers,
            authorizedSeniorShares = dashboard.authorizedSeniorShares,
            onDismiss = { showCaregiverSheet = false },
            onAddCaregiver = { name, email, phone, autoSms ->
                viewModel.addCaregiverShare(name, email, phone, autoSms)
            },
            onToggleMissedSms = { share, enabled ->
                viewModel.toggleCaregiverMissedSms(share, enabled)
            },
            onDeleteCaregiver = { viewModel.deleteCaregiverShare(it) }
        )
    }
}

@Composable
private fun CareTabStripBar(
    selectedTab: CareTab,
    onSelectTab: (CareTab) -> Unit
) {
    Surface(
        color = Color.White,
        shadowElevation = 6.dp
    ) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CareTab.entries.forEach { tab ->
                    val palette = paletteForTab(tab)
                    val isSelected = selectedTab == tab
                    Surface(
                        color = if (isSelected) palette.softContainer else Color.Transparent,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(56.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectTab(tab) }
                            .semantics { contentDescription = "${tab.label} tab" }
                            .testTag("tab_bottom_${tab.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = iconForTab(tab),
                                contentDescription = null,
                                tint = if (isSelected) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) palette.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun iconForTab(tab: CareTab): ImageVector = when (tab) {
    CareTab.SCHEDULE -> Icons.Filled.DateRange
    CareTab.HISTORY -> CareIcons.History
    CareTab.DOCTOR_NOTES -> CareIcons.MedicalNotes
    CareTab.SOS -> CareIcons.SosEmergency
    CareTab.REPORTS -> CareIcons.Science
    CareTab.WOMENS_CARE -> Icons.Filled.Favorite
}
