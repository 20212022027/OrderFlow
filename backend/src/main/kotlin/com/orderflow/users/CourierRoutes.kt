package com.orderflow.users

import com.orderflow.auth.AuthenticatedUser
import io.ktor.server.auth.principal
import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import io.ktor.server.routing.get
import java.util.UUID
import io.ktor.server.routing.patch

@Serializable
class CreateCourierRequest(
    val firstName: String,
    val lastName: String,
    val phoneNumber: String,
    val accessCode: String? = null,
    val password: String? = null,
    val reason: String? = null
)

@Serializable
class CreateCourierResponse(
    val userId: String,
    val firstName: String,
    val lastName: String,
    val accessCode: String,
    val temporaryPassword: String,
    val role: String,
    val mustChangePassword: Boolean
)

@Serializable
class EditCourierRequest(
    val firstName: String,
    val lastName: String,
    val phoneNumber: String,
    val accessCode: String,
    val reason: String? = null
)

@Serializable
data class EditCourierResponse(
    val message: String,
    val changed: Boolean
)

@Serializable
class ResetCourierPasswordRequest(
    val password: String? = null,
    val reason: String? = null
)

@Serializable
class ResetCourierPasswordResponse(
    val userId: String,
    val accessCode: String,
    val temporaryPassword: String,
    val mustChangePassword: Boolean
)

