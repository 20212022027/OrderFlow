
package com.orderflow.withdrawals

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

@Serializable
data class WithdrawalDetailsResponse(
    val id: String,
    val courierId: String,
    val walletId: String,
    val amount: Long,
    val method: String,
    val status: String,
    val transferDetails: String?,
    val scheduledAt: String?,
    val meetingLocation: String?,
    val managerId: String?,
    val managerNote: String,
    val rescheduleReason: String?,
    val rejectionReason: String?,
    val managerConfirmedAt: String?,
    val courierConfirmedAt: String?,
    val completedAt: String?,
    val createdAt: String,
    val updatedAt: String,
    val currency: String
)

class WithdrawalQueryRepository(
    private val dataSource: DataSource
) {

    suspend fun findCourierWithdrawalById(
        courierId: UUID,
        withdrawalId: UUID
    ): WithdrawalDetailsResponse? {

        return findCourierWithdrawals(
            courierId = courierId,
            withdrawalId = withdrawalId,
            limit = 1
        ).firstOrNull()
    }

    suspend fun findCourierWithdrawals(
        courierId: UUID,
        status: String? = null,
        limit: Int = 50,
        offset: Int = 0,
        withdrawalId: UUID? = null
    ): List<WithdrawalDetailsResponse> =
        withContext(Dispatchers.IO) {

            val sql = """
                SELECT
                    id,
                    courier_id,
                    wallet_id,
                    amount,
                    method,
                    status,
                    transfer_details,
                    scheduled_at,
                    meeting_location,
                    manager_id,
                    manager_note,
                    reschedule_reason,
                    rejection_reason,
                    manager_confirmed_at,
                    courier_confirmed_at,
                    completed_at,
                    created_at,
                    updated_at

                FROM withdrawal_requests

                WHERE courier_id = ?

                  AND (
                      ?::VARCHAR IS NULL
                      OR status = ?
                  )

                  AND (
                      ?::UUID IS NULL
                      OR id = ?
                  )

                ORDER BY created_at DESC, id DESC

                LIMIT ? OFFSET ?
            """.trimIndent()

            dataSource.connection.use { connection ->

                connection.prepareStatement(sql)
                    .use { statement ->

                        statement.setObject(1, courierId)
                        statement.setString(2, status)
                        statement.setString(3, status)
                        statement.setObject(4, withdrawalId)
                        statement.setObject(5, withdrawalId)
                        statement.setInt(6, limit)
                        statement.setInt(7, offset)

                        statement.executeQuery().use { result ->

                            val withdrawals =
                                mutableListOf<WithdrawalDetailsResponse>()

                            while (result.next()) {

                                withdrawals.add(
                                    WithdrawalDetailsResponse(

                                        id = result.getString("id"),

                                        courierId = result.getString(
                                            "courier_id"
                                        ),

                                        walletId = result.getString(
                                            "wallet_id"
                                        ),

                                        amount = result.getLong(
                                            "amount"
                                        ),

                                        method = result.getString(
                                            "method"
                                        ),

                                        status = result.getString(
                                            "status"
                                        ),

                                        transferDetails =
                                            result.getString(
                                                "transfer_details"
                                            ),

                                        scheduledAt = result.getObject(
                                            "scheduled_at",
                                            OffsetDateTime::class.java
                                        )?.toString(),

                                        meetingLocation =
                                            result.getString(
                                                "meeting_location"
                                            ),

                                        managerId = result.getString(
                                            "manager_id"
                                        ),

                                        managerNote = result.getString(
                                            "manager_note"
                                        ),

                                        rescheduleReason =
                                            result.getString(
                                                "reschedule_reason"
                                            ),

                                        rejectionReason =
                                            result.getString(
                                                "rejection_reason"
                                            ),

                                        managerConfirmedAt =
                                            result.getObject(
                                                "manager_confirmed_at",
                                                OffsetDateTime::class.java
                                            )?.toString(),

                                        courierConfirmedAt =
                                            result.getObject(
                                                "courier_confirmed_at",
                                                OffsetDateTime::class.java
                                            )?.toString(),

                                        completedAt = result.getObject(
                                            "completed_at",
                                            OffsetDateTime::class.java
                                        )?.toString(),

                                        createdAt = result.getObject(
                                            "created_at",
                                            OffsetDateTime::class.java
                                        ).toString(),

                                        updatedAt = result.getObject(
                                            "updated_at",
                                            OffsetDateTime::class.java
                                        ).toString(),

                                        currency = "USD"
                                    )
                                )
                            }

                            withdrawals
                        }
                    }
            }
        }
}
