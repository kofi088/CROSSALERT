package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.AlertEvent
import com.example.data.CrossAlertConfig
import com.example.data.CrossingRequest
import com.example.data.GeoUtils
import com.example.data.GpsReading
import com.example.data.UserProfile
import com.example.services.LocationPermissionState
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LocationPermissionExplanationDialog
import com.example.ui.components.MetricCard
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.SuccessBanner
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.NavyBase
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
import java.util.Date
import java.util.Locale

@Composable
fun PedestrianDashboardScreen(
    profile: UserProfile,
    permissionState: LocationPermissionState,
    gpsReading: GpsReading?,
    gpsBusy: Boolean,
    isSubmitting: Boolean,
    activeRequest: CrossingRequest?,
    acknowledgementsForActive: List<AlertEvent>,
    nowMillis: Long,
    statusMessage: String?,
    errorMessage: String?,
    maxAccuracyMetres: Double,
    onRefreshPermission: () -> Unit,
    onRefreshLocation: () -> Unit,
    onRequestCrossingAlert: () -> Unit,
    onCancelRequest: (CrossingRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showExplainDialog by remember { mutableStateOf(false) }
    var pendingActionAfterPermission by remember { mutableStateOf<(() -> Unit)?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        onRefreshPermission()
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            pendingActionAfterPermission?.invoke()
        }
        pendingActionAfterPermission = null
    }

    fun ensurePermissionThen(action: () -> Unit) {
        onRefreshPermission()
        when (permissionState) {
            LocationPermissionState.GRANTED,
            LocationPermissionState.LOCATION_DISABLED,
            -> action()
            LocationPermissionState.DENIED,
            LocationPermissionState.COARSE_ONLY,
            -> {
                pendingActionAfterPermission = action
                showExplainDialog = true
            }
        }
    }

    if (showExplainDialog) {
        LocationPermissionExplanationDialog(
            isRider = false,
            onContinue = {
                showExplainDialog = false
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            },
            onDismiss = {
                showExplainDialog = false
                pendingActionAfterPermission = null
            },
        )
    }

    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Welcome Header
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = NavyCard),
            border = BorderStroke(1.dp, NavyBorder),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Hello, ${profile.displayName.ifBlank { "Pedestrian" }}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                                contentDescription = null,
                                tint = CyanPulse,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Pedestrian Mode",
                                style = MaterialTheme.typography.labelMedium,
                                color = CyanBright,
                            )
                        }
                    }
                    StatusPill(
                        label = if (activeRequest != null) "ALERT ACTIVE" else "READY",
                        color = if (activeRequest != null) SafetyAmber else SafetyEmerald,
                    )
                }

                val permLabel = when (permissionState) {
                    LocationPermissionState.GRANTED -> "Location: Precise granted"
                    LocationPermissionState.COARSE_ONLY -> "Location: Approximate only"
                    LocationPermissionState.DENIED -> "Location: Permission needed"
                    LocationPermissionState.LOCATION_DISABLED -> "Location: GPS turned off"
                }
                val permColor = when (permissionState) {
                    LocationPermissionState.GRANTED -> SafetyEmerald
                    LocationPermissionState.COARSE_ONLY -> SafetyAmber
                    LocationPermissionState.DENIED -> SafetyAmber
                    LocationPermissionState.LOCATION_DISABLED -> SafetyRed
                }
                StatusPill(label = permLabel, color = permColor)
            }
        }

        // Active Crossing Request Card (with 90s countdown)
        if (activeRequest != null) {
            val remaining = activeRequest.remainingSeconds(nowMillis)
            val progress = (remaining.toFloat() / CrossAlertConfig.REQUEST_TTL_SECONDS.toFloat())
                .coerceIn(0f, 1f)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("active_crossing_request_card"),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = NavyBase),
                border = BorderStroke(2.dp, SafetyAmber),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "CROSSING REQUEST ACTIVE",
                        style = MaterialTheme.typography.titleLarge,
                        color = SafetyAmber,
                        fontWeight = FontWeight.Bold,
                    )

                    Box(
                        modifier = Modifier.size(126.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawArc(
                                color = NavyBorder,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = Stroke(width = 12.dp.toPx()),
                            )
                            drawArc(
                                color = if (remaining <= 20) SafetyRed else SafetyAmber,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${remaining}s",
                                style = MaterialTheme.typography.displayMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = "remaining",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            label = "Created",
                            value = activeRequest.createdAt?.toDate()?.let { timeFmt.format(it) } ?: "Pending",
                            modifier = Modifier.weight(1f),
                            accent = CyanPulse,
                        )
                        MetricCard(
                            label = "Rider Acks",
                            value = acknowledgementsForActive.size.toString(),
                            subtitle = "Recorded events",
                            modifier = Modifier.weight(1f),
                            accent = if (acknowledgementsForActive.isNotEmpty()) SafetyEmerald else TextSecondary,
                        )
                    }

                    Text(
                        text = "GPS ±${activeRequest.accuracyMetres.toInt()} m • Geohash ${activeRequest.geohash}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )

                    OutlinedButton(
                        onClick = { onCancelRequest(activeRequest) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("cancel_request_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, SafetyRed),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Cancel,
                            contentDescription = null,
                            tint = SafetyRed,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "CANCEL REQUEST",
                            style = MaterialTheme.typography.labelLarge,
                            color = SafetyRed,
                        )
                    }
                }
            }
        } else {
            // Primary Action CTA
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = NavyCard,
                border = BorderStroke(1.dp, NavyBorder),
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Ready to Cross?",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Broadcast a temporary 90-second alert to nearby participating riders. GPS accuracy must be within ${maxAccuracyMetres.toInt()} m.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = { ensurePermissionThen(onRequestCrossingAlert) },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(68.dp)
                            .testTag("request_crossing_alert_button"),
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CyanPulse,
                            contentColor = OnCyan,
                        ),
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                color = OnCyan,
                                strokeWidth = 3.dp,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("OBTAINING GPS...", style = MaterialTheme.typography.labelLarge)
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "REQUEST CROSSING ALERT",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        if (statusMessage != null) {
            SuccessBanner(message = statusMessage)
        }
        if (errorMessage != null) {
            ErrorBanner(message = errorMessage)
        }

        // Current GPS Location Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = NavySurface),
            border = BorderStroke(1.dp, NavyBorder),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.GpsFixed,
                            contentDescription = null,
                            tint = CyanPulse,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Current Location",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { ensurePermissionThen(onRefreshLocation) },
                        enabled = !gpsBusy,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("refresh_location_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.6f)),
                    ) {
                        if (gpsBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = CyanPulse,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Refresh location",
                                tint = CyanPulse,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "REFRESH",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanBright,
                            maxLines = 1,
                        )
                    }
                }

                if (gpsReading != null) {
                    val accGood = gpsReading.accuracyMetres <= maxAccuracyMetres
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            label = "Latitude",
                            value = GeoUtils.formatCoord(gpsReading.latitude),
                            modifier = Modifier.weight(1f),
                        )
                        MetricCard(
                            label = "Longitude",
                            value = GeoUtils.formatCoord(gpsReading.longitude),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Accuracy: ±${gpsReading.accuracyMetres.toInt()} m (limit ${maxAccuracyMetres.toInt()} m)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (accGood) SafetyEmerald else SafetyAmber,
                        )
                        Text(
                            text = timeFmt.format(Date(gpsReading.timestampMillis)),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                } else {
                    Text(
                        text = "No GPS fix captured yet. Tap Refresh Location or Request Crossing Alert when ready.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        // Mandatory Safety Disclaimer
        SafetyNoticeBanner(
            text = CrossAlertConfig.PEDESTRIAN_SAFETY_MESSAGE,
            isCritical = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}
