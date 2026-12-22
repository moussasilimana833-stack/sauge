package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Vaccines
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.IntakeStatus
import com.example.data.model.MedicationForm
import com.example.ui.theme.LocalSaugeColors

fun medicationFormIcon(form: MedicationForm): ImageVector {
    return when (form) {
        MedicationForm.TABLET -> Icons.Outlined.Medication
        MedicationForm.SYRUP -> Icons.Outlined.LocalDrink
        MedicationForm.DROPS -> Icons.Outlined.WaterDrop
        MedicationForm.INJECTION -> Icons.Outlined.Vaccines
    }
}

@Composable
fun AnimatedDoseCheck(
    status: IntakeStatus,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    contentDesc: String
) {
    val saugeColors = LocalSaugeColors.current
    val isTaken = status == IntakeStatus.TAKEN
    val isSkipped = status == IntakeStatus.SKIPPED
    val isMissed = status == IntakeStatus.MISSED

    val bgColor by animateColorAsState(
        targetValue = when {
            isTaken -> MaterialTheme.colorScheme.primary
            isSkipped -> MaterialTheme.colorScheme.surfaceVariant
            else -> Color.Transparent
        },
        animationSpec = tween(200),
        label = "check_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isTaken -> MaterialTheme.colorScheme.primary
            isSkipped -> MaterialTheme.colorScheme.outline
            isMissed -> saugeColors.missed
            else -> MaterialTheme.colorScheme.outline
        },
        animationSpec = tween(200),
        label = "check_border"
    )
    val scale by animateFloatAsState(
        targetValue = if (isTaken) 1f else 0.94f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "check_scale"
    )

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics { contentDescription = contentDesc },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .scale(scale)
                .clip(CircleShape)
                .background(bgColor)
                .border(1.5.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when {
                isTaken -> Icon(
                    imageVector = Icons.Outlined.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(15.dp)
                )
                isSkipped -> Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = null,
                    tint = saugeColors.skipped,
                    modifier = Modifier.size(13.dp)
                )
                isMissed -> Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(saugeColors.missed)
                )
            }
        }
    }
}

@Composable
fun StatusPill(
    status: IntakeStatus,
    modifier: Modifier = Modifier
) {
    val saugeColors = LocalSaugeColors.current
    val (bg, fg) = when (status) {
        IntakeStatus.TAKEN -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.onPrimary
        IntakeStatus.SKIPPED -> MaterialTheme.colorScheme.surfaceVariant to saugeColors.skipped
        IntakeStatus.MISSED -> saugeColors.missedContainer to saugeColors.missed
        IntakeStatus.PENDING -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        color = bg,
        shape = RoundedCornerShape(50),
        tonalElevation = 0.dp
    ) {
        Text(
            text = status.labelFr,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun CalmEmptyState(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    icon: ImageVector = Icons.Outlined.Medication,
    actionLabel: String? = null,
    actionTestTag: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 44.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            modifier = Modifier.size(64.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 0.dp
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 280.dp)
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(24.dp))
            MonochromePillButton(
                label = actionLabel,
                onClick = onAction,
                filled = true,
                testTag = actionTestTag
            )
        }
    }
}

@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = 6.dp, vertical = 4.dp)
    )
}
