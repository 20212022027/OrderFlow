
package com.example.orderflow.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.orderflow.ui.theme.OrderFlowDimensions
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
fun OrderFlowPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    isLoading: Boolean = false
) {

    Button(
        onClick = onClick,
        modifier = modifier.heightIn(
            min = OrderFlowDimensions.ButtonHeight
        ),
        enabled = enabled && !isLoading,
        shape = MaterialTheme.shapes.medium
    ) {

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {

            if (isLoading) {

                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = LocalContentColor.current
                )

                Spacer(
                    modifier = Modifier.width(
                        OrderFlowSpacing.Small
                    )
                )
            }

            Text(
                text = if (isLoading) "Loading..." else text,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
fun OrderFlowSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true
) {

    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(
            min = OrderFlowDimensions.ButtonHeight
        ),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium
    ) {

        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}
