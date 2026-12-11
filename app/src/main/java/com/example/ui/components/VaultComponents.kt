package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notes
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.model.EnvironmentType
import com.example.core.model.PasswordStrengthResult
import com.example.core.model.VaultEntryType
import com.example.ui.theme.LocalApexColors
import com.example.ui.theme.MonoCodeStyle

@Composable
fun VaultSurfaceCard(
    modifier: Modifier = Modifier,
    borderColor: Color = LocalApexColors.current.borderSubtle,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.clip(shape).clickable(onClick = onClick)
                } else {
                    Modifier
                }
            ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun ApexShieldHero(
    modifier: Modifier = Modifier,
    size: Dp = 84.dp
) {
    val primary = MaterialTheme.colorScheme.primary
    val green = LocalApexColors.current.securityGreen
    val surface = MaterialTheme.colorScheme.surface

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f

            // Subtle radial cyber aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primary.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = w * 0.52f
                )
            )

            val shield = Path().apply {
                moveTo(cx, h * 0.12f)
                lineTo(w * 0.84f, h * 0.25f)
                lineTo(w * 0.84f, h * 0.56f)
                cubicTo(w * 0.84f, h * 0.76f, w * 0.68f, h * 0.86f, cx, h * 0.91f)
                cubicTo(w * 0.32f, h * 0.86f, w * 0.16f, h * 0.76f, w * 0.16f, h * 0.56f)
                lineTo(w * 0.16f, h * 0.25f)
                close()
            }

            drawPath(path = shield, color = surface)
            drawPath(
                path = shield,
                color = primary,
                style = Stroke(width = w * 0.045f, cap = StrokeCap.Round)
            )

            // Keyhole head
            drawCircle(
                color = primary,
                radius = w * 0.11f,
                center = Offset(cx, h * 0.46f)
            )
            // Keyhole stem
            val stem = Path().apply {
                moveTo(cx - w * 0.055f, h * 0.52f)
                lineTo(cx + w * 0.055f, h * 0.52f)
                lineTo(cx + w * 0.075f, h * 0.71f)
                lineTo(cx - w * 0.075f, h * 0.71f)
                close()
            }
            drawPath(path = stem, color = primary)

            // Inner verified core dot
            drawCircle(
                color = green,
                radius = w * 0.045f,
                center = Offset(cx, h * 0.46f)
            )
        }
    }
}

@Composable
fun StrengthMeterBar(
    result: PasswordStrengthResult,
    modifier: Modifier = Modifier
) {
    val apex = LocalApexColors.current
    val activeColor by animateColorAsState(
        targetValue = when (result.score) {
            0 -> apex.dangerRed
            1 -> apex.warningAmber
            2 -> MaterialTheme.colorScheme.primary
            3 -> apex.securityGreen
            else -> apex.securityGreen
        },
        label = "strength_color"
    )
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (segment in 0..3) {
                val filled = result.score >= segment + 1 || (segment == 0 && result.estimatedEntropyBits > 0.0)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (filled) activeColor else trackColor)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Strength: ${result.label}",
                style = MaterialTheme.typography.labelMedium,
                color = activeColor,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "~${result.estimatedEntropyBits.toInt()} bits est.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EnvironmentBadge(environment: EnvironmentType) {
    if (environment == EnvironmentType.NONE) return
    val apex = LocalApexColors.current
    val color = when (environment) {
        EnvironmentType.PRODUCTION -> apex.dangerRed
        EnvironmentType.STAGING -> apex.warningAmber
        EnvironmentType.DEVELOPMENT -> MaterialTheme.colorScheme.primary
        EnvironmentType.LOCAL -> apex.securityGreen
        EnvironmentType.NONE -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    StatusPill(text = environment.label.uppercase(), color = color)
}

@Composable
fun SecretFieldRow(
    label: String,
    value: String,
    isSecret: Boolean,
    revealed: Boolean,
    onToggleReveal: (() -> Unit)? = null,
    onCopy: () -> Unit,
    copyTestTag: String
) {
    val apex = LocalApexColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(apex.codeBackground)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (!isSecret || revealed) {
                    value.ifBlank { "—" }
                } else {
                    "•".repeat(value.length.coerceIn(10, 20))
                },
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = if (revealed || !isSecret) 6 else 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isSecret && onToggleReveal != null) {
                IconButton(
                    onClick = onToggleReveal,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (revealed) "Hide $label" else "Reveal $label",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(copyTestTag)
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "Copy $label",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun CircularOtpCountdown(
    remainingSeconds: Int,
    periodSeconds: Int,
    modifier: Modifier = Modifier
) {
    val apex = LocalApexColors.current
    val progress = (remainingSeconds.toFloat() / periodSeconds.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val ringColor = when {
        remainingSeconds <= 5 -> apex.dangerRed
        remainingSeconds <= 10 -> apex.warningAmber
        else -> MaterialTheme.colorScheme.primary
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = modifier.size(44.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokeWidth = 3.5.dp.toPx()
            val inset = strokeWidth / 2f
            val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth)
            )
            drawArc(
                color = ringColor,
                startAngle = -90f,
                sweepAngle = 360f * progress,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
        }
        Text(
            text = "${remainingSeconds}s",
            style = MaterialTheme.typography.labelSmall,
            color = ringColor,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    VaultSurfaceCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (action != null) {
                Spacer(modifier = Modifier.height(16.dp))
                action()
            }
        }
    }
}

fun iconForEntryType(type: VaultEntryType): ImageVector = when (type) {
    VaultEntryType.WEBSITE_LOGIN -> Icons.Filled.Language
    VaultEntryType.ANDROID_APP_LOGIN -> Icons.Outlined.PhoneAndroid
    VaultEntryType.EMAIL_ACCOUNT -> Icons.Outlined.Email
    VaultEntryType.API_KEY -> Icons.Filled.Key
    VaultEntryType.JWT_TOKEN -> Icons.Filled.Security
    VaultEntryType.SSH_CREDENTIAL -> Icons.Filled.Terminal
    VaultEntryType.DATABASE_CONNECTION -> Icons.Filled.Storage
    VaultEntryType.ENV_VARIABLE -> Icons.Filled.Dns
    VaultEntryType.CERTIFICATE -> Icons.Outlined.VerifiedUser
    VaultEntryType.SECURE_NOTE -> Icons.Filled.Notes
    VaultEntryType.PAYMENT_CARD -> Icons.Outlined.CreditCard
    VaultEntryType.IDENTITY_DOCUMENT -> Icons.Outlined.Badge
    VaultEntryType.SOFTWARE_LICENCE -> Icons.Filled.Key
    VaultEntryType.RECOVERY_CODES -> Icons.Filled.Lock
    VaultEntryType.WIFI_CREDENTIALS -> Icons.Outlined.Wifi
    VaultEntryType.CUSTOM -> Icons.Filled.Lock
}
