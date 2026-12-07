
package com.orderflow.notifications

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.sql.DataSource

class NotificationReadRepository(
    private val dataSource: DataSource
) {

    // Mark one notification as read

    suspend fun markAsRead(
        userId: UUID,
        notificationId: UUID
    ): Boolean = withContext(Dispatchers.IO) {

        val sql = """
            UPDATE notifications
            SET
                is_read = TRUE,
                read_at = COALESCE(read_at, NOW())
            WHERE id = ?
              AND user_id = ?
        """.trimIndent()

        dataSource.connection.use { connection ->

            connection.prepareStatement(sql)
                .use { statement ->

                    statement.setObject(1, notificationId)
                    statement.setObject(2, userId)

                    statement.executeUpdate() == 1
                }
        }
    }

    // Mark all user notifications as read

    suspend fun markAllAsRead(
        userId: UUID
    ): Int = withContext(Dispatchers.IO) {

        val sql = """
            UPDATE notifications
            SET
                is_read = TRUE,
                read_at = NOW()
            WHERE user_id = ?
              AND is_read = FALSE
        """.trimIndent()

        dataSource.connection.use { connection ->

            connection.prepareStatement(sql)
                .use { statement ->

                    statement.setObject(1, userId)

                    statement.executeUpdate()
                }
        }
    }
}
