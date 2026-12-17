package com.orderflow.withdrawals

import com.orderflow.notifications.WithdrawalNotificationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

class WithdrawalScheduleRepository(
    private val dataSource: DataSource
) {

    suspend fun scheduleWithdrawal(
        withdrawalId: UUID,
        managerId: UUID,
        scheduledAt: OffsetDateTime,
        meetingLocation: String?,
        managerNote: String
    ): Boolean = withContext(Dispatchers.IO) {

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                // 1. Schedule cash withdrawal

                val scheduleSql = """
                    UPDATE withdrawal_requests
                    SET
                        status = 'SCHEDULED',
                        manager_id = orderflow_scope(?),
                        scheduled_at = ?,
                        meeting_location = ?,
                        manager_note = ?,
                        updated_at = NOW()
                    WHERE id = ?
                      AND method = 'CASH'
                      AND status = 'PENDING'
                      AND (
                          manager_id IS NULL
                          OR manager_id = orderflow_scope(?)
                      )
                      AND ? > NOW()
                """.trimIndent()

                val scheduled = connection
                    .prepareStatement(scheduleSql)
                    .use { statement ->

                        statement.setObject(1, managerId)
                        statement.setObject(2, scheduledAt)
                        statement.setString(3, meetingLocation)
                        statement.setString(4, managerNote)
                        statement.setObject(5, withdrawalId)
                        statement.setObject(6, managerId)
                        statement.setObject(7, scheduledAt)

                        statement.executeUpdate() == 1
                    }

                if (!scheduled) {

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
                        new_scheduled_at,
                        new_meeting_location,
                        reason
                    )
                    VALUES (
                        ?, ?,
                        'PENDING',
                        'SCHEDULED',
                        ?, ?, ?
                    )
                """.trimIndent()

                connection.prepareStatement(historySql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, managerId)
                        statement.setObject(3, scheduledAt)
                        statement.setString(4, meetingLocation)

                        statement.setString(
                            5,
                            "Cash withdrawal scheduled"
                        )

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                // 3. Commit all changes

                WithdrawalNotificationService.notifyScheduleChanged(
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
