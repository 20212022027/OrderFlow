
package com.orderflow.orders

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.log
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.patch
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class OrderActionResponse(
    val orderId: String,
    val status: String,
    val message: String
)

fun Application.configureCourierOrderActionRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = OrderStatusRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            // Accept order

            patch("/courier/orders/{id}/accept") {

                call.handleOrderAction(
                    newStatus = "ACCEPTED",
                    successMessage =
                        "Order accepted successfully",
                    errorMessage =
                        "Order is not available",
                    action = repository::acceptOrder
                )
            }

            // Release order

            patch("/courier/orders/{id}/release") {

                call.handleOrderAction(
                    newStatus = "AVAILABLE",
                    successMessage =
                        "Order released successfully",
                    errorMessage =
                        "Order cannot be released",
                    action = repository::releaseOrder
                )
            }

            // Start delivery

            patch("/courier/orders/{id}/start") {

                call.handleOrderAction(
                    newStatus = "ON_THE_WAY",
                    successMessage =
                        "Delivery started successfully",
                    errorMessage =
                        "Delivery cannot be started",
                    action = repository::startDelivery
                )
            }

            // Complete delivery

            patch("/courier/orders/{id}/complete") {

                call.handleOrderAction(
                    newStatus = "DELIVERED",
                    successMessage =
                        "Delivery completed successfully",
                    errorMessage =
                        "Delivery cannot be completed",
                    action = repository::completeDelivery
                )
            }
        }
    }
}

private suspend fun ApplicationCall.handleOrderAction(
    newStatus: String,
    successMessage: String,
    errorMessage: String,
    action: suspend (UUID, UUID, Long) -> Boolean
) {

    if (!requireRole(UserRole.COURIER)) {
        return
    }

    val courier = principal<AuthenticatedUser>()!!

    val orderId = parameters["id"]?.let {
        runCatching {
            UUID.fromString(it)
        }.getOrNull()
    }

    if (orderId == null) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid order ID")
        )

        return
    }

    val success = action(
        orderId,
        courier.id,
        courier.authVersion
    )

    if (!success) {

        respond(
            HttpStatusCode.Conflict,
            ErrorResponse(errorMessage)
        )

        return
    }

    application.log.info(successMessage)

    respond(
        HttpStatusCode.OK,
        OrderActionResponse(
            orderId = orderId.toString(),
            status = newStatus,
            message = successMessage
        )
    )
}
