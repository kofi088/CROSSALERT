package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.CrossAlertConfig
import com.example.data.GeoUtils
import com.example.data.NearbyAlertMatch
import com.example.ui.theme.CyanBright
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.NavyBorder
import com.example.ui.theme.NavyCard
import com.example.ui.theme.NavySurface
import com.example.ui.theme.SafetyAmber
import com.example.ui.theme.SafetyAmberContainer
import com.example.ui.theme.SafetyEmerald
import com.example.ui.theme.SafetyRed
import com.example.ui.theme.SafetyRedContainer
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.cos
import kotlin.math.sin

/**
 * Custom drawn CrossAlert vector logo mark: shield + radar arcs + crosswalk bars.
 */
@Composable
fun CrossAlertLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    accent: Color = CyanPulse,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height

        // Shield outline
        val shield = Path().apply {
            moveTo(w * 0.50f, h * 0.08f)
            lineTo(w * 0.88f, h * 0.22f)
            lineTo(w * 0.84f, h * 0.58f)
            cubicTo(w * 0.80f, h * 0.76f, w * 0.66f, h * 0.88f, w * 0.50f, h * 0.94f)
            cubicTo(w * 0.34f, h * 0.88f, w * 0.20f, h * 0.76f, w * 0.16f, h * 0.58f)
            lineTo(w * 0.12f, h * 0.22f)
            close()
        }
        drawPath(shield, color = accent.copy(alpha = 0.14f))
        drawPath(shield, color = accent, style = Stroke(width = w * 0.065f, cap = StrokeCap.Round))

        // Radar arcs
        for (i in 1..2) {
            val r = w * (0.14f + i * 0.10f)
            drawArc(
                color = accent,
                startAngle = 215f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(w * 0.5f - r, h * 0.48f - r),
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = w * 0.055f, cap = StrokeCap.Round),
            )
        }

        // Crosswalk stripes
        val stripeWidths = listOf(0.32f, 0.44f, 0.54f)
        val stripeYs = listOf(0.56f, 0.66f, 0.76f)
        stripeWidths.zip(stripeYs).forEach { (sw, sy) ->
            drawRoundRect(
                color = accent,
                topLeft = Offset(w * (0.5f - sw / 2f), h * sy),
                size = Size(w * sw, h * 0.055f),
                cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
            )
        }
    }
}

@Composable
fun SafetyNoticeBanner(
    text: String,
    modifier: Modifier = Modifier,
    isCritical: Boolean = false,
    icon: ImageVector = if (isCritical) Icons.Outlined.WarningAmber else Icons.Outlined.Shield,
) {
    val bg = if (isCritical) SafetyAmberContainer else NavySurface
    val border = if (isCritical) SafetyAmber.copy(alpha = 0.55f) else NavyBorder
    val iconTint = if (isCritical) SafetyAmber else CyanPulse

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = if (isCritical) TextPrimary else TextSecondary,
            )
        }
    }
}

@Composable
fun DemoModePermanentBanner(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("demo_mode_banner"),
        color = SafetyAmberContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.5.dp, SafetyAmber),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.Science,
                contentDescription = "Demo mode indicator",
                tint = SafetyAmber,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = CrossAlertConfig.DEMO_MODE_LABEL,
                style = MaterialTheme.typography.labelLarge,
                color = SafetyAmber,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
