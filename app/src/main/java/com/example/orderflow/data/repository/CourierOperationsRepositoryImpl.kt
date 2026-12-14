package com.example.orderflow.data.repository
import com.example.orderflow.data.remote.api.CourierOperationsApi
import com.example.orderflow.data.remote.dto.*
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor
import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.repository.CourierOperationsRepository

class CourierOperationsRepositoryImpl(private val api: CourierOperationsApi, private val executor: AuthorizedApiExecutor): CourierOperationsRepository {
    override suspend fun available(offset: Int) = executor.execute({ api.available(it, 50, offset) }) { rows -> rows.map { it.toDomain() } }
    override suspend fun orders(owner: String, status: OrderStatus?, offset: Int) = executor.execute({ api.orders(it, status?.name, 50, offset) }) { rows ->
        rows.map { it.toDomain().also { o -> require(o.courierId == owner && o.status != OrderStatus.AVAILABLE && (status == null || status == o.status)) } }
    }
    override suspend fun order(owner: String, id: String) = executor.execute({ api.order(it, id) }) { it.toDomain().also { o -> require(o.id == id && o.courierId == owner) } }
    override suspend fun orderAction(id: String, action: CourierOrderAction) = executor.execute({ api.orderAction(it, id, action.path) }) {
        require(it.orderId == id && it.status == action.target.name); requireNotNull(it.message)
    }
    override suspend fun summary(id: String) = executor.execute({ api.summary(it, id) }) { it.toDomain() }
    override suspend fun payments(id: String) = executor.execute({ api.payments(it, id) }) { rows -> rows.map { it.toDomain().also { p -> require(p.orderId == id) } } }
    override suspend fun pay(id: String, owner: String, amount: Long, method: PaymentMethod, allowOverpayment: Boolean) = executor.execute({ api.pay(it, id, CreatePaymentRequestDto(amount, method.name, allowOverpayment)) }) {
        it.toDomain().also { r -> require(r.payment.orderId == id && r.payment.receivedByUserId == owner && r.payment.amount == amount && r.payment.method == method) }
    }
    override suspend fun paymentIssue(id: String, reason: String) = executor.execute({ api.paymentIssue(it, id, PaymentIssueRequestDto("OPEN", reason)) }) { requireNotNull(it.message) }
    override suspend fun wallet(owner: String) = executor.execute({ api.wallet(it) }) { it.toDomain().also { w -> require(w.courierId == owner) } }
    override suspend fun transactions(owner: String, type: TransactionType?, offset: Int) = executor.execute({ api.transactions(it, type?.name, 50, offset) }) { rows ->
        rows.map { it.toDomain().also { t -> require(t.courierId == owner && (type == null || t.type == type)) } }
    }
    override suspend fun withdrawals(owner: String, status: WithdrawalStatus?, offset: Int) = executor.execute({ api.withdrawals(it, status?.name, 50, offset) }) { rows ->
        rows.map { it.toDomain().also { w -> require(w.courierId == owner && (status == null || w.status == status)) } }
    }
    override suspend fun withdrawal(owner: String, id: String) = executor.execute({ api.withdrawal(it, id) }) { it.toDomain().also { w -> require(w.id == id && w.courierId == owner) } }
    override suspend fun createWithdrawal(owner: String, amount: Long, method: WithdrawalMethod, details: String?) = executor.execute({ api.createWithdrawal(it, CourierWithdrawalInputDto(amount, method.name, details)) }) {
        require(requireNotNull(it.availableBalance) >= 0 && requireNotNull(it.reservedBalance) >= amount)
        requireNotNull(it.withdrawal).toDomain().also { w -> require(w.courierId == owner && w.amount == amount && w.method == method && w.status == WithdrawalStatus.PENDING) }
    }
    override suspend fun withdrawalAction(id: String, action: CourierWithdrawalAction, reason: String) = executor.execute({ auth ->
        if (action == CourierWithdrawalAction.CONFIRM) api.confirmWithdrawal(auth, id) else api.withdrawalReasonAction(auth, id, action.path, WithdrawalReasonRequestDto(reason.trim()))
    }) { require(it.withdrawalId == id && it.status == action.target.name); requireNotNull(it.message) }
}
