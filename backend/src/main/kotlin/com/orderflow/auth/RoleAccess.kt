package com.orderflow.auth

import com.orderflow.users.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.log
import io.ktor.server.auth.principal
import io.ktor.server.response.respond

suspend fun ApplicationCall.requireRole(
    requiredRole: UserRole
): Boolean {

    val user = principal<AuthenticatedUser>()

    if (user == null) {
        respond(
            HttpStatusCode.Unauthorized,
            ErrorResponse("Authentication required")
        )
        return false
    }

    if (user.role != requiredRole) {

        application.log.warn("Access denied: insufficient role")

        respond(
            HttpStatusCode.Forbidden,
            ErrorResponse("Access denied")
        )
        return false
    }

    if (user.mustChangePassword) {
        respond(
            HttpStatusCode.Forbidden,
            ErrorResponse("Password change required")
        )
        return false
    }

    return true
}
