package com.example.orderflow.ui.manager.operations

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.repository.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job

internal enum class OrderPage { LIST, CREATE, DETAILS }

internal class ManagerOrdersViewModel(
    private val orders: ManagerOrderRepository,
    private val productsRepository: ProductRepository,
    private val paymentsRepository: ManagerPaymentRepository
) : ViewModel() {
    var page by mutableStateOf(OrderPage.LIST); private set
    var busy by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var message by mutableStateOf<String?>(null); private set
    var list by mutableStateOf<List<OrderDetails>>(emptyList()); private set
    var filter by mutableStateOf<OrderStatus?>(null); private set
    var offset by mutableIntStateOf(0); private set
    var hasNext by mutableStateOf(false); private set
    var listLoaded by mutableStateOf(false); private set
    var products by mutableStateOf<List<Product>>(emptyList()); private set
    var productsLoaded by mutableStateOf(false); private set
    var order by mutableStateOf<OrderDetails?>(null); private set
    var summary by mutableStateOf<PaymentSummary?>(null); private set
    var payments by mutableStateOf<List<Payment>>(emptyList()); private set
    var selectedId by mutableStateOf<String?>(null); private set
    var createUncertain by mutableStateOf(false); private set
    var paymentUncertain by mutableStateOf(false); private set
    var customerId by mutableStateOf<String?>(null)
    var name by mutableStateOf("")
    var phone by mutableStateOf("")
    var address by mutableStateOf("")
    var notes by mutableStateOf("")
    var reward by mutableStateOf("0.00")
    var schedule by mutableStateOf("")
    var deliveryMethod by mutableStateOf("COURIER_DELIVERY")
    var quantities by mutableStateOf<Map<String, String>>(emptyMap()); private set

    private var pollJob: Job? = null
    private fun launchOperation(block: suspend () -> Unit) {
        if (busy) return
        pollJob?.cancel()
        busy = true; error = null; message = null
        viewModelScope.launch {
            try { block() } finally { busy = false }
        }
    }

    private suspend fun loadList() {
        list = emptyList(); listLoaded = false; hasNext = false
        when (val result = orders.getOrders(filter, 50, offset)) {
            is ApiResult.Success -> { list = result.data; hasNext = list.size == 50; listLoaded = true }
            is ApiResult.Failure -> error = result.message
        }
    }

    fun pollDetails() {
        val id=selectedId?:return
        if(pollJob?.isActive==true||busy||page!=OrderPage.DETAILS)return
        pollJob = viewModelScope.launch {
            try {
                val o=orders.getOrder(id);val s=paymentsRepository.getPaymentSummary(id);val p=paymentsRepository.getPayments(id)
                if(o is ApiResult.Success && s is ApiResult.Success && p is ApiResult.Success && o.data.id==id && o.data.totalAmount==s.data.totalAmount && p.data.all{it.orderId==id}) {
                    order=o.data;summary=s.data;payments=p.data
                } else if (listOf(o,s,p).any { it is ApiResult.Failure && it.statusCode in setOf(401,403,404) }) { order=null;summary=null;payments=emptyList();error="Order is no longer accessible. Refresh before continuing." }
                // On temporary failures keep the last coherent snapshot; the server validates all writes.
            }finally{}
        }
    }
    fun pollList() {
        if (pollJob?.isActive == true || busy || page != OrderPage.LIST || offset != 0) return
        pollJob = viewModelScope.launch {
            try {
                when (val r = orders.getOrders(filter, 50, offset)) {
                    is ApiResult.Success -> { list = r.data; hasNext = list.size == 50; listLoaded = true }
                    is ApiResult.Failure -> { if (r.statusCode in setOf(401,403)) { list=emptyList(); listLoaded=false; error=r.message } }
                }
            } finally {}
        }
    }
    fun load(status: OrderStatus? = filter, newOffset: Int = offset) {
        if (busy) return
        filter = status; offset = newOffset.coerceAtLeast(0); page = OrderPage.LIST
        launchOperation { loadList() }
    }
    fun back() { if (!busy) load(filter, 0) }
    fun refresh() {
        when (page) {
            OrderPage.LIST -> load()
            OrderPage.CREATE -> launchOperation { loadProducts() }
            OrderPage.DETAILS -> selectedId?.let { open(it) }
        }
    }
    private suspend fun loadProducts() {
        productsLoaded = false; products = emptyList()
        when (val result = productsRepository.getProducts(false)) {
            is ApiResult.Success -> { products = result.data.filter { it.isActive }; productsLoaded = true }
            is ApiResult.Failure -> error = result.message
        }
    }
    fun create() {
        if (busy) return
        customerId = null; name = ""; phone = ""; address = ""; notes = ""; reward = "0.00"; schedule = ""; deliveryMethod = "COURIER_DELIVERY"; quantities = emptyMap()
        createUncertain = false; page = OrderPage.CREATE
        launchOperation { loadProducts() }
    }
    fun quantity(id: String, quantity: String?) {
        if (!busy) quantities = if (quantity == null) quantities - id else quantities + (id to quantity)
    }
    fun submit() {
        if (busy || createUncertain || !productsLoaded) return
        val input = ManagerOperationRules.orderInput(name, phone, address, notes, reward, schedule, products, quantities)
        if (input == null) { error = "Check required fields, quantities, courier reward (maximum 20% of total) and optional future delivery date."; return }
        launchOperation {
            when (val result = orders.createOrder(input.copy(deliveryMethod = deliveryMethod, customerId = customerId))) {
                is ApiResult.Success -> {
                    selectedId = result.data.id; page = OrderPage.DETAILS; paymentUncertain = false
                    message = "Order created. Verify the final server prices and totals."
                    loadDetails(result.data.id)
                }
                is ApiResult.Failure -> {
                    createUncertain = uncertain(result)
                    error = result.message + if (createUncertain) ". Outcome unknown. Go back and check Orders before creating again." else ""
                }
            }
        }
    }
    fun open(id: String) {
        if (busy) return
        if (selectedId != id) paymentUncertain = false
        selectedId = id; page = OrderPage.DETAILS
        launchOperation { loadDetails(id) }
    }
    private suspend fun loadDetails(id: String) {
        order = null; summary = null; payments = emptyList()
        when (val result = orders.getOrder(id)) {
            is ApiResult.Success -> if (result.data.id == id) order = result.data else { error = "Unexpected order response"; return }
            is ApiResult.Failure -> { error = result.message; return }
        }
        when (val result = paymentsRepository.getPaymentSummary(id)) {
            is ApiResult.Success -> summary = result.data
            is ApiResult.Failure -> { error = result.message; return }
        }
        when (val result = paymentsRepository.getPayments(id)) {
            is ApiResult.Success -> {
                if (result.data.any { it.orderId != id }) { summary = null; error = "Unexpected payment history"; return }
                payments = result.data
            }
            is ApiResult.Failure -> { summary = null; error = result.message; return }
        }
    }
    fun loadEditProducts() { if(!busy) launchOperation { loadProducts() } }
    fun editItems(original:OrderDetails, items:List<OrderItemInput>, courierReward:Long) {
        if(busy||order?.id!=original.id||original.status !in setOf(OrderStatus.AVAILABLE,OrderStatus.ACCEPTED))return
        launchOperation {
            val result=orders.editItems(original,items,courierReward)
            val problem=(result as? ApiResult.Failure)?.message
            loadDetails(original.id)
            if(problem!=null)error=problem+". Review the current order before trying again."
            else message=if(original.status==OrderStatus.ACCEPTED) "Order updated. Courier assignment released." else "Order updated."
        }
    }
    fun acknowledgePaymentCheck() { if (!busy && order != null && summary != null) paymentUncertain = false }
    fun cancel() {
        val o = order ?: return; val s = summary ?: return
        if (busy || !ManagerOperationRules.canCancel(o, s)) return
        launchOperation {
            when (val result = orders.cancelOrder(o.id)) {
                is ApiResult.Success -> message = "Order cancelled"
                is ApiResult.Failure -> error = result.message + if (uncertain(result)) ". Outcome unknown; check current order status." else ""
            }
            val actionError = error
            loadDetails(o.id)
            if (actionError != null) error = listOfNotNull(actionError, error?.takeIf { it != actionError }).joinToString("\n")
        }
    }
    fun paymentIssue(action: String, reason: String) {
        val o = order ?: return; val s = summary ?: return
        if (busy || paymentUncertain || reason.trim().length !in 1..1000) return
        if (action !in ManagerOperationRules.issueActions(o, s)) return
        launchOperation {
            when(val r = paymentsRepository.paymentIssue(o.id, action, reason.trim())) {
                is ApiResult.Success -> message = r.data
                is ApiResult.Failure -> error = r.message + ". Refresh and verify the outcome."
            }
            val previousError = error; loadDetails(o.id); if (previousError != null) error = previousError
        }
    }
    fun pay(raw: String, method: PaymentMethod) {
        val o = order ?: return; val s = summary ?: return
        if (busy || paymentUncertain || !ManagerOperationRules.canPay(o, s)) return
        val amount = ManagerOperationRules.receivedAmount(raw, s)
        if (amount == null) { error = "Enter a valid positive USD amount."; return }
        launchOperation {
            when (val result = paymentsRepository.registerPayment(o.id, amount, method, amount > s.remainingAmount)) {
                is ApiResult.Success -> message = "Payment recorded"
                is ApiResult.Failure -> {
                    paymentUncertain = uncertain(result)
                    error = result.message + if (paymentUncertain) ". Outcome unknown. Review payment history before another payment." else ""
                }
            }
            val actionError = error
            loadDetails(o.id)
            if (actionError != null) error = listOfNotNull(actionError, error?.takeIf { it != actionError }).joinToString("\n")
        }
    }
}

internal fun uncertain(failure: ApiResult.Failure): Boolean =
    failure.statusCode == null || failure.statusCode !in setOf(400, 401, 403, 404, 409, 422, 429)
