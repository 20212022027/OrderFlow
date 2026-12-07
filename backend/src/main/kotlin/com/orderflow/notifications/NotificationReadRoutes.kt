
package com.orderflow.notifications

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.database.DatabaseKey
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class NotificationReadResponse(
    val notificationId: String,
    val isRead: Boolean,
    val message: String
)

@Serializable
data class NotificationReadAllResponse(
    val updatedCount: Int,
    val message: String
)

fun Application.configureNotificationReadRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository =
        NotificationReadRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            // Mark one notification as read

            patch("/notifications/{id}/read") {

                val user =
                    call.principal<AuthenticatedUser>()

                if (user == null) {

                    call.respond(
                        HttpStatusCode.Unauthorized,
                        ErrorResponse("Unauthorized")
                    )

                    return@patch
                }

                if (user.mustChangePassword) {

                    call.respond(
                        HttpStatusCode.Forbidden,
                        ErrorResponse(
                            "Password change required"
                        )
                    )

                    return@patch
                }

                val notificationId =
                    call.parameters["id"]?.let {

                        runCatching {
                            UUID.fromString(it)
                        }.getOrNull()
                    }

                if (notificationId == null) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Invalid notification ID"
                        )
                    )

                    return@patch
                }

                val success = repository.markAsRead(
                    userId = user.id,
                    notificationId = notificationId
                )

                if (!success) {

                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse(
                            "Notification not found"
                        )
                    )

                    return@patch
                }

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    NotificationReadResponse(
                        notificationId =
                            notificationId.toString(),

                        isRead = true,

                        message =
                            "Notification marked as read"
                    )
                )
            }

            // Mark all notifications as read

            patch("/notifications/read-all") {

                val user =
                    call.principal<AuthenticatedUser>()

                if (user == null) {

                    call.respond(
                        HttpStatusCode.Unauthorized,
                        ErrorResponse("Unauthorized")
                    )

                    return@patch
                }

                if (user.mustChangePassword) {

                    call.respond(
                        HttpStatusCode.Forbidden,
                        ErrorResponse(
                            "Password change required"
                        )
                    )

                    return@patch
                }

                val updatedCount =
                    repository.markAllAsRead(
                        userId = user.id
                    )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    NotificationReadAllResponse(
                        updatedCount = updatedCount,

                        message =
                            "All notifications marked as read"
                    )
                )
            }
        }
    }
}
