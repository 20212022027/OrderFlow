package com.orderflow.users

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.sql.Connection
import java.util.UUID
import javax.sql.DataSource

@Serializable
class CourierLifecycleRequest(val reason: String? = null)

@Serializable
data class CourierLifecycleResponse(val accountStatus: String, val changed: Boolean)

sealed interface CourierLifecycleResult {
    data class Success(val status: String, val changed: Boolean) : CourierLifecycleResult
    data object NotFound : CourierLifecycleResult
    data class Conflict(val message: String) : CourierLifecycleResult
}

class CourierLifecycleRepository(private val dataSource: DataSource) {
    suspend fun change(courierId: UUID, managerId: UUID, action: String, reason: String?): CourierLifecycleResult =
        withContext(Dispatchers.IO) {
            dataSource.connection.use { c ->
                c.autoCommit = false
                try {
                    val current = c.prepareStatement("""
                        SELECT account_status FROM users WHERE id = ? AND role = 'COURIER' FOR NO KEY UPDATE
                    """.trimIndent()).use { s ->
                        s.setObject(1, courierId)
                        s.executeQuery().use { r -> if (r.next()) r.getString(1) else null }
                    }
                    val target = when (action) {
                        "suspend" -> "SUSPENDED"
                        "archive" -> "ARCHIVED"
                        "unsuspend", "restore" -> "ACTIVE"
                        else -> error("Unsupported lifecycle action")
                    }
                    val result = when {
                        current == null -> CourierLifecycleResult.NotFound
                        current == target -> CourierLifecycleResult.Success(target, false)
                        action == "restore" && current != "ARCHIVED" -> CourierLifecycleResult.Conflict("Only archived couriers can be restored")
                        action == "unsuspend" && current != "SUSPENDED" -> CourierLifecycleResult.Conflict("Only suspended couriers can be unsuspended")
                        current == "ARCHIVED" && action != "restore" -> CourierLifecycleResult.Conflict("Archived courier must be restored first")
                        else -> {
                            val blocker = if (action == "archive") archiveBlocker(c, courierId) else null
                            if (blocker != null) CourierLifecycleResult.Conflict(blocker)
                            else {
                                c.prepareStatement("""
                                    UPDATE users SET is_active = ?,
                                        archived_at = CASE WHEN ? THEN NOW() ELSE NULL END,
                                        auth_version = auth_version + 1, updated_at = NOW()
                                    WHERE id = ? AND role = 'COURIER'
                                """.trimIndent()).use { s ->
                                    s.setBoolean(1, target == "ACTIVE")
                                    s.setBoolean(2, target == "ARCHIVED")
                                    s.setObject(3, courierId)
                                    check(s.executeUpdate() == 1)
                                }
                                val event = when (action) {
                                    "suspend" -> "SUSPENDED"
                                    "unsuspend" -> "UNSUSPENDED"
                                    "archive" -> "ARCHIVED"
                                    else -> "RESTORED"
                                }
                                c.recordCourierActivity(courierId, managerId, event, "$current -> $target", reason)
                                CourierLifecycleResult.Success(target, true)
                            }
                        }
                    }
                    c.commit()
                    result
                } catch (e: Exception) {
                    c.rollback()
                    throw e
                }
            }
        }

    // The user row is already locked. Accept/complete delivery and new withdrawals
    // take the same lock before touching orders/wallets, so obligations cannot be added concurrently.
    private fun archiveBlocker(c: Connection, id: UUID): String? {
        val hasOrders = c.prepareStatement("""
            SELECT EXISTS(SELECT 1 FROM orders WHERE courier_id = ? AND status IN ('ACCEPTED','ON_THE_WAY'))
        """.trimIndent()).use { s ->
            s.setObject(1, id)
            s.executeQuery().use { r -> check(r.next()); r.getBoolean(1) }
        }
        if (hasOrders) return "Courier has unfinished orders"
        val hasPending = c.prepareStatement("""
            SELECT EXISTS(SELECT 1 FROM withdrawal_requests WHERE courier_id = ?
                AND status NOT IN ('COMPLETED','REJECTED','CANCELLED'))
        """.trimIndent()).use { s ->
            s.setObject(1, id)
            s.executeQuery().use { r -> check(r.next()); r.getBoolean(1) }
        }
        if (hasPending) return "Courier has pending withdrawals"
        return c.prepareStatement("""
            SELECT total_earnings - total_withdrawn AS balance, reserved_balance FROM wallets WHERE courier_id = ?
        """.trimIndent()).use { s ->
            s.setObject(1, id)
            s.executeQuery().use { r ->
                when {
                    !r.next() -> "Courier wallet was not found"
                    r.getLong("balance") != 0L || r.getLong("reserved_balance") != 0L -> "Courier wallet balance must be zero"
                    else -> null
                }
            }
        }
    }
}
