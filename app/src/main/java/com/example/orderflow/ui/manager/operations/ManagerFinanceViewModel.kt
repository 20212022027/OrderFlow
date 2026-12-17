package com.example.orderflow.ui.manager.operations

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.repository.ManagerFinanceRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job

internal class ManagerFinanceViewModel(private val finance: ManagerFinanceRepository, val managerId: String) : ViewModel() {
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null); private set
    var wallets by mutableStateOf<List<ManagerWallet>>(emptyList()); private set
    var withdrawals by mutableStateOf<List<ManagerWithdrawal>>(emptyList()); private set
    var status by mutableStateOf<WithdrawalStatus?>(null); private set
    var method by mutableStateOf<WithdrawalMethod?>(null); private set
    var offset by mutableIntStateOf(0); private set
    var hasNext by mutableStateOf(false); private set
    var loaded by mutableStateOf(false); private set
    var selectedId by mutableStateOf<String?>(null); private set
    var detail by mutableStateOf<ManagerWithdrawal?>(null); private set
    var courierId by mutableStateOf<String?>(null); private set

    private var pollJob: Job? = null
    private fun run(block: suspend () -> Unit) {
        if (busy) return
        pollJob?.cancel()
        busy = true; error = null; message = null
        viewModelScope.launch { try { block() } finally { busy = false } }
    }
    fun pollWallets(){if(pollJob?.isActive==true||busy||offset!=0)return;pollJob=viewModelScope.launch{try{when(val r=finance.getWallets(limit = 50, offset = offset)){is ApiResult.Success->{wallets=r.data;loaded=true;hasNext=wallets.size==50};is ApiResult.Failure->if(r.statusCode in setOf(401,403)){wallets=emptyList();loaded=false;error=r.message}}}finally{}}}
    fun pollWithdrawals(){if(pollJob?.isActive==true||busy||offset!=0)return;pollJob=viewModelScope.launch{try{
        val id=selectedId
        if(id==null)when(val r=finance.getWithdrawals(status,method,courierId,50,offset)){is ApiResult.Success->{withdrawals=r.data;loaded=true;hasNext=withdrawals.size==50};is ApiResult.Failure->if(r.statusCode in setOf(401,403)){withdrawals=emptyList();loaded=false;error=r.message}}
        else when(val r=finance.getWithdrawal(id)){is ApiResult.Success->detail=r.data;is ApiResult.Failure->if(r.statusCode in setOf(401,403,404)){detail=null;error=r.message}}
    }finally{}}}
    fun loadWallets(newOffset: Int = offset) {
        if (busy) return
        offset = newOffset.coerceAtLeast(0)
        run {
            wallets = emptyList(); loaded = false; hasNext = false
            when (val result = finance.getWallets(limit = 50, offset = offset)) {
                is ApiResult.Success -> { wallets = result.data; hasNext = wallets.size == 50; loaded = true }
                is ApiResult.Failure -> error = result.message
            }
        }
    }
    fun loadWithdrawals(newStatus: WithdrawalStatus? = status, newMethod: WithdrawalMethod? = method,
                        newOffset: Int = offset, newCourier: String? = courierId) {
        if (busy) return
        status = newStatus; method = newMethod; offset = newOffset.coerceAtLeast(0); courierId = newCourier
        selectedId = null; detail = null
        run {
            withdrawals = emptyList(); loaded = false; hasNext = false
            when (val result = finance.getWithdrawals(status, method, courierId, 50, offset)) {
                is ApiResult.Success -> { withdrawals = result.data; hasNext = withdrawals.size == 50; loaded = true }
                is ApiResult.Failure -> error = result.message
            }
        }
    }
    private suspend fun read(id: String) {
        detail = null
        when (val result = finance.getWithdrawal(id)) {
            is ApiResult.Success -> if (result.data.withdrawal.id == id) detail = result.data else error = "Unexpected request response"
            is ApiResult.Failure -> error = result.message
        }
    }
    fun open(id: String) {
        if (busy) return
        selectedId = id
        run { read(id) }
    }
    fun act(action: WithdrawalAction, meeting: WithdrawalMeetingInput? = null, reason: String = "") {
        val request = detail?.withdrawal ?: return
        if (busy || action !in ManagerOperationRules.withdrawalActions(request, managerId)) return
        if (action in setOf(WithdrawalAction.SCHEDULE, WithdrawalAction.RESCHEDULE) &&
            (meeting == null || meeting.scheduledAt <= System.currentTimeMillis())) { error = "Enter a valid future meeting date"; return }
        if (action in setOf(WithdrawalAction.RESCHEDULE, WithdrawalAction.REJECT) && reason.trim().length !in 1..1000) { error = "Reason is required (maximum 1000 characters)"; return }
        run {
            val id = request.id
            val result = when (action) {
                WithdrawalAction.SCHEDULE -> finance.scheduleWithdrawal(id, requireNotNull(meeting))
                WithdrawalAction.RESCHEDULE -> finance.rescheduleWithdrawal(id, requireNotNull(meeting), reason.trim())
                WithdrawalAction.START_CASH -> finance.startCashPayment(id)
                WithdrawalAction.PROCESS_BANK -> finance.processBankWithdrawal(id)
                WithdrawalAction.CONFIRM -> finance.confirmWithdrawal(id)
                WithdrawalAction.REJECT -> finance.rejectWithdrawal(id, reason.trim())
            }
            when (result) {
                is ApiResult.Success -> message = result.data.message
                is ApiResult.Failure -> error = result.message + if (uncertain(result)) ". Outcome unknown. Review the current status before repeating any action." else ""
            }
            val actionError = error
            read(id)
            if (actionError != null) error = listOfNotNull(actionError, error?.takeIf { it != actionError }).joinToString("\n")
        }
    }
}
