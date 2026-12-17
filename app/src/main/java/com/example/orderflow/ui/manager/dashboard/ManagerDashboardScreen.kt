
package com.example.orderflow.ui.manager.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import com.example.orderflow.domain.model.OrderStatus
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
    ForegroundRefresh(10_000, true, viewModel::poll)
    ForegroundRefresh(60_000, true, viewModel::pollFinancial)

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
                    text = "Manager Dashboard",
                    style =
                        MaterialTheme.typography.headlineMedium
                )

                Text(
                    text = "Business overview · latest 50 orders",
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

                OrderStatistics(data)
                OrderValueCard(data)
                RecentOrderTrend(data)
                FinancialOverview(
                    data = state.financialData,
                    isLoading = state.isLoading,
                    errorMessage = state.financialErrorMessage,
                    onRetry = viewModel::refresh
                )

                ActiveProductsCard(
                    count = data.activeProductCount
                )

                OutlinedButton(onClick = { onNavigate(AppDestination.ANALYTICS) }, modifier = Modifier.fillMaxWidth()) { Text("View advanced analytics") }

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

    MoneyHero("Total order value", MoneyFormatter.format(data.totalOrderValue),
        "Excluding cancelled orders · not received revenue", AppDestination.MANAGER_ORDERS.icon)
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

    Surface(modifier = modifier, color = color.copy(alpha = .10f), shape = MaterialTheme.shapes.large) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value.toString(), style = MaterialTheme.typography.headlineLarge, color = color)
        }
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

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconTile(AppDestination.MANAGER_ORDERS.icon)
                    Column(Modifier.weight(1f)) {
                        Text(order.orderNumber, style = MaterialTheme.typography.titleMedium)
                        Text(order.customerName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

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
            text = "Last calculated from ${data.orderCount} non-cancelled orders",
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

@Composable
private fun RecentOrderTrend(data: ManagerDashboardData) {
    val today = LocalDate.now(ZoneOffset.UTC)
    val days = (6 downTo 0).map { today.minusDays(it.toLong()) }
    val counts = days.map { day -> data.orders.count { Instant.ofEpochMilli(it.createdAt).atZone(ZoneOffset.UTC).toLocalDate() == day } }
    val max = (counts.maxOrNull() ?: 0).coerceAtLeast(1)
    OrderFlowCard {
        Text("Orders · last 7 days", style = MaterialTheme.typography.titleLarge)
        Text("UTC · based on up to 50 loaded orders, not full history", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
            days.forEachIndexed { i, day ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(counts[i].toString(), style = MaterialTheme.typography.labelMedium)
                    Box(Modifier.fillMaxWidth().height(84.dp), contentAlignment = Alignment.BottomCenter) {
                        if (counts[i] > 0) Box(Modifier.fillMaxWidth(.72f).height((84f * counts[i] / max).dp).clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).background(MaterialTheme.colorScheme.primary))
                        else Box(Modifier.fillMaxWidth(.72f).height(2.dp).background(MaterialTheme.colorScheme.outlineVariant))
                    }
                    Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}
