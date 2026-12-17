package com.example.orderflow.ui.courier.operations
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.repository.CourierOperationsRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job

internal class CourierFinanceViewModel(private val repo: CourierOperationsRepository, private val owner: String): ViewModel() {
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null); private set
    var wallet by mutableStateOf<Wallet?>(null); private set
    var availableCount by mutableStateOf<Int?>(null); private set
    var transactions by mutableStateOf<List<Transaction>>(emptyList()); private set
    var withdrawals by mutableStateOf<List<WithdrawalRequest>>(emptyList()); private set
    var type by mutableStateOf<TransactionType?>(null); private set
    var status by mutableStateOf<WithdrawalStatus?>(null); private set
    var offset by mutableIntStateOf(0); private set
    var hasNext by mutableStateOf(false); private set
    var loaded by mutableStateOf(false); private set
    var selectedId by mutableStateOf<String?>(null); private set
    var detail by mutableStateOf<WithdrawalRequest?>(null); private set
    var creating by mutableStateOf(false); private set
    var uncertainCreate by mutableStateOf(false); private set
    private var pollJob: Job? = null
    private fun run(block: suspend () -> Unit) {
        if (busy) return
        pollJob?.cancel()
        busy = true; error = null; message = null
        viewModelScope.launch { try { block() } finally { busy = false } }
    }
    private fun <T> take(result: ApiResult<T>): T? = when(result) {
        is ApiResult.Success -> result.data
        is ApiResult.Failure -> { error = result.message; null }
    }
    private suspend fun loadWallet() { wallet = null; wallet = take(repo.wallet(owner)) }
    fun dashboard() = run { loadWallet() }
    fun home() = run { loadWallet(); availableCount = null; availableCount = take(repo.available(0))?.size }
    private fun <T> takePoll(result:ApiResult<T>):T?=when(result){is ApiResult.Success->result.data;is ApiResult.Failure->{if(result.statusCode in setOf(401,403)){wallet=null;transactions=emptyList();withdrawals=emptyList();loaded=false;error=result.message};null}}
    fun pollTransactions(){if(pollJob?.isActive==true||busy||offset!=0)return;pollJob=viewModelScope.launch{try{takePoll(repo.wallet(owner))?.let{wallet=it};takePoll(repo.transactions(owner,type,offset))?.let{transactions=it;loaded=true;hasNext=it.size==50}}finally{}}}
    fun pollWithdrawals(){if(pollJob?.isActive==true||busy||creating||offset!=0)return;pollJob=viewModelScope.launch{try{takePoll(repo.wallet(owner))?.let{wallet=it};val id=selectedId;if(id==null)takePoll(repo.withdrawals(owner,status,offset))?.let{withdrawals=it;loaded=true;hasNext=it.size==50}else when(val r=repo.withdrawal(owner,id)){is ApiResult.Success->detail=r.data;is ApiResult.Failure->if(r.statusCode in setOf(401,403,404)){detail=null;error=r.message}}}finally{}}}
    fun loadTransactions(filter: TransactionType? = type, pageOffset: Int = offset) {
        if (busy) return
        type = filter; offset = pageOffset.coerceAtLeast(0)
        run {
            loadWallet(); transactions = emptyList(); loaded = false; hasNext = false
            take(repo.transactions(owner, type, offset))?.let { transactions = it; loaded = true; hasNext = it.size == 50 }
        }
    }
    private suspend fun list() {
        withdrawals = emptyList(); loaded = false; hasNext = false
        loadWallet()
        take(repo.withdrawals(owner, status, offset))?.let { withdrawals = it; loaded = true; hasNext = it.size == 50 }
    }
    fun loadWithdrawals(filter: WithdrawalStatus? = status, pageOffset: Int = offset) {
        if (busy) return
        creating = false; selectedId = null; detail = null; status = filter; offset = pageOffset.coerceAtLeast(0)
        run { list() }
    }
    fun create() {
        if (busy || uncertainCreate) return
        creating = true; selectedId = null; detail = null
        run { loadWallet() }
    }
    fun acknowledgeCreate() { if (!busy && loaded && wallet != null && status == null && offset == 0) uncertainCreate = false }
    private suspend fun loadDetail(id: String) { detail = null; loadWallet(); detail = take(repo.withdrawal(owner, id)) }
    fun open(id: String) { if (busy) return; creating = false; selectedId = id; run { loadDetail(id) } }
    fun submit(raw: String, method: WithdrawalMethod, details: String) {
        val w = wallet ?: return
        if (busy || !creating || uncertainCreate || !CourierOperationRules.withdrawalValid(raw, w.availableBalance, method, details)) return
        val amount = CourierOperationRules.amount(raw, w.availableBalance) ?: return
        run {
            when(val r = repo.createWithdrawal(owner, amount, method, if (method == WithdrawalMethod.CASH) null else details.trim())) {
                is ApiResult.Success -> { creating = false; selectedId = r.data.id; message = "Withdrawal requested"; loadDetail(r.data.id) }
                is ApiResult.Failure -> {
                    uncertainCreate = CourierOperationRules.uncertain(r)
                    if (uncertainCreate) { creating = false; loaded = false; status = null; offset = 0; withdrawals = emptyList() }
                    error = r.message + ". Refresh wallet and requests before trying again."
                    wallet = null
                }
            }
        }
    }
    fun action(action: CourierWithdrawalAction, reason: String) {
        val w = detail ?: return
        if (busy || action !in CourierOperationRules.withdrawalActions(w) || (action != CourierWithdrawalAction.CONFIRM && !CourierOperationRules.reasonValid(reason))) return
        run {
            when(val r = repo.withdrawalAction(w.id, action, reason)) {
                is ApiResult.Success -> { message = r.data; loadDetail(w.id) }
                is ApiResult.Failure -> { detail = null; wallet = null; error = r.message + ". Refresh request before trying again." }
            }
        }
    }
}
