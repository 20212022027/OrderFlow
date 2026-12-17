package com.orderflow.products

import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.auth.authenticate
import io.ktor.server.plugins.BadRequestException
import io.ktor.server.plugins.ContentTransformationException
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.put
import io.ktor.server.routing.routing
import kotlinx.serialization.SerializationException
import java.sql.SQLException
import java.util.UUID

fun Application.configureProductUpdateRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = ProductRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            put("/manager/products/{id}") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@put
                }

                val id = runCatching {
                    UUID.fromString(call.parameters["id"])
                }.getOrNull()

                if (id == null) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid product ID")
                    )
                    return@put
                }

                val request = try {
                    call.receive<CreateProductRequest>()
                } catch (e: BadRequestException) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )
                    return@put
                } catch (e: ContentTransformationException) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )
                    return@put
                } catch (e: SerializationException) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid request")
                    )
                    return@put
                }

                val name = request.name.trim()
                val article = request.article.trim()
                val category = request.category.trim()
                val description = request.description.trim()

                val imageUrl = request.imageUrl
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }

                if (
                    name.isBlank() ||
                    name.length > 255 ||
                    article.isBlank() ||
                    article.length > 100 ||
                    category.isBlank() ||
                    category.length > 100 ||
                    description.length > 5000 ||
                    (imageUrl?.length ?: 0) > 2048 ||
                    request.price < 0
                ) {
                    call.respond(
                        HttpStatusCode.BadRequest,
                        ErrorResponse("Invalid product data")
                    )
                    return@put
                }

                val product = try {

                    repository.updateProduct(
                        id = id,
                        name = name,
                        article = article,
                        category = category,
                        description = description,
                        price = request.price,
                        imageUrl = imageUrl
                    )

                } catch (e: SQLException) {

                    if (e.sqlState == "23505") {

                        call.application.log.warn(
                            "Product update rejected: duplicate article"
                        )

                        call.respond(
                            HttpStatusCode.Conflict,
                            ErrorResponse("Product article already exists")
                        )

                        return@put
                    }

                    throw e
                }

                if (product == null) {
                    call.respond(
                        HttpStatusCode.NotFound,
                        ErrorResponse("Product not found")
                    )
                    return@put
                }

                call.application.log.info(
                    "Product updated successfully"
                )

                call.respond(
                    HttpStatusCode.OK,
                    ProductResponse(
                        id = product.id.toString(),
                        name = product.name,
                        article = product.article,
                        category = product.category,
                        description = product.description,
                        price = product.price,
                        imageUrl = product.imageUrl,
                        isActive = product.isActive,
                        photoUpdatedAt = product.photoUpdatedAt
                    )
                )
            }
        }
    }
}
