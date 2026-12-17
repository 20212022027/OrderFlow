
package com.example.orderflow.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.example.orderflow.ui.theme.OrderFlowSpacing
import com.example.orderflow.ui.theme.businessStatusColors

enum class OrderFlowMessageType {
    SUCCESS,
    ERROR,
    WARNING,
    INFO
}

@Composable
fun OrderFlowMessage(
    message: String,
    type: OrderFlowMessageType,
    modifier: Modifier = Modifier.fillMaxWidth()
) {

    val colors = MaterialTheme.colorScheme
    val statusColors = businessStatusColors()

    val (backgroundColor, textColor) = when (type) {

        OrderFlowMessageType.SUCCESS ->
            statusColors.successContainer to
                    statusColors.success

        OrderFlowMessageType.ERROR ->
            colors.errorContainer to
                    colors.onErrorContainer

        OrderFlowMessageType.WARNING ->
            statusColors.warningContainer to
                    statusColors.warning

        OrderFlowMessageType.INFO ->
            colors.primaryContainer to
                    colors.onPrimaryContainer
    }

    Surface(
        modifier = modifier,
        color = backgroundColor,
        contentColor = textColor,
        shape = MaterialTheme.shapes.medium
    ) {

        Text(
            text = message,
            modifier = Modifier.padding(
                OrderFlowSpacing.Large
            ),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
fun OrderFlowLoading(
    modifier: Modifier = Modifier.fillMaxWidth(),
    message: String = "Loading..."
) {

    Column(
        modifier = modifier.padding(
            OrderFlowSpacing.ExtraLarge
        ),
        horizontalAlignment =
            Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Large
        )
    ) {

        CircularProgressIndicator()

        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun OrderFlowEmptyState(
    title: String,
    description: String,
    modifier: Modifier = Modifier.fillMaxWidth()
) {

    Column(
        modifier = modifier.padding(
            OrderFlowSpacing.ExtraLarge
        ),
        horizontalAlignment =
            Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Small
        )
    ) {

        IconTile(Icons.Default.Info)
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )

        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun OrderFlowErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth()
) {

    Column(
        modifier = modifier.padding(
            OrderFlowSpacing.Large
        ),
        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Large
        )
    ) {

        OrderFlowMessage(
            message = message,
            type = OrderFlowMessageType.ERROR
        )

        OrderFlowSecondaryButton(
            text = "Try Again",
            onClick = onRetry
        )
    }
}
