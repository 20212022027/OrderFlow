
package com.orderflow.payments

import com.orderflow.notifications.PaymentNotificationService
import com.orderflow.users.UserRole
import com.orderflow.users.lockActiveCourier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

enum class RecordedPaymentMethod {
    CASH,
    CARD
}

data class PaymentRecord(
    val id: UUID,
    val orderId: UUID,
    val amount: Long,
    val method: RecordedPaymentMethod,
    val receivedByUserId: UUID,
    val createdAt: OffsetDateTime
)

data class OrderPaymentSummary(
    val totalAmount: Long,
    val paidAmount: Long,
    val cashPaid: Long,
    val cardPaid: Long,
    val approvedShortfall: Long = 0,
    val paymentIssueStatus: String? = null,
    val paymentIssueReason: String? = null,
    val paymentDecisionReason: String? = null
) {
    val remainingAmount: Long
        get() = (totalAmount - paidAmount - approvedShortfall).coerceAtLeast(0)

    val overpaidAmount: Long get() = (paidAmount - totalAmount).coerceAtLeast(0)

    val paymentStatus: String
        get() = when {
            overpaidAmount > 0 -> "OVERPAID"
            approvedShortfall > 0 -> "SHORT_PAYMENT_ACCEPTED"
            remainingAmount == 0L -> "PAID"
            paidAmount == 0L -> "UNPAID"
            else -> "PARTIALLY_PAID"
        }
}

sealed interface PaymentResult {

    data class Success(
        val payment: PaymentRecord,
        val summary: OrderPaymentSummary
    ) : PaymentResult

    data object OrderNotFound : PaymentResult

    data object InvalidOrderStatus : PaymentResult

    data object InvalidAmount : PaymentResult

    data object AlreadyPaid : PaymentResult

    data class Overpayment(
        val remainingAmount: Long
    ) : PaymentResult
}

class PaymentRepository(
    private val dataSource: DataSource
) {

    suspend fun registerPayment(
        orderId: UUID,
        amount: Long,
        method: RecordedPaymentMethod,
        userId: UUID,
        userRole: UserRole,
        allowOverpayment: Boolean = false,
        authVersion: Long? = null
    ): PaymentResult = withContext<PaymentResult>(Dispatchers.IO) {

        if (amount <= 0) {
            return@withContext PaymentResult.InvalidAmount
        }

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                if (userRole == UserRole.COURIER && (authVersion == null || !connection.lockActiveCourier(userId, authVersion))) {
                    connection.rollback(); return@withContext PaymentResult.OrderNotFound
                }
                // 1. Lock the order and check ownership

                val ownerColumn = when (userRole) {
                    UserRole.MANAGER -> "manager_id"
                    UserRole.COURIER -> "courier_id"
                }

                val orderSql = """
                    SELECT status
                    FROM orders
                    WHERE id = ?
                      AND $ownerColumn = ${if (userRole == UserRole.MANAGER) "orderflow_scope(?)" else "?"}
                    FOR UPDATE
                """.trimIndent()

                val orderStatus = connection
                    .prepareStatement(orderSql)
                    .use { statement ->

                        statement.setObject(1, orderId)
                        statement.setObject(2, userId)

                        statement.executeQuery().use { result ->

                            if (result.next()) {
                                result.getString("status")
                            } else {
                                null
                            }
                        }
                    }

                if (orderStatus == null) {

                    connection.rollback()

                    return@withContext PaymentResult.OrderNotFound
                }

                // 2. Validate order status

                val allowedStatuses = when (userRole) {

                    UserRole.MANAGER -> setOf(
                        "AVAILABLE",
                        "ACCEPTED",
                        "ON_THE_WAY",
                        "DELIVERED"
                    )

                    UserRole.COURIER -> setOf(
                        "ON_THE_WAY",
                        "DELIVERED"
                    )
                }

                if (orderStatus !in allowedStatuses) {

                    connection.rollback()

                    return@withContext PaymentResult.InvalidOrderStatus
                }

                val currentSummary = readLockedPaymentSummary(connection, orderId)
                if (currentSummary.remainingAmount <= 0) {
                    connection.rollback()
                    return@withContext PaymentResult.AlreadyPaid
                }
                if (amount > currentSummary.remainingAmount && !allowOverpayment) {
                    connection.rollback()
                    return@withContext PaymentResult.Overpayment(currentSummary.remainingAmount)
                }
                if (amount > Long.MAX_VALUE - currentSummary.paidAmount) {
                    connection.rollback(); return@withContext PaymentResult.InvalidAmount
                }

                // 6. Register payment

                val paymentId = UUID.randomUUID()

                val paymentSql = """
                    INSERT INTO payments (
                        id,
                        order_id,
                        amount,
                        method,
                        received_by_user_id
                    )
                    VALUES (?, ?, ?, ?, ?)
                    RETURNING created_at
                """.trimIndent()

                val createdAt = connection
                    .prepareStatement(paymentSql)
                    .use { statement ->

                        statement.setObject(1, paymentId)
                        statement.setObject(2, orderId)
                        statement.setLong(3, amount)
                        statement.setString(4, method.name)
                        statement.setObject(5, userId)

                        statement.executeQuery().use { result ->

                            check(result.next())

                            result.getObject(
                                "created_at",
                                OffsetDateTime::class.java
                            )
                        }
                    }

                var updatedSummary = readLockedPaymentSummary(connection, orderId)
                if (updatedSummary.remainingAmount == 0L && updatedSummary.paymentIssueStatus in setOf("OPEN", "REQUIRE_FULL", "REJECTED")) {
                    connection.prepareStatement("UPDATE orders SET payment_issue_status = 'RESOLVED', payment_decision_reason = 'Full payment received', updated_at = NOW() WHERE id = ?").use { q -> q.setObject(1, orderId); q.executeUpdate() }
                    recordPaymentIssueEvent(connection, orderId, userId, "RESOLVED", "Full payment received", updatedSummary)
                    updatedSummary = readLockedPaymentSummary(connection, orderId)
                }

                val payment = PaymentRecord(
                    id = paymentId,
                    orderId = orderId,
                    amount = amount,
                    method = method,
                    receivedByUserId = userId,
                    createdAt = createdAt
                )

                // 9. Save all changes

                PaymentNotificationService.notifyPaymentReceived(
                    connection = connection,
                    orderId = orderId,
                    registeredByUserId = userId,
                    amount = amount
                )

                connection.commit()

                PaymentResult.Success(
                    payment = payment,
                    summary = updatedSummary
                )

            } catch (e: Exception) {

                connection.rollback()

                throw e
            }
        }
    }
}
