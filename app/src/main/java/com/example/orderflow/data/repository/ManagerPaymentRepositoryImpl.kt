
package com.example.orderflow.data.repository

import com.example.orderflow.data.remote.api.ManagerPaymentApi
import com.example.orderflow.data.remote.dto.CreatePaymentRequestDto
import com.example.orderflow.data.remote.dto.PaymentIssueRequestDto
import com.example.orderflow.data.remote.dto.toDomain
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor
import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.repository.ManagerPaymentRepository

class ManagerPaymentRepositoryImpl(
    private val paymentApi: ManagerPaymentApi,
    private val apiExecutor: AuthorizedApiExecutor
) : ManagerPaymentRepository {

    override suspend fun registerPayment(
        orderId: String,
        amount: Long,
        method: PaymentMethod,
        allowOverpayment: Boolean
    ): ApiResult<RegisteredPayment> {

        return apiExecutor.execute(
            request = { authorization ->

                paymentApi.registerPayment(
                    authorization = authorization,
                    orderId = orderId,
                    request = CreatePaymentRequestDto(
                        amount = amount,
                        method = method.name,
                        allowOverpayment = allowOverpayment
                    )
                )
            },

            transform = { response ->

                val result = response.toDomain()

                require(result.payment.orderId == orderId)
                require(result.payment.amount == amount)
                require(result.payment.method == method)

                result
            }
        )
    }

    override suspend fun paymentIssue(orderId: String, action: String, reason: String): ApiResult<String> =
        apiExecutor.execute({ paymentApi.paymentIssue(it, orderId, PaymentIssueRequestDto(action, reason)) }) { requireNotNull(it.message) }

    override suspend fun getPayments(
        orderId: String
    ): ApiResult<List<Payment>> {

        return apiExecutor.execute(
            request = { authorization ->

                paymentApi.getPayments(
                    authorization = authorization,
                    orderId = orderId
                )
            },

            transform = { payments ->

                payments.map {
                    it.toDomain().also { payment ->
                        require(payment.orderId == orderId)
                    }
                }
            }
        )
    }

    override suspend fun getPaymentSummary(
        orderId: String
    ): ApiResult<PaymentSummary> {

        return apiExecutor.execute(
            request = { authorization ->

                paymentApi.getPaymentSummary(
                    authorization = authorization,
                    orderId = orderId
                )
            },

            transform = { it.toDomain() }
        )
    }
}
