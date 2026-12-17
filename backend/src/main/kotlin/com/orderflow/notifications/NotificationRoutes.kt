
package com.orderflow.notifications

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.database.DatabaseKey
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.serialization.Serializable

@Serializable
data class NotificationResponse(
    val id: String,
    val userId: String,
    val type: String,
    val title: String,
    val message: String,
    val orderId: String?,
    val withdrawalRequestId: String?,
    val isRead: Boolean,
    val createdAt: String,
    val readAt: String?
)

fun NotificationRecord.toResponse(): NotificationResponse {

    return NotificationResponse(
        id = id.toString(),
        userId = userId.toString(),
        type = type.name,
        title = title,
        message = message,
        orderId = orderId?.toString(),
        withdrawalRequestId =
            withdrawalRequestId?.toString(),
        isRead = isRead,
        createdAt = createdAt.toString(),
        readAt = readAt?.toString()
    )
}

fun Application.configureNotificationRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    configurePushRoutes(dataSource)
    startFcmPushDispatcher(dataSource)

    val repository =
        NotificationRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            get("/notifications") {

                val user =
                    call.principal<AuthenticatedUser>()

                if (user == null) {

                    call.respond(
                        HttpStatusCode.Unauthorized,
                        ErrorResponse("Unauthorized")
                    )

                    return@get
                }

                if (user.mustChangePassword) {

                    call.respond(
                        HttpStatusCode.Forbidden,
                        ErrorResponse(
                            "Password change required"
                        )
                    )

                    return@get
                }

                val unreadOnly = (
                        call.request.queryParameters["unreadOnly"]
                            ?: "false"
                        ).toBooleanStrictOrNull()

                val limit = (
                        call.request.queryParameters["limit"]
                            ?: "50"
                        ).toIntOrNull()

                val offset = (
                        call.request.queryParameters["offset"]
                            ?: "0"
                        ).toIntOrNull()

                if (
                    unreadOnly == null ||
                    limit == null ||
                    limit !in 1..100 ||
                    offset == null ||
                    offset < 0
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Invalid notification filters"
                        )
                    )

                    return@get
                }

                val notifications =
                    repository.findNotifications(
                        userId = user.id,
                        unreadOnly = unreadOnly,
                        limit = limit,
                        offset = offset
                    )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    notifications.map {
                        it.toResponse()
                    }
                )
            }
        }
    }
}
