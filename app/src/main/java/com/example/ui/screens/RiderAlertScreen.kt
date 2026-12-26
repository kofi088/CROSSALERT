package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.CrossAlertConfig
import com.example.data.GeoUtils
import com.example.data.NearbyAlertMatch
import com.example.ui.components.MetricCard
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyCard
import com.example.ui.theme.SafetyAmber
import com.example.ui.theme.SafetyRed
import com.example.ui.theme.SafetyRedBright
import com.example.ui.theme.SafetyRedContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RiderAlertScreen(
    alert: NearbyAlertMatch,
    onDismiss: () -> Unit,
    onToggleFalseAlert: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler { onDismiss() }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SafetyRedContainer, NavyAbyss),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    modifier = Modifier.size(104.dp),
                    shape = CircleShape,
                    color = SafetyRed.copy(alpha = 0.25f),
                    border = BorderStroke(3.dp, SafetyRedBright),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = "Pedestrian crossing warning",
                            tint = SafetyRedBright,
                            modifier = Modifier.size(56.dp),
                        )
                    }
                }

                Text(
                    text = "PEDESTRIAN CROSSING REQUEST NEARBY",
                    style = MaterialTheme.typography.displayMedium,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Slow down and watch for pedestrians.",
                    style = MaterialTheme.typography.titleMedium,
                    color = SafetyAmber,
                    textAlign = TextAlign.Center,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricCard(
                        label = "Approx. Distance",
                        value = GeoUtils.formatDistance(alert.distanceMetres),
                        modifier = Modifier.weight(1f),
                        accent = SafetyRedBright,
                    )
                    MetricCard(
                        label = "Alert Time",
                        value = timeFmt.format(Date(alert.alertTimeMillis)),
                        modifier = Modifier.weight(1f),
                        accent = SafetyAmber,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MetricCard(
                        label = "GPS Accuracy",
                        value = "±${alert.riderAccuracyMetres.toInt()} m",
                        subtitle = "Ped: ±${alert.request.accuracyMetres.toInt()} m",
                        modifier = Modifier.weight(1f),
                        accent = TextPrimary,
                    )
                    MetricCard(
                        label = "Alert Status",
                        value = alert.alertType.label,
                        subtitle = if (alert.recordedEventId != null) "Event recorded" else "Recording...",
                        modifier = Modifier.weight(1f),
                        accent = SafetyAmber,
                    )
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = NavyCard.copy(alpha = 0.85f)),
                    border = BorderStroke(1.dp, SafetyAmber.copy(alpha = 0.5f)),
                ) {
                    Text(
                        text = alert.headingStatusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SafetyNoticeBanner(
                    text = CrossAlertConfig.RIDER_SAFETY_INSTRUCTION,
                    isCritical = true,
                )

                val eventId = alert.recordedEventId
                if (eventId != null) {
                    OutlinedButton(
                        onClick = { onToggleFalseAlert(eventId, !alert.flaggedFalseAlert) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("flag_false_alert_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SafetyAmber),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Flag,
                            contentDescription = null,
                            tint = SafetyAmber,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (alert.flaggedFalseAlert) "FLAGGED AS FALSE ALERT (TAP TO UNDO)" else "REPORT FALSE ALERT (POST-RIDE)",
                            style = MaterialTheme.typography.labelSmall,
                            color = SafetyAmber,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("dismiss_rider_alert_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = SafetyRed),
                ) {
                    Text("RETURN TO DASHBOARD", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
