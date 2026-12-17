
package com.orderflow.withdrawals

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.sql.DataSource

class WithdrawalBankRepository(
    private val dataSource: DataSource
) {

    suspend fun processBankWithdrawal(
        withdrawalId: UUID,
        managerId: UUID
    ): Boolean = withContext(Dispatchers.IO) {

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                // 1. Start processing bank withdrawal

                val processSql = """
                    UPDATE withdrawal_requests
                    SET
                        status = 'PROCESSING',
                        manager_id = orderflow_scope(?),
                        updated_at = NOW()
                    WHERE id = ?
                      AND method = 'BANK_TRANSFER'
                      AND status = 'PENDING'
                      AND transfer_details IS NOT NULL
                      AND BTRIM(transfer_details) <> ''
                      AND manager_confirmed_at IS NULL
                      AND courier_confirmed_at IS NULL
                      AND (
                          manager_id IS NULL
                          OR manager_id = orderflow_scope(?)
                      )
                """.trimIndent()

                val processed = connection
                    .prepareStatement(processSql)
                    .use { statement ->

                        statement.setObject(1, managerId)
                        statement.setObject(2, withdrawalId)
                        statement.setObject(3, managerId)

                        statement.executeUpdate() == 1
                    }

                if (!processed) {

                    connection.rollback()

                    return@withContext false
                }

                // 2. Save withdrawal history

                val historySql = """
                    INSERT INTO withdrawal_history (
                        withdrawal_request_id,
                        changed_by_user_id,
                        old_status,
                        new_status,
                        reason
                    )
                    VALUES (
                        ?, ?,
                        'PENDING',
                        'PROCESSING',
                        ?
                    )
                """.trimIndent()

                connection.prepareStatement(historySql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, managerId)

                        statement.setString(
                            3,
                            "Bank withdrawal processing started"
                        )

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                // 3. Commit all changes

                connection.commit()

                true

            } catch (e: Exception) {

                connection.rollback()

                throw e
            }
        }
    }
}
