package com.orderflow.orders

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

data class AvailableOrderRecord(
    val id: UUID,
    val orderNumber: String,
    val totalAmount: Long,
    val courierReward: Long,
    val totalQuantity: Long,
    val createdAt: OffsetDateTime,
    val scheduledDeliveryAt: OffsetDateTime?
)

class CourierOrderRepository(
    private val dataSource: DataSource
) {

    suspend fun findAvailableOrders(
        limit: Int = 50,
        offset: Int = 0
    ): List<AvailableOrderRecord> =
        withContext(Dispatchers.IO) {

            val sql = """
                WITH selected_orders AS (
                    SELECT *
                    FROM orders
                    WHERE status = 'AVAILABLE'
                      AND courier_id IS NULL
                      AND delivery_method = 'COURIER_DELIVERY'
                    ORDER BY created_at DESC, id DESC
                    LIMIT ? OFFSET ?
                )
                SELECT
                    o.id,
                    o.display_id AS order_number,
                    o.courier_reward,
                    o.created_at,
                    o.scheduled_delivery_at,
                    COALESCE(
                        SUM(i.quantity::NUMERIC * i.unit_price),
                        0
                    ) AS total_amount,
                    COALESCE(
                        SUM(i.quantity),
                        0
                    ) AS total_quantity
                FROM selected_orders o
                LEFT JOIN order_items i
                    ON i.order_id = o.id
                GROUP BY
                    o.id,
                    o.display_id,
                    o.courier_reward,
                    o.created_at,
                    o.scheduled_delivery_at
                ORDER BY o.created_at DESC, o.id DESC
            """.trimIndent()

            dataSource.connection.use { connection ->
                connection.prepareStatement(sql)
                    .use { statement ->

                        statement.setInt(1, limit)
                        statement.setInt(2, offset)

                        statement.executeQuery().use { result ->

                            val orders =
                                mutableListOf<AvailableOrderRecord>()

                            while (result.next()) {

                                orders.add(
                                    AvailableOrderRecord(
                                        id = result.getObject(
                                            "id",
                                            UUID::class.java
                                        ),
                                        orderNumber =
                                            result.getString(
                                                "order_number"
                                            ),
                                        totalAmount =
                                            result.getLong(
                                                "total_amount"
                                            ),
                                        courierReward =
                                            result.getLong(
                                                "courier_reward"
                                            ),
                                        totalQuantity =
                                            result.getLong(
                                                "total_quantity"
                                            ),
                                        createdAt =
                                            result.getObject(
                                                "created_at",
                                                OffsetDateTime::class.java
                                            ),
                                        scheduledDeliveryAt =
                                            result.getObject(
                                                "scheduled_delivery_at",
                                                OffsetDateTime::class.java
                                            )
                                    )
                                )
                            }

                            orders
                        }
                    }
            }
        }
}
