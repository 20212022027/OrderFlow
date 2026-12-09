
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
                colors.secondaryContainer,
                colors.onSecondaryContainer
            )

            "ACCEPTED" -> Triple(
                "Accepted",
                colors.primaryContainer,
                colors.onPrimaryContainer
            )

            "ON_THE_WAY" -> Triple(
                "On the way",
                statusColors.warningContainer,
                statusColors.warning
            )

            "DELIVERED" -> Triple(
                "Delivered",
                statusColors.successContainer,
                statusColors.success
            )

            "CANCELLED" -> Triple(
                "Cancelled",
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
