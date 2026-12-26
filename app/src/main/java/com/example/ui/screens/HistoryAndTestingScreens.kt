package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Assessment
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AlertEvent
import com.example.data.CrossingRequest
import com.example.data.CrossingStatus
import com.example.data.GeoUtils
import com.example.data.PerformanceStats
import com.example.data.UserRole
import com.example.ui.components.ErrorBanner
import com.example.ui.components.MetricCard
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavySurface
import com.example.ui.theme.OnCyan
import com.example.ui.theme.SafetyAmber
import com.example.ui.theme.SafetyEmerald
import com.example.ui.theme.SafetyRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun AlertHistoryScreen(
    role: UserRole,
    ownRequests: List<CrossingRequest>,
    alertEvents: List<AlertEvent>,
    nowMillis: Long,
    errorMessage: String? = null,
    onDeleteRequest: (String) -> Unit,
    onDeleteAlertEvent: (String) -> Unit,
    onToggleFalseAlert: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fmt = remember { SimpleDateFormat("dd MMM, HH:mm:ss", Locale.US) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.History, contentDescription = null, tint = CyanPulse)
            Text(
                text = "Alert History",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )
        }
        Text(
            text = if (role == UserRole.PEDESTRIAN) {
                "Your recorded crossing requests and privacy deletion controls."
            } else {
                "Crossing alerts received on your device. Flag false alert observations post-ride."
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )

        if (errorMessage != null) {
            ErrorBanner(message = errorMessage)
        }

        if (role == UserRole.PEDESTRIAN) {
            if (ownRequests.isEmpty()) {
                EmptyDataCard("No crossing requests recorded yet.")
            } else {
                ownRequests.forEach { req ->
                    val statusColor = when {
                        req.parsedStatus == CrossingStatus.CANCELLED -> SafetyRed
                        req.isExpired(nowMillis) -> TextSecondary
                        else -> SafetyAmber
                    }
                    val statusLabel = when {
                        req.parsedStatus == CrossingStatus.CANCELLED -> "CANCELLED"
                        req.isExpired(nowMillis) -> "EXPIRED"
                        else -> "ACTIVE (${req.remainingSeconds(nowMillis)}s)"
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = NavyCard),
                        border = BorderStroke(1.dp, NavyBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                StatusPill(label = statusLabel, color = statusColor)
                                Text(
                                    text = req.createdAt?.toDate()?.let { fmt.format(it) } ?: "Saving...",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = "Accuracy ±${req.accuracyMetres.toInt()} m • Geohash ${req.geohash}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                )
                            }
                            IconButton(
                                onClick = { onDeleteRequest(req.requestId) },
                                modifier = Modifier.testTag("delete_request_${req.requestId}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete request record",
                                    tint = SafetyRed,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            if (alertEvents.isEmpty()) {
                EmptyDataCard("No rider alert events recorded yet.")
            } else {
                alertEvents.forEach { ev ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = NavyCard),
                        border = BorderStroke(1.dp, NavyBorder),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Approx. ${GeoUtils.formatDistance(ev.approximateDistanceMetres)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = CyanPulse,
                                    fontWeight = FontWeight.Bold,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (ev.falseAlert) {
                                        StatusPill(label = "FALSE ALERT", color = SafetyAmber)
                                    }
                                    IconButton(
                                        onClick = { onDeleteAlertEvent(ev.eventId) },
                                        modifier = Modifier.testTag("delete_alert_event_${ev.eventId}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.DeleteOutline,
                                            contentDescription = "Delete alert event",
                                            tint = SafetyRed,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = ev.receivedAt?.toDate()?.let { fmt.format(it) } ?: "Recording...",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                            )
                            Text(
                                text = "${ev.parsedAlertType.label} • Heading: ${if (ev.headingAvailable) "Yes" else "No"}${ev.deliveryDelayMillis?.let { " • Delay ${it} ms" } ?: ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                            TextButton(
                                onClick = { onToggleFalseAlert(ev.eventId, !ev.falseAlert) },
                                modifier = Modifier.testTag("toggle_false_alert_${ev.eventId}"),
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Flag,
                                    contentDescription = null,
                                    tint = SafetyAmber,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (ev.falseAlert) "Remove False Alert Flag" else "Flag as False Alert",
                                    color = SafetyAmber,
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
fun TestingDashboardScreen(
    stats: PerformanceStats,
    errorMessage: String? = null,
    onBuildCsv: () -> String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Outlined.Assessment, contentDescription = null, tint = CyanPulse)
            Column {
                Text(
                    text = "Testing Dashboard",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                )
                Text(
                    text = "Team CYBERPUNKS • Prototype test observations only",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        SafetyNoticeBanner(
            text = "Metrics below reflect real recorded Firestore records only. Demo Mode simulations are excluded. Treat these as prototype test observations, not verified safety outcomes.",
        )

        if (errorMessage != null) {
            ErrorBanner(message = errorMessage)
        }

        if (!stats.hasData) {
            EmptyDataCard("No real testing data available yet.")
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricCard(
                    label = "Total Requests",
                    value = stats.totalRequests.toString(),
                    subtitle = "${stats.activeRequests} active now",
                    modifier = Modifier.weight(1f),
                    accent = CyanPulse,
                )
                MetricCard(
                    label = "Alert Events",
                    value = stats.totalAlertEvents.toString(),
                    subtitle = "${stats.falseAlertCount} false flagged",
                    modifier = Modifier.weight(1f),
                    accent = SafetyEmerald,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricCard(
                    label = "Avg Delivery Delay",
                    value = stats.averageDeliveryDelayMs?.let { "${it} ms" } ?: "--",
                    subtitle = "Server timestamps",
                    modifier = Modifier.weight(1f),
                    accent = SafetyAmber,
                )
                MetricCard(
                    label = "Avg GPS Accuracy",
                    value = stats.averageGpsAccuracyMetres?.let { "±${"%.1f".format(Locale.US, it)} m" } ?: "--",
                    subtitle = "Testing limit 50 m",
                    modifier = Modifier.weight(1f),
                    accent = CyanPulse,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricCard(
                    label = "Avg Alert Distance",
                    value = stats.averageAlertDistanceMetres?.let { GeoUtils.formatDistance(it) } ?: "--",
                    modifier = Modifier.weight(1f),
                    accent = TextPrimary,
                )
                MetricCard(
                    label = "Cancelled / Expired",
                    value = "${stats.cancelledRequests} / ${stats.expiredRequests}",
                    modifier = Modifier.weight(1f),
                    accent = SafetyRed,
                )
            }
        }

        Button(
            onClick = {
                val csv = onBuildCsv()
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/csv"
                    putExtra(Intent.EXTRA_SUBJECT, "CrossAlert Prototype Testing Export")
                    putExtra(Intent.EXTRA_TEXT, csv)
                }
                try {
                    context.startActivity(Intent.createChooser(shareIntent, "Export CrossAlert CSV"))
                } catch (_: ActivityNotFoundException) {
                    // No compatible share target installed on this device
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("export_csv_button"),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = OnCyan),
        ) {
            Icon(
                imageVector = Icons.Outlined.Download,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("EXPORT CSV OBSERVATIONS", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun EmptyDataCard(message: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = NavySurface,
        border = BorderStroke(1.dp, NavyBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            Text(
                text = "Run a live test with two accounts to populate real observations.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}
