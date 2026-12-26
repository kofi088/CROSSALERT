package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.TwoWheeler
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AlertType
import com.example.data.CrossAlertConfig
import com.example.data.CrossingRequest
import com.example.data.DemoSimulationState
import com.example.data.GeoUtils
import com.example.data.NearbyAlertMatch
import com.example.ui.components.DemoModePermanentBanner
import com.example.ui.components.MetricCard
import com.example.ui.components.ProximityRadarCanvas
import com.example.ui.components.SafetyNoticeBanner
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
fun DemoModeScreen(
    demoState: DemoSimulationState,
    onSelectTab: (Boolean) -> Unit,
    onStartSimulatedRequest: () -> Unit,
    onCancelSimulatedRequest: () -> Unit,
    onChangeDistance: (Double) -> Unit,
    onToggleHeading: (Boolean) -> Unit,
    onTriggerSampleAlert: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val simulatedMatches = if (demoState.simulatedAlertTriggered) {
        listOf(
            NearbyAlertMatch(
                request = CrossingRequest(
                    requestId = "demo_req",
                    latitude = demoState.simulatedLat,
                    longitude = demoState.simulatedLng,
                    accuracyMetres = demoState.simulatedAccuracyMetres,
                ),
                distanceMetres = demoState.simulatedDistanceMetres,
                bearingToPedestrianDeg = if (demoState.simulatedApproaching) 12.0 else 195.0,
                headingAvailable = demoState.simulatedHeadingAvailable,
                headingDeltaDeg = if (demoState.simulatedHeadingAvailable) {
                    if (demoState.simulatedApproaching) 12.0 else 165.0
                } else null,
                headingStatusText = if (demoState.simulatedHeadingAvailable) {
                    if (demoState.simulatedApproaching) {
                        "Simulated heading cue: approaching crossing area."
                    } else {
                        "Simulated heading cue: moving away from crossing area."
                    }
                } else {
                    CrossAlertConfig.HEADING_UNAVAILABLE_MESSAGE
                },
                riderAccuracyMetres = 8.0,
                alertType = AlertType.FULL,
                alertTimeMillis = demoState.lastSimulatedAlertTimeMillis ?: System.currentTimeMillis(),
            ),
        )
    } else {
        emptyList()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        DemoModePermanentBanner()

        Text(
            text = "Hackathon Presentation Simulator",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
        )
        Text(
            text = "All data on this screen is simulated strictly in memory. Nothing is saved to Firestore or included in real Testing Dashboard statistics.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )

        // Demo Role Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilterChip(
                selected = !demoState.activeTabIsRider,
                onClick = { onSelectTab(false) },
                label = { Text("Demo Pedestrian") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("demo_pedestrian_tab"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CyanPulse.copy(alpha = 0.22f),
                    selectedLabelColor = CyanBright,
                    selectedLeadingIconColor = CyanBright,
                ),
            )
            FilterChip(
                selected = demoState.activeTabIsRider,
                onClick = { onSelectTab(true) },
                label = { Text("Demo Rider") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.TwoWheeler,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("demo_rider_tab"),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = SafetyAmber.copy(alpha = 0.22f),
                    selectedLabelColor = SafetyAmber,
                    selectedLeadingIconColor = SafetyAmber,
                ),
            )
        }

        if (!demoState.activeTabIsRider) {
            // Demo Pedestrian Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = NavyCard),
                border = BorderStroke(1.dp, NavyBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Simulated Crossing Request",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        MetricCard(
                            label = "Sample Lat",
                            value = GeoUtils.formatCoord(demoState.simulatedLat),
                            modifier = Modifier.weight(1f),
                        )
                        MetricCard(
                            label = "Sample Lng",
                            value = GeoUtils.formatCoord(demoState.simulatedLng),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        text = "Sample GPS accuracy: ±${demoState.simulatedAccuracyMetres} m • CoERS IIT Madras Campus (simulated)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )

                    if (demoState.simulatedRequestActive) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = SafetyAmber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, SafetyAmber),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "SIMULATED REQUEST ACTIVE • ${demoState.simulatedCountdownSeconds}s left",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SafetyAmber,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Switch to Demo Rider to move the simulated rider into the 150 m warning zone.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextPrimary,
                                )
                            }
                        }
                        OutlinedButton(
                            onClick = onCancelSimulatedRequest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("demo_cancel_request_button"),
                            border = BorderStroke(1.dp, SafetyRed),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Cancel,
                                contentDescription = null,
                                tint = SafetyRed,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("CANCEL SIMULATED REQUEST", color = SafetyRed)
                        }
                    } else {
                        Button(
                            onClick = onStartSimulatedRequest,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("demo_start_request_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CyanPulse,
                                contentColor = OnCyan,
                            ),
                        ) {
                            Text(
                                text = "SIMULATE CROSSING REQUEST",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        } else {
            // Demo Rider Controls
            ProximityRadarCanvas(
                isActive = demoState.simulatedRequestActive,
                radiusMetres = CrossAlertConfig.WARNING_RADIUS_METRES,
                matches = simulatedMatches,
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = NavyCard),
                border = BorderStroke(1.dp, NavyBorder),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Simulated Rider Distance",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                        )
                        Text(
                            text = "${demoState.simulatedDistanceMetres.toInt()} m (${if (demoState.simulatedApproaching) "Approaching" else "Moving away"})",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (demoState.simulatedDistanceMetres <= 150.0) SafetyAmber else CyanBright,
                        )
                    }
                    Slider(
                        value = demoState.simulatedDistanceMetres.toFloat(),
                        onValueChange = { onChangeDistance(it.toDouble()) },
                        valueRange = 10f..250f,
                        modifier = Modifier.testTag("demo_distance_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = CyanPulse,
                            activeTrackColor = CyanPulse,
                        ),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Simulate GPS Heading Available",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                        )
                        Switch(
                            checked = demoState.simulatedHeadingAvailable,
                            onCheckedChange = onToggleHeading,
                            modifier = Modifier.testTag("demo_heading_switch"),
                            colors = SwitchDefaults.colors(checkedTrackColor = CyanPulse),
                        )
                    }

                    Button(
                        onClick = onTriggerSampleAlert,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("demo_trigger_alert_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = SafetyAmber, contentColor = OnCyan),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("TEST SAMPLE WARNING", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Simulated Alert Banner
            if (demoState.simulatedAlertTriggered) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = SafetyRed.copy(alpha = 0.18f),
                    border = BorderStroke(2.dp, SafetyRed),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = SafetyRed,
                            )
                            Text(
                                text = "SIMULATED: PEDESTRIAN CROSSING REQUEST NEARBY",
                                style = MaterialTheme.typography.titleSmall,
                                color = SafetyRed,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Text(
                            text = "Approx. ${demoState.simulatedDistanceMetres.toInt()} m away • ${if (demoState.simulatedHeadingAvailable) "Heading cue active" else CrossAlertConfig.HEADING_UNAVAILABLE_MESSAGE}",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                        )
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = NavySurface,
                    border = BorderStroke(1.dp, NavyBorder),
                ) {
                    Text(
                        text = if (demoState.simulatedRequestActive) {
                            "Rider is outside the 150 m warning radius (${demoState.simulatedDistanceMetres.toInt()} m). Drag slider below 150 m to trigger alert."
                        } else {
                            "No simulated request active. Start a Demo Pedestrian request or tap Trigger Sample Warning."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SafetyEmerald,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }

        SafetyNoticeBanner(
            text = "DEMO MODE RESULTS ARE NEVER SAVED OR COUNTED IN PERFORMANCE STATISTICS. Always label presentations clearly as simulated.",
            isCritical = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}
