
package com.example.orderflow.ui.components

import androidx.compose.foundation.layout.*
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

    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,

        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surface,
            contentColor =
                MaterialTheme.colorScheme.onSurface
        ),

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
                OrderFlowSpacing.Medium
            ),
            content = content
        )
    }
}
