package com.example.orderflow.ui.courier.operations

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.*
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.manager.operations.*

@Composable
fun CourierOrdersScreen(owner: String, availablePage: Boolean, initialOrderId: String? = null, onInitialOrderConsumed: () -> Unit = {}, onBusyChanged: (Boolean) -> Unit = {}) {
    val app = LocalContext.current.applicationContext as OrderFlowApplication
    val factory = remember(app, owner, availablePage) { OperationsFactory(CourierOrdersViewModel::class.java) {
        CourierOrdersViewModel(app.container.courierOperationsRepository, owner, availablePage)
    } }
    val vm: CourierOrdersViewModel = viewModel(key = "courier-orders-$owner-$availablePage", factory = factory)
    SideEffect { onBusyChanged(vm.busy) }
    DisposableEffect(vm) { onDispose { onBusyChanged(false) } }
    LaunchedEffect(vm) { if (initialOrderId == null) { if (vm.selectedId == null) vm.load() else vm.selectedId?.let { vm.open(it) } } }
    LaunchedEffect(vm, initialOrderId, vm.busy) {
        if (!availablePage && !vm.busy && initialOrderId != null) { vm.open(initialOrderId); onInitialOrderConsumed() }
    }
    BackHandler(enabled = vm.busy || vm.selectedId != null) { if (!vm.busy) vm.load(pageOffset = 0) }
    key(vm.selectedId) {
        OperationsColumn {
            OperationFeedback(vm.busy, vm.error, vm.message)
            if (vm.selectedId == null) CourierOrderList(vm) else {
                OrderFlowSecondaryButton("Back to my orders", { vm.load(pageOffset = 0) }, enabled = !vm.busy)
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
    Text(if (vm.availablePage) "Available Orders" else "My Orders", style = MaterialTheme.typography.headlineSmall)
    OrderFlowSecondaryButton("Refresh orders", { vm.load() }, enabled = !vm.busy)
    if (!vm.availablePage) FilterRow(listOf<OrderStatus?>(null) + OrderStatus.entries.filter { it != OrderStatus.AVAILABLE }, vm.filter, !vm.busy, { it?.name ?: "ALL" }) { vm.load(it, 0) }
    OrderFlowTextField(search, { search = it }, "Search current page")
    if (vm.availablePage) {
        val rows = vm.available.filter { it.orderNumber.contains(search.trim(), true) }
        if (vm.loaded && rows.isEmpty()) OrderFlowEmptyState("No available orders", "No matching orders on this page.")
        rows.forEach { o -> OrderFlowCard {
            Text(o.orderNumber, style = MaterialTheme.typography.titleLarge)
            Text("Order total: ${money(o.totalAmount)}"); Text("Your reward: ${money(o.courierReward)}")
            Text("Quantity: ${o.totalQuantity}"); Text("Delivery: ${dateLabel(o.scheduledDeliveryAt)}")
            Text("Customer details become visible after acceptance.")
            OrderFlowPrimaryButton("Accept order", { accept = o }, enabled = !vm.busy)
        } }
    } else {
        val rows = vm.orders.filter { it.orderNumber.contains(search.trim(), true) || it.customerName.contains(search.trim(), true) }
        if (vm.loaded && rows.isEmpty()) OrderFlowEmptyState("No orders", "No matching orders on this page.")
        rows.forEach { o -> OrderFlowCard {
            Text(o.orderNumber, style = MaterialTheme.typography.titleLarge); Text(o.status.name)
            Text(o.customerName); Text(o.deliveryAddress); Text("Your reward: ${money(o.courierReward)}")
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
    val context = LocalContext.current
    OrderFlowCard {
        Text(o.orderNumber, style = MaterialTheme.typography.titleLarge); Text("Status: ${o.status.name}")
        Text("Customer: ${o.customerName}"); Text("Phone: ${o.customerPhone}"); Text("Address: ${o.deliveryAddress}")
        if (o.status in setOf(OrderStatus.ACCEPTED, OrderStatus.ON_THE_WAY)) OrderFlowSecondaryButton("Call customer", {
            try { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", o.customerPhone, null))) }
            catch (_: android.content.ActivityNotFoundException) { android.widget.Toast.makeText(context, "No phone app available", android.widget.Toast.LENGTH_SHORT).show() }
        }, enabled = !vm.busy)
        Text("Delivery: ${dateLabel(o.scheduledDeliveryAt)}"); Text("Notes: ${o.notes}")
        o.items.forEach { Text("${it.productName}: ${it.quantity} × ${money(it.unitPrice)} = ${money(it.totalPrice)}") }
        Text("Order total: ${money(o.totalAmount)}"); Text("Your reward: ${money(o.courierReward)}")
        CourierOperationRules.visibleOrderActions(o.status, vm.summary, vm.uncertainPayment).forEach { a ->
            OrderFlowPrimaryButton(a.label, { action = a }, enabled = !vm.busy)
        }
    }
    vm.summary?.let { s -> OrderFlowCard {
        Text("Customer payments", style = MaterialTheme.typography.titleLarge)
        Text(s.paymentStatus.name); Text("Paid: ${money(s.paidAmount)}"); Text("Remaining: ${money(s.remainingAmount)}")
        Text("Cash: ${money(s.cashPaid)}; Card: ${money(s.cardPaid)}")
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
        Text("Payment history", style = MaterialTheme.typography.titleMedium)
        if (vm.payments.isEmpty()) Text("No payments")
        vm.payments.forEach { p -> Text("${money(p.amount)} · ${p.method.name} · ${dateLabel(p.createdAt)}") }
    } }
    action?.let { a -> ConfirmOperation(a.label, "${a.label} for ${o.orderNumber}?" + if (a == CourierOrderAction.COMPLETE) " Complete only after the delivery has actually been made." else "", { action = null }) { action = null; vm.action(a) } }
    if (confirmPayment) ConfirmOperation("Record Payment", "Record ${amount.trim()} USD by ${method.name}? Only record money actually received. " + if ((ManagerOperationRules.cents(amount) ?: 0L) > (vm.summary?.remainingAmount ?: Long.MAX_VALUE)) "The excess will be recorded separately as overpayment." else "", { confirmPayment = false }) { confirmPayment = false; vm.pay(amount, method); amount = "" }
    if (reportIssue) AlertDialog(onDismissRequest = { reportIssue = false }, title = { Text("Report payment issue") }, text = {
        OrderFlowTextField(issueReason, { issueReason = it }, "Why can the customer not pay the full amount?", singleLine = false)
    }, dismissButton = { TextButton(onClick = { reportIssue = false }) { Text("Cancel") } }, confirmButton = {
        TextButton(enabled = issueReason.trim().length in 1..1000 && !vm.busy, onClick = { reportIssue = false; vm.reportIssue(issueReason) }) { Text("Send to manager") }
    })

}
