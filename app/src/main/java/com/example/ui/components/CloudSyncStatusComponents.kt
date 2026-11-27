package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.CloudSyncStatus
import com.example.ui.theme.CareIcons
import com.example.ui.theme.ClinicalBlue
import com.example.ui.theme.ClinicalBlueContainer
import com.example.ui.theme.SosAccent
import com.example.ui.theme.SosSoftAccent
import com.example.ui.theme.StatusTakenBg
import com.example.ui.theme.StatusTakenGreen
import com.example.util.formatEpochDateTime

@Composable
fun AnimatedCheckmarkCircle(
    triggerKey: Any,
    size: Dp = 48.dp,
    circleColor: Color = StatusTakenGreen,
    haloColor: Color = StatusTakenGreen,
    checkColor: Color = Color.White,
    modifier: Modifier = Modifier
) {
    val drawProgress = remember { Animatable(0f) }
    val scaleAnim = remember { Animatable(0.82f) }
    val haloAlpha = remember { Animatable(0.22f) }

    LaunchedEffect(triggerKey) {
        drawProgress.snapTo(0f)
        scaleAnim.snapTo(0.82f)
        haloAlpha.snapTo(0.36f)
        scaleAnim.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessMediumLow
            )
        )
        drawProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing)
        )
        haloAlpha.animateTo(
            targetValue = 0.18f,
            animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing)
        )
    }

    Box(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scaleAnim.value
                scaleY = scaleAnim.value
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val outerRadius = this.size.minDimension / 2f
            val innerRadius = outerRadius * 0.78f

            drawCircle(
                color = haloColor.copy(alpha = haloAlpha.value),
                radius = outerRadius
            )
            drawCircle(
                color = circleColor,
                radius = innerRadius
            )

            val fullPath = Path().apply {
                moveTo(this@Canvas.size.width * 0.29f, this@Canvas.size.height * 0.52f)
                lineTo(this@Canvas.size.width * 0.44f, this@Canvas.size.height * 0.67f)
                lineTo(this@Canvas.size.width * 0.72f, this@Canvas.size.height * 0.36f)
            }
            val measure = PathMeasure().apply { setPath(fullPath, false) }
            val segmentPath = Path()
            measure.getSegment(
                startDistance = 0f,
                stopDistance = measure.length * drawProgress.value,
                destination = segmentPath,
                startWithMoveTo = true
            )

            drawPath(
                path = segmentPath,
                color = checkColor,
                style = Stroke(
                    width = (this@Canvas.size.minDimension * 0.105f).coerceAtLeast(3.dp.toPx()),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        }
    }
}

