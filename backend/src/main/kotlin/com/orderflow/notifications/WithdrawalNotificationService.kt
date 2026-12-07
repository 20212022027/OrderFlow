
package com.orderflow.notifications

import java.math.BigDecimal
import java.sql.Connection
import java.util.UUID

object WithdrawalNotificationService {

    fun notifyWithdrawalRequested(
        connection: Connection,
        withdrawalId: UUID,
        amount: Long
    ): Int {

        require(amount > 0)

        val formattedAmount =
            BigDecimal.valueOf(amount, 2).toPlainString()

        val message =
            "A courier has requested a withdrawal of \$$formattedAmount."

        val sql = """
            INSERT INTO notifications (
                user_id,
                type,
                title,
                message,
                withdrawal_request_id,
                is_read
            )
            SELECT
                id,
                'WITHDRAWAL_REQUESTED',
                'New withdrawal request',
                ?,
                ?,
                FALSE
            FROM users
            WHERE role = 'MANAGER'
              AND is_active = TRUE
        """.trimIndent()

        return connection.prepareStatement(sql)
            .use { statement ->

                statement.setString(1, message)
                statement.setObject(2, withdrawalId)

                statement.executeUpdate()
            }
    }

    fun notifyScheduleChanged(
        connection: Connection,
        withdrawalId: UUID
    ) {

        val sql = """
        INSERT INTO notifications (
            user_id,
            type,
            title,
            message,
            withdrawal_request_id,
            is_read
        )

        SELECT

            CASE status
                WHEN 'RESCHEDULE_REQUESTED'
                    THEN manager_id
                ELSE courier_id
            END,

            CASE status
                WHEN 'SCHEDULED'
                    THEN 'WITHDRAWAL_SCHEDULED'
                WHEN 'RESCHEDULE_REQUESTED'
                    THEN 'WITHDRAWAL_RESCHEDULE_REQUESTED'
                WHEN 'RESCHEDULED'
                    THEN 'WITHDRAWAL_RESCHEDULED'
            END,

            CASE status
                WHEN 'SCHEDULED'
                    THEN 'Withdrawal scheduled'
                WHEN 'RESCHEDULE_REQUESTED'
                    THEN 'Meeting reschedule requested'
                WHEN 'RESCHEDULED'
                    THEN 'Withdrawal rescheduled'
            END,

            CASE status
                WHEN 'SCHEDULED'
                    THEN 'Your cash withdrawal meeting has been scheduled. Check the withdrawal details.'
                WHEN 'RESCHEDULE_REQUESTED'
                    THEN 'A courier has requested to reschedule the cash withdrawal meeting.'
                WHEN 'RESCHEDULED'
                    THEN 'Your cash withdrawal meeting has been rescheduled. Check the updated details.'
            END,

            id,
            FALSE

        FROM withdrawal_requests

        WHERE id = ?
          AND method = 'CASH'
          AND manager_id IS NOT NULL
          AND status IN (
              'SCHEDULED',
              'RESCHEDULE_REQUESTED',
              'RESCHEDULED'
          )
    """.trimIndent()

        connection.prepareStatement(sql)
            .use { statement ->

                statement.setObject(1, withdrawalId)

                check(statement.executeUpdate() == 1)
            }
    }

    fun notifyAwaitingConfirmation(
        connection: Connection,
        withdrawalId: UUID
    ) {

        val sql = """
        INSERT INTO notifications (
            user_id,
            type,
            title,
            message,
            withdrawal_request_id,
            is_read
        )
        SELECT
            courier_id,
            'WITHDRAWAL_AWAITING_CONFIRMATION',
            'Withdrawal awaiting confirmation',
            'The manager has confirmed the payment. Please confirm when you receive the money.',
            id,
            FALSE
        FROM withdrawal_requests
        WHERE id = ?
          AND status = 'AWAITING_CONFIRMATION'
          AND manager_confirmed_at IS NOT NULL
          AND courier_confirmed_at IS NULL
    """.trimIndent()

        connection.prepareStatement(sql)
            .use { statement ->

                statement.setObject(1, withdrawalId)

                check(statement.executeUpdate() == 1)
            }
    }

    fun notifyWithdrawalCompleted(
        connection: Connection,
        withdrawalId: UUID
    ) {

        val sql = """
        INSERT INTO notifications (
            user_id,
            type,
            title,
            message,
            withdrawal_request_id,
            is_read
        )

        SELECT
            recipient.user_id,
            'WITHDRAWAL_COMPLETED',
            'Withdrawal completed',
            recipient.message,
            w.id,
            FALSE

        FROM withdrawal_requests w

        CROSS JOIN LATERAL (
            VALUES
                (
                    w.courier_id,
                    'Your withdrawal has been successfully completed.'
                ),
                (
                    w.manager_id,
                    'The courier has confirmed receipt of the withdrawal payment.'
                )
        ) AS recipient(user_id, message)

        WHERE w.id = ?
          AND w.status = 'COMPLETED'
          AND w.manager_id IS NOT NULL
          AND w.manager_confirmed_at IS NOT NULL
          AND w.courier_confirmed_at IS NOT NULL
          AND w.completed_at IS NOT NULL
    """.trimIndent()

        connection.prepareStatement(sql)
            .use { statement ->

                statement.setObject(1, withdrawalId)

                check(statement.executeUpdate() == 2)
            }
    }


    fun notifyWithdrawalClosed(
        connection: Connection,
        withdrawalId: UUID
    ): Int {

        val sql = """
        INSERT INTO notifications (
            user_id,
            type,
            title,
            message,
            withdrawal_request_id,
            is_read
        )

        SELECT
            u.id,

            CASE w.status
                WHEN 'REJECTED'
                    THEN 'WITHDRAWAL_REJECTED'
                WHEN 'CANCELLED'
                    THEN 'WITHDRAWAL_CANCELLED'
            END,

            CASE w.status
                WHEN 'REJECTED'
                    THEN 'Withdrawal rejected'
                WHEN 'CANCELLED'
                    THEN 'Withdrawal cancelled'
            END,

            CASE w.status
                WHEN 'REJECTED'
                    THEN 'Your withdrawal request has been rejected. Check the withdrawal details.'
                WHEN 'CANCELLED'
                    THEN 'A courier has cancelled a withdrawal request.'
            END,

            w.id,
            FALSE

        FROM withdrawal_requests w

        JOIN users u ON (

            (
                w.status = 'REJECTED'
                AND u.id = w.courier_id
            )

            OR

            (
                w.status = 'CANCELLED'
                AND (
                    u.id = w.manager_id

                    OR (
                        w.manager_id IS NULL
                        AND u.role = 'MANAGER'
                        AND u.is_active = TRUE
                    )
                )
            )
        )

        WHERE w.id = ?
          AND w.status IN (
              'REJECTED',
              'CANCELLED'
          )
    """.trimIndent()

        return connection.prepareStatement(sql)
            .use { statement ->

                statement.setObject(1, withdrawalId)

                statement.executeUpdate()
            }
    }

}
