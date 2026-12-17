
package com.example.orderflow.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.unit.dp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.orderflow.ui.theme.OrderFlowDimensions
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
fun OrderFlowCard(
    modifier: Modifier = Modifier.fillMaxWidth(),
    content: @Composable ColumnScope.() -> Unit
) {

    OutlinedCard(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,

        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surface,
            contentColor =
                MaterialTheme.colorScheme.onSurface
        ),

        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(
            defaultElevation =
                OrderFlowDimensions.CardElevation
        )
    ) {

        Column(
            modifier = Modifier.padding(
                OrderFlowSpacing.Large
            ),
            verticalArrangement = Arrangement.spacedBy(
                OrderFlowSpacing.Small
            ),
            content = content
        )
    }
}
