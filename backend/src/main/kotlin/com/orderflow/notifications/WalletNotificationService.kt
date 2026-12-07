
package com.orderflow.notifications

import java.math.BigDecimal
import java.sql.Connection
import java.util.UUID

object WalletNotificationService {

    fun notifyEarningReceived(
        connection: Connection,
        courierId: UUID,
        orderId: UUID,
        amount: Long
    ) {

        require(amount > 0)

        val formattedAmount =
            BigDecimal.valueOf(amount, 2).toPlainString()

        val message =
            "You earned \$$formattedAmount for completing a delivery."

        val sql = """
            INSERT INTO notifications (
                user_id,
                type,
                title,
                message,
                order_id,
                is_read
            )
            VALUES (
                ?,
                'EARNING_RECEIVED',
                'New earnings',
                ?,
                ?,
                FALSE
            )
        """.trimIndent()

        connection.prepareStatement(sql)
            .use { statement ->

                statement.setObject(1, courierId)
                statement.setString(2, message)
                statement.setObject(3, orderId)

                check(statement.executeUpdate() == 1)
            }
    }
}
