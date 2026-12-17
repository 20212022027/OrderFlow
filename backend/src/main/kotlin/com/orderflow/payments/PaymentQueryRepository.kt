package com.orderflow.payments

import com.orderflow.users.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

class PaymentQueryRepository(
    private val dataSource: DataSource
) {

    suspend fun findPayments(
        orderId: UUID,
        userId: UUID,
        userRole: UserRole
    ): List<PaymentRecord>? = withContext(Dispatchers.IO) {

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
                o.id AS order_id,
                p.id AS payment_id,
                p.amount,
                p.method,
                p.received_by_user_id,
                p.created_at
            FROM orders o
            LEFT JOIN payments p
                ON p.order_id = o.id
            WHERE o.id = ?
              AND $accessCondition
            ORDER BY p.created_at ASC, p.id ASC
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

                        val payments =
                            mutableListOf<PaymentRecord>()

                        do {

                            val paymentId = result.getObject(
                                "payment_id",
                                UUID::class.java
                            )

                            if (paymentId != null) {

                                payments.add(
                                    PaymentRecord(
                                        id = paymentId,

                                        orderId = result.getObject(
                                            "order_id",
                                            UUID::class.java
                                        ),

                                        amount = result.getLong(
                                            "amount"
                                        ),

                                        method =
                                            RecordedPaymentMethod.valueOf(
                                                result.getString("method")
                                            ),

                                        receivedByUserId =
                                            result.getObject(
                                                "received_by_user_id",
                                                UUID::class.java
                                            ),

                                        createdAt =
                                            result.getObject(
                                                "created_at",
                                                OffsetDateTime::class.java
                                            )
                                    )
                                )
                            }

                        } while (result.next())

                        payments
                    }
                }
        }
    }
}
