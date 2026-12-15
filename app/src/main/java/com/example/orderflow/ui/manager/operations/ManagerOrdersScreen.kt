package com.example.orderflow.ui.manager.operations

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.*
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
fun ManagerOrdersScreen(initialOrderId: String? = null, onInitialOrderConsumed: () -> Unit = {}, onBusyChanged: (Boolean) -> Unit = {}) {
    val app = LocalContext.current.applicationContext as OrderFlowApplication
    val factory = remember(app) { OperationsFactory(ManagerOrdersViewModel::class.java) {
        ManagerOrdersViewModel(app.container.managerOrderRepository, app.container.productRepository, app.container.managerPaymentRepository)
    } }
    val vm: ManagerOrdersViewModel = viewModel(factory = factory)
    SideEffect { onBusyChanged(vm.busy) }
    DisposableEffect(vm) { onDispose { onBusyChanged(false) } }
    LaunchedEffect(vm, initialOrderId, vm.busy) {
        if (!vm.busy && initialOrderId != null) { vm.open(initialOrderId); onInitialOrderConsumed() }
        else if (initialOrderId == null && !vm.busy && vm.page == OrderPage.LIST && !vm.listLoaded && vm.error == null) vm.load()
    }
    BackHandler(enabled = vm.page != OrderPage.LIST || vm.busy) { if (!vm.busy) vm.back() }
    key(vm.page, vm.selectedId) {
        OperationsColumn {
            if (vm.page != OrderPage.LIST) OrderFlowSecondaryButton("Back to Orders", vm::back, enabled = !vm.busy)
            OperationFeedback(vm.busy, vm.error, vm.message)
            when (vm.page) {
                OrderPage.LIST -> OrderList(vm)
                OrderPage.CREATE -> OrderCreate(vm)
                OrderPage.DETAILS -> OrderDetailsContent(vm)
            }
        }
    }
}

@Composable
private fun OrderList(vm: ManagerOrdersViewModel) {
    var search by rememberSaveable { mutableStateOf("") }
    OrderFlowPrimaryButton("+ Create Order", vm::create, enabled = !vm.busy)
    OrderFlowSecondaryButton("Refresh orders", vm::refresh, enabled = !vm.busy)
    FilterRow(listOf<OrderStatus?>(null) + OrderStatus.entries, vm.filter, !vm.busy,
        { it?.name?.replace('_', ' ') ?: "ALL" }) { vm.load(it, 0) }
    OrderFlowTextField(search, { search = it }, "Search current page")
    val filtered = vm.list.filter { order ->
        val q = search.trim()
        listOf(order.orderNumber, order.customerName, order.customerPhone, order.deliveryAddress).any { it.contains(q, ignoreCase = true) }
    }
    if (vm.listLoaded && filtered.isEmpty()) OrderFlowEmptyState("No orders", "No matching orders on this page.")
    filtered.forEach { order ->
        OrderFlowCard {
            Text(order.orderNumber, style = MaterialTheme.typography.titleMedium)
            Text("${order.customerName} · ${order.customerPhone}")
            Text(order.deliveryAddress)
            OrderStatusChip(order.status.name)
            Text("Total: ${money(order.totalAmount)}  •  Reward: ${money(order.courierReward)}")
            Text(dateLabel(order.createdAt))
            OrderFlowSecondaryButton("Order details", { vm.open(order.id) }, enabled = !vm.busy)
        }
    }
    PageButtons(vm.offset, vm.hasNext, vm.busy) { vm.load(vm.filter, it) }
}

