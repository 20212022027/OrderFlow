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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.CourierInfo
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

    LaunchedEffect(viewModel, courierId) {

        viewModel.loadCourier(courierId)
    }

    BackHandler {

        onBack()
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
                onClick = onBack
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
                    isCurrentCourier && !state.isLoading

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

                    onClick = onBack
                )

            } else {

                state.courier?.let { courier ->

                    if (courier.id == courierId) {

                        CourierProfileCard(
                            courier = courier
                        )

                        CourierPersonalInformationCard(
                            courier = courier
                        )

                        CourierAccountInformationCard(
                            courier = courier
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CourierProfileCard(
    courier: CourierInfo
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

                    Icon(

                        imageVector = Icons.Default.Person,

                        contentDescription = null,

                        modifier = Modifier.size(48.dp),

                        tint =
                            MaterialTheme.colorScheme
                                .onPrimaryContainer
                    )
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
                isActive = courier.isActive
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

            value = if (courier.isActive) {
                "Active"
            } else {
                "Inactive"
            }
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