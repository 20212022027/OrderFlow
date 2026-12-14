package com.orderflow.users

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

@Serializable
data class CreateCourierRequest(
    val firstName: String,
    val lastName: String,
    val phoneNumber: String
)

@Serializable
data class CreateCourierResponse(
    val userId: String,
    val firstName: String,
    val lastName: String,
    val accessCode: String,
    val temporaryPassword: String,
    val role: String,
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

                val courier = repository.createCourier(
                    firstName = firstName,
                    lastName = lastName,
                    phoneNumber = phoneNumber
                )

                if (courier == null) {
                    call.respond(
                        HttpStatusCode.Conflict,
                        ErrorResponse("Please try again")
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
