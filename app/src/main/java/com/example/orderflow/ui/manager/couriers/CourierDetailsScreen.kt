package com.example.orderflow.ui.manager.couriers

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.CourierInfo
import com.example.orderflow.domain.model.CourierAccountStatus
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
fun CourierDetailsScreen(

    courierId: String,

    onBack: () -> Unit

) {

    val app =
        LocalContext.current.applicationContext
                as OrderFlowApplication

    val factory = remember(app) {

        CourierDetailsViewModelFactory(
            courierRepository =
                app.container.courierRepository
        )
    }

    val viewModel: CourierDetailsViewModel =
        viewModel(factory = factory)

    val state by
    viewModel.uiState.collectAsStateWithLifecycle()

    val account by viewModel.accountState.collectAsStateWithLifecycle()
    val canLeave = !account.busy && account.credentials == null
    fun leave() {
        if (canLeave) {
            viewModel.clearAccountState()
            onBack()
        }
    }

    LaunchedEffect(viewModel, courierId) {

        viewModel.loadCourier(courierId)
    }

    BackHandler {

        leave()
    }

    if (account.busy && state.requestedId == courierId) {
        Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false,
            dismissOnClickOutside = false, securePolicy = SecureFlagPolicy.SecureOn)) {
            Surface(shape = MaterialTheme.shapes.medium) {
                Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator()
                    Text("Please wait while the request completes.")
                }
            }
        }
    }
    account.credentials?.takeIf { state.requestedId == courierId }?.let { credentials ->
        CourierCredentialsScreen(courier = credentials, onDone = viewModel::dismissResetCredentials, isReset = true)
    }

    val isCurrentCourier =
        state.requestedId == courierId

    Column(

        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(OrderFlowSpacing.ScreenPadding),

        verticalArrangement =
            Arrangement.spacedBy(
                OrderFlowSpacing.Medium
            )

    ) {

        Row(

            modifier = Modifier.fillMaxWidth(),

            verticalAlignment =
                Alignment.CenterVertically

        ) {

            TextButton(
                onClick = ::leave,
                enabled = canLeave
            ) {

                Text("Back")
            }

            Text(

                text = "Courier Details",

                modifier = Modifier.weight(1f),

                style =
                    MaterialTheme.typography.titleLarge
            )

            IconButton(

                onClick = viewModel::refresh,

                enabled =
                    isCurrentCourier && !state.isLoading && !account.busy

            ) {

                Icon(

                    imageVector = Icons.Default.Refresh,

                    contentDescription =
                        "Refresh courier details"
                )
            }
        }

        if (!isCurrentCourier || state.isLoading) {

            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (isCurrentCourier) {

            state.errorMessage?.let { message ->

                OrderFlowMessage(

                    message = message,

                    type = OrderFlowMessageType.ERROR,

                    modifier = Modifier.fillMaxWidth()
                )

                OrderFlowSecondaryButton(

                    text = "Try Again",

                    onClick = viewModel::refresh,

                    enabled = !state.isLoading
                )
            }

            if (state.isNotFound) {

                OrderFlowEmptyState(

                    title = "Courier not found",

                    description =
                        "This courier account could not be found."
                )

                OrderFlowSecondaryButton(

                    text = "Back to Couriers",

                    onClick = ::leave,
                    enabled = canLeave
                )

            } else {

                state.courier?.let { courier ->

                    if (courier.id == courierId) {

                        CourierProfileCard(courier = courier, viewModel = viewModel, revision = account.revision)

                        CourierPersonalInformationCard(
                            courier = courier
                        )

                        CourierAccountInformationCard(courier = courier)
                        CourierAccountActions(courier = courier, viewModel = viewModel, account = account,
                            enabled = !state.isLoading && state.errorMessage == null)
                    }
                }
            }
        }
    }
}

@Composable
private fun CourierProfileCard(
    courier: CourierInfo,
    viewModel: CourierDetailsViewModel,
    revision: Int
) {

    OrderFlowCard {

        Column(

            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp),

            horizontalAlignment =
                Alignment.CenterHorizontally,

            verticalArrangement =
                Arrangement.spacedBy(12.dp)

        ) {

            Surface(

                shape = MaterialTheme.shapes.large,

                color =
                    MaterialTheme.colorScheme.primaryContainer

            ) {

                Box(

                    modifier = Modifier.size(88.dp),

                    contentAlignment = Alignment.Center

                ) {

                    CourierProfileImage(courier, viewModel, revision)
                }
            }

            Text(

                text = courier.fullName,

                style =
                    MaterialTheme.typography.headlineSmall
            )

            Text(

                text = "Courier",

                style =
                    MaterialTheme.typography.bodyMedium,

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )

            CourierStatusLabel(
                accountStatus = courier.accountStatus
            )
        }
    }
}

@Composable
private fun CourierPersonalInformationCard(
    courier: CourierInfo
) {

    OrderFlowCard {

        Text(

            text = "Personal Information",

            style =
                MaterialTheme.typography.titleMedium
        )

        HorizontalDivider()

        CourierInformationField(

            label = "First Name",

            value = courier.firstName
        )

        CourierInformationField(

            label = "Last Name",

            value = courier.lastName
        )

        CourierInformationField(

            label = "Phone Number",

            value = courier.phoneNumber
        )
    }
}

@Composable
private fun CourierAccountInformationCard(
    courier: CourierInfo
) {

    OrderFlowCard {

        Text(

            text = "Account Information",

            style =
                MaterialTheme.typography.titleMedium
        )

        HorizontalDivider()

        CourierInformationField(

            label = "Access Code",

            value = courier.accessCode
        )

        CourierInformationField(

            label = "Role",

            value = courier.role.name
        )

        CourierInformationField(

            label = "Account Status",

            value = courier.accountStatus.name
        )

        CourierInformationField(

            label = "Password Status",

            value = if (courier.mustChangePassword) {
                "Password change required"
            } else {
                "Password changed"
            }
        )

        if (courier.mustChangePassword) {

            Text(

                text =
                    "The courier must change the temporary password after signing in.",

                style =
                    MaterialTheme.typography.bodySmall,

                color =
                    MaterialTheme.colorScheme.tertiary
            )
        }

        CourierInformationField("Created At", courier.createdAt ?: "Unknown")
        CourierInformationField("Last Login", courier.lastLoginAt ?: "No recorded login")
        if (courier.archivedAt != null) CourierInformationField("Archived At", courier.archivedAt)
        HorizontalDivider()

        CourierInformationField(

            label = "Courier ID",

            value = courier.id
        )
    }
}

@Composable
private fun CourierInformationField(

    label: String,

    value: String

) {

    Column(

        modifier = Modifier.fillMaxWidth(),

        verticalArrangement =
            Arrangement.spacedBy(4.dp)

    ) {

        Text(

            text = label,

            style =
                MaterialTheme.typography.labelMedium,

            color =
                MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(

            text = value.ifBlank {
                "Not provided"
            },

            style =
                MaterialTheme.typography.bodyLarge,

            color =
                MaterialTheme.colorScheme.onSurface
        )
    }
}