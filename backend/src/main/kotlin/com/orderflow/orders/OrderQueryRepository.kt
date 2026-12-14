
package com.orderflow.orders

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

class OrderQueryRepository(
    private val dataSource: DataSource
) {

    suspend fun findManagerOrderById(
        managerId: UUID,
        orderId: UUID
    ): OrderRecord? {

        return findManagerOrders(
            managerId = managerId,
            orderId = orderId,
            limit = 1
        ).firstOrNull()
    }

    suspend fun findManagerOrders(
        managerId: UUID,
        status: String? = null,
        limit: Int = 50,
        offset: Int = 0,
        orderId: UUID? = null
    ): List<OrderRecord> = withContext(Dispatchers.IO) {

        val sql = """
            WITH selected_orders AS (
                SELECT *
                FROM orders
                WHERE manager_id = ?
                  AND (?::VARCHAR IS NULL OR status = ?)
                  AND (?::UUID IS NULL OR id = ?)
                ORDER BY created_at DESC, id DESC
                LIMIT ? OFFSET ?
            )
            SELECT
                o.*,
                i.id AS item_id,
                i.product_id,
                i.product_name,
                i.quantity,
                i.unit_price
            FROM selected_orders o
            LEFT JOIN order_items i
                ON i.order_id = o.id
            ORDER BY o.created_at DESC, o.id DESC, i.id
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use { statement ->

                statement.setObject(1, managerId)
                statement.setString(2, status)
                statement.setString(3, status)
                statement.setObject(4, orderId)
                statement.setObject(5, orderId)
                statement.setInt(6, limit)
                statement.setInt(7, offset)

                statement.executeQuery().use { result ->

                    val orders = linkedMapOf<
                            UUID,
                            Pair<OrderRecord, MutableList<OrderItemRecord>>
                            >()

                    while (result.next()) {

                        val currentOrderId = result.getObject(
                            "id",
                            UUID::class.java
                        )

                        val entry = orders.getOrPut(currentOrderId) {

                            val items =
                                mutableListOf<OrderItemRecord>()

                            val order = OrderRecord(
                                id = currentOrderId,
                                orderNumber =
                                    result.getString("order_number"),
                                customerName =
                                    result.getString("customer_name"),
                                customerPhone =
                                    result.getString("customer_phone"),
                                deliveryAddress =
                                    result.getString("delivery_address"),
                                items = items,
                                courierReward =
                                    result.getLong("courier_reward"),
                                managerId = result.getObject(
                                    "manager_id",
                                    UUID::class.java
                                ),
                                courierFirstName = result.getString("courier_first_name"),
                                courierLastName = result.getString("courier_last_name"),
                                deliveryMethod = result.getString("delivery_method"),
                                courierId = result.getObject(
                                    "courier_id",
                                    UUID::class.java
                                ),
                                status =
                                    result.getString("status"),
                                notes =
                                    result.getString("notes"),
                                createdAt = result.getObject(
                                    "created_at",
                                    OffsetDateTime::class.java
                                ),
                                scheduledDeliveryAt = result.getObject(
                                    "scheduled_delivery_at",
                                    OffsetDateTime::class.java
                                )
                            )

                            order to items
                        }

                        val itemId = result.getObject(
                            "item_id",
                            UUID::class.java
                        )

                        if (itemId != null) {

                            entry.second.add(
                                OrderItemRecord(
                                    id = itemId,
                                    productId = result.getObject(
                                        "product_id",
                                        UUID::class.java
                                    ),
                                    productName =
                                        result.getString("product_name"),
                                    quantity =
                                        result.getInt("quantity"),
                                    unitPrice =
                                        result.getLong("unit_price")
                                )
                            )
                        }
                    }

                    orders.values.map { it.first }
                }
            }
        }
    }
}
