package com.orderflow.payments

import com.orderflow.users.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.sql.DataSource

class PaymentSummaryRepository(
    private val dataSource: DataSource
) {

    suspend fun findPaymentSummary(
        orderId: UUID,
        userId: UUID,
        userRole: UserRole
    ): OrderPaymentSummary? =
        withContext(Dispatchers.IO) {

            val accessCondition = when (userRole) {

                UserRole.MANAGER ->
                    "o.manager_id = orderflow_scope(?)"

                UserRole.COURIER ->
                    """
                    o.courier_id = ?
                    AND o.status IN (
                        'ACCEPTED',
                        'ON_THE_WAY',
                        'DELIVERED'
                    )
                    """.trimIndent()
            }

            val sql = """
                SELECT
                    (
                        SELECT COALESCE(
                            SUM(quantity::NUMERIC * unit_price),
                            0
                        )
                        FROM order_items
                        WHERE order_id = o.id
                    ) AS total_amount,

                    (
                        SELECT COALESCE(SUM(amount), 0)
                        FROM payments
                        WHERE order_id = o.id
                    ) AS paid_amount,

                    (
                        SELECT COALESCE(SUM(amount), 0)
                        FROM payments
                        WHERE order_id = o.id
                          AND method = 'CASH'
                    ) AS cash_paid,

                    (
                        SELECT COALESCE(SUM(amount), 0)
                        FROM payments
                        WHERE order_id = o.id
                          AND method = 'CARD'
                    ) AS card_paid,
                    o.approved_shortfall, o.payment_issue_status, o.payment_issue_reason, o.payment_decision_reason

                FROM orders o
                WHERE o.id = ?
                  AND $accessCondition
            """.trimIndent()

            dataSource.connection.use { connection ->

                connection.prepareStatement(sql)
                    .use { statement ->

                        statement.setObject(1, orderId)
                        statement.setObject(2, userId)

                        statement.executeQuery().use { result ->

                            if (!result.next()) {

                                return@withContext null
                            }

                            OrderPaymentSummary(
                                totalAmount = result
                                    .getBigDecimal("total_amount")
                                    .longValueExact(),

                                paidAmount = result
                                    .getBigDecimal("paid_amount")
                                    .longValueExact(),

                                cashPaid = result
                                    .getBigDecimal("cash_paid")
                                    .longValueExact(),

                                cardPaid = result
                                    .getBigDecimal("card_paid")
                                    .longValueExact(),
                                approvedShortfall = result.getLong("approved_shortfall"),
                                paymentIssueStatus = result.getString("payment_issue_status"),
                                paymentIssueReason = result.getString("payment_issue_reason"),
                                paymentDecisionReason = result.getString("payment_decision_reason")
                            )
                        }
                    }
            }
        }
}
