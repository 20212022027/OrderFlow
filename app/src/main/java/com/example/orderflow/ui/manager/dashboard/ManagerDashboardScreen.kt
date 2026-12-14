
package com.example.orderflow.ui.manager.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.navigation.AppDestination
import com.example.orderflow.ui.theme.OrderFlowSpacing
import com.example.orderflow.ui.theme.businessStatusColors
import com.example.orderflow.utils.MoneyFormatter

@Composable
fun ManagerDashboardScreen(
    onNavigate: (AppDestination) -> Unit
) {

    val app = LocalContext.current.applicationContext
            as OrderFlowApplication

    val factory = remember(app) {

        ManagerDashboardViewModelFactory(
            orderRepository =
                app.container.managerOrderRepository,

            productRepository =
                app.container.productRepository,

            paymentRepository =
                app.container.managerPaymentRepository
        )
    }

    val viewModel: ManagerDashboardViewModel =
        viewModel(factory = factory)

    val state by
    viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {

        viewModel.refresh()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(OrderFlowSpacing.ScreenPadding),

        verticalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Large
        )
    ) {

        // Dashboard header

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Column(
                modifier = Modifier.weight(1f)
            ) {

                Text(
                    text = "Welcome, Manager",
                    style =
                        MaterialTheme.typography.headlineMedium
                )

                Text(
                    text = "Business overview",
                    style = MaterialTheme.typography.bodyMedium,
                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            IconButton(
                onClick = viewModel::refresh,
                enabled = !state.isLoading
            ) {

                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh dashboard"
                )
            }
        }

        val data = state.data

        if (state.isLoading && data == null) {

            OrderFlowLoading(
                message = "Loading dashboard..."
            )

        } else {

            if (state.isLoading) {

                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth()
                )
            }

            state.errorMessage?.let { message ->

                OrderFlowErrorState(
                    message = message,
                    onRetry = viewModel::refresh
                )

                if (data != null) {

                    Text(
                        text = "Showing last loaded data.",
                        style =
                            MaterialTheme.typography.bodySmall,
                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (data != null) {

                OrderValueCard(data)

                FinancialOverview(
                    data = state.financialData,
                    isLoading = state.isLoading,
                    errorMessage = state.financialErrorMessage,
                    onRetry = viewModel::refresh
                )

                OrderStatistics(data)

                ActiveProductsCard(
                    count = data.activeProductCount
                )

                QuickActions(
                    onNavigate = onNavigate
                )

                RecentOrders(
                    data = data,
                    onViewAll = {
                        onNavigate(
                            AppDestination.MANAGER_ORDERS
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun OrderValueCard(
    data: ManagerDashboardData
) {

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary
    ) {

        Column(
            modifier = Modifier.padding(
                OrderFlowSpacing.ExtraLarge
            ),

            verticalArrangement = Arrangement.spacedBy(
                OrderFlowSpacing.Small
            )
        ) {

            Text(
                text = "Total order value",
                style = MaterialTheme.typography.bodyMedium
            )

            Text(
                text = MoneyFormatter.format(
                    data.totalOrderValue
                ),
                style =
                    MaterialTheme.typography.displaySmall
            )

            Text(
                text = "Excluding cancelled orders",
                style = MaterialTheme.typography.bodySmall
            )

            HorizontalDivider(
                color = MaterialTheme.colorScheme
                    .onPrimary.copy(alpha = 0.25f)
            )

            Text(
                text = "Based on ${data.totalOrders} loaded orders",
                style = MaterialTheme.typography.bodySmall
            )

            Text(
                text = "Order value is not received revenue.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun OrderStatistics(
    data: ManagerDashboardData
) {

    val statusColors = businessStatusColors()

    Text(
        text = "Order Statistics",
        style = MaterialTheme.typography.titleLarge
    )

    Text(
        text = "Based on up to 50 loaded orders",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Row(
        modifier = Modifier.fillMaxWidth(),

        horizontalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Medium
        )
    ) {

        StatisticCard(
            title = "Total Orders",
            value = data.totalOrders,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )

        StatisticCard(
            title = "Available",
            value = data.availableOrders,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),

        horizontalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Medium
        )
    ) {

        StatisticCard(
            title = "Accepted",
            value = data.acceptedOrders,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )

        StatisticCard(
            title = "In Delivery",
            value = data.inDeliveryOrders,
            color = statusColors.warning,
            modifier = Modifier.weight(1f)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),

        horizontalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Medium
        )
    ) {

        StatisticCard(
            title = "Delivered",
            value = data.deliveredOrders,
            color = statusColors.success,
            modifier = Modifier.weight(1f)
        )

        StatisticCard(
            title = "Cancelled",
            value = data.cancelledOrders,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun StatisticCard(
    title: String,
    value: Int,
    color: Color,
    modifier: Modifier = Modifier
) {

    OrderFlowCard(
        modifier = modifier
    ) {

        Text(
            text = value.toString(),
            style =
                MaterialTheme.typography.headlineLarge,
            color = color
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
private fun ActiveProductsCard(
    count: Int
) {

    OrderFlowCard {

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Icon(
                imageVector =
                    AppDestination.PRODUCTS.icon,

                contentDescription = null,

                modifier = Modifier.size(32.dp),

                tint = MaterialTheme.colorScheme.primary
            )

            Spacer(
                modifier = Modifier.width(
                    OrderFlowSpacing.Large
                )
            )

            Text(
                text = "Active Products",
                modifier = Modifier.weight(1f),
                style =
                    MaterialTheme.typography.titleMedium
            )

            Text(
                text = count.toString(),
                style =
                    MaterialTheme.typography.headlineMedium
            )
        }
    }
}

@Composable
private fun QuickActions(
    onNavigate: (AppDestination) -> Unit
) {

    Text(
        text = "Quick Actions",
        style = MaterialTheme.typography.titleLarge
    )

    Row(
        modifier = Modifier.fillMaxWidth(),

        horizontalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Medium
        )
    ) {

        QuickActionCard(
            title = "Manage Orders",
            destination =
                AppDestination.MANAGER_ORDERS,

            onNavigate = onNavigate,
            modifier = Modifier.weight(1f)
        )

        QuickActionCard(
            title = "Products",
            destination = AppDestination.PRODUCTS,
            onNavigate = onNavigate,
            modifier = Modifier.weight(1f)
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),

        horizontalArrangement = Arrangement.spacedBy(
            OrderFlowSpacing.Medium
        )
    ) {

        QuickActionCard(
            title = "Couriers",
            destination = AppDestination.COURIERS,
            onNavigate = onNavigate,
            modifier = Modifier.weight(1f)
        )

        QuickActionCard(
            title = "Withdrawals",
            destination =
                AppDestination.MANAGER_WITHDRAWALS,

            onNavigate = onNavigate,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    destination: AppDestination,
    onNavigate: (AppDestination) -> Unit,
    modifier: Modifier = Modifier
) {

    Card(
        onClick = {
            onNavigate(destination)
        },

        modifier = modifier,

        shape = MaterialTheme.shapes.large,

        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surface
        ),

        elevation = CardDefaults.cardElevation(
            defaultElevation = 2.dp
        )
    ) {

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(OrderFlowSpacing.Large),

            horizontalAlignment =
                Alignment.CenterHorizontally,

            verticalArrangement = Arrangement.spacedBy(
                OrderFlowSpacing.Small
            )
        ) {

            Icon(
                imageVector = destination.icon,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.primary
            )

            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }
}

@Composable
private fun RecentOrders(
    data: ManagerDashboardData,
    onViewAll: () -> Unit
) {

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {

        Text(
            text = "Recent Orders",
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge
        )

        TextButton(
            onClick = onViewAll
        ) {

            Text("View All")
        }
    }

    if (data.recentOrders.isEmpty()) {

        OrderFlowCard {

            OrderFlowEmptyState(
                title = "No orders yet",
                description =
                    "New orders will appear here."
            )
        }

    } else {

        data.recentOrders.forEach { order ->

            OrderFlowCard {

                Text(
                    text = order.orderNumber,
                    style =
                        MaterialTheme.typography.titleMedium
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment =
                        Alignment.CenterVertically
                ) {

                    OrderStatusChip(
                        status = order.status.name
                    )

                    Spacer(
                        modifier = Modifier.weight(1f)
                    )

                    Text(
                        text = MoneyFormatter.format(
                            order.totalAmount
                        ),

                        style =
                            MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun FinancialOverview(
    data: ManagerDashboardFinancialData?,
    isLoading: Boolean,
    errorMessage: String?,
    onRetry: () -> Unit
) {

    Text(
        text = "Financial Overview",
        style = MaterialTheme.typography.titleLarge
    )

    when {

        errorMessage != null -> {

            OrderFlowErrorState(
                message = errorMessage,
                onRetry = onRetry
            )
        }

        data != null -> {

            FinancialOverviewCard(data)
        }

        isLoading -> {

            OrderFlowCard {

                OrderFlowLoading(
                    message = "Loading financial data..."
                )
            }
        }
    }
}


@Composable
private fun FinancialOverviewCard(
    data: ManagerDashboardFinancialData
) {

    val statusColors = businessStatusColors()

    OrderFlowCard {

        Text(
            text = "Customer Payments",
            style = MaterialTheme.typography.titleMedium
        )

        Text(
            text = "Based on ${data.orderCount} non-cancelled orders",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(
            modifier = Modifier.height(
                OrderFlowSpacing.Small
            )
        )

        Text(
            text = "Payments Received",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = MoneyFormatter.format(data.paidAmount),
            style = MaterialTheme.typography.headlineLarge,
            color = statusColors.success
        )

        LinearProgressIndicator(
            progress = { data.paymentProgress },

            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp),

            color = statusColors.success,

            trackColor = MaterialTheme.colorScheme
                .surfaceVariant
        )

        Text(
            text = "Outstanding Amount",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = MoneyFormatter.format(
                data.remainingAmount
            ),

            style = MaterialTheme.typography.headlineMedium,
            color = statusColors.warning
        )

        HorizontalDivider()

        FinancialValueRow(
            title = "Cash Payments",
            amount = data.cashPaid
        )

        FinancialValueRow(
            title = "Card Payments",
            amount = data.cardPaid
        )
        FinancialValueRow(title = "Overpayment (unallocated)", amount = data.overpaidAmount)
        FinancialValueRow(title = "Approved shortfall", amount = data.approvedShortfall)
        FinancialValueRow(title = "Sales received (excluding excess)", amount = data.actualSalesReceived)
    }


    OrderFlowCard {

        Text(
            text = "Courier Rewards",
            style = MaterialTheme.typography.titleMedium
        )

        FinancialValueRow(
            title = "Total Planned Rewards",
            amount = data.courierRewards
        )

        FinancialValueRow(
            title = "Earned Rewards",
            amount = data.earnedCourierRewards,
            valueColor = statusColors.success
        )

        Text(
            text =
                "Earned rewards are calculated from delivered orders.",
            style = MaterialTheme.typography.bodySmall,
            color =
                MaterialTheme.colorScheme.onSurfaceVariant
        )
    }


    OrderFlowCard {

        Text(
            text = "Manager Overview",
            style = MaterialTheme.typography.titleMedium
        )

        FinancialValueRow(
            title = "Total Order Value",
            amount = data.totalOrderValue
        )

        FinancialValueRow(title = "Approved shortfall", amount = -data.approvedShortfall)
        FinancialValueRow(
            title = "Courier Rewards",
            amount = -data.courierRewards,
            valueColor = MaterialTheme.colorScheme.error
        )

        HorizontalDivider()

        Text(
            text = "Expected Manager Share",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = MoneyFormatter.format(
                data.expectedManagerShare
            ),

            style = MaterialTheme.typography.headlineLarge,

            color = MaterialTheme.colorScheme.primary
        )

        Text(
            text = "Before product costs and other expenses.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = "This is not the actual cash balance or profit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}


@Composable
private fun FinancialValueRow(
    title: String,
    amount: Long,
    valueColor: Color =
        MaterialTheme.colorScheme.onSurface
) {

    Row(
        modifier = Modifier.fillMaxWidth(),

        verticalAlignment =
            Alignment.CenterVertically,

        horizontalArrangement =
            Arrangement.spacedBy(
                OrderFlowSpacing.Medium
            )
    ) {

        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color =
                MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = MoneyFormatter.format(amount),
            style = MaterialTheme.typography.titleMedium,
            color = valueColor
        )
    }
}
