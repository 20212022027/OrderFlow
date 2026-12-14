package com.example.orderflow.domain.repository
import com.example.orderflow.domain.model.*

interface CourierOperationsRepository {
    suspend fun available(offset: Int): ApiResult<List<AvailableOrder>>
    suspend fun orders(owner: String, status: OrderStatus?, offset: Int): ApiResult<List<OrderDetails>>
    suspend fun order(owner: String, id: String): ApiResult<OrderDetails>
    suspend fun orderAction(id: String, action: CourierOrderAction): ApiResult<String>
    suspend fun summary(id: String): ApiResult<PaymentSummary>
    suspend fun payments(id: String): ApiResult<List<Payment>>
    suspend fun pay(id: String, owner: String, amount: Long, method: PaymentMethod, allowOverpayment: Boolean = false): ApiResult<RegisteredPayment>
    suspend fun paymentIssue(id: String, reason: String): ApiResult<String>
    suspend fun wallet(owner: String): ApiResult<Wallet>
    suspend fun transactions(owner: String, type: TransactionType?, offset: Int): ApiResult<List<Transaction>>
    suspend fun withdrawals(owner: String, status: WithdrawalStatus?, offset: Int): ApiResult<List<WithdrawalRequest>>
    suspend fun withdrawal(owner: String, id: String): ApiResult<WithdrawalRequest>
    suspend fun createWithdrawal(owner: String, amount: Long, method: WithdrawalMethod, details: String?): ApiResult<WithdrawalRequest>
    suspend fun withdrawalAction(id: String, action: CourierWithdrawalAction, reason: String): ApiResult<String>
}
