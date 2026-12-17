package com.example.orderflow.ui.manager.operations

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import com.example.orderflow.ui.navigation.AppDestination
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
    com.example.orderflow.ui.navigation.ReportDetail(vm.page != OrderPage.LIST)
    SideEffect { onBusyChanged(vm.busy) }
    DisposableEffect(vm) { onDispose { onBusyChanged(false) } }
    LaunchedEffect(vm, initialOrderId, vm.busy) {
        if (!vm.busy && initialOrderId != null) { vm.open(initialOrderId); onInitialOrderConsumed() }
        else if (initialOrderId == null && !vm.busy && vm.page == OrderPage.LIST && !vm.listLoaded && vm.error == null) vm.load()
    }
    ForegroundRefresh(3_000, vm.page == OrderPage.LIST, vm::pollList)
    ForegroundRefresh(5_000, vm.page == OrderPage.DETAILS && (vm.order == null || vm.summary == null), vm::pollDetails)
    BackHandler(enabled = vm.page != OrderPage.LIST || vm.busy) { if (!vm.busy) vm.back() }
    key(vm.page, vm.selectedId) {
        OperationsColumn {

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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconTile(AppDestination.MANAGER_ORDERS.icon)
                Column(Modifier.weight(1f)) {
                    Text(order.orderNumber, style = MaterialTheme.typography.titleMedium)
                    Text(order.customerName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            OrderStatusChip(order.status.name)
            Text(order.customerPhone, style = MaterialTheme.typography.bodySmall)
            Text(order.deliveryAddress, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ValueLine("Total", money(order.totalAmount))
            ValueLine("Courier reward", money(order.courierReward))
            Text(dateLabel(order.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        DeliveryDatePicker(vm.schedule, editable) { vm.schedule = it }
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
                QuantityStepper(q, editable) { vm.quantity(product.id, it) }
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
        if (vm.deliveryMethod == "COURIER_DELIVERY") RewardLimitHint(total, reward)
        Text("Estimated order total: ${total?.let(::money) ?: "—"}")
        Text("Courier reward: ${reward?.let(::money) ?: "—"}")
        Text("Estimated manager revenue: ${if (total != null && reward != null && reward <= total) money(total - reward) else "—"}")
        Text("Reward is deducted from the order total, not added to the customer price. Final prices are confirmed by the server.")
        OrderFlowPrimaryButton("Create Order", { confirm = true }, enabled = editable && vm.productsLoaded && total != null && reward != null && ManagerOperationRules.validReward(total, reward))
    }
    if (confirm) ConfirmOperation("Create order?", "Verify customer data, products and estimated total. Delivery availability depends on the selected delivery method.", { confirm = false }) { confirm = false; vm.submit() }
}

@Composable
private fun OrderDetailsContent(vm: ManagerOrdersViewModel) {
    val order = vm.order
    OrderFlowSecondaryButton("Refresh order", vm::refresh, enabled = !vm.busy)
    if (order == null) return
    OrderHeaderCard(order, manager = true)
    OrderAddressCard(order, enabled = !vm.busy)
    OrderDeliveryCard(order, manager = true)
    OrderItemsCard(order)
    var editing by remember(order.id) { mutableStateOf(false) }
    if (order.status in setOf(OrderStatus.AVAILABLE,OrderStatus.ACCEPTED)) {
        OrderFlowSecondaryButton("Edit order", { editing=true;vm.loadEditProducts() },enabled=!vm.busy)
    }
    if(editing) EditItemsDialog(order,vm.products,vm.productsLoaded,vm.busy,{editing=false}){items,reward->editing=false;vm.editItems(order,items,reward)}
    val summary = vm.summary ?: return
    var amount by rememberSaveable(order.id) { mutableStateOf("") }
    var methodName by rememberSaveable(order.id) { mutableStateOf(PaymentMethod.CASH.name) }
    val method = PaymentMethod.valueOf(methodName)
    var confirmPayment by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
    var decision by remember(order.id) { mutableStateOf<String?>(null) }
    var reason by remember(order.id) { mutableStateOf("") }
    ForegroundRefresh(5_000, !editing && !confirmPayment && !confirmCancel && decision == null, vm::pollDetails)
    LaunchedEffect(vm.message) { if (vm.message == "Payment recorded") amount = "" }
    OrderFlowCard {
        Text("Payments", style = MaterialTheme.typography.titleLarge)
        ValueLine("Status", summary.paymentStatus.name.replace('_', ' '))
        ValueLine("Paid", money(summary.paidAmount))
        ValueLine("Remaining", money(summary.remainingAmount), MaterialTheme.colorScheme.primary)
        HorizontalDivider()
        ValueLine("Cash", money(summary.cashPaid))
        ValueLine("Card", money(summary.cardPaid))
        PaymentResolutionDetails(summary)
        ValueLine("Sales received (excluding excess)", money(minOf(summary.paidAmount, summary.totalAmount)))
        if (summary.approvedShortfall > 0) ValueLine("Net after courier reward", money(summary.paidAmount - order.courierReward))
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
            ValueLine(payment.method.name, money(payment.amount))
            Text(dateLabel(payment.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Payment: ${readableId(payment.id)} · Received by: ${readableId(payment.receivedByUserId)}", style = MaterialTheme.typography.bodySmall)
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

@Composable private fun EditItemsDialog(order:OrderDetails, products:List<Product>, loaded:Boolean, busy:Boolean, close:()->Unit, save:(List<OrderItemInput>,Long)->Unit) {
    var quantities by remember(order.id){mutableStateOf(order.items.associate{it.productId to it.quantity.toString()})}
    val previous=order.items.associateBy{it.productId}
    val ids=(previous.keys+products.map{it.id}).distinct()
    var rewardText by remember(order.id){mutableStateOf(java.math.BigDecimal.valueOf(order.courierReward,2).toPlainString())}
    val reward=if(order.deliveryMethod=="SELF_PICKUP") 0L else ManagerOperationRules.cents(rewardText)
    val total=runCatching {
        require(quantities.size in 1..100)
        quantities.entries.fold(0L){sum,(id,raw)->
            val quantity=raw.toInt();require(quantity in 1..10000)
            val price=previous[id]?.unitPrice?:products.first{it.id==id}.price
            Math.addExact(sum,Math.multiplyExact(price,quantity.toLong()))
        }
    }.getOrNull()
    val valid=total!=null&&reward!=null&&ManagerOperationRules.validReward(total,reward)&&(quantities!=order.items.associate{it.productId to it.quantity.toString()}||reward!=order.courierReward)
    AlertDialog(onDismissRequest={if(!busy)close()},title={Text("Edit order")},text={
        Column(Modifier.heightIn(max=440.dp).verticalScroll(androidx.compose.foundation.rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Text("If a courier has accepted this order, saving releases the assignment. The server checks payments and the current delivery status.")
            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
            if(order.deliveryMethod=="COURIER_DELIVERY") OrderFlowTextField(rewardText,{rewardText=it},"Courier Reward (USD)",enabled=!busy,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
            else Text("Self pickup: no courier reward.")
            if (order.deliveryMethod == "COURIER_DELIVERY") RewardLimitHint(total, reward)
            Text("Order total: ${total?.let(::money) ?: "—"}")
            Text("Estimated manager revenue: ${if(total!=null&&reward!=null&&reward<=total) money(total-reward) else "—"}")
            ids.forEach{id->val old=previous[id];val p=products.firstOrNull{it.id==id};val q=quantities[id]
                Text(old?.productName?:p?.name.orEmpty());Text(money(old?.unitPrice?:p?.price?:0))
                if(q==null)OrderFlowSecondaryButton("Add product",{quantities=quantities+(id to "1")},enabled=!busy&&p!=null)
                else{QuantityStepper(q,!busy){quantities=quantities+(id to it)};OrderFlowSecondaryButton("Remove product",{quantities=quantities-id},enabled=!busy)}
            }
        }
    },confirmButton={TextButton(enabled=!busy&&loaded&&valid,onClick={save(quantities.map{(id,q)->OrderItemInput(id,q.toInt())},requireNotNull(reward))}){Text("Save changes")}},dismissButton={TextButton(enabled=!busy,onClick=close){Text("Cancel")}})
}

@Composable
private fun RewardLimitHint(total: Long?, reward: Long?) {
    val max = total?.let(ManagerOperationRules::maxReward)
    val invalid = total != null && reward != null && !ManagerOperationRules.validReward(total, reward)
    Text("Maximum courier reward: ${ManagerOperationRules.MAX_REWARD_PERCENT}%${max?.let { " (${money(it)})" } ?: ""}",
        style = MaterialTheme.typography.bodySmall,
        color = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    if (invalid) Text("Reduce the courier reward to continue.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}
