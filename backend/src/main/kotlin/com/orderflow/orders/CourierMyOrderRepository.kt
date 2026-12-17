
package com.orderflow.orders

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

class CourierMyOrderRepository(
    private val dataSource: DataSource
) {

    private val allowedStatuses = setOf(
        "ACCEPTED",
        "ON_THE_WAY",
        "DELIVERED",
        "CANCELLED"
    )

    suspend fun findMyOrders(
        courierId: UUID,
        status: String? = null,
        limit: Int = 50,
        offset: Int = 0
    ): List<OrderRecord> {

        return findOrders(
            courierId = courierId,
            status = status,
            limit = limit,
            offset = offset
        )
    }

    suspend fun findMyOrderById(
        courierId: UUID,
        orderId: UUID
    ): OrderRecord? {

        return findOrders(
            courierId = courierId,
            orderId = orderId,
            limit = 1,
            offset = 0
        ).firstOrNull()
    }

    private suspend fun findOrders(
        courierId: UUID,
        status: String? = null,
        orderId: UUID? = null,
        limit: Int,
        offset: Int
    ): List<OrderRecord> = withContext(Dispatchers.IO) {

        require(status == null || status in allowedStatuses)
        require(limit in 1..100)
        require(offset >= 0)

        val conditions = mutableListOf(
            "o.courier_id = ?",
            """
            o.status IN (
                'ACCEPTED',
                'ON_THE_WAY',
                'DELIVERED',
                'CANCELLED'
            )
            """.trimIndent()
        )

        if (status != null) {
            conditions.add("o.status = ?")
        }

        if (orderId != null) {
            conditions.add("o.id = ?")
        }

        val sql = """
            WITH selected_orders AS (

                SELECT
                    o.id,
                    o.display_id AS order_number,
                    o.customer_name,
                    o.customer_phone,
                    o.delivery_address,
                    o.courier_reward,
                    o.manager_id,
                    o.courier_id,
                    o.courier_first_name,
                    o.courier_last_name,
                    o.status,
                    o.notes,
                    o.created_at,
                    o.scheduled_delivery_at,
                    o.delivery_method

                FROM orders o

                WHERE ${conditions.joinToString(" AND ")}

                ORDER BY o.created_at DESC, o.id DESC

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

            ORDER BY
                o.created_at DESC,
                o.id DESC,
                i.created_at ASC,
                i.id ASC
        """.trimIndent()

        dataSource.connection.use { connection ->

            connection.prepareStatement(sql)
                .use { statement ->

                    var index = 1

                    statement.setObject(index++, courierId)

                    if (status != null) {
                        statement.setString(index++, status)
                    }

                    if (orderId != null) {
                        statement.setObject(index++, orderId)
                    }

                    statement.setInt(index++, limit)
                    statement.setInt(index, offset)

                    statement.executeQuery().use { result ->

                        val orders =
                            linkedMapOf<UUID, OrderRecord>()

                        val orderItems =
                            mutableMapOf<
                                    UUID,
                                    MutableList<OrderItemRecord>
                                    >()

                        while (result.next()) {

                            val id = result.getObject(
                                "id",
                                UUID::class.java
                            )

                            if (id !in orders) {

                                orders[id] = OrderRecord(

                                    id = id,

                                    orderNumber = result.getString(
                                        "order_number"
                                    ),

                                    customerName = result.getString(
                                        "customer_name"
                                    ),

                                    customerPhone = result.getString(
                                        "customer_phone"
                                    ),

                                    deliveryAddress = result.getString(
                                        "delivery_address"
                                    ),

                                    items = emptyList(),

                                    courierReward = result.getLong(
                                        "courier_reward"
                                    ),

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

                                    status = result.getString(
                                        "status"
                                    ),

                                    notes = result.getString(
                                        "notes"
                                    ),

                                    createdAt = result.getObject(
                                        "created_at",
                                        OffsetDateTime::class.java
                                    ),

                                    scheduledDeliveryAt =
                                        result.getObject(
                                            "scheduled_delivery_at",
                                            OffsetDateTime::class.java
                                        )
                                )
                            }

                            val itemId = result.getObject(
                                "item_id",
                                UUID::class.java
                            )

                            if (itemId != null) {

                                val item = OrderItemRecord(

                                    id = itemId,

                                    productId = result.getObject(
                                        "product_id",
                                        UUID::class.java
                                    ),

                                    productName = result.getString(
                                        "product_name"
                                    ),

                                    quantity = result.getInt(
                                        "quantity"
                                    ),

                                    unitPrice = result.getLong(
                                        "unit_price"
                                    )
                                )

                                orderItems.getOrPut(id) {
                                    mutableListOf()
                                }.add(item)
                            }
                        }

                        orders.values.map { order ->

                            order.copy(
                                items = orderItems[order.id]
                                    ?.toList()
                                    ?: emptyList()
                            )
                        }
                    }
                }
        }
    }
}
