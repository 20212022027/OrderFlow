
package com.example.orderflow.ui.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing
import com.example.orderflow.ui.theme.OrderFlowTheme

@Composable
fun SessionRestorationScreen() {

    AuthStatusLayout {

        Surface(
            modifier = Modifier.size(88.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {

            Box(
                contentAlignment = Alignment.Center
            ) {

                Text(
                    text = "OF",
                    style = MaterialTheme.typography.headlineLarge
                )
            }
        }

        Text(
            text = "OrderFlow",
            style = MaterialTheme.typography.headlineLarge
        )

        Text(
            text = "Order & Courier Management",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        OrderFlowLoading(
            message = "Checking your session..."
        )
    }
}

@Composable
fun SessionRestoreErrorScreen(
    onRetry: () -> Unit,
    onLogout: () -> Unit,
    errorMessage: String? = null,
    isLoading: Boolean = false
) {

    AuthStatusLayout {

        Surface(
            modifier = Modifier.size(80.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ) {

            Box(
                contentAlignment = Alignment.Center
            ) {

                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        Text(
            text = "Unable to continue",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )

        Text(
            text = "We couldn't verify your session.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        OrderFlowCard {

            OrderFlowMessage(
                message = errorMessage
                    ?: "Unable to verify your session. Please try again.",
                type = OrderFlowMessageType.ERROR
            )

            Text(
                text = "Check your connection and try again.",
                style = MaterialTheme.typography.bodyMedium
            )

            OrderFlowPrimaryButton(
                text = "Try Again",
                onClick = onRetry,
                isLoading = isLoading
            )

            OrderFlowSecondaryButton(
                text = "Back to Sign In",
                onClick = onLogout,
                enabled = !isLoading
            )
        }

        Text(
            text = "Returning to sign in will clear your saved session.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AuthStatusLayout(
    content: @Composable ColumnScope.() -> Unit
) {

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center
        ) {

            Column(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(OrderFlowSpacing.ExtraLarge),

                horizontalAlignment = Alignment.CenterHorizontally,

                verticalArrangement = Arrangement.spacedBy(
                    OrderFlowSpacing.ExtraLarge
                ),

                content = content
            )
        }
    }
}

@Preview(
    name = "Session Restoration - Light",
    showBackground = true,
    widthDp = 390,
    heightDp = 850
)
@Composable
private fun SessionRestorationLightPreview() {

    OrderFlowTheme(darkTheme = false) {
        SessionRestorationScreen()
    }
}

@Preview(
    name = "Session Restoration - Dark",
    showBackground = true,
    widthDp = 390,
    heightDp = 850
)
@Composable
private fun SessionRestorationDarkPreview() {

    OrderFlowTheme(darkTheme = true) {
        SessionRestorationScreen()
    }
}

@Preview(
    name = "Session Error - Light",
    showBackground = true,
    widthDp = 390,
    heightDp = 850
)
@Composable
private fun SessionErrorLightPreview() {

    OrderFlowTheme(darkTheme = false) {

        SessionRestoreErrorScreen(
            onRetry = {},
            onLogout = {},
            errorMessage = "Unable to connect to the server."
        )
    }
}

@Preview(
    name = "Session Error - Dark",
    showBackground = true,
    widthDp = 390,
    heightDp = 850
)
@Composable
private fun SessionErrorDarkPreview() {

    OrderFlowTheme(darkTheme = true) {

        SessionRestoreErrorScreen(
            onRetry = {},
            onLogout = {},
            errorMessage = "Unable to connect to the server."
        )
    }
}
