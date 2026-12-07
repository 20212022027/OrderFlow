
package com.orderflow.auth

import com.orderflow.users.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable

@Serializable
data class RoleAccessResponse(
    val message: String
)

fun Application.configureRoleRoutes() {

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    routing {
        authenticate("orderflow-jwt") {

            get("/manager/access") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@get
                }

                call.respond(
                    HttpStatusCode.OK,
                    RoleAccessResponse(
                        "Manager access granted"
                    )
                )
            }

            get("/courier/access") {

                if (!call.requireRole(UserRole.COURIER)) {
                    return@get
                }

                call.respond(
                    HttpStatusCode.OK,
                    RoleAccessResponse(
                        "Courier access granted"
                    )
                )
            }
        }
    }
}
