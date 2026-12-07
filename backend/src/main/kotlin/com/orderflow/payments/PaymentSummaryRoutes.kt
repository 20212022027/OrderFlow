package com.orderflow.payments

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.util.UUID

fun Application.configurePaymentSummaryRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = PaymentSummaryRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            // Manager payment summary

            get("/manager/orders/{id}/payment-summary") {

                call.handlePaymentSummary(
                    repository = repository,
                    requiredRole = UserRole.MANAGER
                )
            }

            // Courier payment summary

            get("/courier/orders/{id}/payment-summary") {

                call.handlePaymentSummary(
                    repository = repository,
                    requiredRole = UserRole.COURIER
                )
            }
        }
    }
}

private suspend fun ApplicationCall.handlePaymentSummary(
    repository: PaymentSummaryRepository,
    requiredRole: UserRole
) {

    if (!requireRole(requiredRole)) {
        return
    }

    val user = principal<AuthenticatedUser>()!!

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

    val summary = repository.findPaymentSummary(
        orderId = orderId,
        userId = user.id,
        userRole = requiredRole
    )

    if (summary == null) {

        respond(
            HttpStatusCode.NotFound,
            ErrorResponse("Order not found")
        )

        return
    }

    response.headers.append(
        HttpHeaders.CacheControl,
        "no-store"
    )

    respond(
        HttpStatusCode.OK,
        summary.toResponse()
    )
}