@Composable
private fun OrderCreate(vm: ManagerOrdersViewModel) {
    var search by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val editable = !vm.busy && !vm.createUncertain
    Text("Create Order", style = MaterialTheme.typography.headlineSmall)
    OrderFlowCard {
        com.example.orderflow.ui.manager.business.CustomerPicker(vm.customerId, editable, onClear = { vm.customerId = null }) { customer ->
            vm.customerId = customer.id; vm.name = customer.fullName; vm.phone = customer.phone; vm.address = customer.address
        }
        OrderFlowTextField(vm.name, { vm.name = it }, "Customer Name", enabled = editable)
        OrderFlowTextField(vm.phone, { vm.phone = it }, "Customer Phone", enabled = editable, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        Text("Delivery method")
        FilterRow(listOf("COURIER_DELIVERY", "SELF_PICKUP"), vm.deliveryMethod, editable, { if (it == "SELF_PICKUP") "Self pickup" else "Courier delivery" }) {
            vm.deliveryMethod = it; if (it == "SELF_PICKUP") { vm.reward = "0.00"; vm.schedule = "" }
        }
        OrderFlowTextField(vm.address, { vm.address = it }, if (vm.deliveryMethod == "SELF_PICKUP") "Pickup location" else "Delivery Address", enabled = editable, singleLine = false)
        OrderFlowTextField(vm.notes, { vm.notes = it }, "Notes (optional)", enabled = editable, singleLine = false)
        OrderFlowTextField(vm.schedule, { vm.schedule = it }, "Delivery date (optional, ISO with offset)", enabled = editable)
        Text("Example: ${futureExample()}")
        FutureDatePicker(vm.schedule, editable) { vm.schedule = it }
        OrderFlowSecondaryButton("Set tomorrow", { vm.schedule = futureExample() }, enabled = editable)
    }
    Text("Products", style = MaterialTheme.typography.titleLarge)
    OrderFlowSecondaryButton("Refresh products", vm::refresh, enabled = editable)
    OrderFlowTextField(search, { search = it }, "Search products", enabled = editable)
    val available = vm.products.filter { it.name.contains(search.trim(), true) || it.article.contains(search.trim(), true) || it.id in vm.quantities }
    if (vm.productsLoaded && available.isEmpty()) OrderFlowEmptyState("No products", "Select active products from the catalog.")
    available.forEach { product ->
        OrderFlowCard {
            Text("${product.name} · ${product.article}")
            Text(money(product.price))
            val q = vm.quantities[product.id]
            if (q == null) OrderFlowSecondaryButton("Add product", { vm.quantity(product.id, "1") }, enabled = editable)
            else {
                OrderFlowTextField(q, { vm.quantity(product.id, it) }, "Quantity", enabled = editable, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OrderFlowSecondaryButton("Remove product", { vm.quantity(product.id, null) }, enabled = editable)
            }
        }
    }
    val missing = vm.quantities.keys - vm.products.map { it.id }.toSet()
    missing.forEach { id -> OrderFlowSecondaryButton("Remove unavailable product $id", { vm.quantity(id, null) }, enabled = editable) }
    OrderFlowCard {
        val total = ManagerOperationRules.orderTotal(vm.products, vm.quantities)
        val reward = ManagerOperationRules.cents(vm.reward)
        if (vm.deliveryMethod == "COURIER_DELIVERY") OrderFlowTextField(vm.reward, { vm.reward = it }, "Courier Reward (USD)", enabled = editable, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        else Text("Self pickup: no courier reward.")
        Text("Estimated order total: ${total?.let(::money) ?: "—"}")
        Text("Courier reward: ${reward?.let(::money) ?: "—"}")
        Text("Estimated manager revenue: ${if (total != null && reward != null && reward <= total) money(total - reward) else "—"}")
        Text("Reward is deducted from the order total, not added to the customer price. Final prices are confirmed by the server.")
        OrderFlowPrimaryButton("Create Order", { confirm = true }, enabled = editable && vm.productsLoaded)
    }
    if (confirm) ConfirmOperation("Create order?", "Verify customer data, products and estimated total. Delivery availability depends on the selected delivery method.", { confirm = false }) { confirm = false; vm.submit() }
}

@Composable
private fun OrderDetailsContent(vm: ManagerOrdersViewModel) {
    val order = vm.order
    OrderFlowSecondaryButton("Refresh order", vm::refresh, enabled = !vm.busy)
    if (order == null) return
    OrderFlowCard {
        Text(order.orderNumber, style = MaterialTheme.typography.titleLarge)
        OrderStatusChip(order.status.name)
        Text("Delivery method: ${order.deliveryMethod.replace('_', ' ')}")
        Text("Customer: ${order.customerName}")
        Text("Phone: ${order.customerPhone}")
        Text("Address: ${order.deliveryAddress}")
        Text("Created: ${dateLabel(order.createdAt)}")
        Text("Scheduled delivery: ${dateLabel(order.scheduledDeliveryAt)}")
        Text("Notes: ${order.notes.ifBlank { "—" }}")
        val courierName = listOfNotNull(order.courierFirstName, order.courierLastName).joinToString(" ").trim()
        Text("Courier: ${courierName.ifBlank { order.courierId ?: "Not assigned" }}")
        order.courierId?.let { Text("Courier ID: $it") }
    }
    OrderFlowCard {
        Text("Items", style = MaterialTheme.typography.titleLarge)
        order.items.forEach { item -> Text("${item.productName} × ${item.quantity}  ·  ${money(item.unitPrice)}  =  ${money(item.totalPrice)}") }
        Text("Order total: ${money(order.totalAmount)}")
        Text("Courier reward: ${money(order.courierReward)}")
        Text("Expected manager revenue: ${money(order.netRevenue)}")
    }
    val summary = vm.summary ?: return
    var amount by rememberSaveable(order.id) { mutableStateOf("") }
    var methodName by rememberSaveable(order.id) { mutableStateOf(PaymentMethod.CASH.name) }
    val method = PaymentMethod.valueOf(methodName)
    var confirmPayment by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var decision by remember(order.id) { mutableStateOf<String?>(null) }
    var reason by remember(order.id) { mutableStateOf("") }
    LaunchedEffect(vm.message) { if (vm.message == "Payment recorded") amount = "" }
    OrderFlowCard {
        Text("Payments", style = MaterialTheme.typography.titleLarge)
        Text("Status: ${summary.paymentStatus.name}")
        Text("Paid: ${money(summary.paidAmount)}")
        Text("Remaining: ${money(summary.remainingAmount)}")
        Text("Cash: ${money(summary.cashPaid)}")
        Text("Card: ${money(summary.cardPaid)}")
        PaymentResolutionDetails(summary)
        Text("Sales received (excluding excess): ${money(minOf(summary.paidAmount, summary.totalAmount))}")
        if (summary.approvedShortfall > 0) Text("Net after courier reward: ${money(summary.paidAmount - order.courierReward)}")
        val issueActions = ManagerOperationRules.issueActions(order, summary)
        if ("ACCEPTED" in issueActions) OrderFlowPrimaryButton("Accept short payment", { reason = ""; decision = "ACCEPTED" }, enabled = !vm.busy && !vm.paymentUncertain)
        if ("REQUIRE_FULL" in issueActions) OrderFlowSecondaryButton("Require full payment", { reason = ""; decision = "REQUIRE_FULL" }, enabled = !vm.busy && !vm.paymentUncertain)
        if ("REJECTED" in issueActions) OrderFlowSecondaryButton("Reject delivery completion", { reason = ""; decision = "REJECTED" }, enabled = !vm.busy && !vm.paymentUncertain)
        if ("PICKUP" in issueActions) {
            OrderFlowPrimaryButton("Confirm pickup", { reason = "Customer collected the order"; decision = "PICKUP" }, enabled = !vm.busy && !vm.paymentUncertain)
        }
        if (vm.paymentUncertain) {
            OrderFlowMessage("Previous payment outcome is unknown. Review payment history and refresh before recording another payment.", OrderFlowMessageType.WARNING)
            OrderFlowSecondaryButton("I checked payment history", vm::acknowledgePaymentCheck, enabled = !vm.busy)
        }
        if (ManagerOperationRules.canPay(order, summary)) {
            val allowed = !vm.busy && !vm.paymentUncertain
            OrderFlowTextField(amount, { amount = it }, "Amount (USD)", enabled = allowed, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            FilterRow(PaymentMethod.entries, method, allowed, { it.name }) { methodName = it.name }
            OrderFlowSecondaryButton("Pay remaining amount", { amount = java.math.BigDecimal.valueOf(summary.remainingAmount, 2).toPlainString() }, enabled = allowed)
            OrderFlowPrimaryButton("Record Payment", { confirmPayment = true }, enabled = allowed && ManagerOperationRules.receivedAmount(amount, summary) != null)
        }
        Text("Record money already received. This does not charge a card or collect funds.")
    }
    OrderFlowCard {
        Text("Payment History", style = MaterialTheme.typography.titleLarge)
        if (vm.payments.isEmpty()) Text("No payments")
        vm.payments.forEach { payment ->
            Text("${money(payment.amount)} · ${payment.method.name} · ${dateLabel(payment.createdAt)}")
            Text("Received by: ${payment.receivedByUserId}")
            HorizontalDivider()
        }
    }
    if (ManagerOperationRules.canCancel(order, summary)) OrderFlowSecondaryButton("Cancel Order", { confirmCancel = true }, enabled = !vm.busy)
    if (confirmCancel) ConfirmOperation("Cancel order?", "Only an unpaid available or accepted order can be cancelled. This action cannot be undone.", { confirmCancel = false }) { confirmCancel = false; vm.cancel() }
    if (confirmPayment) ConfirmOperation("Record payment?", "Record ${ManagerOperationRules.receivedAmount(amount, summary)?.let(::money) ?: "—"} by ${method.name} for this order. Confirm only if received. " + if ((ManagerOperationRules.receivedAmount(amount, summary) ?: 0L) > summary.remainingAmount) "The excess will be recorded separately as overpayment." else "", { confirmPayment = false }) { confirmPayment = false; vm.pay(amount, method) }
    decision?.let { action ->
        AlertDialog(onDismissRequest = { decision = null }, title = { Text(action.replace('_',' ')) }, text = {
            Column {
                if (action == "ACCEPTED") Text("Accept ${money(summary.paidAmount)} as final payment and write off ${money(summary.remainingAmount)}. Courier reward remains unchanged.")
                if (action == "PICKUP") Text("Confirm only after the customer has collected the order.")
                OrderFlowTextField(reason, { reason = it }, "Reason", singleLine = false)
            }
        }, dismissButton = { TextButton(onClick = { decision = null }) { Text("Cancel") } }, confirmButton = {
            TextButton(enabled = reason.trim().length in 1..1000 && !vm.busy, onClick = { decision = null; vm.paymentIssue(action, reason) }) { Text("Confirm") }
        })
    }

}
