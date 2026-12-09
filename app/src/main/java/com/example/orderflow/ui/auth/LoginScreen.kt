
package com.example.orderflow.ui.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing
import com.example.orderflow.ui.theme.OrderFlowTheme

@Composable
fun LoginScreen(
    onLogin: (String, String) -> Unit,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    successMessage: String? = null
) {

    var accessCode by remember {
        mutableStateOf("")
    }

    var password by remember {
        mutableStateOf("")
    }

    val focusManager = LocalFocusManager.current

    Scaffold(
        containerColor =
            MaterialTheme.colorScheme.background
    ) { innerPadding ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {

            Column(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(OrderFlowSpacing.ExtraLarge),

                horizontalAlignment =
                    Alignment.CenterHorizontally,

                verticalArrangement = Arrangement.spacedBy(
                    OrderFlowSpacing.ExtraLarge
                )
            ) {

                LoginHeader()

                OrderFlowCard {

                    Text(
                        text = "Welcome back",
                        style =
                            MaterialTheme.typography.headlineMedium
                    )

                    Text(
                        text = "Sign in to your account",
                        style = MaterialTheme.typography.bodyMedium,
                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    successMessage?.let { message ->

                        OrderFlowMessage(
                            message = message,
                            type = OrderFlowMessageType.SUCCESS
                        )
                    }

                    errorMessage?.let { message ->

                        OrderFlowMessage(
                            message = message,
                            type = OrderFlowMessageType.ERROR
                        )
                    }

                    OrderFlowTextField(
                        value = accessCode,
                        onValueChange = {
                            accessCode = it
                        },
                        label = "Access Code",
                        enabled = !isLoading
                    )

                    OrderFlowPasswordField(
                        value = password,
                        onValueChange = {
                            password = it
                        },
                        label = "Password",
                        enabled = !isLoading
                    )

                    Spacer(
                        modifier = Modifier.height(
                            OrderFlowSpacing.ExtraSmall
                        )
                    )

                    OrderFlowPrimaryButton(
                        text = "Sign In",
                        isLoading = isLoading,
                        onClick = {

                            focusManager.clearFocus()

                            onLogin(
                                accessCode.trim(),
                                password
                            )

                            if (
                                accessCode.isNotBlank() &&
                                password.isNotBlank()
                            ) {
                                password = ""
                            }
                        }
                    )
                }

                LoginFooter()
            }
        }
    }
}

@Composable
private fun LoginHeader() {

    Column(
        horizontalAlignment =
            Alignment.CenterHorizontally,

        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Medium
        )
    ) {

        Surface(
            modifier = Modifier.size(80.dp),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ) {

            Box(
                contentAlignment = Alignment.Center
            ) {

                Text(
                    text = "OF",
                    style =
                        MaterialTheme.typography.headlineLarge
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
            color =
                MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LoginFooter() {

    Column(
        horizontalAlignment =
            Alignment.CenterHorizontally,

        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.ExtraSmall
        )
    ) {

        Text(
            text = "Need help accessing your account?",
            style = MaterialTheme.typography.bodySmall,
            color =
                MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Text(
            text = "Contact your administrator.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
    }
}

@Preview(
    name = "Login - Light",
    showBackground = true,
    widthDp = 390,
    heightDp = 850
)
@Composable
private fun LoginLightPreview() {

    OrderFlowTheme(darkTheme = false) {

        LoginScreen(
            onLogin = { _, _ -> }
        )
    }
}

@Preview(
    name = "Login - Dark",
    showBackground = true,
    widthDp = 390,
    heightDp = 850
)
@Composable
private fun LoginDarkPreview() {

    OrderFlowTheme(darkTheme = true) {

        LoginScreen(
            onLogin = { _, _ -> }
        )
    }
}
