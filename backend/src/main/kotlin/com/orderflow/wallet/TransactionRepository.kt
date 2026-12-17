package com.orderflow.wallet

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

data class TransactionRecord(
    val id: UUID,
    val walletId: UUID,
    val courierId: UUID,
    val type: String,
    val amount: Long,
    val orderId: UUID?,
    val orderNumber: String?,
    val withdrawalRequestId: UUID?,
    val description: String,
    val createdAt: OffsetDateTime
)

class TransactionRepository(
    private val dataSource: DataSource
) {

    suspend fun findCourierTransactions(
        courierId: UUID,
        type: String? = null,
        limit: Int = 50,
        offset: Int = 0
    ): List<TransactionRecord> =
        withContext(Dispatchers.IO) {

            val sql = """
                SELECT
                    t.id,
                    t.wallet_id,
                    t.courier_id,
                    t.type,
                    t.amount,
                    t.order_id,
                    o.display_id AS order_number,
                    t.withdrawal_request_id,
                    t.description,
                    t.created_at

                FROM transactions t

                LEFT JOIN orders o
                    ON o.id = t.order_id

                WHERE t.courier_id = ?
                  AND (
                      ?::VARCHAR IS NULL
                      OR t.type = ?
                  )

                ORDER BY t.created_at DESC, t.id DESC

                LIMIT ? OFFSET ?
            """.trimIndent()

            dataSource.connection.use { connection ->

                connection.prepareStatement(sql)
                    .use { statement ->

                        statement.setObject(1, courierId)
                        statement.setString(2, type)
                        statement.setString(3, type)
                        statement.setInt(4, limit)
                        statement.setInt(5, offset)

                        statement.executeQuery().use { result ->

                            val transactions =
                                mutableListOf<TransactionRecord>()

                            while (result.next()) {

                                transactions.add(
                                    TransactionRecord(

                                        id = result.getObject(
                                            "id",
                                            UUID::class.java
                                        ),

                                        walletId = result.getObject(
                                            "wallet_id",
                                            UUID::class.java
                                        ),

                                        courierId = result.getObject(
                                            "courier_id",
                                            UUID::class.java
                                        ),

                                        type = result.getString(
                                            "type"
                                        ),

                                        amount = result.getLong(
                                            "amount"
                                        ),

                                        orderId = result.getObject(
                                            "order_id",
                                            UUID::class.java
                                        ),

                                        orderNumber = result.getString(
                                            "order_number"
                                        ),

                                        withdrawalRequestId =
                                            result.getObject(
                                                "withdrawal_request_id",
                                                UUID::class.java
                                            ),

                                        description = result.getString(
                                            "description"
                                        ),

                                        createdAt = result.getObject(
                                            "created_at",
                                            OffsetDateTime::class.java
                                        )
                                    )
                                )
                            }

                            transactions
                        }
                    }
            }
        }
}
