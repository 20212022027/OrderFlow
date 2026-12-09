
package com.example.orderflow.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.example.orderflow.ui.theme.OrderFlowDimensions

@Composable
fun OrderFlowTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    singleLine: Boolean = true,
    errorMessage: String? = null,
    keyboardOptions: KeyboardOptions =
        KeyboardOptions.Default
) {

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.heightIn(
            min = OrderFlowDimensions.TextFieldHeight
        ),
        enabled = enabled,
        singleLine = singleLine,
        isError = errorMessage != null,
        shape = MaterialTheme.shapes.small,
        keyboardOptions = keyboardOptions,
        supportingText = if (errorMessage != null) {
            { Text(errorMessage) }
        } else {
            null
        }
    )
}

@Composable
fun OrderFlowPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String = "Password",
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    errorMessage: String? = null
) {

    var passwordVisible by remember {
        mutableStateOf(false)
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier.heightIn(
            min = OrderFlowDimensions.TextFieldHeight
        ),
        enabled = enabled,
        singleLine = true,
        isError = errorMessage != null,
        shape = MaterialTheme.shapes.small,

        visualTransformation = if (passwordVisible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },

        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password
        ),

        trailingIcon = {

            TextButton(
                onClick = {
                    passwordVisible = !passwordVisible
                },
                enabled = enabled
            ) {

                Text(
                    if (passwordVisible) "Hide" else "Show"
                )
            }
        },

        supportingText = if (errorMessage != null) {
            { Text(errorMessage) }
        } else {
            null
        }
    )
}
