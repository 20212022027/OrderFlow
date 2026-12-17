
package com.orderflow.withdrawals

import com.orderflow.notifications.WithdrawalNotificationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.Connection
import java.util.UUID
import javax.sql.DataSource

class WithdrawalConfirmationRepository(
    private val dataSource: DataSource
) {

    private data class WithdrawalSnapshot(
        val walletId: UUID,
        val amount: Long
    )

    // Manager confirms payment

    suspend fun confirmByManager(
        withdrawalId: UUID,
        managerId: UUID
        ): Boolean = withContext(Dispatchers.IO) {

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                // 1. Lock withdrawal request

                val lockSql = """
                    SELECT status
                    FROM withdrawal_requests
                    WHERE id = ?
                      AND manager_id = orderflow_scope(?)
                      AND manager_confirmed_at IS NULL
                      AND courier_confirmed_at IS NULL
                      AND status = 'PROCESSING'
                    FOR UPDATE
                """.trimIndent()

                val oldStatus = connection
                    .prepareStatement(lockSql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, managerId)

                        statement.executeQuery().use { result ->

                            if (result.next()) {
                                result.getString("status")
                            } else {
                                null
                            }
                        }
                    }

                if (oldStatus == null) {

                    connection.rollback()

                    return@withContext false
                }

                // 2. Confirm payment by manager

                val updateSql = """
                    UPDATE withdrawal_requests
                    SET
                        status = 'AWAITING_CONFIRMATION',
                        manager_confirmed_at = NOW(),
                        updated_at = NOW()
                    WHERE id = ?
                """.trimIndent()

                connection.prepareStatement(updateSql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                // 3. Save withdrawal history

                saveHistory(
                    connection = connection,
                    withdrawalId = withdrawalId,
                    actorId = managerId,
                    oldStatus = oldStatus,
                    newStatus = "AWAITING_CONFIRMATION",
                    reason = "Manager confirmed payment"
                )

                WithdrawalNotificationService.notifyAwaitingConfirmation(
                    connection = connection,
                    withdrawalId = withdrawalId
                )

                connection.commit()

                true

            } catch (e: Exception) {

                connection.rollback()

                throw e
            }
        }
    }

    // Courier confirms receipt of payment

    suspend fun confirmByCourier(
        withdrawalId: UUID,
        courierId: UUID
        ): Boolean = withContext(Dispatchers.IO) {

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                // 1. Lock withdrawal request

                val lockSql = """
                    SELECT
                        wallet_id,
                        amount
                    FROM withdrawal_requests
                    WHERE id = ?
                      AND courier_id = ?
                      AND status = 'AWAITING_CONFIRMATION'
                      AND manager_confirmed_at IS NOT NULL
                      AND courier_confirmed_at IS NULL
                    FOR UPDATE
                """.trimIndent()

                val withdrawal = connection
                    .prepareStatement(lockSql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, courierId)

                        statement.executeQuery().use { result ->

                            if (!result.next()) {
                                null
                            } else {

                                WithdrawalSnapshot(
                                    walletId = result.getObject(
                                        "wallet_id",
                                        UUID::class.java
                                    ),

                                    amount = result.getLong(
                                        "amount"
                                    )
                                )
                            }
                        }
                    }

                if (withdrawal == null) {

                    connection.rollback()

                    return@withContext false
                }

                // 2. Update courier wallet

                val walletSql = """
                    UPDATE wallets
                    SET
                        total_withdrawn =
                            total_withdrawn + ?,

                        reserved_balance =
                            reserved_balance - ?,

                        updated_at = NOW()

                    WHERE id = ?
                      AND courier_id = ?
                      AND reserved_balance >= ?
                      AND total_earnings -
                          total_withdrawn >= ?
                """.trimIndent()

                connection.prepareStatement(walletSql)
                    .use { statement ->

                        statement.setLong(
                            1,
                            withdrawal.amount
                        )

                        statement.setLong(
                            2,
                            withdrawal.amount
                        )

                        statement.setObject(
                            3,
                            withdrawal.walletId
                        )

                        statement.setObject(4, courierId)

                        statement.setLong(
                            5,
                            withdrawal.amount
                        )

                        statement.setLong(
                            6,
                            withdrawal.amount
                        )

                        check(
                            statement.executeUpdate() == 1
                        ) {
                            "Invalid wallet reservation"
                        }
                    }

                // 3. Complete withdrawal request

                val completeSql = """
                    UPDATE withdrawal_requests
                    SET
                        status = 'COMPLETED',
                        courier_confirmed_at = NOW(),
                        completed_at = NOW(),
                        updated_at = NOW()
                    WHERE id = ?
                """.trimIndent()

                connection.prepareStatement(completeSql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                // 4. Create financial transaction

                val transactionSql = """
                    INSERT INTO transactions (
                        wallet_id,
                        courier_id,
                        type,
                        amount,
                        withdrawal_request_id,
                        description
                    )
                    VALUES (
                        ?, ?,
                        'WITHDRAWAL',
                        ?, ?, ?
                    )
                """.trimIndent()

                connection.prepareStatement(transactionSql)
                    .use { statement ->

                        statement.setObject(
                            1,
                            withdrawal.walletId
                        )

                        statement.setObject(2, courierId)

                        statement.setLong(
                            3,
                            withdrawal.amount
                        )

                        statement.setObject(
                            4,
                            withdrawalId
                        )

                        statement.setString(
                            5,
                            "Withdrawal completed"
                        )

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                // 5. Save withdrawal history

                saveHistory(
                    connection = connection,
                    withdrawalId = withdrawalId,
                    actorId = courierId,
                    oldStatus = "AWAITING_CONFIRMATION",
                    newStatus = "COMPLETED",
                    reason = "Courier confirmed receipt of payment"
                )

                // 6. Commit all financial changes

                WithdrawalNotificationService.notifyWithdrawalCompleted(
                    connection = connection,
                    withdrawalId = withdrawalId
                )

                connection.commit()

                true

            } catch (e: Exception) {

                connection.rollback()

                throw e
            }
        }
    }

    private fun saveHistory(
        connection: Connection,
        withdrawalId: UUID,
        actorId: UUID,
        oldStatus: String,
        newStatus: String,
        reason: String
    ) {

        val historySql = """
            INSERT INTO withdrawal_history (
                withdrawal_request_id,
                changed_by_user_id,
                old_status,
                new_status,
                reason
            )
            VALUES (?, ?, ?, ?, ?)
        """.trimIndent()

        connection.prepareStatement(historySql)
            .use { statement ->

                statement.setObject(1, withdrawalId)
                statement.setObject(2, actorId)
                statement.setString(3, oldStatus)
                statement.setString(4, newStatus)
                statement.setString(5, reason)

                check(
                    statement.executeUpdate() == 1
                )
            }
    }
}
