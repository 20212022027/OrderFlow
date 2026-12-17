package com.orderflow.orders


import com.orderflow.users.lockActiveCourier
import com.orderflow.notifications.NotificationType
import com.orderflow.notifications.OrderNotificationService
import com.orderflow.notifications.WalletNotificationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.sql.DataSource

class OrderStatusRepository(
    private val dataSource: DataSource
) {


    suspend fun acceptOrder(
        orderId: UUID,
        courierId: UUID,
        authVersion: Long
    ): Boolean {

        return changeStatusWithNotification(
            orderId = orderId,
            courierId = courierId,
            authVersion = authVersion,
            type = NotificationType.ORDER_ACCEPTED
        )
    }



    suspend fun releaseOrder(
        orderId: UUID,
        courierId: UUID,
        authVersion: Long
    ): Boolean {

        return changeStatusWithNotification(
            orderId = orderId,
            courierId = courierId,
            authVersion = authVersion,
            type = NotificationType.ORDER_RELEASED
        )
    }


    suspend fun startDelivery(
        orderId: UUID,
        courierId: UUID,
        authVersion: Long
    ): Boolean = withContext(Dispatchers.IO) {

        val sql = """
            UPDATE orders
            SET
                status = 'ON_THE_WAY',
                updated_at = NOW()
            WHERE id = ?
              AND courier_id = ?
              AND status = 'ACCEPTED'
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.autoCommit = false
            try {
                if (!connection.lockActiveCourier(courierId, authVersion)) {
                    connection.rollback()
                    return@withContext false
                }
                val updated = connection.prepareStatement(sql).use { statement ->
                    statement.setObject(1, orderId)
                    statement.setObject(2, courierId)
                    statement.executeUpdate() == 1
                }
                if (updated) OrderNotificationService.notifyManager(connection, orderId, NotificationType.DELIVERY_STARTED)
                connection.commit()
                updated
            } catch (e: Exception) {
                connection.rollback()
                throw e
            }
        }
    }

    suspend fun completeDelivery(
        orderId: UUID,
        courierId: UUID,
        authVersion: Long
    ): Boolean = withContext(Dispatchers.IO) {

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {
                if (!connection.lockActiveCourier(courierId, authVersion)) {
                    connection.rollback()
                    return@withContext false
                }

                // Lock before reading financial state; payments and decisions use the same order lock.
                val eligible = connection.prepareStatement("SELECT id FROM orders WHERE id = ? AND courier_id = ? AND status = 'ON_THE_WAY' FOR UPDATE").use { s ->
                    s.setObject(1, orderId); s.setObject(2, courierId); s.executeQuery().use { it.next() }
                }
                if (!eligible) { connection.rollback(); return@withContext false }
                val financial = com.orderflow.payments.readLockedPaymentSummary(connection, orderId)
                if (financial.remainingAmount > 0 && financial.paymentIssueStatus in setOf("OPEN", "REQUIRE_FULL", "REJECTED")) {
                    connection.rollback(); return@withContext false
                }
                // 1. Complete the order

                val orderSql = """
                    UPDATE orders
                    SET
                        status = 'DELIVERED',
                        delivered_at = NOW(),
                        updated_at = NOW()
                    WHERE id = ?
                      AND courier_id = ?
                      AND status = 'ON_THE_WAY'
                    RETURNING courier_reward
                """.trimIndent()

                val reward = connection
                    .prepareStatement(orderSql)
                    .use { statement ->

                        statement.setObject(1, orderId)
                        statement.setObject(2, courierId)

                        statement.executeQuery().use { result ->

                            if (result.next()) {
                                result.getLong("courier_reward")
                            } else {
                                null
                            }
                        }
                    }

                if (reward == null) {

                    connection.rollback()

                    return@withContext false
                }

                if (reward > 0) {

                    // 2. Update courier wallet

                    val walletSql = """
                        UPDATE wallets
                        SET
                            total_earnings =
                                total_earnings + ?,
                            updated_at = NOW()
                        WHERE courier_id = ?
                        RETURNING id
                    """.trimIndent()

                    val walletId = connection
                        .prepareStatement(walletSql)
                        .use { statement ->

                            statement.setLong(1, reward)
                            statement.setObject(2, courierId)

                            statement.executeQuery().use { result ->

                                check(result.next()) {
                                    "Courier wallet not found"
                                }

                                result.getObject(
                                    "id",
                                    UUID::class.java
                                )
                            }
                        }

                        // 3. Create earning transaction

                    val transactionSql = """
                            INSERT INTO transactions (
                            wallet_id,
                            courier_id,
                            type,
                            amount,
                            order_id,
                            description
                            )
                            VALUES (
                            ?, ?,
                            'EARNING',
                            ?, ?, ?
                            )
                            """.trimIndent()

                    connection.prepareStatement(transactionSql).use { statement ->

                            statement.setObject(1, walletId)
                            statement.setObject(2, courierId)
                            statement.setLong(3, reward)
                            statement.setObject(4, orderId)
                            statement.setString(
                                5, "Delivery reward"
                            )

                            check(
                                statement.executeUpdate() == 1
                            )
                        }

                        // 4. Notify courier about earnings

                    WalletNotificationService.notifyEarningReceived(
                        connection = connection,
                        courierId = courierId,
                        orderId = orderId,
                        amount = reward
                    )

                }

                // Save all changes

                OrderNotificationService.notifyManager(
                    connection = connection,
                    orderId = orderId,
                    type = NotificationType.ORDER_DELIVERED
                )

                connection.commit()

                true

            } catch (e: Exception) {

                connection.rollback()

                throw e
            }
        }
    }

    private suspend fun changeStatusWithNotification(
        orderId: UUID,
        courierId: UUID,
        authVersion: Long,
        type: NotificationType
    ): Boolean = withContext(Dispatchers.IO) {

        val sql = when (type) {

            NotificationType.ORDER_ACCEPTED -> """
            UPDATE orders
            SET
                status = 'ACCEPTED',
                courier_id = ?,
                accepted_at = NOW(),
                updated_at = NOW()
            WHERE id = ?
              AND status = 'AVAILABLE'
              AND courier_id IS NULL
              AND delivery_method = 'COURIER_DELIVERY'
        """.trimIndent()

            NotificationType.ORDER_RELEASED -> """
            UPDATE orders
            SET
                status = 'AVAILABLE',
                courier_id = NULL,
                accepted_at = NULL,
                updated_at = NOW()
            WHERE courier_id = ?
              AND id = ?
              AND status = 'ACCEPTED'
        """.trimIndent()

            else -> error(
                "Unsupported status notification: $type"
            )
        }

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {
                if (!connection.lockActiveCourier(courierId, authVersion)) {
                    connection.rollback()
                    return@withContext false
                }

                val updated =
                    connection.prepareStatement(sql)
                        .use { statement ->

                            statement.setObject(1, courierId)
                            statement.setObject(2, orderId)

                            statement.executeUpdate() == 1
                        }

                if (updated) {

                    OrderNotificationService.notifyManager(
                        connection = connection,
                        orderId = orderId,
                        type = type
                    )
                }

                connection.commit()

                updated

            } catch (exception: Exception) {

                connection.rollback()

                throw exception
            }
        }
    }

}