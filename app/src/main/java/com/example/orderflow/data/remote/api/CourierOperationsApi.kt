package com.example.orderflow.data.remote.api

import com.example.orderflow.data.remote.dto.*
import retrofit2.Response
import retrofit2.http.*

interface CourierOperationsApi {
    @GET("courier/orders/available") suspend fun available(@Header("Authorization") auth: String, @Query("limit") limit: Int, @Query("offset") offset: Int): Response<List<AvailableOrderDto>>
    @GET("courier/orders") suspend fun orders(@Header("Authorization") auth: String, @Query("status") status: String?, @Query("limit") limit: Int, @Query("offset") offset: Int): Response<List<OrderDto>>
    @GET("courier/orders/{id}") suspend fun order(@Header("Authorization") auth: String, @Path("id") id: String): Response<OrderDto>
    @PATCH("courier/orders/{id}/{action}") suspend fun orderAction(@Header("Authorization") auth: String, @Path("id") id: String, @Path("action") action: String): Response<OrderActionResponseDto>
    @GET("courier/orders/{id}/payment-summary") suspend fun summary(@Header("Authorization") auth: String, @Path("id") id: String): Response<PaymentSummaryDto>
    @GET("courier/orders/{id}/payments") suspend fun payments(@Header("Authorization") auth: String, @Path("id") id: String): Response<List<PaymentDto>>
    @POST("courier/orders/{id}/payment-issue") suspend fun paymentIssue(@Header("Authorization") auth: String, @Path("id") id: String, @Body request: PaymentIssueRequestDto): Response<PaymentIssueResponseDto>
    @POST("courier/orders/{id}/payments") suspend fun pay(@Header("Authorization") auth: String, @Path("id") id: String, @Body input: CreatePaymentRequestDto): Response<CreatePaymentResponseDto>
    @GET("courier/wallet") suspend fun wallet(@Header("Authorization") auth: String): Response<CourierWalletDto>
    @GET("courier/wallet/transactions") suspend fun transactions(@Header("Authorization") auth: String, @Query("type") type: String?, @Query("limit") limit: Int, @Query("offset") offset: Int): Response<List<CourierTransactionDto>>
    @GET("courier/wallet/withdrawals") suspend fun withdrawals(@Header("Authorization") auth: String, @Query("status") status: String?, @Query("limit") limit: Int, @Query("offset") offset: Int): Response<List<WithdrawalDetailsDto>>
    @GET("courier/wallet/withdrawals/{id}") suspend fun withdrawal(@Header("Authorization") auth: String, @Path("id") id: String): Response<WithdrawalDetailsDto>
    @POST("courier/wallet/withdrawals") suspend fun createWithdrawal(@Header("Authorization") auth: String, @Body input: CourierWithdrawalInputDto): Response<CourierWithdrawalCreatedDto>
    @PATCH("courier/wallet/withdrawals/{id}/{action}") suspend fun withdrawalReasonAction(@Header("Authorization") auth: String, @Path("id") id: String, @Path("action") action: String, @Body reason: WithdrawalReasonRequestDto): Response<WithdrawalActionResponseDto>
    @PATCH("courier/wallet/withdrawals/{id}/confirm") suspend fun confirmWithdrawal(@Header("Authorization") auth: String, @Path("id") id: String): Response<WithdrawalActionResponseDto>
}
