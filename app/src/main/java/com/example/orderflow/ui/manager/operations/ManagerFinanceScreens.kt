package com.example.orderflow.ui.manager.operations

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.orderflow.OrderFlowApplication
import com.example.orderflow.domain.model.*
import com.example.orderflow.ui.components.*
import com.example.orderflow.ui.theme.OrderFlowSpacing

@Composable
private fun financeModel(managerId: String, key: String): ManagerFinanceViewModel {
    val app = LocalContext.current.applicationContext as OrderFlowApplication
    val factory = remember(app, managerId) { OperationsFactory(ManagerFinanceViewModel::class.java) {
        ManagerFinanceViewModel(app.container.managerFinanceRepository, managerId)
    } }
    return viewModel(key = key, factory = factory)
}

@Composable
fun ManagerWalletsScreen(managerId: String, onBusyChanged: (Boolean) -> Unit = {}) {
    val vm = financeModel(managerId, "manager-wallets")
    var selectedCourier by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = selectedCourier
    if (selected != null) {
        ManagerWithdrawalsScreen(managerId, selected, onBackToWallets = { selectedCourier = null; vm.loadWallets() }, onBusyChanged = onBusyChanged)
        return
    }
    SideEffect { onBusyChanged(vm.busy) }
    DisposableEffect(vm) { onDispose { onBusyChanged(false) } }
    BackHandler(enabled = vm.busy) {}
    var search by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(vm) { vm.loadWallets() }
    OperationsColumn {
        Text("Courier Wallets", style = MaterialTheme.typography.headlineSmall)
        OrderFlowSecondaryButton("Refresh wallets", { vm.loadWallets() }, enabled = !vm.busy)
        OperationFeedback(vm.busy, vm.error, vm.message)
        OrderFlowTextField(search, { search = it }, "Search current page")
        val filtered = vm.wallets.filter { it.courierName.contains(search.trim(), true) || it.wallet.courierId.contains(search.trim(), true) }
        if (vm.loaded && filtered.isEmpty()) OrderFlowEmptyState("No wallets", "No matching wallets on this page.")
        filtered.forEach { item ->
            OrderFlowCard {
                Text(item.courierName, style = MaterialTheme.typography.titleLarge)
                Text("Courier ID: ${item.wallet.courierId}")
                Text("Total earnings: ${money(item.wallet.totalEarnings)}")
                Text("Total withdrawn: ${money(item.wallet.totalWithdrawn)}")
                Text("Balance: ${money(item.wallet.balance)}")
                Text("Reserved: ${money(item.wallet.reservedBalance)}")
                Text("Available: ${money(item.wallet.availableBalance)}")
                OrderFlowSecondaryButton("View withdrawals", { selectedCourier = item.wallet.courierId }, enabled = !vm.busy)
            }
        }
        PageButtons(vm.offset, vm.hasNext, vm.busy) { vm.loadWallets(it) }
    }
}

@Composable
fun ManagerWithdrawalsScreen(managerId: String, initialCourierId: String? = null, onBackToWallets: (() -> Unit)? = null, onBusyChanged: (Boolean) -> Unit = {}) {
    val vm = financeModel(managerId, "manager-withdrawals-${initialCourierId ?: "all"}")
    SideEffect { onBusyChanged(vm.busy) }
    DisposableEffect(vm) { onDispose { onBusyChanged(false) } }
    LaunchedEffect(vm) { if (vm.selectedId == null) vm.loadWithdrawals(newCourier = initialCourierId) }
    BackHandler(enabled = vm.selectedId != null || onBackToWallets != null || vm.busy) {
        if (!vm.busy) {
            if (vm.selectedId != null) vm.loadWithdrawals()
            else onBackToWallets?.invoke()
        }
    }
    key(vm.selectedId) {
        OperationsColumn {
            if (vm.selectedId != null) OrderFlowSecondaryButton("Back to withdrawals", { vm.loadWithdrawals() }, enabled = !vm.busy)
            else if (onBackToWallets != null) OrderFlowSecondaryButton("Back to wallets", onBackToWallets, enabled = !vm.busy)
            OperationFeedback(vm.busy, vm.error, vm.message)
            val id = vm.selectedId
            if (id == null) WithdrawalList(vm) else {
                OrderFlowSecondaryButton("Refresh request", { vm.open(id) }, enabled = !vm.busy)
                vm.detail?.let { WithdrawalDetailsContent(vm, it) }
            }
        }
    }
}

@Composable
private fun WithdrawalList(vm: ManagerFinanceViewModel) {
    var search by rememberSaveable { mutableStateOf("") }
    Text("Withdrawal Requests", style = MaterialTheme.typography.headlineSmall)
    vm.courierId?.let { Text("Courier ID: $it") }
    OrderFlowSecondaryButton("Refresh withdrawals", { vm.loadWithdrawals() }, enabled = !vm.busy)
    FilterRow(listOf<WithdrawalStatus?>(null) + WithdrawalStatus.entries, vm.status, !vm.busy, { it?.name ?: "ALL STATUSES" }) { vm.loadWithdrawals(newStatus = it, newOffset = 0) }
    FilterRow(listOf<WithdrawalMethod?>(null) + WithdrawalMethod.entries, vm.method, !vm.busy, { it?.name ?: "ALL METHODS" }) { vm.loadWithdrawals(newMethod = it, newOffset = 0) }
    OrderFlowTextField(search, { search = it }, "Search current page")
    val filtered = vm.withdrawals.filter { it.courierName.contains(search.trim(), true) || it.withdrawal.id.contains(search.trim(), true) }
    if (vm.loaded && filtered.isEmpty()) OrderFlowEmptyState("No withdrawals", "No matching requests on this page.")
    filtered.forEach { item ->
        OrderFlowCard {
            Text(item.courierName, style = MaterialTheme.typography.titleLarge)
            Text("${money(item.withdrawal.amount)} · ${item.withdrawal.method.name}")
            OrderStatusChip(item.withdrawal.status.name)
            Text(dateLabel(item.withdrawal.createdAt))
            OrderFlowSecondaryButton("Withdrawal details", { vm.open(item.withdrawal.id) }, enabled = !vm.busy)
        }
    }
    PageButtons(vm.offset, vm.hasNext, vm.busy) { vm.loadWithdrawals(newOffset = it) }
}

