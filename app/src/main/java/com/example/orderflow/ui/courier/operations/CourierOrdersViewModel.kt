package com.example.orderflow.ui.courier.operations
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.repository.CourierOperationsRepository
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import com.example.orderflow.ui.manager.operations.ManagerOperationRules
import com.example.orderflow.ui.manager.operations.blocksCompletion

internal class CourierOrdersViewModel(private val repo: CourierOperationsRepository, private val owner: String, val availablePage: Boolean): ViewModel() {
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null); private set
    var available by mutableStateOf<List<AvailableOrder>>(emptyList()); private set
    var orders by mutableStateOf<List<OrderDetails>>(emptyList()); private set
    var filter by mutableStateOf<OrderStatus?>(null); private set
    var offset by mutableIntStateOf(0); private set
    var hasNext by mutableStateOf(false); private set
    var loaded by mutableStateOf(false); private set
    var selectedId by mutableStateOf<String?>(null); private set
    var detail by mutableStateOf<OrderDetails?>(null); private set
    var summary by mutableStateOf<PaymentSummary?>(null); private set
    var payments by mutableStateOf<List<Payment>>(emptyList()); private set
    var uncertainPayment by mutableStateOf(false); private set
    private var reviewLoaded = false
    private val uncertainIds = mutableSetOf<String>()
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
    private suspend fun list() {
        available = emptyList(); orders = emptyList(); loaded = false; hasNext = false
        if (availablePage) take(repo.available(offset))?.let { available = it; hasNext = it.size == 50; loaded = true }
        else take(repo.orders(owner, filter, offset))?.let { orders = it; hasNext = it.size == 50; loaded = true }
    }
    fun pollDetails() {
        val id=selectedId?:return
        if(pollJob?.isActive==true||busy||availablePage)return
        pollJob = viewModelScope.launch {
            try {
                when(val r=repo.order(owner,id)){
                    is ApiResult.Success->{
                        if(r.data.status==OrderStatus.CANCELLED){detail=r.data;summary=null;payments=emptyList();reviewLoaded=false}
                        else { val s=repo.summary(id);val p=repo.payments(id)
                            if(s is ApiResult.Success && p is ApiResult.Success && s.data.totalAmount==r.data.totalAmount && p.data.all{it.orderId==id}){detail=r.data;summary=s.data;payments=p.data;reviewLoaded=true}
                            else if(listOf(s,p).any{it is ApiResult.Failure&&it.statusCode in setOf(401,403,404)}){detail=null;summary=null;payments=emptyList();reviewLoaded=false}
                        }
                    }
                    is ApiResult.Failure->if(r.statusCode in setOf(401,403,404)){detail=null;summary=null;payments=emptyList();error=r.message;reviewLoaded=false;if(r.statusCode==404||r.statusCode==403){selectedId=null;pollListAfterRelease()}}
                }
            }finally{}
        }
    }
    private suspend fun pollListAfterRelease(){
        if(availablePage){when(val r=repo.available(offset)){is ApiResult.Success->{available=r.data;hasNext=r.data.size==50;loaded=true};is ApiResult.Failure->Unit}}
        else {when(val r=repo.orders(owner,filter,offset)){is ApiResult.Success->{orders=r.data;hasNext=r.data.size==50;loaded=true};is ApiResult.Failure->Unit}}
    }
    fun pollList() {
        if (pollJob?.isActive == true || busy || selectedId != null || offset != 0) return
        pollJob = viewModelScope.launch {
            try {
                if (availablePage) when(val r=repo.available(offset)){is ApiResult.Success->{available=r.data;hasNext=r.data.size==50;loaded=true};is ApiResult.Failure->if(r.statusCode in setOf(401,403)){available=emptyList();loaded=false;error=r.message}}
                else when(val r=repo.orders(owner,filter,offset)){is ApiResult.Success->{orders=r.data;hasNext=r.data.size==50;loaded=true};is ApiResult.Failure->if(r.statusCode in setOf(401,403)){orders=emptyList();loaded=false;error=r.message}}
            } finally {}
        }
    }
    fun load(status: OrderStatus? = filter, pageOffset: Int = offset) {
        if (busy) return
        selectedId = null; detail = null; summary = null; payments = emptyList(); filter = status; offset = pageOffset.coerceAtLeast(0)
        run { list() }
    }
    private suspend fun loadDetail(id: String) {
        detail = null; summary = null; payments = emptyList(); reviewLoaded = false
        detail = take(repo.order(owner, id)) ?: return
        if (detail?.status == OrderStatus.CANCELLED) return
        val s = take(repo.summary(id))
        val p = take(repo.payments(id))
        if (s != null && p != null) { summary = s; payments = p; reviewLoaded = true }
    }
    fun open(id: String) {
        if (busy || availablePage) return
        uncertainPayment = id in uncertainIds
        selectedId = id
        run { loadDetail(id) }
    }
    fun accept(id: String) {
        if (busy || !availablePage || available.none { it.id == id }) return
        run {
            when(val r = repo.orderAction(id, CourierOrderAction.ACCEPT)) {
                is ApiResult.Success -> message = "Order accepted. Open My Orders."
                is ApiResult.Failure -> error = r.message + ". Refresh and check My Orders before trying again."
            }
            val actionError = error; list(); if (error == null) error = actionError
        }
    }
    fun action(action: CourierOrderAction) {
        val o = detail ?: return
        if (busy || action !in CourierOperationRules.visibleOrderActions(o.status, summary, uncertainPayment)) return
        run {
            when(val r = repo.orderAction(o.id, action)) {
                is ApiResult.Success -> {
                    message = r.data
                    if (action == CourierOrderAction.RELEASE) { selectedId = null; detail = null; summary = null; payments = emptyList(); list() }
                    else loadDetail(o.id)
                }
                is ApiResult.Failure -> {
                    detail = null; summary = null; payments = emptyList()
                    error = r.message + ". Refresh the order before taking another action."
                }
            }
        }
    }
    fun pay(raw: String, method: PaymentMethod) {
        val o = detail ?: return; val s = summary ?: return
        val amount = ManagerOperationRules.receivedAmount(raw, s) ?: return
        if (busy || uncertainPayment || !CourierOperationRules.canPay(o.status, s.remainingAmount)) return
        run {
            when(val r = repo.pay(o.id, owner, amount, method, amount > s.remainingAmount)) {
                is ApiResult.Success -> { message = "Payment recorded"; loadDetail(o.id) }
                is ApiResult.Failure -> {
                    uncertainPayment = CourierOperationRules.uncertain(r); if (uncertainPayment) uncertainIds.add(o.id); reviewLoaded = false
                    summary = null; payments = emptyList()
                    error = r.message + ". Refresh and check payment history before recording another payment."
                }
            }
        }
    }
    fun reportIssue(reason: String) {
        val o = detail ?: return; val s = summary ?: return
        if (busy || uncertainPayment || reason.trim().length !in 1..1000 || s.remainingAmount <= 0 || s.paymentIssueStatus == "OPEN" || !CourierOperationRules.canPay(o.status,s.remainingAmount)) return
        run {
            when(val r = repo.paymentIssue(o.id, reason.trim())) {
                is ApiResult.Success -> message = "Payment issue reported"
                is ApiResult.Failure -> error = r.message + ". Refresh and verify the outcome."
            }
            val previousError = error; loadDetail(o.id); if (previousError != null) error = previousError
        }
    }
    fun acknowledgePayment() { if (!busy && reviewLoaded) { selectedId?.let { uncertainIds.remove(it) }; uncertainPayment = false } }
}
