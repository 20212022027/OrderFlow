
package com.orderflow.notifications

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.sql.DataSource

class NotificationCountRepository(
    private val dataSource: DataSource
) {

    suspend fun countUnreadNotifications(
        userId: UUID
    ): Long = withContext(Dispatchers.IO) {

        val sql = """
            SELECT COUNT(*)
            FROM notifications
            WHERE user_id = ?
              AND is_read = FALSE
        """.trimIndent()

        dataSource.connection.use { connection ->

            connection.prepareStatement(sql)
                .use { statement ->

                    statement.setObject(1, userId)

                    statement.executeQuery().use { result ->

                        check(result.next())

                        result.getLong(1)
                    }
                }
        }
    }
}