fun StatusPill(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.16f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, color.copy(alpha = 0.5f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color, CircleShape),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
fun MetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    accent: Color = CyanPulse,
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = NavyCard),
        border = BorderStroke(1.dp, NavyBorder),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = accent,
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
fun LocationPermissionExplanationDialog(
    isRider: Boolean,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NavyCard,
        icon = {
            Icon(
                imageVector = Icons.Outlined.LocationOn,
                contentDescription = null,
                tint = CyanPulse,
                modifier = Modifier.size(32.dp),
            )
        },
        title = {
            Text(
                text = "Why CrossAlert Needs Location",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
        },
        text = {
            Text(
                text = if (isRider) {
                    "Rider Mode uses foreground GPS only while active to detect nearby pedestrian crossing requests within your warning radius. Your rider coordinates stay strictly on this device and stop immediately when you tap STOP RIDER MODE."
                } else {
                    "CrossAlert uses your GPS coordinates only when you press REQUEST CROSSING ALERT to create a temporary 90-second alert for nearby riders. Your name and email are never shared with riders."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        },
        confirmButton = {
            Button(
                onClick = onContinue,
                modifier = Modifier.testTag("permission_allow_button"),
                colors = ButtonDefaults.buttonColors(containerColor = CyanPulse),
            ) {
                Text("Allow Location")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not Now", color = TextSecondary)
            }
        },
    )
}

/**
 * Live radar visualization showing nearby active crossing requests within the warning radius.
 */
@Composable
fun ProximityRadarCanvas(
    isActive: Boolean,
    radiusMetres: Double,
    matches: List<NearbyAlertMatch>,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "radar")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )

    val hasAlert = matches.isNotEmpty()
    val ringColor = when {
        hasAlert -> SafetyRed
        isActive -> CyanPulse
        else -> NavyBorder
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(
                        if (hasAlert) SafetyRedContainer.copy(alpha = 0.55f) else CyanContainer.copy(alpha = 0.35f),
                        NavySurface,
                    ),
                ),
                shape = RoundedCornerShape(20.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .size(180.dp),
        ) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f - 8f

            // Concentric distance rings
            listOf(0.33f, 0.66f, 1.0f).forEach { fraction ->
                drawCircle(
                    color = ringColor.copy(alpha = 0.25f),
                    radius = maxR * fraction,
                    center = center,
                    style = Stroke(width = 1.5f),
                )
            }

            // Crosshair lines
            drawLine(
                color = ringColor.copy(alpha = 0.16f),
                start = Offset(center.x - maxR, center.y),
                end = Offset(center.x + maxR, center.y),
                strokeWidth = 1f,
            )
            drawLine(
                color = ringColor.copy(alpha = 0.16f),
                start = Offset(center.x, center.y - maxR),
                end = Offset(center.x, center.y + maxR),
                strokeWidth = 1f,
            )

            // Expanding pulse ring when active
            if (isActive) {
                drawCircle(
                    color = ringColor.copy(alpha = (1f - pulse) * 0.55f),
                    radius = maxR * pulse,
                    center = center,
                    style = Stroke(width = 3f),
                )
            }

            // Plot nearby crossing requests relative to bearing & distance
            matches.forEach { match ->
                val norm = (match.distanceMetres / radiusMetres).coerceIn(0.12, 0.96).toFloat()
                val rad = Math.toRadians(match.bearingToPedestrianDeg - 90.0)
                val px = center.x + (cos(rad) * maxR * norm).toFloat()
                val py = center.y + (sin(rad) * maxR * norm).toFloat()
                drawCircle(
                    color = SafetyRed.copy(alpha = 0.35f),
                    radius = 16f,
                    center = Offset(px, py),
                )
                drawCircle(
                    color = SafetyRed,
                    radius = 8f,
                    center = Offset(px, py),
                )
            }

            // Rider center dot
            drawCircle(
                color = if (isActive) CyanBright else TextSecondary,
                radius = 9f,
                center = center,
            )
            drawCircle(
                color = NavySurface,
                radius = 4f,
                center = center,
            )
        }

        // Bottom radius label
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp),
            color = NavyCard.copy(alpha = 0.9f),
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, ringColor.copy(alpha = 0.4f)),
        ) {
            Text(
                text = if (isActive) {
                    "Radius: ${GeoUtils.formatDistance(radiusMetres)} • ${matches.size} nearby"
                } else {
                    "Rider radar inactive"
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (hasAlert) SafetyRed else if (isActive) CyanBright else TextSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun ErrorBanner(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SafetyRedContainer,
        border = BorderStroke(1.dp, SafetyRed.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = "Error",
                tint = SafetyRed,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
            )
        }
    }
}

@Composable
fun SuccessBanner(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = SafetyEmerald.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, SafetyEmerald.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Info,
                contentDescription = "Success",
                tint = SafetyEmerald,
                modifier = Modifier.size(20.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = TextPrimary,
            )
        }
    }
}
