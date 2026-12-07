
package com.orderflow.orders

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.sql.DataSource
import com.orderflow.notifications.OrderNotificationService

class OrderCancellationRepository(
    private val dataSource: DataSource
) {

    suspend fun cancelOrder(
        orderId: UUID,
        managerId: UUID
    ): Boolean = withContext(Dispatchers.IO) {

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                // Lock and validate the order

                val lockSql = """
                    SELECT id
                    FROM orders
                    WHERE id = ?
                      AND manager_id = ?
                      AND status IN (
                          'AVAILABLE',
                          'ACCEPTED'
                      )
                    FOR UPDATE
                """.trimIndent()

                val canCancel = connection
                    .prepareStatement(lockSql)
                    .use { statement ->

                        statement.setObject(1, orderId)
                        statement.setObject(2, managerId)

                        statement.executeQuery().use {
                            it.next()
                        }
                    }

                if (!canCancel) {

                    connection.rollback()

                    return@withContext false
                }

                // Cancel only unpaid orders

                val cancelSql = """
                    UPDATE orders
                    SET
                        status = 'CANCELLED',
                        cancelled_at = NOW(),
                        updated_at = NOW()
                    WHERE id = ?
                      AND manager_id = ?
                      AND NOT EXISTS (
                          SELECT 1
                          FROM payments
                          WHERE order_id = ?
                      )
                """.trimIndent()

                val cancelled = connection
                    .prepareStatement(cancelSql)
                    .use { statement ->

                        statement.setObject(1, orderId)
                        statement.setObject(2, managerId)
                        statement.setObject(3, orderId)

                        statement.executeUpdate() == 1
                    }

                if (!cancelled) {

                    connection.rollback()

                    return@withContext false
                }

                OrderNotificationService.notifyOrderCancelled(
                    connection = connection,
                    orderId = orderId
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
