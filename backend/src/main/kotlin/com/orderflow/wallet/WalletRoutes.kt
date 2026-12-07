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

@Serializable
data class WalletResponse(
    val id: String,
    val courierId: String,
    val totalEarnings: Long,
    val totalWithdrawn: Long,
    val reservedBalance: Long,
    val balance: Long,
    val availableBalance: Long,
    val currency: String,
    val createdAt: String,
    val updatedAt: String
)

fun WalletRecord.toResponse(): WalletResponse {

    return WalletResponse(
        id = id.toString(),
        courierId = courierId.toString(),
        totalEarnings = totalEarnings,
        totalWithdrawn = totalWithdrawn,
        reservedBalance = reservedBalance,
        balance = balance,
        availableBalance = availableBalance,
        currency = "USD",
        createdAt = createdAt.toString(),
        updatedAt = updatedAt.toString()
    )
}

fun Application.configureWalletRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = WalletRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            get("/courier/wallet") {

                if (!call.requireRole(UserRole.COURIER)) {
                    return@get
                }

                val courier =
                    call.principal<AuthenticatedUser>()!!

                val wallet = repository.findByCourierId(
                    courierId = courier.id
                )

                if (wallet == null) {

                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse("Wallet not found")
                    )

                    return@get
                }

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    wallet.toResponse()
                )
            }
        }
    }
}
