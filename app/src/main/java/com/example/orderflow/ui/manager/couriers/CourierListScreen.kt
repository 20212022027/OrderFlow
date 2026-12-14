package com.example.orderflow.ui.manager.couriers

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import com.example.orderflow.domain.model.CourierAccountStatus
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing
import androidx.compose.runtime.saveable.rememberSaveable

@Composable
fun CourierListScreen() {

    val app =
        LocalContext.current.applicationContext
                as OrderFlowApplication

    val factory = remember(app) {

        CourierListViewModelFactory(
            courierRepository =
                app.container.courierRepository
        )
    }

    val viewModel: CourierListViewModel =
        viewModel(factory = factory)

    val state by
    viewModel.uiState.collectAsStateWithLifecycle()

    var selectedCourierId by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    val createFactory = remember(app) {
        CreateCourierViewModelFactory(app.container.courierRepository)
    }
    val createViewModel: CreateCourierViewModel = viewModel(factory = createFactory)
    var showCreateCourier by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel) {

        viewModel.refresh()
    }

    val selectedId = selectedCourierId

    if (selectedId != null) {

        CourierDetailsScreen(

            courierId = selectedId,

            onBack = {

                selectedCourierId = null

                viewModel.refresh()
            }
        )

        return
    }

    val filteredCouriers = remember(state) {

        state.filteredCouriers
    }

    LazyColumn(

        modifier = Modifier.fillMaxSize(),

        contentPadding = PaddingValues(
            OrderFlowSpacing.ScreenPadding
        ),

        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Medium
        )

    ) {

        item {

            CourierListHeader(
                isLoading = state.isLoading,
                onRefresh = viewModel::refresh
            )
        }

        item {
            OrderFlowPrimaryButton(
                text = "+ Add Courier",
                enabled = state.canAddCourier,
                onClick = {
                    createViewModel.reset()
                    viewModel.clearCreationResult()
                    showCreateCourier = true
                }
            )
        }

        state.creationResult?.let { result ->
            item {
                when (result) {
                    CourierCreationResult.CREATED -> OrderFlowMessage(
                        message = "Courier created successfully.",
                        type = OrderFlowMessageType.SUCCESS
                    )

                    CourierCreationResult.UNCONFIRMED -> OrderFlowMessage(
                        message = "Check the refreshed list for the courier before trying again. Clear any filters that could hide the account.",
                        type = OrderFlowMessageType.ERROR
                    )
                }
            }
        }

        if (state.hasLoaded) {

            item {

                CourierStatisticsCard(
                    totalCount = state.totalCount,
                    activeCount = state.activeCount,
                    suspendedCount = state.suspendedCount,
                    archivedCount = state.archivedCount
                )
            }
        }

        item {

            OutlinedTextField(

                value = state.searchQuery,

                onValueChange =
                    viewModel::updateSearchQuery,

                modifier = Modifier.fillMaxWidth(),

                label = {
                    Text("Search couriers")
                },

                placeholder = {
                    Text("Name or phone number")
                },

                singleLine = true,

                trailingIcon = {

                    if (state.searchQuery.isNotEmpty()) {

                        TextButton(
                            onClick = viewModel::clearSearch
                        ) {
                            Text("Clear")
                        }
                    }
                }
            )
        }

        item {

            CourierFilterRow(
                selectedFilter = state.filter,
                onFilterSelected =
                    viewModel::updateFilter
            )
        }

        if (state.isLoading) {

            item {

                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        state.errorMessage?.let { message ->

            item {

                OrderFlowMessage(
                    message = message,
                    type = OrderFlowMessageType.ERROR,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (!state.hasLoaded) {

                item {

                    OrderFlowSecondaryButton(
                        text = "Try Again",
                        onClick = viewModel::refresh,
                        enabled = !state.isLoading
                    )
                }
            }
        }

        if (state.hasLoaded) {

            item {

                Text(
                    text = "Showing ${filteredCouriers.size} couriers",

                    style =
                        MaterialTheme.typography.bodyMedium,

                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (filteredCouriers.isEmpty()) {

                item {

                    OrderFlowEmptyState(

                        title = if (state.couriers.isEmpty()) {
                            "No couriers yet"
                        } else {
                            "No couriers found"
                        },

                        description =
                            if (state.couriers.isEmpty()) {

                                "Courier accounts will appear here."

                            } else {

                                "Try another search or filter."
                            }
                    )
                }
            }

            items(
                items = filteredCouriers,
                key = { courier -> courier.id }
            ) { courier ->

                CourierListCard(

                    courier = courier,

                    onDetails = {

                        selectedCourierId = courier.id
                    }
                )
            }
        }
    }

    if (showCreateCourier) {
        CreateCourierScreen(
            viewModel = createViewModel,
            onClose = { result ->
                showCreateCourier = false
                result?.let(viewModel::refreshAfterCreation)
            }
        )
    }
}

@Composable
private fun CourierListHeader(

    isLoading: Boolean,

    onRefresh: () -> Unit

) {

    Row(

        modifier = Modifier.fillMaxWidth(),

        verticalAlignment = Alignment.CenterVertically,

        horizontalArrangement = Arrangement.SpaceBetween

    ) {

        Column(
            modifier = Modifier.weight(1f)
        ) {

            Text(

                text = "Courier Management",

                style =
                    MaterialTheme.typography.headlineSmall
            )

            Text(

                text = "Manage courier accounts",

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant,

                style =
                    MaterialTheme.typography.bodyMedium
            )
        }

        IconButton(
            onClick = onRefresh,
            enabled = !isLoading
        ) {

            Icon(
                imageVector = Icons.Default.Refresh,
                contentDescription = "Refresh couriers"
            )
        }
    }
}

@Composable
private fun CourierStatisticsCard(

    totalCount: Int,

    activeCount: Int,

    suspendedCount: Int,
    archivedCount: Int

) {

    OrderFlowCard {

        Row(

            modifier = Modifier.fillMaxWidth(),

            horizontalArrangement =
                Arrangement.SpaceEvenly

        ) {

            CourierStatisticItem(
                title = "Total",
                count = totalCount,
                modifier = Modifier.weight(1f)
            )

            CourierStatisticItem(
                title = "Active",
                count = activeCount,
                modifier = Modifier.weight(1f)
            )

            CourierStatisticItem(
                title = "Suspended",
                count = suspendedCount,
                modifier = Modifier.weight(1f)
            )
            CourierStatisticItem(title = "Archived", count = archivedCount, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun CourierStatisticItem(

    title: String,

    count: Int,

    modifier: Modifier = Modifier

) {

    Column(

        modifier = modifier,

        horizontalAlignment =
            Alignment.CenterHorizontally

    ) {

        Text(

            text = count.toString(),

            style =
                MaterialTheme.typography.headlineMedium,

            color =
                MaterialTheme.colorScheme.primary
        )

        Text(

            text = title,

            style =
                MaterialTheme.typography.bodyMedium,

            color =
                MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CourierFilterRow(

    selectedFilter: CourierFilter,

    onFilterSelected: (CourierFilter) -> Unit

) {

    Row(

        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),

        horizontalArrangement =
            Arrangement.spacedBy(8.dp)

    ) {

        CourierFilter.entries.filter { it != CourierFilter.INACTIVE }.forEach { filter ->

            FilterChip(

                selected = selectedFilter == filter,

                onClick = {
                    onFilterSelected(filter)
                },

                label = {
                    Text(filter.title)
                }
            )
        }
    }
}

@Composable
private fun CourierListCard(

    courier: CourierInfo,

    onDetails: () -> Unit

) {

    OrderFlowCard {

        Row(

            modifier = Modifier.fillMaxWidth(),

            verticalAlignment = Alignment.Top,

            horizontalArrangement =
                Arrangement.spacedBy(
                    OrderFlowSpacing.Medium
                )

        ) {

            Surface(

                shape = MaterialTheme.shapes.medium,

                color =
                    MaterialTheme.colorScheme.primaryContainer

            ) {

                Box(

                    modifier = Modifier.size(48.dp),

                    contentAlignment = Alignment.Center

                ) {

                    Icon(

                        imageVector = Icons.Default.Person,

                        contentDescription = null,

                        tint =
                            MaterialTheme.colorScheme
                                .onPrimaryContainer
                    )
                }
            }

            Column(

                modifier = Modifier.weight(1f),

                verticalArrangement =
                    Arrangement.spacedBy(6.dp)

            ) {

                Text(

                    text = courier.fullName,

                    style =
                        MaterialTheme.typography.titleMedium
                )

                Text(

                    text = courier.phoneNumber,

                    style =
                        MaterialTheme.typography.bodyMedium,

                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant
                )

                CourierStatusLabel(
                    accountStatus = courier.accountStatus
                )

                if (courier.mustChangePassword) {

                    Text(

                        text = "Password change required",

                        style =
                            MaterialTheme.typography.labelMedium,

                        color =
                            MaterialTheme.colorScheme.tertiary
                    )
                }

                TextButton(

                    onClick = onDetails

                ) {

                    Text("View Details")
                }
            }
        }
    }
}

@Composable
internal fun CourierStatusLabel(
    accountStatus: CourierAccountStatus
) {

    Surface(

        shape = MaterialTheme.shapes.small,

        color = if (accountStatus == CourierAccountStatus.ACTIVE) {

            MaterialTheme.colorScheme.primaryContainer

        } else {

            MaterialTheme.colorScheme.surfaceVariant
        }

    ) {

        Text(

            text = accountStatus.name.lowercase().replaceFirstChar { it.uppercase() },

            color = if (accountStatus == CourierAccountStatus.ACTIVE) {

                MaterialTheme.colorScheme.onPrimaryContainer

            } else {

                MaterialTheme.colorScheme.onSurfaceVariant
            },

            modifier = Modifier.padding(
                horizontal = 10.dp,
                vertical = 4.dp
            ),

            style =
                MaterialTheme.typography.labelMedium
        )
    }
}