fun Application.configureCourierRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = CourierRepository(dataSource)

    val readRepository = CourierReadRepository(dataSource)
    val editRepository = CourierEditRepository(dataSource)
    val passwordResetRepository =
        CourierPasswordResetRepository(dataSource)

    configureCourierLifecycleRoutes(dataSource)
    routing {
        authenticate("orderflow-jwt") {

            get("/manager/couriers") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@get
                }

                val couriers =
                    readRepository.getCouriers()

                call.response.headers.append(
                    "Cache-Control",
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    couriers
                )
            }

            get("/manager/couriers/{id}") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@get
                }

                val courierId = call.parameters["id"]
                    ?.let { value ->

                        runCatching {
                            UUID.fromString(value)
                        }.getOrNull()
                    }

                if (courierId == null) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid courier ID")
                    )

                    return@get
                }

                val courier =
                    readRepository.getCourier(courierId)

                if (courier == null) {

                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse("Courier was not found")
                    )

                    return@get
                }

                call.response.headers.append(
                    "Cache-Control",
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.OK,
                    courier
                )
            }

            patch("/manager/couriers/{id}") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@patch
                }

                val courierId = call.parameters["id"]
                    ?.let { value ->

                        runCatching {
                            UUID.fromString(value)
                        }.getOrNull()
                    }

                if (courierId == null) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid courier ID")
                    )

                    return@patch
                }

                val request = try {

                    call.receive<EditCourierRequest>()

                } catch (e: BadRequestException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )

                    return@patch

                } catch (e: ContentTransformationException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )

                    return@patch

                } catch (e: SerializationException) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )

                    return@patch
                }

                val firstName = request.firstName.trim()
                val lastName = request.lastName.trim()
                val phoneNumber = request.phoneNumber.trim()
                val accessCode = request.accessCode.trim()

                if (
                    firstName.isBlank() ||
                    firstName.length > 100 ||
                    lastName.isBlank() ||
                    lastName.length > 100 ||
                    phoneNumber.isBlank() ||
                    phoneNumber.length > 30
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid courier data")
                    )

                    return@patch
                }

                if (
                    !CourierCredentialsPolicy.isValidAccessCode(accessCode)
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Access code must contain 8 to 50 valid characters"
                        )
                    )

                    return@patch
                }

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                val reason = request.reason?.trim()?.takeIf { it.isNotEmpty() }
                if (reason != null && reason.length > 500) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Reason is too long"))
                    return@patch
                }
                val result = editRepository.updateCourier(
                    managerId = call.principal<AuthenticatedUser>()!!.id,
                    reason = reason,
                    courierId = courierId,
                    firstName = firstName,
                    lastName = lastName,
                    phoneNumber = phoneNumber,
                    accessCode = accessCode
                )

                when (result) {

                    CourierEditResult.UPDATED -> {

                        call.application.log.info(
                            "Courier account updated successfully"
                        )

                        call.respond(
                            HttpStatusCode.OK,
                            EditCourierResponse(
                                message = "Courier updated successfully",
                                changed = true
                            )
                        )
                    }

                    CourierEditResult.UNCHANGED -> {

                        call.respond(
                            HttpStatusCode.OK,
                            EditCourierResponse(
                                message = "No changes detected",
                                changed = false
                            )
                        )
                    }

                    CourierEditResult.NOT_FOUND -> {

                        call.respond(
                            HttpStatusCode.NotFound,
                            ErrorResponse("Courier was not found")
                        )
                    }

                    CourierEditResult.ARCHIVED -> {

                        call.respond(
                            HttpStatusCode.Conflict,
                            ErrorResponse(
                                "Archived courier must be restored before editing"
                            )
                        )
                    }

                    CourierEditResult.DUPLICATE_ACCESS_CODE -> {

                        call.respond(
                            HttpStatusCode.Conflict,
                            ErrorResponse("Access code is already in use")
                        )
                    }
                }
            }

            post("/manager/couriers/{id}/reset-password") {

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@post
                }

                val courierId = call.parameters["id"]
                    ?.let { value ->

                        runCatching {
                            UUID.fromString(value)
                        }.getOrNull()
                    }

                if (courierId == null) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid courier ID")
                    )

                    return@post
                }

                val request = try {

                    call.receive<ResetCourierPasswordRequest>()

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

                val password = request.password

                if (
                    password != null &&
                    !CourierCredentialsPolicy.isValidPassword(password)
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Password must contain 12 to 128 characters"
                        )
                    )

                    return@post
                }

                val reason = request.reason?.trim()?.takeIf { it.isNotEmpty() }
                if (reason != null && reason.length > 500) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Reason is too long"))
                    return@post
                }
                val result = passwordResetRepository.resetPassword(
                    managerId = call.principal<AuthenticatedUser>()!!.id,
                    reason = reason,
                    courierId = courierId,
                    customPassword = password
                )

                when (result) {

                    is CourierPasswordResetResult.Success -> {

                        call.application.log.info(
                            "Courier password reset successfully"
                        )

                        call.respond(
                            HttpStatusCode.OK,
                            ResetCourierPasswordResponse(
                                userId = result.courierId.toString(),
                                accessCode = result.accessCode,
                                temporaryPassword =
                                    result.temporaryPassword,
                                mustChangePassword = true
                            )
                        )
                    }

                    CourierPasswordResetResult.NotFound -> {

                        call.respond(
                            HttpStatusCode.NotFound,
                            ErrorResponse("Courier was not found")
                        )
                    }

                    CourierPasswordResetResult.Archived -> {

                        call.respond(
                            HttpStatusCode.Conflict,
                            ErrorResponse(
                                "Archived courier must be restored before resetting password"
                            )
                        )
                    }

                    CourierPasswordResetResult.SamePassword -> {

                        call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse(
                                "New password must be different from the current password"
                            )
                        )
                    }
                }
            }

            post("/manager/couriers") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@post
                }

                val request = try {
                    call.receive<CreateCourierRequest>()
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

                val firstName = request.firstName.trim()
                val lastName = request.lastName.trim()
                val phoneNumber = request.phoneNumber.trim()

                if (
                    firstName.isBlank() ||
                    firstName.length > 100 ||
                    lastName.isBlank() ||
                    lastName.length > 100 ||
                    phoneNumber.isBlank() ||
                    phoneNumber.length > 30
                ) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid courier data")
                    )
                    return@post
                }

                val accessCode = request.accessCode?.trim()
                val password = request.password

                if (
                    accessCode != null &&
                    !CourierCredentialsPolicy.isValidAccessCode(accessCode)
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Access code must contain 8 to 50 valid characters"
                        )
                    )

                    return@post
                }

                if (
                    password != null &&
                    !CourierCredentialsPolicy.isValidPassword(password)
                ) {

                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse(
                            "Password must contain 12 to 128 characters"
                        )
                    )

                    return@post
                }

                val reason = request.reason?.trim()?.takeIf { it.isNotEmpty() }
                if (reason != null && reason.length > 500) {
                    call.respond(HttpStatusCode.BadRequest, ErrorResponse("Reason is too long"))
                    return@post
                }
                val courier = repository.createCourier(
                    managerId = call.principal<AuthenticatedUser>()!!.id,
                    reason = reason,
                    firstName = firstName,
                    lastName = lastName,
                    phoneNumber = phoneNumber,
                    customAccessCode = accessCode,
                    customPassword = password
                )

                if (courier == null) {

                    val message = if (accessCode != null) {
                        "Access code is already in use"
                    } else {
                        "Please try again"
                    }

                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse(message)
                    )

                    return@post
                }

                call.application.log.info(
                    "Courier account created successfully"
                )

                call.response.headers.append(
                    HttpHeaders.CacheControl,
                    "no-store"
                )

                call.respond(
                    HttpStatusCode.Created,
                    CreateCourierResponse(
                        userId = courier.id.toString(),
                        firstName = firstName,
                        lastName = lastName,
                        accessCode = courier.accessCode,
                        temporaryPassword =
                            courier.temporaryPassword,
                        role = "COURIER",
                        mustChangePassword = true
                    )
                )
            }
        }
    }
}
