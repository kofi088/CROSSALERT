package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.UserProfile
import com.example.ui.components.CrossAlertLogoMark
import com.example.ui.components.ErrorBanner
import com.example.ui.components.SafetyNoticeBanner
import com.example.ui.components.StatusPill
import com.example.ui.components.SuccessBanner
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavySurface
import com.example.ui.theme.OnCyan
import com.example.ui.theme.SafetyAmber
import com.example.ui.theme.SafetyRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ProfileSettingsScreen(
    profile: UserProfile,
    warningRadiusMetres: Double,
    maxAccuracyMetres: Double,
    isSaving: Boolean,
    feedbackMessage: String?,
    feedbackIsError: Boolean = false,
    onUpdateDisplayName: (String) -> Unit,
    onUpdateWarningRadius: (Double) -> Unit,
    onOpenAbout: () -> Unit,
    onDeleteProfile: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var nameInput by remember(profile.displayName) { mutableStateOf(profile.displayName) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = NavyCard,
            title = { Text("Delete Profile Data?", color = TextPrimary) },
            text = {
                Text(
                    "This deletes your CrossAlert profile document from Firestore and signs you out. You will be asked to choose a role if you sign in again.",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteProfile()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SafetyRed),
                ) {
                    Text("Delete & Sign Out")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            },
        )
    }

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
            Icon(Icons.Outlined.Person, contentDescription = null, tint = CyanPulse)
            Text(
                text = "Profile & Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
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
                    Text("Account Role", style = MaterialTheme.typography.titleSmall, color = TextSecondary)
                    StatusPill(
                        label = profile.parsedRole?.label?.uppercase() ?: profile.role.uppercase(),
                        color = if (profile.role == "rider") SafetyAmber else CyanPulse,
                    )
                }
                Text(
                    text = "Email: ${profile.email.ifBlank { "Private Google account" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Text(
                    text = "Role selection is locked by Firestore Security Rules and cannot be altered through profile updates.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                )

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { if (it.length <= 100) nameInput = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("display_name_input"),
                )

                Button(
                    onClick = { onUpdateDisplayName(nameInput) },
                    enabled = nameInput.isNotBlank() && !isSaving,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("save_profile_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPulse, contentColor = OnCyan),
                ) {
                    Text("SAVE DISPLAY NAME", style = MaterialTheme.typography.labelLarge)
                }

                if (feedbackMessage != null) {
                    if (feedbackIsError) {
                        ErrorBanner(message = feedbackMessage)
                    } else {
                        SuccessBanner(message = feedbackMessage)
                    }
                }
            }
        }

        // Prototype Testing Configuration
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = NavySurface),
            border = BorderStroke(1.dp, NavyBorder),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Warning Radius (Prototype)", style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                    Text("${warningRadiusMetres.toInt()} m", style = MaterialTheme.typography.labelSmall, color = CyanBright)
                }
                Slider(
                    value = warningRadiusMetres.toFloat(),
                    onValueChange = { onUpdateWarningRadius(it.toDouble()) },
                    valueRange = 50f..500f,
                    modifier = Modifier.testTag("warning_radius_slider"),
                    colors = SliderDefaults.colors(thumbColor = CyanPulse, activeTrackColor = CyanPulse),
                )
                Text(
                    text = "Max GPS accuracy testing limit: ${maxAccuracyMetres.toInt()} m • Request TTL: ${CrossAlertConfig.REQUEST_TTL_SECONDS} s",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        // Navigation to About
        OutlinedButton(
            onClick = onOpenAbout,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("open_about_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.6f)),
        ) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = CyanPulse, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("ABOUT CROSSALERT & TEAM CYBERPUNKS", color = CyanBright)
        }

        // Sign Out
        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("sign_out_button"),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, NavyBorder),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Logout,
                contentDescription = null,
                tint = TextPrimary,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("SIGN OUT", color = TextPrimary)
        }

        // Privacy Deletion
        TextButton(
            onClick = { showDeleteConfirm = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("delete_profile_button"),
        ) {
            Icon(Icons.Outlined.DeleteForever, contentDescription = null, tint = SafetyRed, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Delete My Profile Data", color = SafetyRed)
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
fun AboutCrossAlertScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CrossAlertLogoMark(size = 48.dp)
            Column {
                Text("CROSSALERT", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
                Text(
                    "Road Safety Innovation Challenge 2027",
                    style = MaterialTheme.typography.bodySmall,
                    color = CyanBright,
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = NavyCard),
            border = BorderStroke(1.dp, NavyBorder),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Smartphone-Based Crossing Alert System", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Text("Organiser: Centre of Excellence for Road Safety (CoERS), IIT Madras", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("Theme: Protecting Two-Wheeler Riders and Pedestrians", style = MaterialTheme.typography.bodySmall, color = CyanBright)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = NavyCard),
            border = BorderStroke(1.dp, NavyBorder),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Team CYBERPUNKS", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                TeamRow("1. Kofi Anand N", "Team Leader and Project Researcher")
                TeamRow("2. Sabapathy S S", "Frontend Developer")
                TeamRow("3. Pavan Sreeram M", "Backend and Integration Developer")
                TeamRow("4. Nandhini K", "Testing and Documentation Lead")
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = NavySurface),
            border = BorderStroke(1.dp, NavyBorder),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Prototype Scope & Limitations", style = MaterialTheme.typography.titleMedium, color = SafetyAmber)
                Text("• Real-time alerts operate in the foreground while CrossAlert is open.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("• Background push notifications (FCM / Web Push VAPID) are a planned future enhancement requiring secure server-side dispatch.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("• Default 150 m warning radius and 50 m GPS accuracy threshold are prototype testing values, not certified safety thresholds.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("• Rider GPS coordinates stay on-device and are never uploaded to Firestore.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }

        SafetyNoticeBanner(
            text = "CrossAlert is a proof of concept for Team CYBERPUNKS, not a certified road safety product. It never guarantees a road is safe to cross.",
            icon = Icons.Outlined.Shield,
            isCritical = true,
        )
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun TeamRow(name: String, role: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = NavySurface,
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = TextPrimary, fontWeight = FontWeight.SemiBold)
            Text(role, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}
