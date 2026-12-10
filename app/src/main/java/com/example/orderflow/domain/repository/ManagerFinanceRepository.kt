
package com.example.orderflow.domain.repository

import com.example.orderflow.domain.model.*

interface ManagerFinanceRepository {

    suspend fun getWallets(
        courierId: String? = null,
        limit: Int = 50,
        offset: Int = 0
    ): ApiResult<List<ManagerWallet>>

    suspend fun getWithdrawals(
        status: WithdrawalStatus? = null,
        method: WithdrawalMethod? = null,
        courierId: String? = null,
        limit: Int = 50,
        offset: Int = 0
    ): ApiResult<List<ManagerWithdrawal>>

    suspend fun getWithdrawal(
        withdrawalId: String
    ): ApiResult<ManagerWithdrawal>

    suspend fun scheduleWithdrawal(
        withdrawalId: String,
        input: WithdrawalMeetingInput
    ): ApiResult<WithdrawalActionResult>

    suspend fun rescheduleWithdrawal(
        withdrawalId: String,
        input: WithdrawalMeetingInput,
        reason: String
    ): ApiResult<WithdrawalActionResult>

    suspend fun startCashPayment(
        withdrawalId: String
    ): ApiResult<WithdrawalActionResult>

    suspend fun processBankWithdrawal(
        withdrawalId: String
    ): ApiResult<WithdrawalActionResult>

    suspend fun confirmWithdrawal(
        withdrawalId: String
    ): ApiResult<WithdrawalActionResult>

    suspend fun rejectWithdrawal(
        withdrawalId: String,
        reason: String
    ): ApiResult<WithdrawalActionResult>
}
