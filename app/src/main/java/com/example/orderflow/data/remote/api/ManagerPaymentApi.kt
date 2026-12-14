
package com.example.orderflow.data.remote.api

import com.example.orderflow.data.remote.dto.*
import retrofit2.Response
import retrofit2.http.*

interface ManagerPaymentApi {

    @POST("manager/orders/{id}/payment-issue")
    suspend fun paymentIssue(@Header("Authorization") auth: String, @Path("id") id: String, @Body request: PaymentIssueRequestDto): Response<PaymentIssueResponseDto>

    @POST("manager/orders/{id}/payments")
    suspend fun registerPayment(
        @Header("Authorization") authorization: String,
        @Path("id") orderId: String,
        @Body request: CreatePaymentRequestDto
    ): Response<CreatePaymentResponseDto>

    @GET("manager/orders/{id}/payments")
    suspend fun getPayments(
        @Header("Authorization") authorization: String,
        @Path("id") orderId: String
    ): Response<List<PaymentDto>>

    @GET("manager/orders/{id}/payment-summary")
    suspend fun getPaymentSummary(
        @Header("Authorization") authorization: String,
        @Path("id") orderId: String
    ): Response<PaymentSummaryDto>
}
