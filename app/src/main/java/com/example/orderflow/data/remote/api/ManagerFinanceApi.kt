
package com.example.orderflow.data.remote.api

import com.example.orderflow.data.remote.dto.*
import retrofit2.Response
import retrofit2.http.*

interface ManagerFinanceApi {

    // Read operations

    @GET("manager/wallets")
    suspend fun getWallets(
        @Header("Authorization") authorization: String,
        @Query("courierId") courierId: String? = null,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): Response<List<ManagerWalletDto>>

    @GET("manager/withdrawals")
    suspend fun getWithdrawals(
        @Header("Authorization") authorization: String,
        @Query("status") status: String? = null,
        @Query("method") method: String? = null,
        @Query("courierId") courierId: String? = null,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): Response<List<ManagerWithdrawalDto>>

    @GET("manager/withdrawals/{id}")
    suspend fun getWithdrawal(
        @Header("Authorization") authorization: String,
        @Path("id") withdrawalId: String
    ): Response<ManagerWithdrawalDto>


    // Withdrawal operations

    @PATCH("manager/withdrawals/{id}/schedule")
    suspend fun scheduleWithdrawal(
        @Header("Authorization") authorization: String,
        @Path("id") withdrawalId: String,
        @Body request: ScheduleWithdrawalRequestDto
    ): Response<WithdrawalActionResponseDto>

    @PATCH("manager/withdrawals/{id}/reschedule")
    suspend fun rescheduleWithdrawal(
        @Header("Authorization") authorization: String,
        @Path("id") withdrawalId: String,
        @Body request: RescheduleWithdrawalRequestDto
    ): Response<WithdrawalActionResponseDto>

    @PATCH("manager/withdrawals/{id}/start-cash-payment")
    suspend fun startCashPayment(
        @Header("Authorization") authorization: String,
        @Path("id") withdrawalId: String
    ): Response<WithdrawalActionResponseDto>

    @PATCH("manager/withdrawals/{id}/process")
    suspend fun processBankWithdrawal(
        @Header("Authorization") authorization: String,
        @Path("id") withdrawalId: String
    ): Response<WithdrawalActionResponseDto>

    @PATCH("manager/withdrawals/{id}/confirm")
    suspend fun confirmWithdrawal(
        @Header("Authorization") authorization: String,
        @Path("id") withdrawalId: String
    ): Response<WithdrawalActionResponseDto>

    @PATCH("manager/withdrawals/{id}/reject")
    suspend fun rejectWithdrawal(
        @Header("Authorization") authorization: String,
        @Path("id") withdrawalId: String,
        @Body request: WithdrawalReasonRequestDto
    ): Response<WithdrawalActionResponseDto>
}
