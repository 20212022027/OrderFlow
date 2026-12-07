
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
import io.ktor.server.response.respond
import io.ktor.server.routing.patch
import io.ktor.server.routing.routing
import java.util.UUID

fun Application.configureWithdrawalBankRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository =
        WithdrawalBankRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            patch("/manager/withdrawals/{id}/process") {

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
                        ErrorResponse(
                            "Invalid withdrawal ID"
                        )
                    )

                    return@patch
                }

                val processed =
                    repository.processBankWithdrawal(
                        withdrawalId = withdrawalId,
                        managerId = manager.id
                    )

                if (!processed) {

                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(
                            "Bank withdrawal cannot be processed"
                        )
                    )

                    return@patch
                }

                call.application.log.info(
                    "Bank withdrawal processing started"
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

                        status = "PROCESSING",

                        message =
                            "Bank withdrawal processing started"
                    )
                )
            }
        }
    }
}
