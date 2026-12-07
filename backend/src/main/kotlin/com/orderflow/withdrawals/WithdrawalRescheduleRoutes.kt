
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
import java.time.OffsetDateTime
import java.util.UUID

@Serializable
data class RequestRescheduleRequest(
    val reason: String
)

@Serializable
data class RescheduleWithdrawalRequest(
    val scheduledAt: String,
    val meetingLocation: String? = null,
    val managerNote: String? = null,
    val reason: String = "Meeting rescheduled"
)

fun Application.configureWithdrawalRescheduleRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository =
        WithdrawalRescheduleRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            // Courier requests reschedule

            patch(
                "/courier/wallet/withdrawals/{id}/request-reschedule"
            ) {

                if (!call.requireRole(UserRole.COURIER)) {
                    return@patch
                }

                val courier =
                    call.principal<AuthenticatedUser>()!!

                val withdrawalId =
                    call.getRescheduleWithdrawalId()
                        ?: return@patch

                val request =
                    call.receiveRescheduleBody<
                            RequestRescheduleRequest
                            >() ?: return@patch

                val reason = request.reason.trim()

                if (
                    reason.isBlank() ||
                    reason.length > 1000
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Invalid reschedule reason"
                        )
                    )

                    return@patch
                }

                val success = repository.requestReschedule(
                    withdrawalId = withdrawalId,
                    courierId = courier.id,
                    reason = reason
                )

                call.respondRescheduleResult(
                    success = success,
                    withdrawalId = withdrawalId,
                    status = "RESCHEDULE_REQUESTED",
                    successMessage =
                        "Reschedule requested successfully"
                )
            }

            // Manager reschedules withdrawal

            patch("/manager/withdrawals/{id}/reschedule") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@patch
                }

                val manager =
                    call.principal<AuthenticatedUser>()!!

                val withdrawalId =
                    call.getRescheduleWithdrawalId()
                        ?: return@patch

                val request =
                    call.receiveRescheduleBody<
                            RescheduleWithdrawalRequest
                            >() ?: return@patch

                val scheduledAt = runCatching {

                    OffsetDateTime.parse(
                        request.scheduledAt
                    )

                }.getOrNull()

                if (
                    scheduledAt == null ||
                    !scheduledAt.isAfter(
                        OffsetDateTime.now()
                    )
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Scheduled date must be in the future"
                        )
                    )

                    return@patch
                }

                val meetingLocation =
                    request.meetingLocation?.trim()

                val managerNote =
                    request.managerNote?.trim()

                val reason = request.reason.trim()

                if (
                    (meetingLocation?.length ?: 0) > 200 ||
                    (managerNote?.length ?: 0) > 1000 ||
                    reason.isBlank() ||
                    reason.length > 1000
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Invalid meeting information"
                        )
                    )

                    return@patch
                }

                val success =
                    repository.rescheduleWithdrawal(
                        withdrawalId = withdrawalId,
                        managerId = manager.id,
                        scheduledAt = scheduledAt,
                        meetingLocation = meetingLocation,
                        managerNote = managerNote,
                        reason = reason
                    )

                call.respondRescheduleResult(
                    success = success,
                    withdrawalId = withdrawalId,
                    status = "RESCHEDULED",
                    successMessage =
                        "Withdrawal rescheduled successfully"
                )
            }
        }
    }
}

private suspend fun ApplicationCall
        .getRescheduleWithdrawalId(): UUID? {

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

private suspend inline fun <reified T : Any>
        ApplicationCall.receiveRescheduleBody(): T? {

    return try {

        receive<T>()

    } catch (e: BadRequestException) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid request")
        )

        null

    } catch (e: ContentTransformationException) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid request")
        )

        null

    } catch (e: SerializationException) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid request")
        )

        null
    }
}

private suspend fun ApplicationCall.respondRescheduleResult(
    success: Boolean,
    withdrawalId: UUID,
    status: String,
    successMessage: String
) {

    if (!success) {

        respond(
            HttpStatusCode.Conflict,
            ErrorResponse(
                "Withdrawal cannot be rescheduled"
            )
        )

        return
    }

    application.log.info(successMessage)

    response.headers.append(
        HttpHeaders.CacheControl,
        "no-store"
    )

    respond(
        HttpStatusCode.OK,
        WithdrawalActionResponse(
            withdrawalId = withdrawalId.toString(),
            status = status,
            message = successMessage
        )
    )
}
