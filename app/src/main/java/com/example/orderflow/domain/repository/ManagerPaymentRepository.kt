
package com.example.orderflow.domain.repository

import com.example.orderflow.domain.model.*

interface ManagerPaymentRepository {

    suspend fun registerPayment(
        orderId: String,
        amount: Long,
        method: PaymentMethod
    ): ApiResult<RegisteredPayment>

    suspend fun getPayments(
        orderId: String
    ): ApiResult<List<Payment>>

    suspend fun getPaymentSummary(
        orderId: String
    ): ApiResult<PaymentSummary>
}
