
package com.orderflow.withdrawals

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
import io.ktor.server.application.log
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.patch
import io.ktor.server.routing.routing
import java.util.UUID

fun Application.configureWithdrawalConfirmationRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository =
        WithdrawalConfirmationRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            // Manager confirms payment

            patch("/manager/withdrawals/{id}/confirm") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@patch
                }

                val manager =
                    call.principal<AuthenticatedUser>()!!

                val withdrawalId =
                    call.getConfirmationWithdrawalId()
                        ?: return@patch

                val confirmed =
                    repository.confirmByManager(
                        withdrawalId = withdrawalId,
                        managerId = manager.id
                    )

                call.respondConfirmationResult(
                    success = confirmed,
                    withdrawalId = withdrawalId,
                    status = "AWAITING_CONFIRMATION",
                    successMessage =
                        "Manager confirmed payment"
                )
            }

            // Courier confirms receipt

            patch(
                "/courier/wallet/withdrawals/{id}/confirm"
            ) {

                if (!call.requireRole(UserRole.COURIER)) {
                    return@patch
                }

                val courier =
                    call.principal<AuthenticatedUser>()!!

                val withdrawalId =
                    call.getConfirmationWithdrawalId()
                        ?: return@patch

                val confirmed =
                    repository.confirmByCourier(
                        withdrawalId = withdrawalId,
                        courierId = courier.id
                    )

                call.respondConfirmationResult(
                    success = confirmed,
                    withdrawalId = withdrawalId,
                    status = "COMPLETED",
                    successMessage =
                        "Withdrawal completed successfully"
                )
            }
        }
    }
}

private suspend fun ApplicationCall
        .getConfirmationWithdrawalId(): UUID? {

    val withdrawalId = parameters["id"]?.let {

        runCatching {
            UUID.fromString(it)
        }.getOrNull()
    }

    if (withdrawalId == null) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid withdrawal ID")
        )
    }

    return withdrawalId
}

private suspend fun ApplicationCall.respondConfirmationResult(
    success: Boolean,
    withdrawalId: UUID,
    status: String,
    successMessage: String
) {

    response.headers.append(
        HttpHeaders.CacheControl,
        "no-store"
    )

    if (!success) {

        respond(
            HttpStatusCode.Conflict,
            ErrorResponse(
                "Withdrawal cannot be confirmed"
            )
        )

        return
    }

    application.log.info(successMessage)

    respond(
        HttpStatusCode.OK,
        WithdrawalActionResponse(
            withdrawalId = withdrawalId.toString(),
            status = status,
            message = successMessage
        )
    )
}
