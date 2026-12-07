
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
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.patch
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.util.UUID

@Serializable
data class CloseWithdrawalRequest(
    val reason: String
)

fun Application.configureWithdrawalCancellationRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository =
        WithdrawalCancellationRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            patch(
                "/courier/wallet/withdrawals/{id}/cancel"
            ) {

                if (!call.requireRole(UserRole.COURIER)) {
                    return@patch
                }

                val courier =
                    call.principal<AuthenticatedUser>()!!

                val withdrawalId =
                    call.getCancellationWithdrawalId()
                        ?: return@patch

                val reason =
                    call.receiveCancellationReason()
                        ?: return@patch

                val cancelled = repository.cancelByCourier(
                    withdrawalId = withdrawalId,
                    courierId = courier.id,
                    reason = reason
                )

                call.respondCancellationResult(
                    success = cancelled,
                    withdrawalId = withdrawalId,
                    status = "CANCELLED",
                    message =
                        "Withdrawal cancelled successfully"
                )
            }

            patch("/manager/withdrawals/{id}/reject") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@patch
                }

                val manager =
                    call.principal<AuthenticatedUser>()!!

                val withdrawalId =
                    call.getCancellationWithdrawalId()
                        ?: return@patch

                val reason =
                    call.receiveCancellationReason()
                        ?: return@patch

                val rejected = repository.rejectByManager(
                    withdrawalId = withdrawalId,
                    managerId = manager.id,
                    reason = reason
                )

                call.respondCancellationResult(
                    success = rejected,
                    withdrawalId = withdrawalId,
                    status = "REJECTED",
                    message =
                        "Withdrawal rejected successfully"
                )
            }
        }
    }
}

private suspend fun ApplicationCall
        .getCancellationWithdrawalId(): UUID? {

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

private suspend fun ApplicationCall
        .receiveCancellationReason(): String? {

    val request = try {

        receive<CloseWithdrawalRequest>()

    } catch (e: BadRequestException) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid request")
        )

        return null

    } catch (e: ContentTransformationException) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid request")
        )

        return null

    } catch (e: SerializationException) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid request")
        )

        return null
    }

    val reason = request.reason.trim()

    if (
        reason.isBlank() ||
        reason.length > 1000
    ) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid reason")
        )

        return null
    }

    return reason
}

private suspend fun ApplicationCall
        .respondCancellationResult(
    success: Boolean,
    withdrawalId: UUID,
    status: String,
    message: String
) {

    response.headers.append(
        HttpHeaders.CacheControl,
        "no-store"
    )

    if (!success) {

        respond(
            HttpStatusCode.Conflict,
            ErrorResponse(
                "Withdrawal cannot be cancelled or rejected"
            )
        )

        return
    }

    application.log.info(message)

    respond(
        HttpStatusCode.OK,
        WithdrawalActionResponse(
            withdrawalId = withdrawalId.toString(),
            status = status,
            message = message
        )
    )
}
