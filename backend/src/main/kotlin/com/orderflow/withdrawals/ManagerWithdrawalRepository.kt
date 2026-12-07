
package com.orderflow.withdrawals

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

@Serializable
data class ManagerWithdrawalResponse(
    val courierName: String,
    val withdrawal: WithdrawalDetailsResponse
)

@Serializable
data class ManagerWalletResponse(
    val walletId: String,
    val courierId: String,
    val courierName: String,
    val totalEarnings: Long,
    val totalWithdrawn: Long,
    val reservedBalance: Long,
    val balance: Long,
    val availableBalance: Long,
    val currency: String
)

class ManagerWithdrawalRepository(
    private val dataSource: DataSource
) {

    suspend fun findWithdrawalById(
        withdrawalId: UUID
    ): ManagerWithdrawalResponse? {

        return findWithdrawals(
            withdrawalId = withdrawalId,
            limit = 1
        ).firstOrNull()
    }

    suspend fun findWithdrawals(
        status: String? = null,
        method: String? = null,
        courierId: UUID? = null,
        withdrawalId: UUID? = null,
        limit: Int = 50,
        offset: Int = 0
    ): List<ManagerWithdrawalResponse> =
        withContext(Dispatchers.IO) {

            val sql = """
                SELECT
                    w.*,
                    CONCAT(
                        u.first_name, ' ', u.last_name
                    ) AS courier_name

                FROM withdrawal_requests w

                JOIN users u
                    ON u.id = w.courier_id

                WHERE
                    (?::VARCHAR IS NULL OR w.status = ?)

                    AND
                    (?::VARCHAR IS NULL OR w.method = ?)

                    AND
                    (?::UUID IS NULL OR w.courier_id = ?)

                    AND
                    (?::UUID IS NULL OR w.id = ?)

                ORDER BY w.created_at DESC, w.id DESC

                LIMIT ? OFFSET ?
            """.trimIndent()

            dataSource.connection.use { connection ->

                connection.prepareStatement(sql)
                    .use { statement ->

                        statement.setString(1, status)
                        statement.setString(2, status)
                        statement.setString(3, method)
                        statement.setString(4, method)
                        statement.setObject(5, courierId)
                        statement.setObject(6, courierId)
                        statement.setObject(7, withdrawalId)
                        statement.setObject(8, withdrawalId)
                        statement.setInt(9, limit)
                        statement.setInt(10, offset)

                        statement.executeQuery().use { result ->

                            val withdrawals =
                                mutableListOf<ManagerWithdrawalResponse>()

                            while (result.next()) {

                                val withdrawal =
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
                                            if (withdrawalId != null) {
                                                result.getString(
                                                    "transfer_details"
                                                )
                                            } else {
                                                null
                                            },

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

                                withdrawals.add(
                                    ManagerWithdrawalResponse(
                                        courierName = result.getString(
                                            "courier_name"
                                        ),

                                        withdrawal = withdrawal
                                    )
                                )
                            }

                            withdrawals
                        }
                    }
            }
        }

    suspend fun findWallets(
        courierId: UUID? = null,
        limit: Int = 50,
        offset: Int = 0
    ): List<ManagerWalletResponse> =
        withContext(Dispatchers.IO) {

            val sql = """
                SELECT
                    w.id AS wallet_id,
                    w.courier_id,

                    CONCAT(
                        u.first_name, ' ', u.last_name
                    ) AS courier_name,

                    w.total_earnings,
                    w.total_withdrawn,
                    w.reserved_balance,

                    w.total_earnings -
                        w.total_withdrawn AS balance,

                    w.total_earnings -
                        w.total_withdrawn -
                        w.reserved_balance AS available_balance

                FROM wallets w

                JOIN users u
                    ON u.id = w.courier_id

                WHERE u.role = 'COURIER'

                  AND (
                      ?::UUID IS NULL
                      OR w.courier_id = ?
                  )

                ORDER BY
                    w.reserved_balance DESC,
                    u.first_name,
                    w.id

                LIMIT ? OFFSET ?
            """.trimIndent()

            dataSource.connection.use { connection ->

                connection.prepareStatement(sql)
                    .use { statement ->

                        statement.setObject(1, courierId)
                        statement.setObject(2, courierId)
                        statement.setInt(3, limit)
                        statement.setInt(4, offset)

                        statement.executeQuery().use { result ->

                            val wallets =
                                mutableListOf<ManagerWalletResponse>()

                            while (result.next()) {

                                wallets.add(
                                    ManagerWalletResponse(

                                        walletId = result.getString(
                                            "wallet_id"
                                        ),

                                        courierId = result.getString(
                                            "courier_id"
                                        ),

                                        courierName = result.getString(
                                            "courier_name"
                                        ),

                                        totalEarnings = result.getLong(
                                            "total_earnings"
                                        ),

                                        totalWithdrawn = result.getLong(
                                            "total_withdrawn"
                                        ),

                                        reservedBalance = result.getLong(
                                            "reserved_balance"
                                        ),

                                        balance = result.getLong(
                                            "balance"
                                        ),

                                        availableBalance = result.getLong(
                                            "available_balance"
                                        ),

                                        currency = "USD"
                                    )
                                )
                            }

                            wallets
                        }
                    }
            }
        }
}
