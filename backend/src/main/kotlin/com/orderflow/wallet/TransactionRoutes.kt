package com.orderflow.wallet

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
data class TransactionResponse(
    val id: String,
    val walletId: String,
    val courierId: String,
    val type: String,
    val amount: Long,
    val orderId: String?,
    val orderNumber: String?,
    val withdrawalRequestId: String?,
    val description: String,
    val currency: String,
    val createdAt: String
)

fun TransactionRecord.toResponse(): TransactionResponse {

    return TransactionResponse(
        id = id.toString(),
        walletId = walletId.toString(),
        courierId = courierId.toString(),
        type = type,
        amount = amount,
        orderId = orderId?.toString(),
        orderNumber = orderNumber,
        withdrawalRequestId =
            withdrawalRequestId?.toString(),
        description = description,
        currency = "USD",
        createdAt = createdAt.toString()
    )
}

fun Application.configureTransactionRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = TransactionRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            get("/courier/wallet/transactions") {

                if (!call.requireRole(UserRole.COURIER)) {
                    return@get
                }

                val courier =
                    call.principal<AuthenticatedUser>()!!

                val type = call.request
                    .queryParameters["type"]
                    ?.trim()
                    ?.uppercase(Locale.ROOT)

                if (
                    type != null &&
                    type !in setOf("EARNING", "WITHDRAWAL")
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Invalid transaction type"
                        )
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

                val transactions =
                    repository.findCourierTransactions(
                        courierId = courier.id,
                        type = type,
                        limit = limit,
                        offset = offset
                    )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    transactions.map { it.toResponse() }
                )
            }
        }
    }
}