@Composable
fun CloudBackupConfirmationBanner(
    visible: Boolean,
    syncStatus: CloudSyncStatus,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(260)) + expandVertically(tween(260)),
        exit = fadeOut(tween(240)) + shrinkVertically(tween(240)),
        modifier = modifier
    ) {
        when (syncStatus) {
            is CloudSyncStatus.Syncing -> {
                Surface(
                    color = ClinicalBlueContainer,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, ClinicalBlue.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { contentDescription = syncStatus.label }
                        .testTag("cloud_syncing_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 3.dp,
                            color = ClinicalBlue
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Backing Up to Cloud...",
                                style = MaterialTheme.typography.titleSmall,
                                color = ClinicalBlue,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = syncStatus.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            is CloudSyncStatus.BackedUp -> {
                Surface(
                    color = StatusTakenBg,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.5.dp, StatusTakenGreen.copy(alpha = 0.45f)),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics {
                            contentDescription = "Cloud backup confirmed. ${syncStatus.summary}"
                        }
                        .testTag("cloud_backup_success_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AnimatedCheckmarkCircle(
                            triggerKey = syncStatus.eventId,
                            size = 46.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Backed Up Safely",
                                style = MaterialTheme.typography.titleMedium,
                                color = StatusTakenGreen,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = syncStatus.summary,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("dismiss_sync_banner_button")
                        ) {
                            Text(
                                text = "OK",
                                style = MaterialTheme.typography.labelLarge,
                                color = StatusTakenGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            is CloudSyncStatus.Error -> {
                Surface(
                    color = SosSoftAccent,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, SosAccent.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("cloud_sync_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = "Sync warning",
                            tint = SosAccent,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = syncStatus.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SosAccent,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                            Text("OK", color = SosAccent)
                        }
                    }
                }
            }

            CloudSyncStatus.Idle -> Unit
        }
    }
}

@Composable
fun TopBarSyncPill(
    syncStatus: CloudSyncStatus,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (bg, fg, label) = when (syncStatus) {
        is CloudSyncStatus.Syncing -> Triple(ClinicalBlueContainer, ClinicalBlue, "Syncing")
        is CloudSyncStatus.BackedUp -> Triple(StatusTakenBg, StatusTakenGreen, "Backed up")
        is CloudSyncStatus.Error -> Triple(SosSoftAccent, SosAccent, "Sync issue")
        CloudSyncStatus.Idle -> Triple(ClinicalBlueContainer, ClinicalBlue, "Cloud")
    }

    Surface(
        color = bg,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
            .height(48.dp)
            .clickable(onClick = onClick)
            .semantics { contentDescription = "Cloud sync status: $label. Tap to open sync details." }
            .testTag("top_bar_sync_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            when (syncStatus) {
                is CloudSyncStatus.Syncing -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.5.dp,
                        color = ClinicalBlue
                    )
                }
                is CloudSyncStatus.BackedUp -> {
                    AnimatedCheckmarkCircle(
                        triggerKey = syncStatus.eventId,
                        size = 22.dp
                    )
                }
                is CloudSyncStatus.Error -> {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = SosAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
                CloudSyncStatus.Idle -> {
                    Icon(
                        imageVector = CareIcons.CloudSync,
                        contentDescription = null,
                        tint = ClinicalBlue,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun CloudSyncStatusCard(
    syncStatus: CloudSyncStatus,
    totalBackedUpRecords: Int,
    onVerifySync: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSyncing = syncStatus is CloudSyncStatus.Syncing
    val backedUp = syncStatus as? CloudSyncStatus.BackedUp
    val error = syncStatus as? CloudSyncStatus.Error

    Surface(
        color = when {
            backedUp != null -> StatusTakenBg
            error != null -> SosSoftAccent
            else -> ClinicalBlueContainer.copy(alpha = 0.65f)
        },
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            when {
                backedUp != null -> StatusTakenGreen.copy(alpha = 0.4f)
                error != null -> SosAccent.copy(alpha = 0.4f)
                else -> ClinicalBlue.copy(alpha = 0.25f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("cloud_sync_status_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when {
                    isSyncing -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(40.dp),
                            strokeWidth = 3.dp,
                            color = ClinicalBlue
                        )
                    }
                    backedUp != null -> {
                        AnimatedCheckmarkCircle(
                            triggerKey = backedUp.eventId,
                            size = 46.dp
                        )
                    }
                    error != null -> {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = "Backup error",
                            tint = SosAccent,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    else -> {
                        Icon(
                            imageVector = CareIcons.CloudDone,
                            contentDescription = "Cloud backup ready",
                            tint = ClinicalBlue,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = when {
                            isSyncing -> "Backing Up Medication Data..."
                            backedUp != null -> "Multi-Device Cloud Backup Active"
                            error != null -> "Cloud Sync Attention Needed"
                            else -> "Encrypted Cloud Backup Ready"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            backedUp != null -> StatusTakenGreen
                            error != null -> SosAccent
                            else -> ClinicalBlue
                        }
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            isSyncing -> (syncStatus as CloudSyncStatus.Syncing).label
                            backedUp != null -> "$totalBackedUpRecords encrypted record(s) backed up · ${formatEpochDateTime(backedUp.syncedAtMillis)}"
                            error != null -> error.message
                            else -> "$totalBackedUpRecords encrypted record(s) synced with your account"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            OutlinedButton(
                onClick = onVerifySync,
                enabled = !isSyncing,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("verify_cloud_sync_button")
            ) {
                Icon(
                    imageVector = if (backedUp != null) CareIcons.CloudDone else CareIcons.CloudSync,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isSyncing) "Verifying Backup..." else "Verify & Back Up Now",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
