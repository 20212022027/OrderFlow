
package com.orderflow.withdrawals

import com.orderflow.notifications.WithdrawalNotificationService
import com.orderflow.users.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

class WithdrawalRescheduleRepository(
    private val dataSource: DataSource
) {

    private data class WithdrawalSnapshot(
        val status: String,
        val scheduledAt: OffsetDateTime,
        val meetingLocation: String?,
        val managerNote: String,
        val rescheduleReason: String?
    )

    suspend fun requestReschedule(
        withdrawalId: UUID,
        courierId: UUID,
        reason: String
    ): Boolean {

        return changeSchedule(
            withdrawalId = withdrawalId,
            actorId = courierId,
            role = UserRole.COURIER,
            reason = reason
        )
    }

    suspend fun rescheduleWithdrawal(
        withdrawalId: UUID,
        managerId: UUID,
        scheduledAt: OffsetDateTime,
        meetingLocation: String?,
        managerNote: String?,
        reason: String
    ): Boolean {

        return changeSchedule(
            withdrawalId = withdrawalId,
            actorId = managerId,
            role = UserRole.MANAGER,
            reason = reason,
            newScheduledAt = scheduledAt,
            newMeetingLocation = meetingLocation,
            newManagerNote = managerNote
        )
    }

    private suspend fun changeSchedule(
        withdrawalId: UUID,
        actorId: UUID,
        role: UserRole,
        reason: String,
        newScheduledAt: OffsetDateTime? = null,
        newMeetingLocation: String? = null,
        newManagerNote: String? = null
    ): Boolean = withContext(Dispatchers.IO) {

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                // 1. Lock withdrawal request

                val ownerColumn = when (role) {
                    UserRole.MANAGER -> "manager_id"
                    UserRole.COURIER -> "courier_id"
                }

                val lockSql = """
                    SELECT
                        status,
                        scheduled_at,
                        meeting_location,
                        manager_note,
                        reschedule_reason
                    FROM withdrawal_requests
                    WHERE id = ?
                      AND $ownerColumn = ${if (role == UserRole.MANAGER) "orderflow_scope(?)" else "?"}
                      AND method = 'CASH'
                      AND manager_confirmed_at IS NULL
                      AND courier_confirmed_at IS NULL
                    FOR UPDATE
                """.trimIndent()

                val current = connection
                    .prepareStatement(lockSql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, actorId)

                        statement.executeQuery().use { result ->

                            if (!result.next()) {
                                null
                            } else {

                                val scheduledAt = result.getObject(
                                    "scheduled_at",
                                    OffsetDateTime::class.java
                                )

                                if (scheduledAt == null) {
                                    null
                                } else {

                                    WithdrawalSnapshot(
                                        status = result.getString(
                                            "status"
                                        ),

                                        scheduledAt = scheduledAt,

                                        meetingLocation =
                                            result.getString(
                                                "meeting_location"
                                            ),

                                        managerNote = result.getString(
                                            "manager_note"
                                        ),

                                        rescheduleReason =
                                            result.getString(
                                                "reschedule_reason"
                                            )
                                    )
                                }
                            }
                        }
                    }

                if (current == null) {

                    connection.rollback()

                    return@withContext false
                }

                // 2. Validate current status

                val allowedStatuses = when (role) {

                    UserRole.COURIER -> setOf(
                        "SCHEDULED",
                        "RESCHEDULED"
                    )

                    UserRole.MANAGER -> setOf(
                        "SCHEDULED",
                        "RESCHEDULED",
                        "RESCHEDULE_REQUESTED"
                    )
                }

                if (current.status !in allowedStatuses) {

                    connection.rollback()

                    return@withContext false
                }

                if (
                    role == UserRole.MANAGER &&
                    (
                            newScheduledAt == null ||
                                    !newScheduledAt.isAfter(
                                        OffsetDateTime.now()
                                    )
                            )
                ) {

                    connection.rollback()

                    return@withContext false
                }

                // 3. Prepare updated information

                val newStatus = when (role) {
                    UserRole.COURIER ->
                        "RESCHEDULE_REQUESTED"

                    UserRole.MANAGER ->
                        "RESCHEDULED"
                }

                val scheduledAt =
                    newScheduledAt ?: current.scheduledAt

                val meetingLocation =
                    newMeetingLocation ?: current.meetingLocation

                val managerNote =
                    newManagerNote ?: current.managerNote

                val rescheduleReason =
                    if (role == UserRole.COURIER) {
                        reason
                    } else {
                        current.rescheduleReason
                    }

                // 4. Update withdrawal request

                val updateSql = """
                    UPDATE withdrawal_requests
                    SET
                        status = ?,
                        scheduled_at = ?,
                        meeting_location = ?,
                        manager_note = ?,
                        reschedule_reason = ?,
                        updated_at = NOW()
                    WHERE id = ?
                """.trimIndent()

                connection.prepareStatement(updateSql)
                    .use { statement ->

                        statement.setString(1, newStatus)
                        statement.setObject(2, scheduledAt)
                        statement.setString(3, meetingLocation)
                        statement.setString(4, managerNote)
                        statement.setString(5, rescheduleReason)
                        statement.setObject(6, withdrawalId)

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                // 5. Save withdrawal history

                val historySql = """
                    INSERT INTO withdrawal_history (
                        withdrawal_request_id,
                        changed_by_user_id,
                        old_status,
                        new_status,
                        old_scheduled_at,
                        new_scheduled_at,
                        old_meeting_location,
                        new_meeting_location,
                        reason
                    )
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()

                connection.prepareStatement(historySql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, actorId)
                        statement.setString(3, current.status)
                        statement.setString(4, newStatus)

                        statement.setObject(
                            5,
                            current.scheduledAt
                        )

                        statement.setObject(
                            6,
                            scheduledAt
                        )

                        statement.setString(
                            7,
                            current.meetingLocation
                        )

                        statement.setString(
                            8,
                            meetingLocation
                        )

                        statement.setString(9, reason)

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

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
