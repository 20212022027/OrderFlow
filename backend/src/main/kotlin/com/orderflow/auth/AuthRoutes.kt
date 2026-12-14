
package com.orderflow.auth

import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.util.UUID

@Serializable
data class LoginRequest(
    val accessCode: String,
    val password: String
)

@Serializable
data class LoginResponse(
    val userId: String,
    val role: String,
    val mustChangePassword: Boolean,
    val accessToken: String,
    val expiresIn: Long
)

@Serializable
data class ErrorResponse(
    val message: String
)

fun Application.configureAuthRoutes() {

    val repository = attributes.getOrNull(DatabaseKey)
        ?.let { UserRepository(it) }

    val jwtService = attributes.getOrNull(JwtServiceKey)

    val dummyHash = if (repository != null) {
        PasswordHasher.hash(UUID.randomUUID().toString())
    } else {
        ""
    }

    routing {
        post("/auth/login") {

            if (repository == null || jwtService == null) {
                call.respond(
                    HttpStatusCode.ServiceUnavailable,
                    ErrorResponse("Authentication unavailable")
                )
                return@post
            }

            val request = try {
                call.receive<LoginRequest>()
            } catch (e: BadRequestException) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse("Invalid request")
                )
                return@post
            } catch (e: ContentTransformationException) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse("Invalid request")
                )
                return@post
            } catch (e: SerializationException) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse("Invalid request")
                )
                return@post
            }

            if (
                request.accessCode.isBlank() ||
                request.accessCode.length > 50 ||
                request.password.isBlank() ||
                request.password.length > 128
            ) {
                call.respond(
                    HttpStatusCode.BadRequest,
                    ErrorResponse("Invalid login data")
                )
                return@post
            }

            val user = repository.findByAccessCode(
                request.accessCode
            )

            val validPassword = withContext(
                Dispatchers.Default
            ) {
                PasswordHasher.verify(
                    request.password,
                    user?.passwordHash ?: dummyHash
                )
            }

            if (
                user == null ||
                !validPassword ||
                !user.isActive ||
                !repository.recordSuccessfulLogin(user)
            ) {
                call.application.log.warn("Login rejected")

                call.respond(
                    HttpStatusCode.Unauthorized,
                    ErrorResponse(
                        "Invalid access code or password"
                    )
                )
                return@post
            }

            call.application.log.info(
                "Login credentials verified"
            )

            call.respond(
                HttpStatusCode.OK,
                LoginResponse(
                    userId = user.id.toString(),
                    role = user.role.name,
                    mustChangePassword =
                        user.mustChangePassword,
                    accessToken =
                        jwtService.createToken(
                            userId = user.id,
                            mustChangePassword = user.mustChangePassword,
                            authVersion = user.authVersion
                        ),
                    expiresIn =
                        jwtService.expiresInSeconds
                )
            )
        }
    }
}
