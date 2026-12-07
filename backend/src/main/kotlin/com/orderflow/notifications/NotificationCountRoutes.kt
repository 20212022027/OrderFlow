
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

@Serializable
data class NotificationCountResponse(
    val unreadCount: Long
)

fun Application.configureNotificationCountRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository =
        NotificationCountRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            get("/notifications/unread-count") {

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

                val unreadCount =
                    repository.countUnreadNotifications(
                        userId = user.id
                    )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    NotificationCountResponse(
                        unreadCount = unreadCount
                    )
                )
            }
        }
    }
}
