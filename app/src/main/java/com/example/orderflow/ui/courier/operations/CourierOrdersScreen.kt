package com.example.orderflow.ui.courier.operations

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import com.example.orderflow.ui.navigation.AppDestination
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.repeatOnLifecycle
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.*
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.manager.operations.*

@Composable
fun CourierOrdersScreen(owner: String, availablePage: Boolean, initialOrderId: String? = null, onInitialOrderConsumed: () -> Unit = {}, home: Boolean = false, onBusyChanged: (Boolean) -> Unit = {}) {
    val app = LocalContext.current.applicationContext as OrderFlowApplication
    val factory = remember(app, owner, availablePage) { OperationsFactory(CourierOrdersViewModel::class.java) {
        CourierOrdersViewModel(app.container.courierOperationsRepository, owner, availablePage)
    } }
    val vm: CourierOrdersViewModel = viewModel(key = "courier-orders-$owner-$availablePage", factory = factory)
    com.example.orderflow.ui.navigation.ReportDetail(vm.selectedId != null)
    var balance by remember(owner) { mutableStateOf<Wallet?>(null) }
    var balanceError by remember(owner) { mutableStateOf<String?>(null) }
    LaunchedEffect(owner, home) {
        if(home) when(val result=app.container.courierOperationsRepository.wallet(owner)) {
            is ApiResult.Success -> { balance=result.data;balanceError=null }
            is ApiResult.Failure -> { balance=null;balanceError=result.message }
        }
    }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(owner, home, lifecycle) {
        if (home) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                kotlinx.coroutines.delay(5_000)
                when (val result=app.container.courierOperationsRepository.wallet(owner)) {
                    is ApiResult.Success -> { balance=result.data; balanceError=null }
                    is ApiResult.Failure -> if(balance==null||result.statusCode in setOf(401,403)){if(result.statusCode in setOf(401,403))balance=null;balanceError=result.message}
                }
            }
        }
    }
    SideEffect { onBusyChanged(vm.busy) }
    DisposableEffect(vm) { onDispose { onBusyChanged(false) } }
    LaunchedEffect(vm) { if (initialOrderId == null) { if (vm.selectedId == null) vm.load() else vm.selectedId?.let { vm.open(it) } } }
    LaunchedEffect(vm, initialOrderId, vm.busy) {
        if (!availablePage && !vm.busy && initialOrderId != null) { vm.open(initialOrderId); onInitialOrderConsumed() }
    }
    ForegroundRefresh(3_000, vm.selectedId == null, vm::pollList)
    ForegroundRefresh(5_000, vm.selectedId != null && vm.detail == null, vm::pollDetails)
    BackHandler(enabled = vm.busy || vm.selectedId != null) { if (!vm.busy) vm.load(pageOffset = 0) }
    key(vm.selectedId) {
        OperationsColumn {
            if (home && vm.selectedId == null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconTile(AppDestination.PROFILE.icon)
                    Column(Modifier.weight(1f)) {
                        Text("Welcome, Courier", style = MaterialTheme.typography.headlineMedium)
                        Text("Your delivery workspace", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                MoneyHero("Available balance", balance?.let { money(it.availableBalance) } ?: "—",
                    balance?.let { "Total earnings: ${money(it.totalEarnings)}" }, AppDestination.WALLET.icon)
                balanceError?.let { OrderFlowMessage(it, OrderFlowMessageType.ERROR) }
            }
            OperationFeedback(vm.busy, vm.error, vm.message)
            if (vm.selectedId == null) CourierOrderList(vm) else {

                OrderFlowSecondaryButton("Refresh order", { vm.selectedId?.let { vm.open(it) } }, enabled = !vm.busy)
                vm.detail?.let { CourierOrderDetail(vm, it) }
            }
        }
    }
}
@Composable
private fun CourierOrderList(vm: CourierOrdersViewModel) {
    var search by remember { mutableStateOf("") }
    var accept by remember { mutableStateOf<AvailableOrder?>(null) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(if (vm.availablePage) "Available Orders" else "My Orders", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        IconButton(onClick = { vm.load() }, enabled = !vm.busy) { Icon(Icons.Default.Refresh, contentDescription = "Refresh orders") }
    }
    if (!vm.availablePage) FilterRow(listOf<OrderStatus?>(null) + OrderStatus.entries.filter { it != OrderStatus.AVAILABLE }, vm.filter, !vm.busy, { it?.name ?: "ALL" }) { vm.load(it, 0) }
    OrderFlowTextField(search, { search = it }, "Search current page")
    if (vm.availablePage) {
        val rows = vm.available.filter { it.orderNumber.contains(search.trim(), true) }
        if (vm.loaded && rows.isEmpty()) OrderFlowEmptyState("No available orders", "No matching orders on this page.")
        rows.forEach { o -> OrderFlowCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconTile(AppDestination.PRODUCTS.icon)
                Text(o.orderNumber, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                OrderStatusChip("AVAILABLE")
            }
            ValueLine("Order total", money(o.totalAmount))
            ValueLine("Your reward", money(o.courierReward), MaterialTheme.colorScheme.primary)
            Text("${o.totalQuantity} items · Delivery: ${deliveryDateLabel(o.scheduledDeliveryAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Customer details become visible after acceptance.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OrderFlowPrimaryButton("Accept order", { accept = o }, enabled = !vm.busy)
        } }
    } else {
        val rows = vm.orders.filter { it.orderNumber.contains(search.trim(), true) || it.customerName.contains(search.trim(), true) }
        if (vm.loaded && rows.isEmpty()) OrderFlowEmptyState("No orders", "No matching orders on this page.")
        rows.forEach { o -> OrderFlowCard {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconTile(AppDestination.COURIER_ORDERS.icon)
                Text(o.orderNumber, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            }
            OrderStatusChip(o.status.name)
            Text(o.customerName, style = MaterialTheme.typography.titleMedium)
            Text(o.deliveryAddress, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ValueLine("Your reward", money(o.courierReward), MaterialTheme.colorScheme.primary)
            OrderFlowSecondaryButton("Order details", { vm.open(o.id) }, enabled = !vm.busy)
        } }
    }
    PageButtons(vm.offset, vm.hasNext, vm.busy) { vm.load(pageOffset = it) }
    accept?.let { o -> ConfirmOperation("Accept order", "Accept ${o.orderNumber} for a reward of ${money(o.courierReward)}?", { accept = null }) { accept = null; vm.accept(o.id) } }
}
@Composable
private fun CourierOrderDetail(vm: CourierOrdersViewModel, o: OrderDetails) {
    var action by remember(o.id) { mutableStateOf<CourierOrderAction?>(null) }
    var amount by remember(o.id) { mutableStateOf("") }
    var method by remember(o.id) { mutableStateOf(PaymentMethod.CASH) }
    var confirmPayment by remember(o.id) { mutableStateOf(false) }
    var reportIssue by remember(o.id) { mutableStateOf(false) }
    var issueReason by remember(o.id) { mutableStateOf("") }
    ForegroundRefresh(5_000, action==null && !confirmPayment && !reportIssue, vm::pollDetails)
    OrderHeaderCard(o, manager = false)
    val actions = CourierOperationRules.visibleOrderActions(o.status, vm.summary, vm.uncertainPayment)
    if (actions.isNotEmpty()) OrderFlowCard {
        Text("Delivery actions", style = MaterialTheme.typography.titleMedium)
        actions.forEach { a -> OrderFlowPrimaryButton(a.label, { action = a }, enabled = !vm.busy) }
    }
    OrderAddressCard(o, enabled = !vm.busy, showCall = o.status in setOf(OrderStatus.ACCEPTED, OrderStatus.ON_THE_WAY))
    OrderDeliveryCard(o, manager = false)
    OrderItemsCard(o)
    vm.summary?.let { s -> OrderFlowCard {
        Text("Customer payments", style = MaterialTheme.typography.titleLarge)
        ValueLine("Status", s.paymentStatus.name.replace('_', ' '))
        ValueLine("Paid", money(s.paidAmount))
        ValueLine("Remaining", money(s.remainingAmount), MaterialTheme.colorScheme.primary)
        HorizontalDivider()
        ValueLine("Cash", money(s.cashPaid))
        ValueLine("Card", money(s.cardPaid))
        PaymentResolutionDetails(s)
        if (blocksCompletion(s)) Text("Delivery completion is blocked until the payment issue is resolved.")
        if (CourierOperationRules.canPay(o.status, s.remainingAmount) && s.paymentIssueStatus != "OPEN") OrderFlowSecondaryButton("Report payment issue", { issueReason = ""; reportIssue = true }, enabled = !vm.busy && !vm.uncertainPayment)
        if (vm.uncertainPayment) {
            Text("Previous payment outcome unknown. Check the history below before continuing.")
            OrderFlowSecondaryButton("I checked payment history", { vm.acknowledgePayment() }, enabled = !vm.busy)
        }
        if (CourierOperationRules.canPay(o.status, s.remainingAmount)) {
            OrderFlowTextField(amount, { amount = it }, "Amount (USD)", enabled = !vm.busy && !vm.uncertainPayment, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OrderFlowSecondaryButton("Pay remaining amount", { amount = java.math.BigDecimal.valueOf(s.remainingAmount, 2).toPlainString() }, enabled = !vm.busy && !vm.uncertainPayment)
            FilterRow(PaymentMethod.entries, method, !vm.busy && !vm.uncertainPayment, { it.name }) { method = it }
            OrderFlowPrimaryButton("Record Payment", { confirmPayment = true }, enabled = !vm.busy && !vm.uncertainPayment && ManagerOperationRules.receivedAmount(amount, s) != null)
        }
    } }
    if (vm.summary != null) OrderFlowCard {
        Text("Payment history", style = MaterialTheme.typography.titleMedium)
        if (vm.payments.isEmpty()) Text("No payments")
        vm.payments.forEachIndexed { index, p ->
            if (index > 0) HorizontalDivider()
            ValueLine(p.method.name, money(p.amount))
            Text(dateLabel(p.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    action?.let { a -> ConfirmOperation(a.label, "${a.label} for ${o.orderNumber}?" + if (a == CourierOrderAction.COMPLETE) " Complete only after the delivery has actually been made." else "", { action = null }) { action = null; vm.action(a) } }
    if (confirmPayment) ConfirmOperation("Record Payment", "Record ${amount.trim()} USD by ${method.name}? Only record money actually received. " + if ((ManagerOperationRules.cents(amount) ?: 0L) > (vm.summary?.remainingAmount ?: Long.MAX_VALUE)) "The excess will be recorded separately as overpayment." else "", { confirmPayment = false }) { confirmPayment = false; vm.pay(amount, method); amount = "" }
    if (reportIssue) AlertDialog(onDismissRequest = { reportIssue = false }, title = { Text("Report payment issue") }, text = {
        OrderFlowTextField(issueReason, { issueReason = it }, "Why can the customer not pay the full amount?", singleLine = false)
    }, dismissButton = { TextButton(onClick = { reportIssue = false }) { Text("Cancel") } }, confirmButton = {
        TextButton(enabled = issueReason.trim().length in 1..1000 && !vm.busy, onClick = { reportIssue = false; vm.reportIssue(issueReason) }) { Text("Send to manager") }
    })

}