@Composable
private fun WithdrawalDetailsContent(vm: ManagerFinanceViewModel, item: ManagerWithdrawal) {
    val w = item.withdrawal
    var action by remember(w.id, w.status) { mutableStateOf<WithdrawalAction?>(null) }
    var showTransferDetails by remember(w.id) { mutableStateOf(false) }
    OrderFlowCard {
        Text(item.courierName, style = MaterialTheme.typography.titleLarge)
        Text("Request ID: ${w.id}")
        Text("Amount: ${money(w.amount)}")
        Text("Method: ${w.method.name}")
        OrderStatusChip(w.status.name)
        Text("Created: ${dateLabel(w.createdAt)}")
        Text("Scheduled: ${dateLabel(w.scheduledAt)}")
        Text("Meeting location: ${w.meetingLocation ?: "—"}")
        Text("Manager note: ${w.managerNote.ifBlank { "—" }}")
        Text("Reschedule reason: ${w.rescheduleReason ?: "—"}")
        Text("Rejection reason: ${w.rejectionReason ?: "—"}")
        Text("Manager confirmed: ${dateLabel(w.managerConfirmedAt)}")
        Text("Courier confirmed: ${dateLabel(w.courierConfirmedAt)}")
        Text("Completed: ${dateLabel(w.completedAt)}")
        if (w.method == WithdrawalMethod.BANK_TRANSFER && !w.transferDetails.isNullOrBlank()) {
            OrderFlowSecondaryButton(if (showTransferDetails) "Hide transfer details" else "Show transfer details", { showTransferDetails = !showTransferDetails })
            if (showTransferDetails) Text(w.transferDetails ?: "Not provided")
        }
    }
    val actions = ManagerOperationRules.withdrawalActions(w, vm.managerId)
    if (w.status == WithdrawalStatus.AWAITING_CONFIRMATION) Text("Waiting for the courier to confirm receipt.")
    if (actions.isNotEmpty()) OrderFlowCard {
        Text("Actions", style = MaterialTheme.typography.titleLarge)
        actions.forEach { option -> OrderFlowSecondaryButton(option.label, { action = option }, enabled = !vm.busy) }
        Text("Payments are handled outside the app. Confirm only after money has actually been sent or handed over.")
    }
    action?.let { selected ->
        WithdrawalActionDialog(w, selected, { action = null }) { meeting, reason ->
            action = null; vm.act(selected, meeting, reason)
        }
    }
}

@Composable
private fun WithdrawalActionDialog(w: WithdrawalRequest, action: WithdrawalAction, dismiss: () -> Unit,
                                   submit: (WithdrawalMeetingInput?, String) -> Unit) {
    val requiresMeeting = action in setOf(WithdrawalAction.SCHEDULE, WithdrawalAction.RESCHEDULE)
    val requiresReason = action in setOf(WithdrawalAction.RESCHEDULE, WithdrawalAction.REJECT)
    var date by remember { mutableStateOf(w.scheduledAt?.let { java.time.Instant.ofEpochMilli(it).atOffset(java.time.ZoneOffset.UTC).toString() } ?: futureExample()) }
    var location by remember { mutableStateOf(w.meetingLocation.orEmpty()) }
    var note by remember { mutableStateOf(w.managerNote) }
    var reason by remember { mutableStateOf("") }
    val meeting = if (requiresMeeting) ManagerOperationRules.meeting(date, location, note) else null
    AlertDialog(onDismissRequest = dismiss, title = { Text(action.label) },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(OrderFlowSpacing.Small)) {
                Text("${money(w.amount)} · ${w.method.name}")
                if (requiresMeeting) {
                    OrderFlowTextField(date, { date = it }, "Future date (ISO with offset)")
                    Text("Example: ${futureExample()}")
                    FutureDatePicker(date) { date = it }
                    OrderFlowSecondaryButton("Set tomorrow", { date = futureExample() })
                    OrderFlowTextField(location, { location = it }, "Meeting location (optional)")
                    OrderFlowTextField(note, { note = it }, "Manager note (optional)", singleLine = false)
                }
                if (requiresReason) OrderFlowTextField(reason, { reason = it }, "Reason", singleLine = false)
                if (action == WithdrawalAction.CONFIRM) Text("Confirm only if you have already paid the courier. The courier must still confirm receipt.")
                if (action == WithdrawalAction.PROCESS_BANK) Text("This records processing status. It does not initiate a bank transfer.")
                if (action == WithdrawalAction.REJECT) Text("This rejects the request and releases the reserved funds according to server rules.")
            }
        }, dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
        confirmButton = { TextButton(onClick = { submit(meeting, reason) }, enabled = (!requiresMeeting || meeting != null) && (!requiresReason || reason.trim().length in 1..1000)) { Text("Confirm") } })
}
