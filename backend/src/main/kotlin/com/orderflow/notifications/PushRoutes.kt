package com.orderflow.notifications

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.util.UUID
import java.time.OffsetDateTime
import java.time.ZoneOffset
import javax.sql.DataSource

@Serializable
data class PushDeviceRequest(val token: String)

internal fun pushBinding(jwt: String): String {
    val sid = runCatching { com.auth0.jwt.JWT.decode(jwt).getClaim("sid").asString()?.let { UUID.fromString(it).toString() } }.getOrNull()
    return MessageDigest.getInstance("SHA-256").digest((sid?.let { "session:$it" } ?: jwt).toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it.toInt() and 255) }
}
internal fun validPushToken(token: String): Boolean = token.length in 16..4096 && token.all { it.code in 33..126 }

fun Application.configurePushRoutes(dataSource: DataSource) {
    val jwtService = attributes.getOrNull(JwtServiceKey) ?: return
    routing {
        authenticate("orderflow-jwt") {
            put("/notifications/push-device") {
                val user = call.principal<AuthenticatedUser>()!!
                if (user.mustChangePassword) {
                    call.respond(HttpStatusCode.Forbidden, ErrorResponse("Password change required")); return@put
                }
                val jwt = call.request.headers[HttpHeaders.Authorization]?.substringAfter(' ', "") ?: ""
                val expires = jwtService.verifier.verify(jwt).expiresAt.toInstant().atOffset(ZoneOffset.UTC)
                val token = call.receive<PushDeviceRequest>().token
                if (!validPushToken(token)) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid push token")); return@put
                }
                val binding = pushBinding(jwt)
                val changed = withContext(Dispatchers.IO) {
                    dataSource.connection.use { c ->
                        c.prepareStatement("""
                            INSERT INTO push_devices(token,user_id,auth_version,binding,expires_at)
                            SELECT ?,id,auth_version,?,? FROM users
                            WHERE id=? AND is_active AND NOT must_change_password AND auth_version=?
                            ON CONFLICT (token) DO UPDATE SET user_id=excluded.user_id,
                                auth_version=excluded.auth_version,binding=excluded.binding,expires_at=excluded.expires_at,
                                registered_at=CASE WHEN push_devices.binding=excluded.binding THEN push_devices.registered_at ELSE now() END
                        """.trimIndent()).use { s ->
                            s.setString(1,token);s.setString(2,binding);s.setObject(3,expires)
                            s.setObject(4,user.id);s.setLong(5,user.authVersion);s.executeUpdate()
                        }
                    }
                }
                if (changed != 1) call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Session invalid"))
                else call.respond(HttpStatusCode.NoContent)
            }
            post("/notifications/push-device/remove") {
                val user = call.principal<AuthenticatedUser>()!!
                val jwt = call.request.headers[HttpHeaders.Authorization]?.substringAfter(' ', "") ?: ""
                val token = call.receive<PushDeviceRequest>().token
                if (!validPushToken(token)) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid push token")); return@post
                }
                withContext(Dispatchers.IO) {
                    dataSource.connection.use { c ->
                        c.prepareStatement("DELETE FROM push_devices WHERE token=? AND user_id=? AND binding=?").use { s ->
                            s.setString(1,token);s.setObject(2,user.id);s.setString(3,pushBinding(jwt));s.executeUpdate()
                        }
                    }
                }
                call.respond(HttpStatusCode.NoContent)
            }
        }
    }
}
