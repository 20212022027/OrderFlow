package com.orderflow.withdrawals

import com.orderflow.users.lockActiveCourier
import com.orderflow.notifications.WithdrawalNotificationService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

enum class WithdrawalMethod {
    CASH,
    BANK_TRANSFER
}

data class WithdrawalRecord(
    val id: UUID,
    val courierId: UUID,
    val walletId: UUID,
    val amount: Long,
    val method: WithdrawalMethod,
    val status: String,
    val transferDetails: String?,
    val createdAt: OffsetDateTime
)

sealed interface WithdrawalResult {

    data class Success(
        val withdrawal: WithdrawalRecord,
        val availableBalance: Long,
        val reservedBalance: Long
    ) : WithdrawalResult

    data object AccountUnavailable : WithdrawalResult

    data object WalletNotFound : WithdrawalResult

    data object InvalidAmount : WithdrawalResult

    data object InvalidTransferDetails : WithdrawalResult

    data class InsufficientBalance(
        val availableBalance: Long
    ) : WithdrawalResult
}

class WithdrawalRepository(
    private val dataSource: DataSource
) {

    suspend fun createWithdrawal(
        courierId: UUID,
        authVersion: Long,
        amount: Long,
        method: WithdrawalMethod,
        transferDetails: String? = null
    ): WithdrawalResult = withContext(Dispatchers.IO) {

        if (amount <= 0) {
            return@withContext WithdrawalResult.InvalidAmount
        }

        val details = transferDetails?.trim()

        if (
            method == WithdrawalMethod.BANK_TRANSFER &&
            (details.isNullOrBlank() || details.length > 1000)
        ) {
            return@withContext WithdrawalResult.InvalidTransferDetails
        }

        if (
            method == WithdrawalMethod.CASH &&
            !details.isNullOrBlank()
        ) {
            return@withContext WithdrawalResult.InvalidTransferDetails
        }

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {
                if (!connection.lockActiveCourier(courierId, authVersion)) {
                    connection.rollback()
                    return@withContext WithdrawalResult.AccountUnavailable
                }

                // 1. Lock courier wallet

                val walletSql = """
                    SELECT
                        id,
                        total_earnings,
                        total_withdrawn,
                        reserved_balance
                    FROM wallets
                    WHERE courier_id = ?
                    FOR UPDATE
                """.trimIndent()

                val wallet = connection
                    .prepareStatement(walletSql)
                    .use { statement ->

                        statement.setObject(1, courierId)

                        statement.executeQuery().use { result ->

                            if (!result.next()) {
                                null
                            } else {

                                Triple(
                                    result.getObject(
                                        "id",
                                        UUID::class.java
                                    ),

                                    result.getLong("total_earnings") -
                                            result.getLong("total_withdrawn") -
                                            result.getLong("reserved_balance"),

                                    result.getLong("reserved_balance")
                                )
                            }
                        }
                    }

                if (wallet == null) {

                    connection.rollback()

                    return@withContext WithdrawalResult.WalletNotFound
                }

                val (walletId, availableBalance, reservedBalance) =
                    wallet

                // 2. Check available balance

                if (amount > availableBalance) {

                    connection.rollback()

                    return@withContext WithdrawalResult.InsufficientBalance(
                        availableBalance = availableBalance
                    )
                }

                // 3. Reserve funds

                val reserveSql = """
                    UPDATE wallets
                    SET
                        reserved_balance =
                            reserved_balance + ?,
                        updated_at = NOW()
                    WHERE id = ?
                """.trimIndent()

                connection.prepareStatement(reserveSql)
                    .use { statement ->

                        statement.setLong(1, amount)
                        statement.setObject(2, walletId)

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                // 4. Create withdrawal request

                val withdrawalId = UUID.randomUUID()

                val withdrawalSql = """
                    INSERT INTO withdrawal_requests (
                        id,
                        courier_id,
                        wallet_id,
                        amount,
                        method,
                        status,
                        transfer_details
                    )
                    VALUES (
                        ?, ?, ?, ?, ?,
                        'PENDING', ?
                    )
                    RETURNING created_at
                """.trimIndent()

                val createdAt = connection
                    .prepareStatement(withdrawalSql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, courierId)
                        statement.setObject(3, walletId)
                        statement.setLong(4, amount)
                        statement.setString(5, method.name)

                        statement.setString(
                            6,
                            if (
                                method ==
                                WithdrawalMethod.BANK_TRANSFER
                            ) details else null
                        )

                        statement.executeQuery().use { result ->

                            check(result.next())

                            result.getObject(
                                "created_at",
                                OffsetDateTime::class.java
                            )
                        }
                    }

                // 5. Save withdrawal history

                val historySql = """
                    INSERT INTO withdrawal_history (
                        withdrawal_request_id,
                        changed_by_user_id,
                        old_status,
                        new_status,
                        reason
                    )
                    VALUES (
                        ?, ?, NULL,
                        'PENDING', ?
                    )
                """.trimIndent()

                connection.prepareStatement(historySql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, courierId)

                        statement.setString(
                            3,
                            "Withdrawal request created"
                        )

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                // 6. Prepare response

                val withdrawal = WithdrawalRecord(
                    id = withdrawalId,
                    courierId = courierId,
                    walletId = walletId,
                    amount = amount,
                    method = method,
                    status = "PENDING",

                    transferDetails =
                        if (
                            method ==
                            WithdrawalMethod.BANK_TRANSFER
                        ) details else null,

                    createdAt = createdAt
                )

                // 7. Commit all changes

                WithdrawalNotificationService.notifyWithdrawalRequested(
                    connection = connection,
                    withdrawalId = withdrawalId,
                    amount = amount
                )

                connection.commit()

                WithdrawalResult.Success(
                    withdrawal = withdrawal,

                    availableBalance =
                        availableBalance - amount,

                    reservedBalance =
                        reservedBalance + amount
                )

            } catch (e: Exception) {

                connection.rollback()

                throw e
            }
        }
    }
}
