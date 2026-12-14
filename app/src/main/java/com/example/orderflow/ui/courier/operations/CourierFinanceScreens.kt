package com.example.orderflow.ui.courier.operations

import androidx.activity.compose.BackHandler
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
private fun courierFinanceModel(owner: String, page: String): CourierFinanceViewModel {
    val app = LocalContext.current.applicationContext as OrderFlowApplication
    val factory = remember(app, owner) { OperationsFactory(CourierFinanceViewModel::class.java) { CourierFinanceViewModel(app.container.courierOperationsRepository, owner) } }
    return viewModel(key = "courier-$owner-$page", factory = factory)
}
@Composable
private fun WalletCard(w: Wallet) {
    OrderFlowCard {
        Text("My Wallet · USD", style = MaterialTheme.typography.titleLarge)
        Text("Total earnings: ${money(w.totalEarnings)}"); Text("Total withdrawn: ${money(w.totalWithdrawn)}")
        Text("Balance: ${money(w.balance)}"); Text("Reserved: ${money(w.reservedBalance)}"); Text("Available: ${money(w.availableBalance)}")
    }
}
@Composable
fun CourierDashboardScreen(owner: String, onAvailable: () -> Unit, onOrders: () -> Unit, onWallet: () -> Unit, onWithdrawals: () -> Unit) {
    val vm = courierFinanceModel(owner, "dashboard")
    LaunchedEffect(vm) { vm.home() }
    OperationsColumn {
        Text("Courier Dashboard", style = MaterialTheme.typography.headlineSmall)
        OperationFeedback(vm.busy, vm.error, vm.message)
        vm.wallet?.let { w -> OrderFlowCard {
            Text("Available balance", style = MaterialTheme.typography.titleMedium)
            Text(money(w.availableBalance), style = MaterialTheme.typography.headlineLarge)
            Text("Balance: ${money(w.balance)} · Reserved: ${money(w.reservedBalance)}")
        } }
        OrderFlowCard {
            Text("Available orders", style = MaterialTheme.typography.titleLarge)
            Text(vm.availableCount?.let { if (it >= 50) "50+ orders" else "$it orders" } ?: "—")
            OrderFlowPrimaryButton("Available Orders", onAvailable)
        }
        OrderFlowSecondaryButton("Refresh dashboard", { vm.home() }, enabled = !vm.busy)
    }
}
@Composable
fun CourierWalletScreen(owner: String, onWithdrawals: () -> Unit) {
    val vm = courierFinanceModel(owner, "wallet")
    LaunchedEffect(vm) { vm.loadTransactions() }
    OperationsColumn {
        OperationFeedback(vm.busy, vm.error, vm.message)
        OrderFlowSecondaryButton("Refresh wallet", { vm.loadTransactions() }, enabled = !vm.busy)
        vm.wallet?.let { WalletCard(it) }
        OrderFlowPrimaryButton("My Withdrawals", onWithdrawals)
        Text("Transaction History", style = MaterialTheme.typography.titleLarge)
        FilterRow(listOf<TransactionType?>(null) + TransactionType.entries, vm.type, !vm.busy, { it?.name ?: "ALL" }) { vm.loadTransactions(it, 0) }
        if (vm.loaded && vm.transactions.isEmpty()) OrderFlowEmptyState("No transactions", "No transactions on this page.")
        vm.transactions.forEach { t -> OrderFlowCard {
            Text(t.type.name, style = MaterialTheme.typography.titleMedium); Text(money(t.amount)); Text(t.description)
            t.orderId?.let { Text("Order ID: $it") }; t.withdrawalRequestId?.let { Text("Withdrawal ID: $it") }
            Text(dateLabel(t.createdAt))
        } }
        PageButtons(vm.offset, vm.hasNext, vm.busy) { vm.loadTransactions(pageOffset = it) }
    }
}
@Composable
fun CourierWithdrawalsScreen(owner: String, onBusyChanged: (Boolean) -> Unit = {}) {
    val vm = courierFinanceModel(owner, "withdrawals")
    SideEffect { onBusyChanged(vm.busy) }
    DisposableEffect(vm) { onDispose { onBusyChanged(false) } }
    LaunchedEffect(vm) { if (vm.creating) vm.dashboard() else if (vm.selectedId == null) vm.loadWithdrawals() else vm.selectedId?.let { vm.open(it) } }
    BackHandler(enabled = vm.busy || vm.creating || vm.selectedId != null) { if (!vm.busy) vm.loadWithdrawals(pageOffset = 0) }
    key(vm.creating, vm.selectedId) {
        OperationsColumn {
            OperationFeedback(vm.busy, vm.error, vm.message)
            vm.wallet?.let { WalletCard(it) }
            if (vm.creating || vm.selectedId != null) OrderFlowSecondaryButton("Back to withdrawals", { vm.loadWithdrawals(pageOffset = 0) }, enabled = !vm.busy)
            when {
                vm.creating -> CreateWithdrawalForm(vm)
                vm.selectedId != null -> {
                    OrderFlowSecondaryButton("Refresh request", { vm.selectedId?.let { vm.open(it) } }, enabled = !vm.busy)
                    vm.detail?.let { CourierWithdrawalDetail(vm, it) }
                }
                else -> {
                    OrderFlowSecondaryButton("Refresh withdrawals", { vm.loadWithdrawals() }, enabled = !vm.busy)
                    if (vm.uncertainCreate) {
                        Text("Previous request outcome unknown. Refresh all requests on the first page and check your wallet before continuing.")
                        OrderFlowSecondaryButton("I checked requests and balance", { vm.acknowledgeCreate() }, enabled = !vm.busy && vm.loaded && vm.wallet != null && vm.status == null && vm.offset == 0)
                    }
                    if (!vm.uncertainCreate && (vm.wallet?.availableBalance ?: 0L) > 0L) OrderFlowPrimaryButton("Request withdrawal", { vm.create() }, enabled = !vm.busy)
                    else if (vm.wallet?.availableBalance == 0L) Text("No funds available for withdrawal.")
                    FilterRow(listOf<WithdrawalStatus?>(null) + WithdrawalStatus.entries, vm.status, !vm.busy, { it?.name ?: "ALL" }) { vm.loadWithdrawals(it, 0) }
                    if (vm.loaded && vm.withdrawals.isEmpty()) OrderFlowEmptyState("No withdrawals", "No matching requests on this page.")
                    vm.withdrawals.forEach { w -> OrderFlowCard {
                        Text("${money(w.amount)} · ${w.method.name}", style = MaterialTheme.typography.titleMedium); Text(w.status.name); Text(dateLabel(w.createdAt))
                        OrderFlowSecondaryButton("Withdrawal details", { vm.open(w.id) }, enabled = !vm.busy)
                    } }
                    PageButtons(vm.offset, vm.hasNext, vm.busy) { vm.loadWithdrawals(pageOffset = it) }
                }
            }
        }
    }
}
@Composable
private fun CreateWithdrawalForm(vm: CourierFinanceViewModel) {
    var raw by remember { mutableStateOf("") }
    var method by remember { mutableStateOf(WithdrawalMethod.CASH) }
    var details by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    val available = vm.wallet?.availableBalance ?: 0L
    Text("Request withdrawal", style = MaterialTheme.typography.titleLarge)
    OrderFlowSecondaryButton("Refresh balance", { vm.dashboard() }, enabled = !vm.busy)
    OrderFlowTextField(raw, { raw = it }, "Amount (USD)", enabled = !vm.busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
    FilterRow(WithdrawalMethod.entries, method, !vm.busy, { it.name }) { method = it; details = "" }
    if (method == WithdrawalMethod.BANK_TRANSFER) OrderFlowTextField(details, { details = it }, "Bank transfer details", enabled = !vm.busy, singleLine = false)
    else Text("The manager will schedule a cash meeting.")
    Text("Funds are reserved when the request is created. No automatic bank transfer is made.")
    OrderFlowPrimaryButton("Submit request", { confirm = true }, enabled = !vm.busy && !vm.uncertainCreate && CourierOperationRules.withdrawalValid(raw, available, method, details))
    if (confirm) ConfirmOperation("Request withdrawal", "Reserve ${raw.trim()} USD for ${method.name}?", { confirm = false }) { confirm = false; vm.submit(raw, method, details) }
}
@Composable
private fun CourierWithdrawalDetail(vm: CourierFinanceViewModel, w: WithdrawalRequest) {
    var action by remember(w.id) { mutableStateOf<CourierWithdrawalAction?>(null) }
    var reason by remember(w.id) { mutableStateOf("") }
    OrderFlowCard {
        Text("Withdrawal details", style = MaterialTheme.typography.titleLarge); Text("Request ID: ${w.id}")
        Text("Amount: ${money(w.amount)}"); Text(w.method.name); Text("Status: ${w.status.name}"); Text("Created: ${dateLabel(w.createdAt)}")
        w.transferDetails?.let { Text("Transfer details: $it") }; w.scheduledAt?.let { Text("Meeting: ${dateLabel(it)}") }
        w.meetingLocation?.let { Text("Location: $it") }; if (w.managerNote.isNotBlank()) Text("Manager note: ${w.managerNote}")
        w.rescheduleReason?.let { Text("Reschedule reason: $it") }; w.rejectionReason?.let { Text("Closing reason: $it") }
        Text("Manager confirmed: ${dateLabel(w.managerConfirmedAt)}"); Text("Courier confirmed: ${dateLabel(w.courierConfirmedAt)}"); Text("Completed: ${dateLabel(w.completedAt)}")
        CourierOperationRules.withdrawalActions(w).forEach { a -> OrderFlowPrimaryButton(a.label, { reason = ""; action = a }, enabled = !vm.busy) }
    }
    action?.let { a ->
        AlertDialog(onDismissRequest = { action = null; reason = "" }, title = { Text(a.label) }, text = {
            if (a == CourierWithdrawalAction.CONFIRM) Text("Confirm only after actually receiving ${money(w.amount)}. This completes the withdrawal.")
            else OrderFlowTextField(reason, { reason = it }, "Reason", singleLine = false)
        }, dismissButton = { TextButton(onClick = { action = null; reason = "" }) { Text("Back") } }, confirmButton = {
            TextButton(enabled = a == CourierWithdrawalAction.CONFIRM || CourierOperationRules.reasonValid(reason), onClick = { val value = reason; action = null; reason = ""; vm.action(a, value) }) { Text("Confirm") }
        })
    }
}
