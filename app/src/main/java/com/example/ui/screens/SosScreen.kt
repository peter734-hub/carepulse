package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.model.CareTab
import com.example.model.SosContact
import com.example.ui.theme.CareIcons
import com.example.ui.theme.paletteForTab
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.util.Locale

@Composable
fun SosScreen(
    contacts: List<SosContact>,
    onSaveContact: (
        existingId: String?,
        name: String,
        relationship: String,
        phoneNumber: String,
        primaryContact: Boolean
    ) -> Unit,
    onDeleteContact: (String) -> Unit
) {
    val context = LocalContext.current
    val palette = paletteForTab(CareTab.SOS)
    val fusedClient = remember(context) { LocationServices.getFusedLocationProviderClient(context) }

    var latitude by remember { mutableStateOf<Double?>(null) }
    var longitude by remember { mutableStateOf<Double?>(null) }
    var locationStatus by remember { mutableStateOf("Checking GPS location...") }
    var showAddContactDialog by remember { mutableStateOf(false) }
    var showConfirmSosDialog by remember { mutableStateOf(false) }

    @SuppressLint("MissingPermission")
    fun fetchCurrentGps() {
        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

        if (!hasFine && !hasCoarse) {
            locationStatus = "Tap 'Refresh GPS' to allow location sharing for SOS."
            return
        }
        locationStatus = "Fetching current GPS coordinates..."
        val cts = CancellationTokenSource()
        fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token)
            .addOnSuccessListener { loc ->
                if (loc != null) {
                    latitude = loc.latitude
                    longitude = loc.longitude
                    locationStatus = String.format(
                        Locale.US,
                        "GPS Ready: %.5f, %.5f",
                        loc.latitude,
                        loc.longitude
                    )
                } else {
                    fusedClient.lastLocation.addOnSuccessListener { last ->
                        if (last != null) {
                            latitude = last.latitude
                            longitude = last.longitude
                            locationStatus = String.format(
                                Locale.US,
                                "Last GPS: %.5f, %.5f",
                                last.latitude,
                                last.longitude
                            )
                        } else {
                            locationStatus = "GPS unavailable indoors. SOS SMS will still send immediately."
                        }
                    }
                }
            }
            .addOnFailureListener {
                locationStatus = "Unable to lock GPS right now. SOS SMS can still be sent."
            }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) {
            fetchCurrentGps()
        } else {
            locationStatus = "Location permission declined. SOS SMS will send without map coordinates."
        }
    }

    LaunchedEffect(Unit) {
        val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            fetchCurrentGps()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    fun sendSosSmsToAllContacts() {
        val numbers = contacts.map { it.phoneNumber.trim() }.filter { it.isNotBlank() }
        if (numbers.isEmpty()) {
            Toast.makeText(context, "Please add at least one family contact first.", Toast.LENGTH_LONG).show()
            return
        }
        val locationPart = if (latitude != null && longitude != null) {
            val latStr = String.format(Locale.US, "%.6f", latitude)
            val lngStr = String.format(Locale.US, "%.6f", longitude)
            "My current GPS location: https://maps.google.com/?q=$latStr,$lngStr (Lat: $latStr, Lng: $lngStr)"
        } else {
            "GPS coordinates could not be locked yet; please call me immediately."
        }
        val body = "EMERGENCY SOS from CarePulse! I need help right away. $locationPart"
        val recipients = numbers.joinToString(";")
        val smsIntent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("smsto:$recipients")
            putExtra("sms_body", body)
        }
        try {
            context.startActivity(smsIntent)
        } catch (_: Exception) {
            Toast.makeText(context, "No SMS app found on this device.", Toast.LENGTH_LONG).show()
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
                    text = "Emergency SOS",
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.accent,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = "Alert all close family members via SMS with your GPS location",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Giant SOS Button Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = palette.card),
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Button(
                        onClick = {
                            if (contacts.isEmpty()) {
                                showAddContactDialog = true
                            } else {
                                showConfirmSosDialog = true
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.accent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .size(188.dp)
                            .semantics {
                                contentDescription = "Emergency SOS button. Tap to alert family members via SMS with GPS location."
                            }
                            .testTag("sos_emergency_button")
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = CareIcons.SosEmergency,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "SEND SOS",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }

                    Text(
                        text = if (contacts.isEmpty()) {
                            "Add a close family member below to enable SOS SMS alerts"
                        } else {
                            "Alerts ${contacts.size} family contact(s) with your live GPS map link"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center
                    )

                    Surface(
                        color = palette.softContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = "GPS status",
                                    tint = palette.accent
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = locationStatus,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(CareIcons.MyLocation, contentDescription = "Refresh GPS")
                            }
                        }
                    }

                    val primary = contacts.firstOrNull { it.primaryContact } ?: contacts.firstOrNull()
                    if (primary != null) {
                        OutlinedButton(
                            onClick = {
                                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${primary.phoneNumber}"))
                                context.startActivity(dialIntent)
                            },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("call_primary_contact_button")
                        ) {
                            Icon(Icons.Filled.Call, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Call ${primary.name} (${primary.relationship})",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Family Contacts Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Close Family Contacts",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.semantics { heading() }
                )
                Button(
                    onClick = { showAddContactDialog = true },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("add_sos_contact_button")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Family", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        if (contacts.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No emergency family contacts added yet. Tap 'Add Family' to add your spouse, children, or caregiver.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(
                items = contacts,
                key = { it.id },
                contentType = { "sos_contact_card" }
            ) { contact ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(20.dp),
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
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(text = contact.name, style = MaterialTheme.typography.titleMedium)
                                if (contact.primaryContact) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        color = palette.softContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "Primary",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = palette.accent,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${contact.relationship} · ${contact.phoneNumber}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row {
                            IconButton(
                                onClick = {
                                    val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${contact.phoneNumber}"))
                                    context.startActivity(dial)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Call, contentDescription = "Call ${contact.name}")
                            }
                            IconButton(
                                onClick = { onDeleteContact(contact.id) },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove ${contact.name}")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfirmSosDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmSosDialog = false },
            title = { Text("Send Emergency SOS SMS?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "This will open your SMS message pre-filled with your current GPS location for all ${contacts.size} family contact(s). Tap Send in the SMS screen to dispatch.",
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmSosDialog = false
                        sendSosSmsToAllContacts()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent),
                    modifier = Modifier.testTag("confirm_send_sos_button")
                ) {
                    Icon(CareIcons.Sms, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send SOS SMS")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSosDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddContactDialog) {
        AddSosContactDialog(
            onDismiss = { showAddContactDialog = false },
            onConfirm = { name, rel, phone, isPrimary ->
                onSaveContact(null, name, rel, phone, isPrimary)
                showAddContactDialog = false
            }
        )
    }
}

@Composable
private fun AddSosContactDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var relationship by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var primary by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Family Contact", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("sos_contact_name_input")
                )
                OutlinedTextField(
                    value = relationship,
                    onValueChange = { relationship = it },
                    label = { Text("Relationship (e.g. Daughter, Son)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Mobile Phone Number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth().testTag("sos_contact_phone_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Primary Emergency Contact", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = primary, onCheckedChange = { primary = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, relationship, phone, primary) },
                modifier = Modifier.testTag("save_sos_contact_confirm")
            ) {
                Text("Save Contact")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
