
package com.orderflow.notifications

import java.math.BigDecimal
import java.sql.Connection
import java.util.UUID

object PaymentNotificationService {

    fun notifyPaymentReceived(
        connection: Connection,
        orderId: UUID,
        registeredByUserId: UUID,
        amount: Long
    ): Int {

        val formattedAmount =
            BigDecimal.valueOf(amount, 2).toPlainString()

        val message =
            "A payment of \$$formattedAmount has been registered for your order."

        val sql = """
            WITH recipient AS (
                SELECT
                    CASE
                        WHEN manager_id = orderflow_scope(?) THEN courier_id
                        ELSE manager_id
                    END AS user_id
                FROM orders
                WHERE id = ?
                  AND (
                      manager_id = orderflow_scope(?)
                      OR courier_id = ?
                  )
            )

            INSERT INTO notifications (
                user_id,
                type,
                title,
                message,
                order_id,
                is_read
            )

            SELECT
                user_id,
                'PAYMENT_RECEIVED',
                'Payment received',
                ?,
                ?,
                FALSE

            FROM recipient
            WHERE user_id IS NOT NULL
              AND user_id <> ?
        """.trimIndent()

        return connection.prepareStatement(sql)
            .use { statement ->

                statement.setObject(1, registeredByUserId)
                statement.setObject(2, orderId)
                statement.setObject(3, registeredByUserId)
                statement.setObject(4, registeredByUserId)
                statement.setString(5, message)
                statement.setObject(6, orderId)
                statement.setObject(7, registeredByUserId)

                statement.executeUpdate()
            }
    }
}
