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
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.util.Locale

@Serializable
data class CreateWithdrawalRequest(
    val amount: Long,
    val method: String,
    val transferDetails: String? = null
)

@Serializable
data class WithdrawalResponse(
    val id: String,
    val courierId: String,
    val walletId: String,
    val amount: Long,
    val method: String,
    val status: String,
    val transferDetails: String?,
    val currency: String,
    val createdAt: String
)

@Serializable
data class CreateWithdrawalResponse(
    val withdrawal: WithdrawalResponse,
    val availableBalance: Long,
    val reservedBalance: Long
)

@Serializable
data class InsufficientBalanceResponse(
    val message: String,
    val availableBalance: Long
)

fun WithdrawalRecord.toResponse(): WithdrawalResponse {

    return WithdrawalResponse(
        id = id.toString(),
        courierId = courierId.toString(),
        walletId = walletId.toString(),
        amount = amount,
        method = method.name,
        status = status,
        transferDetails = transferDetails,
        currency = "USD",
        createdAt = createdAt.toString()
    )
}

fun Application.configureWithdrawalRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = WithdrawalRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            post("/courier/wallet/withdrawals") {

                if (!call.requireRole(UserRole.COURIER)) {
                    return@post
                }

                val courier =
                    call.principal<AuthenticatedUser>()!!

                val request = try {

                    call.receive<CreateWithdrawalRequest>()

                } catch (e: BadRequestException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )

                    return@post

                } catch (e: ContentTransformationException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )

                    return@post

                } catch (e: SerializationException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )

                    return@post
                }

                val method = runCatching {

                    WithdrawalMethod.valueOf(
                        request.method
                            .trim()
                            .uppercase(Locale.ROOT)
                    )

                }.getOrNull()

                if (method == null) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Invalid withdrawal method"
                        )
                    )

                    return@post
                }

                val result = repository.createWithdrawal(
                    courierId = courier.id,
                    authVersion = courier.authVersion,
                    amount = request.amount,
                    method = method,
                    transferDetails =
                        request.transferDetails
                )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                when (result) {

                    is WithdrawalResult.Success -> {

                        call.application.log.info(
                            "Withdrawal request created"
                        )

                        call.respond(
                            HttpStatusCode.Created,
                            CreateWithdrawalResponse(
                                withdrawal =
                                    result.withdrawal.toResponse(),

                                availableBalance =
                                    result.availableBalance,

                                reservedBalance =
                                    result.reservedBalance
                            )
                        )
                    }

                    WithdrawalResult.AccountUnavailable -> {
                        call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Invalid or expired token"))
                    }

                    WithdrawalResult.WalletNotFound -> {

                        call.respond(
                            HttpStatusCode.NotFound,
                            ErrorResponse("Wallet not found")
                        )
                    }

                    WithdrawalResult.InvalidAmount -> {

                        call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse(
                                "Amount must be greater than zero"
                            )
                        )
                    }

                    WithdrawalResult.InvalidTransferDetails -> {

                        call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse(
                                "Invalid bank transfer details"
                            )
                        )
                    }

                    is WithdrawalResult.InsufficientBalance -> {

                        call.respond(
                            HttpStatusCode.Conflict,
                            InsufficientBalanceResponse(
                                message = "Insufficient balance",
                                availableBalance =
                                    result.availableBalance
                            )
                        )
                    }
                }
            }
        }
    }
}
