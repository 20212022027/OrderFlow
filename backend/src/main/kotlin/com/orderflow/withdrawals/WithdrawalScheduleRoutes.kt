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
data class ScheduleWithdrawalRequest(
    val scheduledAt: String,
    val meetingLocation: String? = null,
    val managerNote: String = ""
)

@Serializable
data class WithdrawalActionResponse(
    val withdrawalId: String,
    val status: String,
    val message: String
)

fun Application.configureWithdrawalScheduleRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository =
        WithdrawalScheduleRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            patch("/manager/withdrawals/{id}/schedule") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@patch
                }

                val manager =
                    call.principal<AuthenticatedUser>()!!

                val withdrawalId =
                    call.parameters["id"]?.let {

                        runCatching {
                            UUID.fromString(it)
                        }.getOrNull()
                    }

                if (withdrawalId == null) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid withdrawal ID")
                    )

                    return@patch
                }

                val request = try {

                    call.receive<ScheduleWithdrawalRequest>()

                } catch (e: BadRequestException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )

                    return@patch

                } catch (e: ContentTransformationException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )

                    return@patch

                } catch (e: SerializationException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )

                    return@patch
                }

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
                    request.meetingLocation
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }

                val managerNote =
                    request.managerNote.trim()

                if (
                    (meetingLocation?.length ?: 0) > 200 ||
                    managerNote.length > 1000
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Invalid meeting information"
                        )
                    )

                    return@patch
                }

                val scheduled =
                    repository.scheduleWithdrawal(
                        withdrawalId = withdrawalId,
                        managerId = manager.id,
                        scheduledAt = scheduledAt,
                        meetingLocation = meetingLocation,
                        managerNote = managerNote
                    )

                if (!scheduled) {

                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(
                            "Withdrawal cannot be scheduled"
                        )
                    )

                    return@patch
                }

                call.application.log.info(
                    "Cash withdrawal scheduled"
                )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    WithdrawalActionResponse(
                        withdrawalId =
                            withdrawalId.toString(),

                        status = "SCHEDULED",

                        message =
                            "Withdrawal scheduled successfully"
                    )
                )
            }
        }
    }
}
