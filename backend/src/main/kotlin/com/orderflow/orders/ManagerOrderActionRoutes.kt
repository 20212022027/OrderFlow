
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
import io.ktor.server.response.respond
import io.ktor.server.routing.patch
import io.ktor.server.routing.routing
import java.util.UUID

fun Application.configureManagerOrderActionRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    configureOrderEditRoutes(dataSource)
    val repository =
        OrderCancellationRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            patch("/manager/orders/{id}/cancel") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@patch
                }

                val manager =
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

                    return@patch
                }

                val cancelled = repository.cancelOrder(
                    orderId = orderId,
                    managerId = manager.scopeId
                )

                if (!cancelled) {

                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(
                            "Order cannot be cancelled"
                        )
                    )

                    return@patch
                }

                call.application.log.info(
                    "Order cancelled successfully"
                )

                call.respond(
                    HttpStatusCode.OK,
                    OrderActionResponse(
                        orderId = orderId.toString(),
                        status = "CANCELLED",
                        message =
                            "Order cancelled successfully"
                    )
                )
            }
        }
    }
}
