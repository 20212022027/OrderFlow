package com.orderflow.payments

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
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
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.util.Locale
import java.util.UUID

@Serializable
data class CreatePaymentRequest(
    val amount: Long,
    val method: String,
    val allowOverpayment: Boolean = false
)

@Serializable
data class PaymentResponse(
    val id: String,
    val orderId: String,
    val amount: Long,
    val method: String,
    val receivedByUserId: String,
    val createdAt: String
)

@Serializable
data class PaymentSummaryResponse(
    val totalAmount: Long,
    val paidAmount: Long,
    val remainingAmount: Long,
    val cashPaid: Long,
    val cardPaid: Long,
    val paymentStatus: String,
    val overpaidAmount: Long = 0,
    val approvedShortfall: Long = 0,
    val paymentIssueStatus: String? = null,
    val paymentIssueReason: String? = null,
    val paymentDecisionReason: String? = null
)

@Serializable
data class CreatePaymentResponse(
    val payment: PaymentResponse,
    val summary: PaymentSummaryResponse
)

@Serializable
data class OverpaymentResponse(
    val message: String,
    val remainingAmount: Long
)

fun PaymentRecord.toResponse(): PaymentResponse {

    return PaymentResponse(
        id = id.toString(),
        orderId = orderId.toString(),
        amount = amount,
        method = method.name,
        receivedByUserId =
            receivedByUserId.toString(),
        createdAt = createdAt.toString()
    )
}

fun OrderPaymentSummary.toResponse():
        PaymentSummaryResponse {

    return PaymentSummaryResponse(
        totalAmount = totalAmount,
        paidAmount = paidAmount,
        remainingAmount = remainingAmount,
        cashPaid = cashPaid,
        cardPaid = cardPaid,
        paymentStatus = paymentStatus,
        overpaidAmount = overpaidAmount,
        approvedShortfall = approvedShortfall,
        paymentIssueStatus = paymentIssueStatus,
        paymentIssueReason = paymentIssueReason,
        paymentDecisionReason = paymentDecisionReason
    )
}

fun Application.configurePaymentRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = PaymentRepository(dataSource)
    val issues = PaymentIssueRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            post("/courier/orders/{id}/payment-issue") { call.handleIssue(issues, UserRole.COURIER) }
            post("/manager/orders/{id}/payment-issue") { call.handleIssue(issues, UserRole.MANAGER) }
            // Manager payment

            post("/manager/orders/{id}/payments") {

                call.handlePayment(
                    repository = repository,
                    requiredRole = UserRole.MANAGER
                )
            }

            // Courier payment

            post("/courier/orders/{id}/payments") {

                call.handlePayment(
                    repository = repository,
                    requiredRole = UserRole.COURIER
                )
            }
        }
    }
}


private suspend fun ApplicationCall.handlePayment(
    repository: PaymentRepository,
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

    val request = try {

        receive<CreatePaymentRequest>()

    } catch (e: BadRequestException) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid request")
        )

        return

    } catch (e: ContentTransformationException) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid request")
        )

        return

    } catch (e: SerializationException) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid request")
        )

        return
    }

    if (request.amount <= 0) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse(
                "Payment amount must be greater than zero"
            )
        )

        return
    }

    val method = runCatching {

        RecordedPaymentMethod.valueOf(
            request.method
                .trim()
                .uppercase(Locale.ROOT)
        )

    }.getOrNull()

    if (method == null) {

        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid payment method")
        )

        return
    }

    val result = repository.registerPayment(
        orderId = orderId,
        amount = request.amount,
        method = method,
        userId = user.id,
        userRole = requiredRole,
        allowOverpayment = request.allowOverpayment,
        authVersion = user.authVersion
    )

    when (result) {

        is PaymentResult.Success -> {

            application.log.info(
                "Payment registered successfully"
            )

            respond(
                HttpStatusCode.Created,
                CreatePaymentResponse(
                    payment = result.payment.toResponse(),
                    summary = result.summary.toResponse()
                )
            )
        }

        PaymentResult.OrderNotFound -> {

            respond(
                HttpStatusCode.NotFound,
                ErrorResponse("Order not found")
            )
        }

        PaymentResult.InvalidOrderStatus -> {

            respond(
                HttpStatusCode.Conflict,
                ErrorResponse(
                    "Payment is not allowed for this order"
                )
            )
        }

        PaymentResult.InvalidAmount -> {

            respond(
                HttpStatusCode.BadRequest,
                ErrorResponse("Invalid payment amount")
            )
        }

        PaymentResult.AlreadyPaid -> {

            respond(
                HttpStatusCode.Conflict,
                ErrorResponse("Order is already paid")
            )
        }

        is PaymentResult.Overpayment -> {

            respond(
                HttpStatusCode.Conflict,
                OverpaymentResponse(
                    message =
                        "Payment exceeds remaining amount",
                    remainingAmount =
                        result.remainingAmount
                )
            )
        }
    }
}

@Serializable
data class PaymentIssueRequest(val action: String, val reason: String)
@Serializable
data class PaymentIssueResponse(val message: String)
private suspend fun ApplicationCall.handleIssue(repo: PaymentIssueRepository, role: UserRole) {
    if (!requireRole(role)) return
    val user = principal<AuthenticatedUser>()!!
    val id = parameters["id"]?.let { runCatching { UUID.fromString(it) }.getOrNull() }
    val req = try { receive<PaymentIssueRequest>() } catch (e: BadRequestException) { null }
        catch (e: ContentTransformationException) { null } catch (e: SerializationException) { null }
    if (id == null || req == null || req.reason.trim().length !in 1..1000 ||
        req.action !in (if(role==UserRole.COURIER) setOf("OPEN") else setOf("ACCEPTED","REQUIRE_FULL","REJECTED","PICKUP"))) {
        respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid payment issue request")); return
    }
    if (repo.act(id,user.id,role,user.authVersion,req.action,req.reason.trim())) respond(HttpStatusCode.OK, PaymentIssueResponse("Action saved"))
    else respond(HttpStatusCode.Conflict, ErrorResponse("Action not allowed for this order; refresh and check payment status"))
}
