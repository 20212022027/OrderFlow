
package com.orderflow.orders

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.util.UUID

fun Application.configureManagerOrderRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = OrderQueryRepository(dataSource)

    val allowedStatuses = setOf(
        "AVAILABLE",
        "ACCEPTED",
        "ON_THE_WAY",
        "DELIVERED",
        "CANCELLED"
    )

    routing {
        authenticate("orderflow-jwt") {

            // Get all manager orders

            get("/manager/orders") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@get
                }

                val manager =
                    call.principal<AuthenticatedUser>()!!

                val status = call.request
                    .queryParameters["status"]
                    ?.trim()
                    ?.uppercase()

                if (
                    status != null &&
                    status !in allowedStatuses
                ) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid order status")
                    )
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

                val orders = repository.findManagerOrders(
                    managerId = manager.scopeId,
                    status = status,
                    limit = limit,
                    offset = offset
                )

                call.respond(
                    HttpStatusCode.OK,
                    orders.map { it.toResponse() }
                )
            }

            // Get order details

            get("/manager/orders/{id}") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@get
                }

                val manager =
                    call.principal<AuthenticatedUser>()!!

                val orderId = runCatching {
                    UUID.fromString(call.parameters["id"])
                }.getOrNull()

                if (orderId == null) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid order ID")
                    )
                    return@get
                }

                val order = repository.findManagerOrderById(
                    managerId = manager.scopeId,
                    orderId = orderId
                )

                if (order == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse("Order not found")
                    )
                    return@get
                }

                call.respond(
                    HttpStatusCode.OK,
                    order.toResponse()
                )
            }
        }
    }
}
