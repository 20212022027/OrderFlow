
package com.orderflow.notifications

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.Connection
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

enum class NotificationType {
    NEW_ORDER,
    ORDER_ACCEPTED,
    ORDER_RELEASED,
    ORDER_DELIVERED,
    ORDER_CANCELLED,
    ORDER_UPDATED,
    DELIVERY_STARTED,

    PAYMENT_RECEIVED,
    EARNING_RECEIVED,

    WITHDRAWAL_REQUESTED,
    WITHDRAWAL_SCHEDULED,
    WITHDRAWAL_RESCHEDULE_REQUESTED,
    WITHDRAWAL_RESCHEDULED,
    WITHDRAWAL_AWAITING_CONFIRMATION,
    WITHDRAWAL_COMPLETED,
    WITHDRAWAL_REJECTED,
    WITHDRAWAL_CANCELLED,

    CASH_SETTLEMENT_CONFIRMED,
    SYSTEM
}

data class NotificationRecord(
    val id: UUID,
    val userId: UUID,
    val type: NotificationType,
    val title: String,
    val message: String,
    val orderId: UUID?,
    val withdrawalRequestId: UUID?,
    val isRead: Boolean,
    val createdAt: OffsetDateTime,
    val readAt: OffsetDateTime?
)

class NotificationRepository(
    private val dataSource: DataSource
) {

    suspend fun createNotification(
        userId: UUID,
        type: NotificationType,
        title: String,
        message: String,
        orderId: UUID? = null,
        withdrawalRequestId: UUID? = null
    ): UUID = withContext(Dispatchers.IO) {

        dataSource.connection.use { connection ->

            insertNotification(
                connection = connection,
                userId = userId,
                type = type,
                title = title,
                message = message,
                orderId = orderId,
                withdrawalRequestId = withdrawalRequestId
            )
        }
    }

    fun insertNotification(
        connection: Connection,
        userId: UUID,
        type: NotificationType,
        title: String,
        message: String,
        orderId: UUID? = null,
        withdrawalRequestId: UUID? = null
    ): UUID {

        require(title.isNotBlank())
        require(title.length <= 255)
        require(message.isNotBlank())

        val notificationId = UUID.randomUUID()

        val sql = """
            INSERT INTO notifications (
                id,
                user_id,
                type,
                title,
                message,
                order_id,
                withdrawal_request_id,
                is_read
            )
            VALUES (
                ?, ?, ?, ?, ?, ?, ?, FALSE
            )
        """.trimIndent()

        connection.prepareStatement(sql)
            .use { statement ->

                statement.setObject(1, notificationId)
                statement.setObject(2, userId)
                statement.setString(3, type.name)
                statement.setString(4, title)
                statement.setString(5, message)
                statement.setObject(6, orderId)
                statement.setObject(7, withdrawalRequestId)

                check(
                    statement.executeUpdate() == 1
                )
            }

        return notificationId
    }

    suspend fun findNotifications(
        userId: UUID,
        unreadOnly: Boolean = false,
        limit: Int = 50,
        offset: Int = 0
    ): List<NotificationRecord> =
        withContext(Dispatchers.IO) {

            require(limit in 1..100)
            require(offset >= 0)

            val sql = """
                SELECT
                    id,
                    user_id,
                    type,
                    title,
                    message,
                    order_id,
                    withdrawal_request_id,
                    is_read,
                    created_at,
                    read_at

                FROM notifications

                WHERE user_id = ?

                  AND (
                      ? = FALSE
                      OR is_read = FALSE
                  )

                ORDER BY created_at DESC, id DESC

                LIMIT ? OFFSET ?
            """.trimIndent()

            dataSource.connection.use { connection ->

                connection.prepareStatement(sql)
                    .use { statement ->

                        statement.setObject(1, userId)
                        statement.setBoolean(2, unreadOnly)
                        statement.setInt(3, limit)
                        statement.setInt(4, offset)

                        statement.executeQuery().use { result ->

                            val notifications =
                                mutableListOf<NotificationRecord>()

                            while (result.next()) {

                                notifications.add(
                                    NotificationRecord(

                                        id = result.getObject(
                                            "id",
                                            UUID::class.java
                                        ),

                                        userId = result.getObject(
                                            "user_id",
                                            UUID::class.java
                                        ),

                                        type = NotificationType.valueOf(
                                            result.getString("type")
                                        ),

                                        title = result.getString(
                                            "title"
                                        ),

                                        message = result.getString(
                                            "message"
                                        ),

                                        orderId = result.getObject(
                                            "order_id",
                                            UUID::class.java
                                        ),

                                        withdrawalRequestId =
                                            result.getObject(
                                                "withdrawal_request_id",
                                                UUID::class.java
                                            ),

                                        isRead = result.getBoolean(
                                            "is_read"
                                        ),

                                        createdAt = result.getObject(
                                            "created_at",
                                            OffsetDateTime::class.java
                                        ),

                                        readAt = result.getObject(
                                            "read_at",
                                            OffsetDateTime::class.java
                                        )
                                    )
                                )
                            }

                            notifications
                        }
                    }
            }
        }
}
