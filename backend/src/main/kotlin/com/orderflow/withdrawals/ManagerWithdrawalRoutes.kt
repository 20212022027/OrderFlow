
package com.orderflow.withdrawals

import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import java.util.Locale
import java.util.UUID

fun Application.configureManagerWithdrawalRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository =
        ManagerWithdrawalRepository(dataSource)

    val allowedStatuses = setOf(
        "PENDING",
        "SCHEDULED",
        "RESCHEDULE_REQUESTED",
        "RESCHEDULED",
        "PROCESSING",
        "AWAITING_CONFIRMATION",
        "COMPLETED",
        "REJECTED",
        "CANCELLED"
    )

    val allowedMethods = setOf(
        "CASH",
        "BANK_TRANSFER"
    )

    routing {
        authenticate("orderflow-jwt") {

            // Get all withdrawal requests

            get("/manager/withdrawals") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@get
                }

                val status = call.request
                    .queryParameters["status"]
                    ?.trim()
                    ?.uppercase(Locale.ROOT)

                val method = call.request
                    .queryParameters["method"]
                    ?.trim()
                    ?.uppercase(Locale.ROOT)

                if (
                    status != null &&
                    status !in allowedStatuses
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Invalid withdrawal status"
                        )
                    )

                    return@get
                }

                if (
                    method != null &&
                    method !in allowedMethods
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Invalid withdrawal method"
                        )
                    )

                    return@get
                }

                val courierIdParam = call.request
                    .queryParameters["courierId"]

                val courierId = courierIdParam?.let {

                    runCatching {
                        UUID.fromString(it)
                    }.getOrNull()
                }

                if (
                    courierIdParam != null &&
                    courierId == null
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid courier ID")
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

                val withdrawals = repository.findWithdrawals(
                    status = status,
                    method = method,
                    courierId = courierId,
                    limit = limit,
                    offset = offset
                )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    withdrawals
                )
            }

            // Get withdrawal details

            get("/manager/withdrawals/{id}") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@get
                }

                val withdrawalId =
                    call.parameters["id"]?.let {

                        runCatching {
                            UUID.fromString(it)
                        }.getOrNull()
                    }

                if (withdrawalId == null) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Invalid withdrawal ID"
                        )
                    )

                    return@get
                }

                val withdrawal =
                    repository.findWithdrawalById(
                        withdrawalId
                    )

                if (withdrawal == null) {

                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse(
                            "Withdrawal request not found"
                        )
                    )

                    return@get
                }

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    withdrawal
                )
            }

            // Get courier wallets

            get("/manager/wallets") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@get
                }

                val courierIdParam = call.request
                    .queryParameters["courierId"]

                val courierId = courierIdParam?.let {

                    runCatching {
                        UUID.fromString(it)
                    }.getOrNull()
                }

                if (
                    courierIdParam != null &&
                    courierId == null
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid courier ID")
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

                val wallets = repository.findWallets(
                    courierId = courierId,
                    limit = limit,
                    offset = offset
                )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    wallets
                )
            }
        }
    }
}
