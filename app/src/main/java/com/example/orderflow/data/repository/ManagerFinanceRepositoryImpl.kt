
package com.example.orderflow.data.repository

import com.example.orderflow.data.remote.api.ManagerFinanceApi
import com.example.orderflow.data.remote.dto.*
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor
import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.repository.ManagerFinanceRepository
import retrofit2.Response
import java.time.Instant

class ManagerFinanceRepositoryImpl(
    private val financeApi: ManagerFinanceApi,
    private val apiExecutor: AuthorizedApiExecutor
) : ManagerFinanceRepository {

    override suspend fun getWallets(
        courierId: String?,
        limit: Int,
        offset: Int
    ): ApiResult<List<ManagerWallet>> {

        return apiExecutor.execute(
            request = { authorization ->

                financeApi.getWallets(
                    authorization,
                    courierId,
                    limit,
                    offset
                )
            },

            transform = { wallets ->
                wallets.map { it.toDomain() }
            }
        )
    }

    override suspend fun getWithdrawals(
        status: WithdrawalStatus?,
        method: WithdrawalMethod?,
        courierId: String?,
        limit: Int,
        offset: Int
    ): ApiResult<List<ManagerWithdrawal>> {

        return apiExecutor.execute(
            request = { authorization ->

                financeApi.getWithdrawals(
                    authorization,
                    status?.name,
                    method?.name,
                    courierId,
                    limit,
                    offset
                )
            },

            transform = { withdrawals ->
                withdrawals.map { it.toDomain() }
            }
        )
    }

    override suspend fun getWithdrawal(
        withdrawalId: String
    ): ApiResult<ManagerWithdrawal> {

        return apiExecutor.execute(
            request = { authorization ->

                financeApi.getWithdrawal(
                    authorization,
                    withdrawalId
                )
            },

            transform = { response ->

                response.toDomain().also {
                    require(it.withdrawal.id == withdrawalId)
                }
            }
        )
    }

    override suspend fun scheduleWithdrawal(
        withdrawalId: String,
        input: WithdrawalMeetingInput
    ): ApiResult<WithdrawalActionResult> {

        return executeAction(
            withdrawalId = withdrawalId,
            expectedStatus = WithdrawalStatus.SCHEDULED,

            request = { authorization ->

                financeApi.scheduleWithdrawal(
                    authorization = authorization,
                    withdrawalId = withdrawalId,

                    request = ScheduleWithdrawalRequestDto(
                        scheduledAt = Instant
                            .ofEpochMilli(input.scheduledAt)
                            .toString(),

                        meetingLocation =
                            input.meetingLocation?.trim(),

                        managerNote =
                            input.managerNote.orEmpty().trim()
                    )
                )
            }
        )
    }

    override suspend fun rescheduleWithdrawal(
        withdrawalId: String,
        input: WithdrawalMeetingInput,
        reason: String
    ): ApiResult<WithdrawalActionResult> {

        return executeAction(
            withdrawalId = withdrawalId,
            expectedStatus = WithdrawalStatus.RESCHEDULED,

            request = { authorization ->

                financeApi.rescheduleWithdrawal(
                    authorization = authorization,
                    withdrawalId = withdrawalId,

                    request = RescheduleWithdrawalRequestDto(
                        scheduledAt = Instant
                            .ofEpochMilli(input.scheduledAt)
                            .toString(),

                        meetingLocation =
                            input.meetingLocation?.trim(),

                        managerNote =
                            input.managerNote?.trim(),

                        reason = reason.trim()
                    )
                )
            }
        )
    }

    override suspend fun startCashPayment(
        withdrawalId: String
    ): ApiResult<WithdrawalActionResult> {

        return executeAction(
            withdrawalId = withdrawalId,
            expectedStatus = WithdrawalStatus.PROCESSING,

            request = { authorization ->

                financeApi.startCashPayment(
                    authorization,
                    withdrawalId
                )
            }
        )
    }

    override suspend fun processBankWithdrawal(
        withdrawalId: String
    ): ApiResult<WithdrawalActionResult> {

        return executeAction(
            withdrawalId = withdrawalId,
            expectedStatus = WithdrawalStatus.PROCESSING,

            request = { authorization ->

                financeApi.processBankWithdrawal(
                    authorization,
                    withdrawalId
                )
            }
        )
    }

    override suspend fun confirmWithdrawal(
        withdrawalId: String
    ): ApiResult<WithdrawalActionResult> {

        return executeAction(
            withdrawalId = withdrawalId,
            expectedStatus =
                WithdrawalStatus.AWAITING_CONFIRMATION,

            request = { authorization ->

                financeApi.confirmWithdrawal(
                    authorization,
                    withdrawalId
                )
            }
        )
    }

    override suspend fun rejectWithdrawal(
        withdrawalId: String,
        reason: String
    ): ApiResult<WithdrawalActionResult> {

        return executeAction(
            withdrawalId = withdrawalId,
            expectedStatus = WithdrawalStatus.REJECTED,

            request = { authorization ->

                financeApi.rejectWithdrawal(
                    authorization = authorization,
                    withdrawalId = withdrawalId,

                    request = WithdrawalReasonRequestDto(
                        reason = reason.trim()
                    )
                )
            }
        )
    }

    private suspend fun executeAction(
        withdrawalId: String,
        expectedStatus: WithdrawalStatus,
        request: suspend (String) ->
        Response<WithdrawalActionResponseDto>
    ): ApiResult<WithdrawalActionResult> {

        return apiExecutor.execute(
            request = request,

            transform = { response ->

                require(response.withdrawalId == withdrawalId)

                val status = WithdrawalStatus.valueOf(
                    requireNotNull(response.status)
                )

                require(status == expectedStatus)

                WithdrawalActionResult(
                    withdrawalId = withdrawalId,
                    status = status,
                    message = requireNotNull(response.message)
                )
            }
        )
    }
}
