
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
import io.ktor.server.response.respond
import io.ktor.server.routing.patch
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.sql.DataSource

class WithdrawalCashProcessingRepository(
    private val dataSource: DataSource
) {

    suspend fun startCashPayment(
        withdrawalId: UUID,
        managerId: UUID
    ): Boolean = withContext(Dispatchers.IO) {

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                val lockSql = """
                    SELECT status
                    FROM withdrawal_requests
                    WHERE id = ?
                      AND manager_id = orderflow_scope(?)
                      AND method = 'CASH'
                      AND status IN (
                          'SCHEDULED',
                          'RESCHEDULED'
                      )
                      AND manager_confirmed_at IS NULL
                      AND courier_confirmed_at IS NULL
                    FOR UPDATE
                """.trimIndent()

                val oldStatus = connection
                    .prepareStatement(lockSql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, managerId)

                        statement.executeQuery().use { result ->

                            if (result.next()) {
                                result.getString("status")
                            } else {
                                null
                            }
                        }
                    }

                if (oldStatus == null) {

                    connection.rollback()

                    return@withContext false
                }

                val updateSql = """
                    UPDATE withdrawal_requests
                    SET
                        status = 'PROCESSING',
                        updated_at = NOW()
                    WHERE id = ?
                """.trimIndent()

                connection.prepareStatement(updateSql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                val historySql = """
                    INSERT INTO withdrawal_history (
                        withdrawal_request_id,
                        changed_by_user_id,
                        old_status,
                        new_status,
                        reason
                    )
                    VALUES (
                        ?, ?, ?, 'PROCESSING', ?
                    )
                """.trimIndent()

                connection.prepareStatement(historySql)
                    .use { statement ->

                        statement.setObject(1, withdrawalId)
                        statement.setObject(2, managerId)
                        statement.setString(3, oldStatus)

                        statement.setString(
                            4,
                            "Cash payment processing started"
                        )

                        check(
                            statement.executeUpdate() == 1
                        )
                    }

                connection.commit()

                true

            } catch (e: Exception) {

                connection.rollback()

                throw e
            }
        }
    }
}

fun Application.configureWithdrawalCashProcessingRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository =
        WithdrawalCashProcessingRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            patch(
                "/manager/withdrawals/{id}/start-cash-payment"
            ) {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@patch
                }

                val manager =
                    call.principal<AuthenticatedUser>()!!

                val withdrawalId =
                    call.parameters["id"]?.let {

                        runCatching {
                            UUID.fromString(it)
                        }.getOrNull()
                    }

                if (withdrawalId == null) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid withdrawal ID")
                    )

                    return@patch
                }

                val started = repository.startCashPayment(
                    withdrawalId = withdrawalId,
                    managerId = manager.id
                )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                if (!started) {

                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(
                            "Cash payment cannot be started"
                        )
                    )

                    return@patch
                }

                call.application.log.info(
                    "Cash payment processing started"
                )

                call.respond(
                    HttpStatusCode.OK,
                    WithdrawalActionResponse(
                        withdrawalId =
                            withdrawalId.toString(),

                        status = "PROCESSING",

                        message =
                            "Cash payment processing started"
                    )
                )
            }
        }
    }
}
