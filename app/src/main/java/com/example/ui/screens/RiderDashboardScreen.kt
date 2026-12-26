package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Vibration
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CrossAlertConfig
import com.example.data.GeoUtils
import com.example.data.GpsReading
import com.example.data.NearbyAlertMatch
import com.example.data.UserProfile
import com.example.services.AlertCapabilities
import com.example.services.LocationPermissionState
import com.example.ui.components.ErrorBanner
import com.example.ui.components.LocationPermissionExplanationDialog
import com.example.ui.components.MetricCard
import com.example.ui.components.ProximityRadarCanvas
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.CyanBright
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

@Composable
fun RiderDashboardScreen(
    profile: UserProfile,
    permissionState: LocationPermissionState,
    trackingActive: Boolean,
    listenerConnected: Boolean,
    listenerFromCache: Boolean,
    localGps: GpsReading?,
    nearbyMatches: List<NearbyAlertMatch>,
    alertCapabilities: AlertCapabilities,
    warningRadiusMetres: Double,
    maxAccuracyMetres: Double,
    errorMessage: String?,
    onRefreshPermission: () -> Unit,
    onStartRiderMode: () -> Unit,
    onStopRiderMode: () -> Unit,
    onEnableVoiceAlert: () -> Unit,
    onDisableVoiceAlert: () -> Unit,
    onOpenAlertDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPermissionDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        onRefreshPermission()
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            onStartRiderMode()
        }
    }

    if (showPermissionDialog) {
        LocationPermissionExplanationDialog(
            isRider = true,
            onContinue = {
                showPermissionDialog = false
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION,
                    ),
                )
            },
            onDismiss = { showPermissionDialog = false },
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Rider Header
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
                            text = "Rider: ${profile.displayName.ifBlank { "Two-Wheeler Rider" }}",
                            style = MaterialTheme.typography.headlineMedium,
                            color = TextPrimary,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TwoWheeler,
                                contentDescription = null,
                                tint = SafetyAmber,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Two-Wheeler Rider Mode",
                                style = MaterialTheme.typography.labelMedium,
                                color = SafetyAmber,
                            )
                        }
                    }
                    StatusPill(
                        label = if (trackingActive) "TRACKING ON" else "STOPPED",
                        color = if (trackingActive) SafetyEmerald else TextSecondary,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val syncLabel = when {
                        !trackingActive -> "Listener idle"
                        !listenerConnected -> "Connecting to Firestore..."
                        listenerFromCache -> "OFFLINE • Cached"
                        else -> "LIVE • Server synced"
                    }
                    val syncColor = when {
                        !trackingActive -> TextSecondary
                        !listenerConnected -> SafetyAmber
                        listenerFromCache -> SafetyAmber
                        else -> SafetyEmerald
                    }
                    StatusPill(label = syncLabel, color = syncColor)
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = CyanPulse,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Foreground only • Rider GPS stays on this device",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanBright,
                    )
                }
            }
        }

        // Start / Stop Rider Mode Primary Button
        Button(
            onClick = {
                if (trackingActive) {
                    onStopRiderMode()
                } else {
                    onRefreshPermission()
                    when (permissionState) {
                        LocationPermissionState.GRANTED,
                        LocationPermissionState.LOCATION_DISABLED,
                        -> onStartRiderMode()
                        LocationPermissionState.DENIED,
                        LocationPermissionState.COARSE_ONLY,
                        -> showPermissionDialog = true
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .testTag(if (trackingActive) "stop_rider_mode_button" else "start_rider_mode_button"),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (trackingActive) SafetyRed else CyanPulse,
                contentColor = if (trackingActive) TextPrimary else OnCyan,
            ),
        ) {
            Icon(
                imageVector = if (trackingActive) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (trackingActive) "STOP RIDER MODE" else "START RIDER MODE",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        // Voice & Vibration Readiness Row
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = NavySurface),
            border = BorderStroke(1.dp, NavyBorder),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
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
                            imageVector = if (alertCapabilities.voiceEnabled) {
                                Icons.AutoMirrored.Filled.VolumeUp
                            } else {
                                Icons.AutoMirrored.Filled.VolumeOff
                            },
                            contentDescription = null,
                            tint = if (alertCapabilities.voiceEnabled) SafetyEmerald else TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                        Column {
                            Text(
                                text = "Voice Alert",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary,
                            )
                            Text(
                                text = alertCapabilities.voiceStatusMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = {
                            if (alertCapabilities.voiceEnabled) onDisableVoiceAlert() else onEnableVoiceAlert()
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("enable_voice_alert_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (alertCapabilities.voiceEnabled) SafetyEmerald else CyanPulse,
                        ),
                    ) {
                        Text(
                            text = if (alertCapabilities.voiceEnabled) "MUTE" else "ENABLE",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (alertCapabilities.voiceEnabled) SafetyEmerald else CyanBright,
                            maxLines = 1,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Vibration,
                        contentDescription = null,
                        tint = if (alertCapabilities.vibrationSupported) SafetyEmerald else SafetyAmber,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (alertCapabilities.vibrationSupported) {
                            "Vibration supported on this device"
                        } else {
                            "Vibration unsupported — visual warning remains active"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
        }

        if (errorMessage != null) {
            ErrorBanner(message = errorMessage)
        }

        // Live Radar Canvas
        ProximityRadarCanvas(
            isActive = trackingActive,
            radiusMetres = warningRadiusMetres,
            matches = nearbyMatches,
        )

        // GPS Telemetry Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val accText = localGps?.let { "±${it.accuracyMetres.toInt()} m" } ?: "--"
            val accColor = when {
                localGps == null -> TextSecondary
                localGps.accuracyMetres <= maxAccuracyMetres -> SafetyEmerald
                else -> SafetyAmber
            }
            MetricCard(
                label = "GPS Accuracy",
                value = accText,
                subtitle = "Limit ${maxAccuracyMetres.toInt()} m",
                modifier = Modifier.weight(1f),
                accent = accColor,
            )
            MetricCard(
                label = "Warning Radius",
                value = GeoUtils.formatDistance(warningRadiusMetres),
                subtitle = "Prototype testing",
                modifier = Modifier.weight(1f),
                accent = CyanPulse,
            )
        }

        // Heading Status Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = NavySurface,
            border = BorderStroke(1.dp, NavyBorder),
        ) {
            val headingText = when {
                !trackingActive -> "Start Rider Mode to evaluate local GPS heading (optional experimental cue)."
                localGps?.hasValidHeading == true ->
                    "GPS heading available: ${localGps.bearingDegrees?.toInt()}° (experimental cue only — never guarantees collision course)."
                else ->
                    "GPS heading unavailable while stationary. Proximity warnings remain active."
            }
            Text(
                text = headingText,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(14.dp),
            )
        }

        // Nearby Active Crossing Requests List
        if (nearbyMatches.isNotEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SafetyRed.copy(alpha = 0.14f)),
                border = BorderStroke(1.5.dp, SafetyRed),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "PEDESTRIAN CROSSING REQUEST NEARBY (${nearbyMatches.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = SafetyRed,
                        fontWeight = FontWeight.Bold,
                    )
                    nearbyMatches.forEach { match ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = NavyCard,
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Approx. ${GeoUtils.formatDistance(match.distanceMetres)} away • GPS ±${match.request.accuracyMetres.toInt()} m",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary,
                                )
                                Text(
                                    text = match.headingStatusText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                    Button(
                        onClick = onOpenAlertDetail,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_rider_alert_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = SafetyRed),
                    ) {
                        Text("VIEW FULL ALERT SCREEN", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // Mandatory Rider Safety Instruction
        SafetyNoticeBanner(
            text = CrossAlertConfig.RIDER_SAFETY_INSTRUCTION,
            isCritical = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}
