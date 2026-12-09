
package com.example.orderflow.ui.auth

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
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
fun ChangePasswordScreen(
    onChangePassword: (String, String, String) -> Unit,
    onLogout: () -> Unit,
    isLoading: Boolean = false,
    errorMessage: String? = null
) {

    var currentPassword by remember {
        mutableStateOf("")
    }

    var newPassword by remember {
        mutableStateOf("")
    }

    var confirmPassword by remember {
        mutableStateOf("")
    }

    var showValidation by remember {
        mutableStateOf(false)
    }

    val focusManager = LocalFocusManager.current

    val currentPasswordError = when {
        currentPassword.isBlank() ->
            "Temporary password is required"

        else -> null
    }

    val newPasswordError = when {
        newPassword.isBlank() ->
            "New password is required"

        newPassword.length < 12 ->
            "Password must contain at least 12 characters"

        newPassword.length > 128 ->
            "Password must not exceed 128 characters"

        newPassword == currentPassword ->
            "New password must be different"

        else -> null
    }

    val confirmPasswordError = when {
        confirmPassword.isBlank() ->
            "Please confirm your new password"

        confirmPassword != newPassword ->
            "Passwords do not match"

        else -> null
    }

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

                ChangePasswordHeader()

                OrderFlowMessage(
                    message = "For your security, you must " +
                            "change your temporary password " +
                            "before continuing.",

                    type = OrderFlowMessageType.INFO
                )

                OrderFlowCard {

                    errorMessage?.let { message ->

                        OrderFlowMessage(
                            message = message,
                            type = OrderFlowMessageType.ERROR
                        )
                    }

                    OrderFlowPasswordField(
                        value = currentPassword,
                        onValueChange = {
                            currentPassword = it
                        },
                        label = "Temporary Password",
                        enabled = !isLoading,
                        errorMessage = if (showValidation) {
                            currentPasswordError
                        } else {
                            null
                        }
                    )

                    OrderFlowPasswordField(
                        value = newPassword,
                        onValueChange = {
                            newPassword = it
                        },
                        label = "New Password",
                        enabled = !isLoading,
                        errorMessage = if (showValidation) {
                            newPasswordError
                        } else {
                            null
                        }
                    )

                    OrderFlowPasswordField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                        },
                        label = "Confirm New Password",
                        enabled = !isLoading,
                        errorMessage = if (showValidation) {
                            confirmPasswordError
                        } else {
                            null
                        }
                    )

                    Text(
                        text = "Use 12–128 characters.",
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OrderFlowPrimaryButton(
                        text = "Change Password",
                        isLoading = isLoading,
                        onClick = {

                            showValidation = true

                            if (
                                currentPasswordError == null &&
                                newPasswordError == null &&
                                confirmPasswordError == null
                            ) {

                                focusManager.clearFocus()

                                onChangePassword(
                                    currentPassword,
                                    newPassword,
                                    confirmPassword
                                )
                            }
                        }
                    )

                    OrderFlowSecondaryButton(
                        text = "Back to Sign In",
                        enabled = !isLoading,
                        onClick = {

                            focusManager.clearFocus()

                            currentPassword = ""
                            newPassword = ""
                            confirmPassword = ""

                            onLogout()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ChangePasswordHeader() {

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
            color =
                MaterialTheme.colorScheme.primaryContainer,
            contentColor =
                MaterialTheme.colorScheme.onPrimaryContainer
        ) {

            Box(
                contentAlignment = Alignment.Center
            ) {

                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        Text(
            text = "Change Password",
            style =
                MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )

        Text(
            text = "Secure your account",
            style = MaterialTheme.typography.bodyMedium,
            color =
                MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Preview(
    name = "Change Password - Light",
    showBackground = true,
    widthDp = 390,
    heightDp = 850
)
@Composable
private fun ChangePasswordLightPreview() {

    OrderFlowTheme(darkTheme = false) {

        ChangePasswordScreen(
            onChangePassword = { _, _, _ -> },
            onLogout = {}
        )
    }
}

@Preview(
    name = "Change Password - Dark",
    showBackground = true,
    widthDp = 390,
    heightDp = 850
)
@Composable
private fun ChangePasswordDarkPreview() {

    OrderFlowTheme(darkTheme = true) {

        ChangePasswordScreen(
            onChangePassword = { _, _, _ -> },
            onLogout = {}
        )
    }
}
