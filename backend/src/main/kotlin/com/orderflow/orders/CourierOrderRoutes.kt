package com.orderflow.orders

import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable

@Serializable
data class AvailableOrderResponse(
    val id: String,
    val orderNumber: String,
    val totalAmount: Long,
    val courierReward: Long,
    val totalQuantity: Long,
    val createdAt: String,
    val scheduledDeliveryAt: String?,
    val status: String
)

fun Application.configureCourierOrderRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = CourierOrderRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            get("/courier/orders/available") {

                if (!call.requireRole(UserRole.COURIER)) {
                    return@get
                }

                val limit = (
                        call.request.queryParameters["limit"]
                            ?: "50"
                        ).toIntOrNull()

                val offset = (
                        call.request.queryParameters["offset"]
                            ?: "0"
                        ).toIntOrNull()

                if (
                    limit == null ||
                    limit !in 1..100 ||
                    offset == null ||
                    offset < 0
                ) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid pagination")
                    )
                    return@get
                }

                val orders = repository.findAvailableOrders(
                    limit = limit,
                    offset = offset
                )

                val response = orders.map { order ->

                    AvailableOrderResponse(
                        id = order.id.toString(),
                        orderNumber = order.orderNumber,
                        totalAmount = order.totalAmount,
                        courierReward = order.courierReward,
                        totalQuantity = order.totalQuantity,
                        createdAt = order.createdAt.toString(),
                        scheduledDeliveryAt =
                            order.scheduledDeliveryAt?.toString(),
                        status = "AVAILABLE"
                    )
                }

                call.respond(
                    HttpStatusCode.OK,
                    response
                )
            }
        }
    }
}
