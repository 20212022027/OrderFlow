package com.orderflow.auth

import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRepository
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.auth.authenticate
import io.ktor.server.auth.principal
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

@Serializable
data class ChangePasswordRequest(
    val currentPassword: String,
    val newPassword: String
)

@Serializable
data class ChangePasswordResponse(
    val message: String
)

fun Application.configureChangePasswordRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = UserRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            for (temporary in listOf(true, false)) {
                post(if (temporary) "/auth/change-password" else "/auth/profile/change-password") {

                    val principal =
                        call.principal<AuthenticatedUser>()!!

                    val user = repository.findById(principal.id)

                    if (
                        user == null ||
                        !user.isActive ||
                        user.authVersion != principal.authVersion
                    ) {
                        call.respond(
                            HttpStatusCode.Unauthorized,
                            ErrorResponse("Authentication required")
                        )
                        return@post
                    }

                    if (user.mustChangePassword != temporary) {
                        call.respond(
                            HttpStatusCode.Forbidden,
                            ErrorResponse(if (temporary) "Temporary password change not required" else "Password change required")
                        )
                        return@post
                    }

                    val request = try {
                        call.receive<ChangePasswordRequest>()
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
                        request.currentPassword.isBlank() ||
                        request.currentPassword.length > 128 ||
                        request.newPassword.isBlank() ||
                        request.newPassword.length !in 12..128 ||
                        request.newPassword == request.currentPassword
                    ) {
                        call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse("Invalid new password")
                        )
                        return@post
                    }

                    val validPassword =
                        withContext(Dispatchers.Default) {
                            PasswordHasher.verify(
                                request.currentPassword,
                                user.passwordHash
                            )
                        }

                    if (!validPassword) {
                        call.application.log.warn(
                            "Password change rejected"
                        )

                        call.respond(
                            HttpStatusCode.Forbidden,
                            ErrorResponse("Incorrect current password")
                        )
                        return@post
                    }

                    val newHash = withContext(Dispatchers.Default) {
                        PasswordHasher.hash(request.newPassword)
                    }

                    val updated = withContext(Dispatchers.IO) {

                        val sql = """
                            UPDATE users
                            SET password_hash = ?,
                                must_change_password = FALSE,
                                auth_version = auth_version + 1,
                                updated_at = NOW()
                            WHERE id = ?
                              AND password_hash = ?
                              AND is_active = TRUE
                              AND must_change_password = ?
                              AND auth_version = ?
                        """.trimIndent()

                        dataSource.connection.use { connection ->
                            connection.prepareStatement(sql).use { statement ->

                                statement.setString(1, newHash)
                                statement.setObject(2, user.id)
                                statement.setString(3, user.passwordHash)
                                statement.setBoolean(4, temporary)
                                statement.setLong(5, principal.authVersion)

                                statement.executeUpdate() == 1
                            }
                        }
                    }

                    if (!updated) {
                        call.respond(
                            HttpStatusCode.Conflict,
                            ErrorResponse("Account has changed. Please sign in again")
                        )
                        return@post
                    }

                    call.application.log.info(
                        "Password changed successfully"
                    )

                    call.respond(
                        HttpStatusCode.OK,
                        ChangePasswordResponse(
                            "Password changed successfully. Please sign in again"
                        )
                    )
                }
            }
        }
    }
}
