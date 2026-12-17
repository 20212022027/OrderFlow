package com.orderflow.auth

import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRepository
import com.orderflow.users.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.authentication
import io.ktor.server.auth.jwt.jwt
import io.ktor.server.auth.principal
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import java.util.Base64
import java.util.UUID

data class AuthenticatedUser(
    val id: UUID,
    val role: UserRole,
    val mustChangePassword: Boolean,
    val authVersion: Long,
    val businessOwnerId: UUID? = null
) {
    val scopeId: UUID get() = businessOwnerId ?: id
}

@Serializable
data class CurrentUserResponse(
    val userId: String,
    val role: String,
    val mustChangePassword: Boolean
)

fun Application.configureJwtAuthentication() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    val secret = System.getenv("JWT_SECRET")
        ?: error("JWT_SECRET is not configured")

    val secretBytes = Base64.getDecoder().decode(secret)

    require(secretBytes.size >= 32) {
        "JWT secret must contain at least 32 bytes"
    }

    val jwtService = JwtService(secretBytes)

    attributes.put(JwtServiceKey, jwtService)

    val repository = UserRepository(dataSource)

    authentication {
        jwt("orderflow-jwt") {

            realm = "OrderFlow"

            verifier(jwtService.verifier)

            validate { credential ->

                val userId = runCatching {
                    UUID.fromString(
                        credential.payload.subject
                    )
                }.getOrNull()

                val user = userId?.let {
                    repository.findById(it)
                }

                val tokenPasswordState = credential.payload
                    .getClaim("must_change_password")
                    .asBoolean()

                val tokenAuthVersion = credential.payload
                    .getClaim("auth_version")
                    .asLong()

                if (
                    user != null &&
                    user.isActive &&
                    tokenPasswordState == user.mustChangePassword &&
                    tokenAuthVersion != null &&
                    tokenAuthVersion == user.authVersion
                ) {
                    AuthenticatedUser(
                        id = user.id,
                        role = user.role,
                        mustChangePassword =
                            user.mustChangePassword,
                        authVersion =
                            user.authVersion,
                        businessOwnerId = user.businessOwnerId
                    )
                } else {
                    null
                }
            }

            challenge { _, _ ->
                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(
                        "Invalid or expired token"
                    )
                )
            }
        }
    }

    configureSessionRenewalRoutes(dataSource,jwtService)
    configureProfileRoutes(dataSource)
    com.orderflow.users.configureStaffRoutes(this, dataSource)
    com.orderflow.users.configureDisplayIdRoutes(this, dataSource)

    routing {
        authenticate("orderflow-jwt") {
            get("/auth/me") {

                val user =
                    call.principal<AuthenticatedUser>()!!

                call.respond(
                    CurrentUserResponse(
                        userId = user.id.toString(),
                        role = user.role.name,
                        mustChangePassword =
                            user.mustChangePassword
                    )
                )
            }
        }
    }
}
