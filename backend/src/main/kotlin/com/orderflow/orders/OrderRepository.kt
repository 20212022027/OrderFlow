package com.orderflow.orders

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource
import com.orderflow.notifications.OrderNotificationService

data class OrderItemInput(
    val productId: UUID,
    val quantity: Int
)

data class OrderItemRecord(
    val id: UUID,
    val productId: UUID,
    val productName: String,
    val quantity: Int,
    val unitPrice: Long
) {
    val totalPrice: Long
        get() = Math.multiplyExact(
            unitPrice,
            quantity.toLong()
        )
}

data class OrderRecord(
    val id: UUID,
    val orderNumber: String,
    val customerName: String,
    val customerPhone: String,
    val deliveryAddress: String,
    val items: List<OrderItemRecord>,
    val courierReward: Long,
    val managerId: UUID,
    val courierId: UUID?,
    val status: String,
    val notes: String,
    val createdAt: OffsetDateTime,
    val scheduledDeliveryAt: OffsetDateTime?,
    val courierFirstName: String? = null,
    val courierLastName: String? = null,
    val deliveryMethod: String = "COURIER_DELIVERY"
) {
    val totalAmount: Long
        get() = items.fold(0L) { total, item ->
            Math.addExact(total, item.totalPrice)
        }
}

class OrderProductUnavailableException(
    val productId: UUID
) : Exception("Product is unavailable")

class OrderCustomerUnavailableException : Exception("Customer unavailable")

class OrderRepository(
    private val dataSource: DataSource
) {

    suspend fun createOrder(
        customerName: String,
        customerPhone: String,
        deliveryAddress: String,
        items: List<OrderItemInput>,
        courierReward: Long,
        managerId: UUID,
        notes: String = "",
        scheduledDeliveryAt: OffsetDateTime? = null,
        deliveryMethod: String = "COURIER_DELIVERY",
        customerId: UUID? = null
    ): OrderRecord = withContext(Dispatchers.IO) {

        require(items.isNotEmpty())
        require(items.all { it.quantity > 0 })
        require(courierReward >= 0)
        require(deliveryMethod in setOf("COURIER_DELIVERY", "SELF_PICKUP"))
        require(deliveryMethod != "SELF_PICKUP" || courierReward == 0L)
        require(
            items.map { it.productId }.distinct().size ==
                    items.size
        )

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                if (customerId != null) {
                    connection.prepareStatement("SELECT id FROM customers WHERE id=? AND manager_id=? AND is_active FOR SHARE").use { q ->
                        q.setObject(1, customerId); q.setObject(2, managerId)
                        q.executeQuery().use { if (!it.next()) throw OrderCustomerUnavailableException() }
                    }
                }
                val orderItems =
                    mutableListOf<OrderItemRecord>()

                val productSql = """
                    SELECT id, name, price
                    FROM products
                    WHERE id = ?
                      AND is_active = TRUE
                    FOR SHARE
                """.trimIndent()

                connection.prepareStatement(productSql)
                    .use { statement ->

                        for (item in items.sortedBy {
                            it.productId
                        }) {

                            statement.setObject(
                                1,
                                item.productId
                            )

                            statement.executeQuery()
                                .use { result ->

                                    if (!result.next()) {
                                        throw OrderProductUnavailableException(
                                            item.productId
                                        )
                                    }

                                    orderItems.add(
                                        OrderItemRecord(
                                            id = UUID.randomUUID(),
                                            productId = item.productId,
                                            productName =
                                                result.getString("name"),
                                            quantity = item.quantity,
                                            unitPrice =
                                                result.getLong("price")
                                        )
                                    )
                                }
                        }
                    }

                // Validate total amount before saving

                val totalAmount = orderItems.fold(0L) { total, item ->
                    Math.addExact(total, item.totalPrice)
                }
                require(CourierRewardPolicy.allows(totalAmount, courierReward)) { "Courier reward exceeds 20% of order total" }

                val orderId = UUID.randomUUID()
                val number = connection.createStatement().use { s ->
                    s.executeQuery("SELECT nextval('orderflow_order_number_seq')").use { r -> check(r.next()); r.getLong(1) }
                }
                val orderNumber = "ORD-" + number.toString().padStart(6, '0')

                val orderSql = """
                    INSERT INTO orders (
                        id,
                        order_number,
                        customer_name,
                        customer_phone,
                        delivery_address,
                        courier_reward,
                        manager_id,
                        status,
                        notes,
                        scheduled_delivery_at, delivery_method, customer_id
                    )
                    VALUES (
                        ?, ?, ?, ?, ?, ?, ?,
                        'AVAILABLE', ?, ?, ?, ?
                    )
                    RETURNING created_at
                """.trimIndent()

                val createdAt = connection
                    .prepareStatement(orderSql)
                    .use { statement ->

                        statement.setObject(1, orderId)
                        statement.setString(2, orderNumber)
                        statement.setString(3, customerName)
                        statement.setString(4, customerPhone)
                        statement.setString(5, deliveryAddress)
                        statement.setLong(6, courierReward)
                        statement.setObject(7, managerId)
                        statement.setString(8, notes)
                        statement.setObject(
                            9,
                            scheduledDeliveryAt
                        )

                        statement.setString(10, deliveryMethod)
                        statement.setObject(11, customerId)
                        statement.executeQuery()
                            .use { result ->
                                check(result.next())

                                result.getObject(
                                    "created_at",
                                    OffsetDateTime::class.java
                                )
                            }
                    }

                val itemSql = """
                    INSERT INTO order_items (
                        id,
                        order_id,
                        product_id,
                        product_name,
                        quantity,
                        unit_price
                    )
                    VALUES (?, ?, ?, ?, ?, ?)
                """.trimIndent()

                connection.prepareStatement(itemSql)
                    .use { statement ->

                        for (item in orderItems) {

                            statement.setObject(1, item.id)
                            statement.setObject(2, orderId)
                            statement.setObject(3, item.productId)
                            statement.setString(4, item.productName)
                            statement.setInt(5, item.quantity)
                            statement.setLong(6, item.unitPrice)

                            statement.addBatch()
                        }

                        statement.executeBatch()
                    }

                if (deliveryMethod == "COURIER_DELIVERY") OrderNotificationService.notifyNewOrder(
                    connection = connection,
                    orderId = orderId
                )

                connection.commit()

                OrderRecord(
                    id = orderId,
                    orderNumber = orderNumber,
                    customerName = customerName,
                    customerPhone = customerPhone,
                    deliveryAddress = deliveryAddress,
                    items = orderItems,
                    courierReward = courierReward,
                    managerId = managerId,
                    courierId = null,
                    status = "AVAILABLE",
                    notes = notes,
                    createdAt = createdAt,
                    scheduledDeliveryAt =
                        scheduledDeliveryAt,
                    deliveryMethod = deliveryMethod
                )

            } catch (e: Exception) {
                connection.rollback()
                throw e
            }
        }
    }
}
