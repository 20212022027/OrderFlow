package com.orderflow.users

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.sql.Connection
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

@Serializable
data class CourierActivityResponse(
    val id: String,
    val managerId: String?,
    val action: String,
    val details: String,
    val reason: String?,
    val createdAt: String
)

// Called inside the same transaction as the account change. Never include credentials.
internal fun Connection.recordCourierActivity(
    courierId: UUID, managerId: UUID, action: String,
    details: String = "", reason: String? = null
) {
    prepareStatement("""
        INSERT INTO courier_account_activity(courier_id, manager_id, action, details, reason)
        VALUES (?, ?, ?, ?, ?)
    """.trimIndent()).use { s ->
        s.setObject(1, courierId)
        s.setObject(2, managerId)
        s.setString(3, action)
        s.setString(4, details)
        s.setString(5, reason)
        check(s.executeUpdate() == 1)
    }
}

class CourierActivityRepository(private val dataSource: DataSource) {
    suspend fun list(courierId: UUID, limit: Int, offset: Int): List<CourierActivityResponse> =
        withContext(Dispatchers.IO) {
            dataSource.connection.use { c ->
                c.prepareStatement("""
                    SELECT id, manager_id, action, details, reason, created_at
                    FROM courier_account_activity WHERE courier_id = ?
                    ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
                """.trimIndent()).use { s ->
                    s.setObject(1, courierId)
                    s.setInt(2, limit)
                    s.setInt(3, offset)
                    s.executeQuery().use { r ->
                        buildList {
                            while (r.next()) add(CourierActivityResponse(
                                r.getObject("id", UUID::class.java).toString(),
                                r.getObject("manager_id", UUID::class.java)?.toString(),
                                r.getString("action"), r.getString("details"),
                                r.getString("reason"),
                                r.getObject("created_at", OffsetDateTime::class.java).toString()
                            ))
                        }
                    }
                }
            }
        }
}
