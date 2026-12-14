package com.orderflow.users

import com.orderflow.auth.AuthenticatedUser
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.requireRole
import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.auth.*
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import io.ktor.utils.io.*
import kotlinx.io.readByteArray
import kotlinx.serialization.SerializationException
import java.util.UUID
import javax.sql.DataSource

internal fun Application.configureCourierLifecycleRoutes(dataSource: DataSource) {
    val lifecycle = CourierLifecycleRepository(dataSource)
    val activity = CourierActivityRepository(dataSource)
    val read = CourierReadRepository(dataSource)
    val photos = CourierPhotoRepository(dataSource)
    routing {
        authenticate("orderflow-jwt") {
            for (action in listOf("suspend", "unsuspend", "archive", "restore")) {
                post("/manager/couriers/{id}/$action") {
                    call.response.headers.append(HttpHeaders.CacheControl, "no-store")
                    if (!call.requireRole(UserRole.MANAGER)) return@post
                    val id = call.courierIdOrReject() ?: return@post
                    val request = try { call.receive<CourierLifecycleRequest>() }
                    catch (e: BadRequestException) { call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid request")); return@post }
                    catch (e: ContentTransformationException) { call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid request")); return@post }
                    catch (e: SerializationException) { call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid request")); return@post }
                    val reason = request.reason?.trim()?.takeIf { it.isNotEmpty() }
                    if ((reason == null && action in setOf("suspend", "archive")) || (reason != null && reason.length > 500)) {
                        call.respond(HttpStatusCode.BadRequest, ErrorResponse("Reason is required for suspension/archive and must not exceed 500 characters"))
                        return@post
                    }
                    call.respondLifecycle(lifecycle.change(id, call.principal<AuthenticatedUser>()!!.id, action, reason))
                }
            }
            get("/manager/couriers/{id}/activity") {
                if (!call.requireRole(UserRole.MANAGER)) return@get
                call.response.headers.append(HttpHeaders.CacheControl, "no-store")
                val id = call.courierIdOrReject() ?: return@get
                val limit = (call.request.queryParameters["limit"] ?: "50").toIntOrNull()
                val offset = (call.request.queryParameters["offset"] ?: "0").toIntOrNull()
                if (limit == null || limit !in 1..100 || offset == null || offset < 0) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid pagination")); return@get
                }
                if (read.getCourier(id) == null) { call.respond(HttpStatusCode.NotFound, ErrorResponse("Courier was not found")); return@get }
                call.respond(activity.list(id, limit, offset))
            }
            put("/manager/couriers/{id}/photo") {
                if (!call.requireRole(UserRole.MANAGER)) return@put
                call.response.headers.append(HttpHeaders.CacheControl, "no-store")
                val id = call.courierIdOrReject() ?: return@put
                val mime = call.request.contentType().withoutParameters().toString()
                if (mime !in setOf("image/png", "image/jpeg")) {
                    call.respond(HttpStatusCode.UnsupportedMediaType, ErrorResponse("Use PNG or JPEG")); return@put
                }
                // Limit even chunked requests; never buffer an unbounded body.
                val bytes = call.receiveChannel().readRemaining(MAX_COURIER_PHOTO_BYTES.toLong() + 1).readByteArray()
                if (bytes.size > MAX_COURIER_PHOTO_BYTES) {
                    call.respond(HttpStatusCode.PayloadTooLarge, ErrorResponse("Photo exceeds 2 MB")); return@put
                }
                val image = normalizeCourierPhoto(bytes, mime)
                if (image == null) { call.respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid photo or image dimensions exceed 2048 pixels")); return@put }
                call.respondLifecycle(photos.update(id, call.principal<AuthenticatedUser>()!!.id, image))
            }
            delete("/manager/couriers/{id}/photo") {
                if (!call.requireRole(UserRole.MANAGER)) return@delete
                call.response.headers.append(HttpHeaders.CacheControl, "no-store")
                val id = call.courierIdOrReject() ?: return@delete
                call.respondLifecycle(photos.update(id, call.principal<AuthenticatedUser>()!!.id, null))
            }
            get("/couriers/{id}/photo") {
                val user = call.principal<AuthenticatedUser>()!!
                if (!call.requireRole(user.role)) return@get
                val id = call.courierIdOrReject() ?: return@get
                if (user.role != UserRole.MANAGER && user.id != id) {
                    call.respond(HttpStatusCode.Forbidden, ErrorResponse("Access denied")); return@get
                }
                call.response.headers.append(HttpHeaders.CacheControl, "no-store")
                val bytes = photos.get(id)
                if (bytes == null) { call.respond(HttpStatusCode.NotFound, ErrorResponse("Photo not found")); return@get }
                call.respondBytes(bytes, ContentType.Image.PNG)
            }
        }
    }
}

private suspend fun ApplicationCall.courierIdOrReject(): UUID? {
    val id = parameters["id"]?.let { runCatching { UUID.fromString(it) }.getOrNull() }
    if (id == null) respond(HttpStatusCode.BadRequest, ErrorResponse("Invalid courier ID"))
    return id
}

private suspend fun ApplicationCall.respondLifecycle(result: CourierLifecycleResult) {
    when (result) {
        is CourierLifecycleResult.Success -> respond(CourierLifecycleResponse(result.status, result.changed))
        CourierLifecycleResult.NotFound -> respond(HttpStatusCode.NotFound, ErrorResponse("Courier was not found"))
        is CourierLifecycleResult.Conflict -> respond(HttpStatusCode.Conflict, ErrorResponse(result.message))
    }
}
