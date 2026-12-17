package com.example.orderflow.ui.manager.business

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.example.orderflow.data.remote.api.Analytics
import com.example.orderflow.data.remote.api.AuditEvent
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.manager.operations.*
import com.example.orderflow.ui.navigation.AppDestination
import com.example.orderflow.ui.theme.businessStatusColors
import com.example.orderflow.utils.DisplayDateTime
import java.time.LocalDate
import java.time.ZoneId

internal fun auditCategory(type: String): String = when (type) {
    "ALL" -> "All operations"
    "PAYMENT" -> "Customer payments"
    "EARNING" -> "Courier earnings"
    "WITHDRAWAL" -> "Withdrawals"
    "PAYMENT_ISSUE" -> "Payment adjustments"
    else -> type.replace('_', ' ')
}

@Composable
private fun AuditCard(e: AuditEvent, zone: ZoneId) {
    OrderFlowCard {
        val title = financialEventTitle(e)
        val icon = when (e.type) {
            "PAYMENT" -> AppDestination.FINANCIAL_HISTORY.icon
            "EARNING" -> AppDestination.WALLET.icon
            "WITHDRAWAL" -> AppDestination.MANAGER_WITHDRAWALS.icon
            else -> AppDestination.MANAGER_ORDERS.icon
        }
        val tint = when (e.type) {
            "PAYMENT" -> businessStatusColors().success
            "EARNING" -> MaterialTheme.colorScheme.primary
            "WITHDRAWAL" -> MaterialTheme.colorScheme.tertiary
            else -> businessStatusColors().warning
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            IconTile(icon, tint = tint)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                FinanceCaption(e.reference)
            }
            Text(DisplayDateTime.timeText(e.date, zone), style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        e.amount?.let {
            FinanceCaption(when (e.type) {
                "WITHDRAWAL" -> "Request amount"
                "PAYMENT_ISSUE" -> "Recorded paid amount"
                else -> "Amount"
            })
            Text(money(it), style = MaterialTheme.typography.headlineSmall,
                color = if (e.type == "PAYMENT" || e.type == "EARNING") businessStatusColors().success else MaterialTheme.colorScheme.onSurface)
        }
        if (e.type == "WITHDRAWAL" && e.newStatus != null) OrderStatusChip(e.newStatus)
        when (e.type) {
            "PAYMENT" -> ValueLine("Method", e.detail.replace('_', ' '))
            "PAYMENT_ISSUE" -> {
                val action = e.detail.substringBefore(" | outstanding cents:")
                val outstanding = e.detail.substringAfter(" | outstanding cents: ", "").toLongOrNull()
                if (outstanding != null) {
                    Text(action.replace('_', ' '), style = MaterialTheme.typography.bodyMedium)
                    ValueLine("Outstanding at event", money(outstanding))
                } else if (e.detail.isNotBlank()) Text(e.detail.replace('_', ' '))
            }
            "WITHDRAWAL" -> e.detail.substringAfter(" | Scheduled: ", "").takeIf { it.isNotBlank() }?.let {
                ValueLine("Scheduled", DisplayDateTime.dateTimeText(it))
            }
            else -> if (e.detail.isNotBlank()) Text(e.detail, style = MaterialTheme.typography.bodyMedium)
        }
        FinanceDisclosure("Operation details") {
            ValueLine("Event ID", e.displayId.ifBlank { readableId(e.id) })
            ValueLine("Actor", e.actor ?: "Not recorded")
            e.role?.let { ValueLine("Role", it.replace('_', ' ')) }
            e.actorId?.let { ValueLine("Actor ID", readableId(it)) }
            e.courierId?.let { ValueLine("Courier ID", readableId(it)) }
            e.orderId?.let { ValueLine("Order ID", readableId(it)) }
            e.transactionId?.let { ValueLine("Transaction ID", readableId(it)) }
            e.withdrawalId?.let { ValueLine("Withdrawal ID", readableId(it)) }
            e.previousStatus?.let { ValueLine("Previous status", it.replace('_', ' ')) }
            e.newStatus?.let { ValueLine("New status", it.replace('_', ' ')) }
            ValueLine("Currency", e.currency)
            if (e.type == "WITHDRAWAL" && e.detail.isNotBlank()) {
                // The scheduled timestamp is already shown in its own formatted row.
                Text(e.detail.substringBefore(" | Scheduled: ").replace(" -> ", " → ").replace('_', ' '), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
internal fun FinancialHistoryCards(events: List<AuditEvent>) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val groups = remember(events, zone) { financialDays(events, zone) }
    groups.forEach { (day, rows) -> key(day) {
        Text(financialDayTitle(day, today), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        rows.forEach { e -> key(e.type, e.id) { AuditCard(e, zone) } }
    } }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FinanceCaption(label)
            Text(value, style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun OrderStatusBreakdown(a: Analytics, count: Long) {
    listOf("AVAILABLE", "ACCEPTED", "ON_THE_WAY", "DELIVERED", "CANCELLED").forEach { status ->
        val n = a.statuses[status] ?: 0L
        ValueLine(status.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }, n.toString())
        LinearProgressIndicator(progress = { if (count == 0L) 0f else (n.toDouble() / count).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth())
    }
}

@Composable
internal fun AnalyticsCards(a: Analytics, rank: String, onRank: (String) -> Unit) {
    val count = a.statuses.values.sum()
    val delivered = a.statuses["DELIVERED"] ?: 0L
    val cancelled = a.statuses["CANCELLED"] ?: 0L
    val completion = if (count == 0L) 0 else delivered * 100 / count
    val cancellation = if (count == 0L) 0 else cancelled * 100 / count
    MoneyHero("Actual payments · USD", money(a.paid), icon = AppDestination.ANALYTICS.icon)
    FinanceSection("Sales & payments") {
        ValueLine("Order value", money(a.total))
        ValueLine("Outstanding", money(a.outstanding), if (a.outstanding > 0) businessStatusColors().warning else MaterialTheme.colorScheme.onSurface)
        HorizontalDivider()
        ValueLine("Cash", money(a.cash))
        ValueLine("Card", money(a.card))
        if (a.overpaid > 0) ValueLine("Overpayment", money(a.overpaid))
        if (a.shortfall > 0) ValueLine("Approved shortfall", money(a.shortfall))
        FinanceDisclosure("More financial details") {
            if (a.overpaid == 0L) ValueLine("Overpayment", money(a.overpaid))
            if (a.shortfall == 0L) ValueLine("Approved shortfall", money(a.shortfall))
            ValueLine("Average order value", money(if (count == cancelled) 0L else a.total / (count - cancelled)))
            ValueLine("Planned courier rewards", money(a.rewards))
            ValueLine("Earned courier rewards", money(a.earnedRewards))
        }
        HorizontalDivider()
        ValueLine("Expected manager share", money(a.expectedShare), MaterialTheme.colorScheme.primary)
        FinanceCaption("Orders created in this period; current payments and status. Cancelled orders excluded from financial totals. Expected share is not profit.")
    }
    FinanceSection("Orders") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricTile("Total orders", count.toString(), Modifier.weight(1f))
            MetricTile("Completion", "$completion%", Modifier.weight(1f))
        }
        ValueLine("Delivered", delivered.toString(), businessStatusColors().success)
        ValueLine("Cancelled", "$cancelled ($cancellation%)")
        LinearProgressIndicator(progress = { if (count == 0L) 0f else (delivered.toDouble() / count).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth())
        FinanceDisclosure("Status breakdown") { OrderStatusBreakdown(a, count) }
    }
    TrendCard(a)
    ProductRankingCard(a, rank, onRank)
    CourierPerformanceCard(a)
}

@Composable
private fun TrendCard(a: Analytics) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    FinanceSection("Order trends") {
        if (a.trend.isEmpty()) FinanceCaption("No orders in range")
        else {
            FinanceCaption("Daily order value · UTC")
            val max = a.trend.maxOfOrNull { it.value }?.coerceAtLeast(1L) ?: 1L
            val points = if (showAll) a.trend else a.trend.takeLast(7)
            points.forEach { p -> key(p.day) {
                ValueLine(p.day, money(p.value))
                LinearProgressIndicator(progress = { (p.value.toDouble() / max).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                FinanceCaption("${p.count} orders")
            } }
            if (a.trend.size > 7) TextButton(onClick = { showAll = !showAll }, modifier = Modifier.fillMaxWidth()) {
                Text(if (showAll) "Show recent 7 days with orders" else "Show all ${a.trend.size} days with orders")
            }
        }
    }
}

@Composable
private fun ProductRankingCard(a: Analytics, rank: String, onRank: (String) -> Unit) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    FinanceSection("Top delivered products") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = rank == "VALUE", onClick = { onRank("VALUE") }, label = { Text("By value") })
            FilterChip(selected = rank == "QUANTITY", onClick = { onRank("QUANTITY") }, label = { Text("By quantity") })
        }
        val items = if (rank == "QUANTITY") a.products.sortedByDescending { it.count } else a.products
        val ranked = items.take(20)
        val visible = if (showAll) ranked else ranked.take(5)
        if (visible.isEmpty()) FinanceCaption("No delivered products")
        val max = ranked.maxOfOrNull { if (rank == "QUANTITY") it.count else it.value }?.coerceAtLeast(1L) ?: 1L
        visible.forEachIndexed { index, p -> key(p.id) {
            if (index > 0) HorizontalDivider()
            Text("${index + 1}. ${p.name}", style = MaterialTheme.typography.titleMedium)
            ValueLine("${p.count} units", money(p.value))
            LinearProgressIndicator(progress = { ((if (rank == "QUANTITY") p.count else p.value).toDouble() / max).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        } }
        if (ranked.size > 5) TextButton(onClick = { showAll = !showAll }, modifier = Modifier.fillMaxWidth()) {
            Text(if (showAll) "Show top 5" else "Show top ${ranked.size}")
        }
    }
}

@Composable
private fun CourierPerformanceCard(a: Analytics) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    FinanceSection("Courier performance") {
        FinanceCaption("Delivered orders from this reporting period")
        if (a.couriers.isEmpty()) FinanceCaption("No courier wallets")
        val visible = if (showAll) a.couriers else a.couriers.take(5)
        visible.forEachIndexed { index, c -> key(c.id) {
            if (index > 0) HorizontalDivider()
            Text(c.name, style = MaterialTheme.typography.titleMedium)
            ValueLine("Delivered orders", c.completed.toString())
            ValueLine("Rewards in period", money(c.periodEarnings), businessStatusColors().success)
            FinanceDisclosure("Wallet details · all time") {
                ValueLine("Courier ID", readableId(c.id))
                ValueLine("Total earned", money(c.totalEarnings))
                ValueLine("Total withdrawn", money(c.withdrawn))
                ValueLine("Available", money(c.available))
                ValueLine("Reserved", money(c.reserved))
            }
        } }
        if (a.couriers.size > 5) TextButton(onClick = { showAll = !showAll }, modifier = Modifier.fillMaxWidth()) {
            Text(if (showAll) "Show first 5" else "Show all ${a.couriers.size} couriers")
        }
    }
}
