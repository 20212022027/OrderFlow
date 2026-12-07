package com.orderflow.orders

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import java.util.Locale
import java.util.UUID

fun Application.configureCourierMyOrderRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository =
        CourierMyOrderRepository(dataSource)

    val allowedStatuses = setOf(
        "ACCEPTED",
        "ON_THE_WAY",
        "DELIVERED",
        "CANCELLED"
    )

    routing {
        authenticate("orderflow-jwt") {


            get("/courier/orders") {

                if (!call.requireRole(UserRole.COURIER)) {
                    return@get
                }

                val user =
                    call.principal<AuthenticatedUser>()!!

                val status =
                    call.request.queryParameters["status"]
                        ?.trim()
                        ?.uppercase(Locale.ROOT)

                if (status != null && status !in allowedStatuses) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid order status")
                    )

                    return@get
                }

                val limit = (
                        call.request.queryParameters["limit"] ?: "50"
                        ).toIntOrNull()

                val offset = (
                        call.request.queryParameters["offset"] ?: "0"
                        ).toIntOrNull()

                if (
                    limit == null ||
                    limit !in 1..100 ||
                    offset == null ||
                    offset < 0
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid pagination parameters")
                    )

                    return@get
                }

                val orders = repository.findMyOrders(
                    courierId = user.id,
                    status = status,
                    limit = limit,
                    offset = offset
                )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    orders.map { it.toResponse() }
                )
            }

            get("/courier/orders/{id}") {

                if (!call.requireRole(UserRole.COURIER)) {
                    return@get
                }

                val user =
                    call.principal<AuthenticatedUser>()!!

                val orderId = call.parameters["id"]?.let {

                    runCatching {
                        UUID.fromString(it)
                    }.getOrNull()
                }

                if (orderId == null) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid order ID")
                    )

                    return@get
                }

                val order = repository.findMyOrderById(
                    courierId = user.id,
                    orderId = orderId
                )

                if (order == null) {

                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse("Order not found")
                    )

                    return@get
                }

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    order.toResponse()
                )
            }

        }
    }
}
