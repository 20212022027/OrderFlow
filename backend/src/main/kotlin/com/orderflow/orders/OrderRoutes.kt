package com.orderflow.orders

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.time.OffsetDateTime
import java.util.UUID

@Serializable
data class CreateOrderItemRequest(
    val productId: String,
    val quantity: Int
)

@Serializable
data class CreateOrderRequest(
    val customerName: String,
    val customerPhone: String,
    val deliveryAddress: String,
    val items: List<CreateOrderItemRequest>,
    val courierReward: Long,
    val notes: String = "",
    val scheduledDeliveryAt: String? = null,
    val deliveryMethod: String = "COURIER_DELIVERY",
    val customerId: String? = null
)

@Serializable
data class OrderItemResponse(
    val id: String,
    val productId: String,
    val productName: String,
    val quantity: Int,
    val unitPrice: Long,
    val totalPrice: Long
)

@Serializable
data class OrderResponse(
    val id: String,
    val orderNumber: String,
    val customerName: String,
    val customerPhone: String,
    val deliveryAddress: String,
    val items: List<OrderItemResponse>,
    val totalAmount: Long,
    val courierReward: Long,
    val managerId: String,
    val courierId: String?,
    val status: String,
    val notes: String,
    val createdAt: String,
    val scheduledDeliveryAt: String?,
    val courierFirstName: String? = null,
    val courierLastName: String? = null,
    val deliveryMethod: String = "COURIER_DELIVERY"
)

fun OrderRecord.toResponse(): OrderResponse {
    return OrderResponse(
        id = id.toString(),
        orderNumber = orderNumber,
        customerName = customerName,
        customerPhone = customerPhone,
        deliveryAddress = deliveryAddress,
        items = items.map {
            OrderItemResponse(
                id = it.id.toString(),
                productId = it.productId.toString(),
                productName = it.productName,
                quantity = it.quantity,
                unitPrice = it.unitPrice,
                totalPrice = it.totalPrice
            )
        },
        totalAmount = totalAmount,
        courierReward = courierReward,
        managerId = managerId.toString(),
        courierId = courierId?.toString(),
        status = status,
        notes = notes,
        createdAt = createdAt.toString(),
        scheduledDeliveryAt =
            scheduledDeliveryAt?.toString(),
        courierFirstName = courierFirstName,
        courierLastName = courierLastName,
        deliveryMethod = deliveryMethod
    )
}

fun Application.configureOrderRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = OrderRepository(dataSource)
    com.orderflow.business.configureBusinessRoutes(this, dataSource)

    routing {
        authenticate("orderflow-jwt") {

            post("/manager/orders") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@post
                }

                val manager =
                    call.principal<AuthenticatedUser>()!!

                val request = try {
                    call.receive<CreateOrderRequest>()
                } catch (e: BadRequestException) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )
                    return@post
                } catch (e: ContentTransformationException) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )
                    return@post
                } catch (e: SerializationException) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )
                    return@post
                }

                val customerName =
                    request.customerName.trim()

                val customerPhone =
                    request.customerPhone.trim()

                val deliveryAddress =
                    request.deliveryAddress.trim()

                val notes = request.notes.trim()

                if (
                    customerName.isBlank() ||
                    customerName.length > 200 ||
                    customerPhone.isBlank() ||
                    customerPhone.length > 30 ||
                    deliveryAddress.isBlank() ||
                    deliveryAddress.length > 1000 ||
                    notes.length > 5000 ||
                    request.items.isEmpty() ||
                    request.items.size > 100 ||
                    request.courierReward < 0 ||
                    request.deliveryMethod !in setOf("COURIER_DELIVERY", "SELF_PICKUP") ||
                    (request.deliveryMethod == "SELF_PICKUP" && request.courierReward != 0L) ||
                    request.items.any {
                        it.quantity !in 1..10000
                    }
                ) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid order data")
                    )
                    return@post
                }

                val items = try {

                    request.items.map {
                        OrderItemInput(
                            productId =
                                UUID.fromString(it.productId),
                            quantity = it.quantity
                        )
                    }

                } catch (e: IllegalArgumentException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid product ID")
                    )
                    return@post
                }

                if (
                    items.map { it.productId }
                        .distinct().size != items.size
                ) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Duplicate products")
                    )
                    return@post
                }

                val scheduledAt = try {

                    request.scheduledDeliveryAt?.let {
                        OffsetDateTime.parse(it)
                    }

                } catch (e: java.time.format.DateTimeParseException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid delivery date")
                    )
                    return@post
                }

                if (scheduledAt != null && !scheduledAt.isAfter(OffsetDateTime.now())) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Delivery date must be in the future"))
                    return@post
                }

                val customerId = try { request.customerId?.let(UUID::fromString) } catch (_: IllegalArgumentException) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid customer ID")); return@post
                }
                val order = try {

                    repository.createOrder(
                        customerName = customerName,
                        customerPhone = customerPhone,
                        deliveryAddress = deliveryAddress,
                        items = items,
                        courierReward = request.courierReward,
                        managerId = manager.scopeId,
                        notes = notes,
                        scheduledDeliveryAt = scheduledAt,
                        deliveryMethod = request.deliveryMethod,
                        customerId = customerId
                    )

                } catch (e: OrderCustomerUnavailableException) {
                    call.respond(HttpStatusCode.Conflict, ErrorResponse("Customer is unavailable")); return@post
                } catch (e: OrderProductUnavailableException) {

                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse("Product is unavailable")
                    )
                    return@post

                } catch (e: IllegalArgumentException) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid order data or courier reward (maximum 20% of order total)"))
                    return@post
                } catch (e: ArithmeticException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Order amount is too large")
                    )
                    return@post
                }

                call.application.log.info(
                    "Order created successfully"
                )

                call.respond(
                    HttpStatusCode.Created,
                    order.toResponse()
                )
            }
        }
    }
}
