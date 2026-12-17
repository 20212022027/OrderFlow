
package com.example.orderflow.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.orderflow.ui.theme.OrderFlowSpacing
import com.example.orderflow.ui.theme.businessStatusColors
import java.util.Locale

@Composable
fun OrderStatusChip(
    status: String,
    modifier: Modifier = Modifier
) {

    val colors = MaterialTheme.colorScheme
    val statusColors = businessStatusColors()

    val normalizedStatus = status.uppercase(Locale.ROOT)

    val (label, backgroundColor, textColor) =
        when (normalizedStatus) {

            "AVAILABLE" -> Triple(
                "Available",
                colors.primaryContainer,
                colors.onPrimaryContainer
            )

            "ACCEPTED" -> Triple(
                "Accepted",
                colors.primaryContainer,
                colors.onPrimaryContainer
            )

            "ON_THE_WAY", "PENDING", "PROCESSING", "SCHEDULED", "AWAITING_CONFIRMATION", "RESCHEDULE_REQUESTED" -> Triple(
                normalizedStatus.lowercase(Locale.ROOT).replace('_', ' ').replaceFirstChar { it.uppercase() },
                statusColors.warningContainer,
                statusColors.warning
            )

            "DELIVERED", "COMPLETED", "ACTIVE", "PAID" -> Triple(
                normalizedStatus.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() },
                statusColors.successContainer,
                statusColors.success
            )

            "CANCELLED", "REJECTED", "SUSPENDED" -> Triple(
                normalizedStatus.lowercase(Locale.ROOT).replaceFirstChar { it.uppercase() },
                colors.errorContainer,
                colors.onErrorContainer
            )

            else -> Triple(
                status.replace("_", " "),
                colors.surfaceVariant,
                colors.onSurfaceVariant
            )
        }

    Surface(
        modifier = modifier,
        color = backgroundColor,
        contentColor = textColor,
        shape = MaterialTheme.shapes.extraLarge
    ) {

        Text(
            text = label,
            modifier = Modifier.padding(
                horizontal = OrderFlowSpacing.Medium,
                vertical = OrderFlowSpacing.ExtraSmall
            ),
            style = MaterialTheme.typography.labelMedium
        )
    }
}
