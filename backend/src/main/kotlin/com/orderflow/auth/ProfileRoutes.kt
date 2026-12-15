package com.orderflow.auth

import com.orderflow.users.UserRole
import com.orderflow.users.MAX_COURIER_PHOTO_BYTES
import com.orderflow.users.normalizeCourierPhoto
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.io.readByteArray
import javax.sql.DataSource

internal fun Application.configureProfileRoutes(dataSource: DataSource) {
    val repo = ProfileRepository(dataSource)
    routing {
        authenticate("orderflow-jwt") {
            get("/auth/profile") {
                call.response.headers.append(HttpHeaders.CacheControl, "no-store")
                val user = call.principal<AuthenticatedUser>()!!
                if (!call.requireRole(user.role)) return@get
                val profile = repo.get(user)
                if (profile == null) call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Account changed; sign in again"))
                else call.respond(profile)
            }
            get("/auth/profile/photo") {
                call.response.headers.append(HttpHeaders.CacheControl, "no-store")
                val user = call.principal<AuthenticatedUser>()!!
                if (!call.requireRole(user.role)) return@get
                val bytes = repo.photo(user)
                if (bytes == null) call.respond(HttpStatusCode.NotFound, ErrorResponse("Photo not found"))
                else call.respondBytes(bytes, ContentType.Image.PNG)
            }
            put("/auth/profile/photo") {
                call.response.headers.append(HttpHeaders.CacheControl, "no-store")
                if (!call.requireRole(UserRole.MANAGER)) return@put
                val user = call.principal<AuthenticatedUser>()!!
                val mime = call.request.contentType().withoutParameters().toString()
                if (mime !in setOf("image/png", "image/jpeg")) { call.respond(HttpStatusCode.UnsupportedMediaType, ErrorResponse("Use PNG or JPEG")); return@put }
                val bytes = call.receiveChannel().readRemaining(MAX_COURIER_PHOTO_BYTES.toLong() + 1).readByteArray()
                if (bytes.size > MAX_COURIER_PHOTO_BYTES) { call.respond(HttpStatusCode.PayloadTooLarge, ErrorResponse("Photo exceeds 2 MB")); return@put }
                val normalized = normalizeCourierPhoto(bytes, mime)
                if (normalized == null) { call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid photo")); return@put }
                if (!repo.updateManagerPhoto(user, normalized)) call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Account changed; sign in again"))
                else call.respond(RoleAccessResponse("Photo saved"))
            }
            delete("/auth/profile/photo") {
                call.response.headers.append(HttpHeaders.CacheControl, "no-store")
                if (!call.requireRole(UserRole.MANAGER)) return@delete
                if (!repo.updateManagerPhoto(call.principal<AuthenticatedUser>()!!, null)) call.respond(HttpStatusCode.Unauthorized, ErrorResponse("Account changed; sign in again"))
                else call.respond(RoleAccessResponse("Photo removed"))
            }
        }
    }
}
