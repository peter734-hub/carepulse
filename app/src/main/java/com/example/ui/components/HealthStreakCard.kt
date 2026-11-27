package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.HealthStreakStats
import com.example.ui.theme.CareIcons
import com.example.ui.theme.ClinicalBlue
import com.example.ui.theme.ClinicalBlueContainer
import com.example.ui.theme.StatusTakenBg
import com.example.ui.theme.StatusTakenGreen

@Composable
fun HealthStreakCard(
    stats: HealthStreakStats,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = stats.todayProgress,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "streak_progress"
    )

    val calmHaloAlpha = remember { Animatable(0f) }
    LaunchedEffect(stats.regimenCompletedToday) {
        if (stats.regimenCompletedToday) {
            calmHaloAlpha.animateTo(0.36f, tween(durationMillis = 500, easing = FastOutSlowInEasing))
            calmHaloAlpha.animateTo(0.18f, tween(durationMillis = 700, easing = FastOutSlowInEasing))
        } else {
            calmHaloAlpha.snapTo(0f)
        }
    }

    val ringColor = if (stats.regimenCompletedToday) StatusTakenGreen else ClinicalBlue
    val trackColor = if (stats.regimenCompletedToday) StatusTakenBg else ClinicalBlueContainer

    Card(
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(24.dp),
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Health Streak: ${stats.consecutiveDays} consecutive days. Today ${stats.takenToday} of ${stats.scheduledToday} doses taken."
            }
            .testTag("health_streak_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier.size(92.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeWidth = 11.dp.toPx()
                        val inset = strokeWidth / 2f + 4.dp.toPx()
                        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
                        val topLeft = Offset(inset, inset)

                        // Calm celebratory halo when daily regimen is complete
                        if (stats.regimenCompletedToday && calmHaloAlpha.value > 0f) {
                            drawCircle(
                                color = StatusTakenGreen.copy(alpha = calmHaloAlpha.value),
                                radius = size.minDimension / 2f
                            )
                        }

                        // Background ring track
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )

                        // Progress arc
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * animatedProgress,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                        )
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (stats.scheduledToday > 0) "${stats.takenToday}/${stats.scheduledToday}" else "0",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = ringColor
                        )
                        Text(
                            text = "Today",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = CareIcons.LocalFire,
                            contentDescription = null,
                            tint = if (stats.consecutiveDays > 0) StatusTakenGreen else ClinicalBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Health Streak",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (stats.consecutiveDays == 1) "1 consecutive day"
                        else "${stats.consecutiveDays} consecutive days",
                        style = MaterialTheme.typography.headlineSmall,
                        color = ringColor
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when {
                            stats.scheduledToday == 0 -> "Add your daily pills to start building a streak."
                            stats.regimenCompletedToday -> "All doses for today completed calmly!"
                            else -> "${stats.scheduledToday - stats.takenToday} dose(s) remaining today."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(
                visible = stats.regimenCompletedToday,
                enter = fadeIn(tween(500)) + expandVertically(tween(500))
            ) {
                Surface(
                    color = StatusTakenBg,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = CareIcons.Sparkle,
                            contentDescription = "Daily regimen completed celebration",
                            tint = StatusTakenGreen
                        )
                        Text(
                            text = "Well done! Daily medication regimen complete.",
                            style = MaterialTheme.typography.titleSmall,
                            color = StatusTakenGreen
                        )
                    }
                }
            }
        }
    }
}
