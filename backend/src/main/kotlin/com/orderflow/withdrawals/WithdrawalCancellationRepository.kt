package com.orderflow.withdrawals

import com.orderflow.notifications.WithdrawalNotificationService
import com.orderflow.users.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.sql.DataSource

class WithdrawalCancellationRepository(
    private val dataSource: DataSource
) {

    private data class WithdrawalSnapshot(
        val walletId: UUID,
        val courierId: UUID,
        val amount: Long,
        val status: String
    )

    suspend fun cancelByCourier(
        withdrawalId: UUID,
        courierId: UUID,
        reason: String
    ): Boolean {

        return closeWithdrawal(
            withdrawalId = withdrawalId,
            actorId = courierId,
            role = UserRole.COURIER,
            reason = reason
        )
    }

    suspend fun rejectByManager(
        withdrawalId: UUID,
        managerId: UUID,
        reason: String
    ): Boolean {

        return closeWithdrawal(
            withdrawalId = withdrawalId,
            actorId = managerId,
            role = UserRole.MANAGER,
            reason = reason
        )
    }

    private suspend fun closeWithdrawal(
        withdrawalId: UUID,
        actorId: UUID,
        role: UserRole,
        reason: String
        ): Boolean = withContext(Dispatchers.IO) {

        require(reason.isNotBlank() && reason.length <= 1000)

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                // 1. Lock withdrawal request

                val accessCondition = when (role) {

                    UserRole.COURIER ->
                        "courier_id = ?"

                    UserRole.MANAGER ->
                        "(manager_id IS NULL OR manager_id = orderflow_scope(?))"
                }

                val lockSql = """
                    SELECT
                        wallet_id,
                        courier_id,
                        amount,
                        status
                    FROM withdrawal_requests
                    WHERE id = ?
                      AND $accessCondition
                      AND status IN (
                          'PENDING',
                          'SCHEDULED',
                          'RESCHEDULE_REQUESTED',
                          'RESCHEDULED'
                      )
                      AND manager_confirmed_at IS NULL
                      AND courier_confirmed_at IS NULL
                    FOR UPDATE
                """.trimIndent()

                val withdrawal = connection
                    .prepareStatement(lockSql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, actorId)

                        statement.executeQuery().use { result ->

                            if (!result.next()) {
                                null
                            } else {

                                WithdrawalSnapshot(

                                    walletId = result.getObject(
                                        "wallet_id",
                                        UUID::class.java
                                    ),

                                    courierId = result.getObject(
                                        "courier_id",
                                        UUID::class.java
                                    ),

                                    amount = result.getLong(
                                        "amount"
                                    ),

                                    status = result.getString(
                                        "status"
                                    )
                                )
                            }
                        }
                    }

                if (withdrawal == null) {

                    connection.rollback()

                    return@withContext false
                }

                // 2. Release reserved funds

                val walletSql = """
                    UPDATE wallets
                    SET
                        reserved_balance =
                            reserved_balance - ?,

                        updated_at = NOW()

                    WHERE id = ?
                      AND courier_id = ?
                      AND reserved_balance >= ?
                """.trimIndent()

                connection.prepareStatement(walletSql)
                    .use { statement ->

                        statement.setLong(
                            1,
                            withdrawal.amount
                        )

                        statement.setObject(
                            2,
                            withdrawal.walletId
                        )

                        statement.setObject(
                            3,
                            withdrawal.courierId
                        )

                        statement.setLong(
                            4,
                            withdrawal.amount
                        )

                        check(
                            statement.executeUpdate() == 1
                        ) {
                            "Invalid wallet reservation"
                        }
                    }

                // 3. Close withdrawal request

                val newStatus = when (role) {

                    UserRole.COURIER -> "CANCELLED"

                    UserRole.MANAGER -> "REJECTED"
                }

                val updateSql = """
                    UPDATE withdrawal_requests
                    SET
                        status = ?,

                        manager_id = COALESCE(
                            orderflow_scope(?::UUID),
                            manager_id
                        ),

                        rejection_reason = ?,

                        updated_at = NOW()

                    WHERE id = ?
                """.trimIndent()

                connection.prepareStatement(updateSql)
                    .use { statement ->

                        statement.setString(1, newStatus)

                        statement.setObject(
                            2,
                            if (role == UserRole.MANAGER) {
                                actorId
                            } else {
                                null
                            }
                        )

                        statement.setString(
                            3,
                            if (role == UserRole.MANAGER) {
                                reason
                            } else {
                                null
                            }
                        )

                        statement.setObject(
                            4,
                            withdrawalId
                        )

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                // 4. Save withdrawal history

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

                        statement.setString(
                            3,
                            withdrawal.status
                        )

                        statement.setString(4, newStatus)
                        statement.setString(5, reason)

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                // 5. Commit all changes

                WithdrawalNotificationService.notifyWithdrawalClosed(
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
}
