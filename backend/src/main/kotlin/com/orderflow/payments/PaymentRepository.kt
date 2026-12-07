
package com.orderflow.payments

import com.orderflow.notifications.PaymentNotificationService
import com.orderflow.users.UserRole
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
    val cardPaid: Long
) {
    val remainingAmount: Long
        get() = totalAmount - paidAmount

    val paymentStatus: String
        get() = when {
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
        userRole: UserRole
    ): PaymentResult = withContext<PaymentResult>(Dispatchers.IO) {

        if (amount <= 0) {
            return@withContext PaymentResult.InvalidAmount
        }

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                // 1. Lock the order and check ownership

                val ownerColumn = when (userRole) {
                    UserRole.MANAGER -> "manager_id"
                    UserRole.COURIER -> "courier_id"
                }

                val orderSql = """
                    SELECT status
                    FROM orders
                    WHERE id = ?
                      AND $ownerColumn = ?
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

                // 3. Calculate order total

                val totalSql = """
                    SELECT COALESCE(
                        SUM(quantity::NUMERIC * unit_price),
                        0
                    ) AS total_amount
                    FROM order_items
                    WHERE order_id = ?
                """.trimIndent()

                val totalAmount = connection
                    .prepareStatement(totalSql)
                    .use { statement ->

                        statement.setObject(1, orderId)

                        statement.executeQuery().use { result ->

                            check(result.next())

                            result.getBigDecimal(
                                "total_amount"
                            ).longValueExact()
                        }
                    }

                // 4. Calculate existing payments

                val paymentsSql = """
                    SELECT
                        COALESCE(SUM(amount), 0)
                            AS paid_amount,

                        COALESCE(
                            SUM(amount) FILTER (
                                WHERE method = 'CASH'
                            ), 0
                        ) AS cash_paid,

                        COALESCE(
                            SUM(amount) FILTER (
                                WHERE method = 'CARD'
                            ), 0
                        ) AS card_paid

                    FROM payments
                    WHERE order_id = ?
                """.trimIndent()

                val currentSummary = connection
                    .prepareStatement(paymentsSql)
                    .use { statement ->

                        statement.setObject(1, orderId)

                        statement.executeQuery().use { result ->

                            check(result.next())

                            OrderPaymentSummary(
                                totalAmount = totalAmount,

                                paidAmount = result
                                    .getBigDecimal("paid_amount")
                                    .longValueExact(),

                                cashPaid = result
                                    .getBigDecimal("cash_paid")
                                    .longValueExact(),

                                cardPaid = result
                                    .getBigDecimal("card_paid")
                                    .longValueExact()
                            )
                        }
                    }

                // 5. Prevent overpayment

                if (currentSummary.remainingAmount <= 0) {

                    connection.rollback()

                    return@withContext PaymentResult.AlreadyPaid
                }

                if (amount > currentSummary.remainingAmount) {

                    connection.rollback()

                    return@withContext PaymentResult.Overpayment(
                        remainingAmount =
                            currentSummary.remainingAmount
                    )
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

                // 8. Prepare updated payment summary

                val updatedSummary = OrderPaymentSummary(
                    totalAmount = totalAmount,

                    paidAmount =
                        currentSummary.paidAmount + amount,

                    cashPaid =
                        currentSummary.cashPaid +
                                if (
                                    method ==
                                    RecordedPaymentMethod.CASH
                                ) amount else 0L,

                    cardPaid =
                        currentSummary.cardPaid +
                                if (
                                    method ==
                                    RecordedPaymentMethod.CARD
                                ) amount else 0L
                )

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
