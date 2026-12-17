
package com.example.orderflow.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.isSystemInDarkTheme
import com.example.orderflow.ui.theme.LocalAppearance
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
        shape = MaterialTheme.shapes.large,
        colors = ButtonDefaults.buttonColors(containerColor = actionColor(text, true), contentColor = Color.White)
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
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = actionColor(text, false))
    ) {

        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
private fun actionColor(text: String, filled: Boolean): Color {
    val label = text.trim().lowercase(java.util.Locale.ROOT)
    val dark = MaterialTheme.colorScheme.background.red < 0.5f
    val pair = when {
        label.startsWith("cancel") || label.startsWith("reject") || label.startsWith("remove") || label.contains("logout") || label.contains("log out") -> 0xFFB91C1CL to 0xFFFCA5A5L
        label.startsWith("archive") || label.startsWith("suspend") -> 0xFF9A3412L to 0xFFFDBA74L
        label.startsWith("restore") || label.startsWith("unsuspend") -> 0xFF0F766EL to 0xFF5EEAD4L
        label.startsWith("confirm") || label.startsWith("accept") || label.startsWith("save") || label.startsWith("record") -> 0xFF166534L to 0xFF86EFACL
        label.startsWith("withdraw") || label.contains("withdrawal") -> 0xFF6D28D9L to 0xFFC4B5FDL
        label.contains("refresh") -> 0xFF475569L to 0xFFCBD5E1L
        else -> 0xFF1D4ED8L to 0xFF93C5FDL
    }
    return Color(if (dark && !filled) pair.second else pair.first)
}
