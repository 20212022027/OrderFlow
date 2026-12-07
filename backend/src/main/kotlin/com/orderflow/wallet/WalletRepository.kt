package com.orderflow.wallet

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

data class WalletRecord(
    val id: UUID,
    val courierId: UUID,
    val totalEarnings: Long,
    val totalWithdrawn: Long,
    val reservedBalance: Long,
    val createdAt: OffsetDateTime,
    val updatedAt: OffsetDateTime
) {

    val balance: Long
        get() = totalEarnings - totalWithdrawn

    val availableBalance: Long
        get() = balance - reservedBalance
}

class WalletRepository(
    private val dataSource: DataSource
) {

    suspend fun findByCourierId(
        courierId: UUID
    ): WalletRecord? = withContext(Dispatchers.IO) {

        val sql = """
            SELECT
                id,
                courier_id,
                total_earnings,
                total_withdrawn,
                reserved_balance,
                created_at,
                updated_at
            FROM wallets
            WHERE courier_id = ?
        """.trimIndent()

        dataSource.connection.use { connection ->

            connection.prepareStatement(sql)
                .use { statement ->

                    statement.setObject(1, courierId)

                    statement.executeQuery().use { result ->

                        if (!result.next()) {

                            return@withContext null
                        }

                        WalletRecord(

                            id = result.getObject(
                                "id",
                                UUID::class.java
                            ),

                            courierId = result.getObject(
                                "courier_id",
                                UUID::class.java
                            ),

                            totalEarnings = result.getLong(
                                "total_earnings"
                            ),

                            totalWithdrawn = result.getLong(
                                "total_withdrawn"
                            ),

                            reservedBalance = result.getLong(
                                "reserved_balance"
                            ),

                            createdAt = result.getObject(
                                "created_at",
                                OffsetDateTime::class.java
                            ),

                            updatedAt = result.getObject(
                                "updated_at",
                                OffsetDateTime::class.java
                            )
                        )
                    }
                }
        }
    }
}
