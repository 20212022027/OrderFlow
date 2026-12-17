
package com.orderflow.notifications

import java.sql.Connection
import java.util.UUID

object OrderNotificationService {

    fun notifyNewOrder(
        connection: Connection,
        orderId: UUID,
        excludeCourier: UUID? = null
    ): Int {

        val sql = """
            INSERT INTO notifications (
                user_id,
                type,
                title,
                message,
                order_id,
                is_read
            )
            SELECT
                id,
                'NEW_ORDER',
                'New order available',
                'A new delivery order is available.',
                ?,
                FALSE
            FROM users
            WHERE role = 'COURIER'
              AND is_active = TRUE
              AND id IS DISTINCT FROM ?::uuid
        """.trimIndent()

        return connection.prepareStatement(sql)
            .use { statement ->

                statement.setObject(1, orderId)
                statement.setObject(2, excludeCourier)

                statement.executeUpdate()
            }
    }

    fun notifyManager(
        connection: Connection,
        orderId: UUID,
        type: NotificationType
    ) {

        val (title, message) = when (type) {

            NotificationType.ORDER_ACCEPTED ->
                "Order accepted" to
                        "A courier has accepted your order."

            NotificationType.ORDER_RELEASED ->
                "Order released" to
                        "A courier has released your order."

            NotificationType.ORDER_DELIVERED ->
                "Order delivered" to
                        "Your order has been successfully delivered."

            NotificationType.DELIVERY_STARTED -> "Delivery started" to "A courier has started delivering your order."

            else -> error(
                "Unsupported order notification type: $type"
            )
        }

        val sql = """
        INSERT INTO notifications (
            user_id,
            type,
            title,
            message,
            order_id,
            is_read
        )
        SELECT
            manager_id,
            ?,
            ?,
            ?,
            id,
            FALSE
        FROM orders
        WHERE id = ?
    """.trimIndent()

        connection.prepareStatement(sql)
            .use { statement ->

                statement.setString(1, type.name)
                statement.setString(2, title)
                statement.setString(3, message)
                statement.setObject(4, orderId)

                check(statement.executeUpdate() == 1)
            }
    }


    fun notifyOrderCancelled(
        connection: Connection,
        orderId: UUID
    ): Int {

        val sql = """
        INSERT INTO notifications (
            user_id,
            type,
            title,
            message,
            order_id,
            is_read
        )
        SELECT
            courier_id,
            'ORDER_CANCELLED',
            'Order cancelled',
            'Your assigned order has been cancelled by the manager.',
            id,
            FALSE
        FROM orders
        WHERE id = ?
          AND status = 'CANCELLED'
          AND courier_id IS NOT NULL
    """.trimIndent()

        return connection.prepareStatement(sql)
            .use { statement ->

                statement.setObject(1, orderId)

                statement.executeUpdate()
            }
    }

}