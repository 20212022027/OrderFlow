package com.example.orderflow.ui.manager.couriers

import androidx.compose.material.icons.automirrored.filled.ArrowBack

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.orderflow.domain.model.CourierAccountPolicy
import com.example.orderflow.ui.components.OrderFlowPasswordField
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.orderflow.domain.model.CourierInput
import com.example.orderflow.ui.components.OrderFlowCard
import com.example.orderflow.ui.components.OrderFlowMessage
import com.example.orderflow.ui.components.OrderFlowMessageType
import com.example.orderflow.ui.components.OrderFlowPrimaryButton
import com.example.orderflow.ui.components.OrderFlowSecondaryButton
import com.example.orderflow.ui.components.OrderFlowTextField
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
internal fun CreateCourierScreen(
    viewModel: CreateCourierViewModel,
    onClose: (CourierCreationResult?) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showDiscardDialog by rememberSaveable { mutableStateOf(false) }

    fun closeForm() {
        val current = viewModel.uiState.value
        if (current.isSaving || current.createdCourier != null) return

        viewModel.reset()
        onClose(if (current.requiresListCheck) CourierCreationResult.UNCONFIRMED else null)
    }

    fun requestBack() {
        val current = viewModel.uiState.value
        if (current.isSaving || current.createdCourier != null) return

        if (current.requiresListCheck || (current.form == CourierInput("", "", "") && current.confirmation.isEmpty())) {
            closeForm()
        } else {
            showDiscardDialog = true
        }
    }

    val courier = state.createdCourier
    if (courier != null) {
        CourierCredentialsScreen(courier = courier, onDone = {
            if (viewModel.dismissCredentials()) onClose(CourierCreationResult.CREATED)
        })
        return
    }

    Dialog(
        onDismissRequest = ::requestBack,
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            securePolicy = SecureFlagPolicy.SecureOn
        )
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(OrderFlowSpacing.ScreenPadding),
                verticalArrangement = Arrangement.spacedBy(OrderFlowSpacing.Large)
            ) {
                androidx.compose.material3.IconButton(onClick = ::requestBack, enabled = !state.isSaving) {
                    androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }

                Text("Create Courier", style = MaterialTheme.typography.headlineMedium)

                OrderFlowCard {
                    OrderFlowTextField(
                        value = state.form.firstName,
                        onValueChange = { value -> viewModel.updateForm { it.copy(firstName = value) } },
                        label = "First Name",
                        enabled = state.canSave,
                        errorMessage = state.errors.firstName,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
                    )
                    OrderFlowTextField(
                        value = state.form.lastName,
                        onValueChange = { value -> viewModel.updateForm { it.copy(lastName = value) } },
                        label = "Last Name",
                        enabled = state.canSave,
                        errorMessage = state.errors.lastName,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words)
                    )
                    OrderFlowTextField(
                        value = state.form.phoneNumber,
                        onValueChange = { value -> viewModel.updateForm { it.copy(phoneNumber = value) } },
                        label = "Phone Number",
                        enabled = state.canSave,
                        errorMessage = state.errors.phoneNumber,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )
                }

                OrderFlowCard {
                    Text("Credentials (leave empty to generate automatically)")
                    OrderFlowTextField(value = state.form.accessCode.orEmpty(),
                        onValueChange = { value -> viewModel.updateForm { it.copy(accessCode = value.ifEmpty { null }) } },
                        label = "Access Code", enabled = state.canSave, errorMessage = state.errors.accessCode)
                    TextButton(enabled = state.canSave, onClick = { viewModel.updateForm { it.copy(accessCode = CourierAccountPolicy.generate(9)) } }) { Text("Generate Access Code") }
                    OrderFlowPasswordField(value = state.form.password.orEmpty(),
                        onValueChange = { value -> viewModel.updateForm { it.copy(password = value.ifEmpty { null }) } },
                        enabled = state.canSave, errorMessage = state.errors.password)
                    OrderFlowPasswordField(value = state.confirmation, onValueChange = viewModel::updateConfirmation,
                        label = "Confirm Password", enabled = state.canSave, errorMessage = state.errors.confirmation)
                    TextButton(enabled = state.canSave, onClick = viewModel::generatePassword) { Text("Generate Password") }
                }

                state.errorMessage?.let { message ->
                    OrderFlowMessage(message = message, type = OrderFlowMessageType.ERROR)
                }

                if (state.requiresListCheck) {
                    OrderFlowPrimaryButton(text = "Check Couriers", onClick = ::closeForm)
                } else {
                    OrderFlowPrimaryButton(
                        text = "Create Courier",
                        onClick = viewModel::createCourier,
                        enabled = state.canSave,
                        isLoading = state.isSaving
                    )
                    OrderFlowSecondaryButton(
                        text = "Cancel",
                        onClick = ::requestBack,
                        enabled = !state.isSaving
                    )
                }
            }
        }
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Discard changes?") },
            text = { Text("The entered courier information will be lost.") },
            confirmButton = {
                TextButton(onClick = {
                    showDiscardDialog = false
                    closeForm()
                }) {
                    Text("Discard")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) {
                    Text("Continue Editing")
                }
            }
        )
    }
}
