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
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.util.UUID

@Serializable
data class CreateProductRequest(
    val name: String,
    val article: String,
    val category: String,
    val description: String = "",
    val price: Long,
    val imageUrl: String? = null
)

@Serializable
data class ProductResponse(
    val id: String,
    val name: String,
    val article: String,
    val category: String,
    val description: String,
    val price: Long,
    val imageUrl: String?,
    val isActive: Boolean,
    val photoUpdatedAt: String? = null
)

private fun ProductRecord.toResponse(): ProductResponse {
    return ProductResponse(
        id = id.toString(),
        name = name,
        article = article,
        category = category,
        description = description,
        price = price,
        imageUrl = imageUrl,
        isActive = isActive,
        photoUpdatedAt = photoUpdatedAt
    )
}

fun Application.configureProductRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    configureProductPhotoRoutes(dataSource)
    val repository = ProductRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            route("/manager/products") {

                // Create product

                post {

                    if (!call.requireRole(UserRole.MANAGER)) {
                        return@post
                    }

                    val request = try {
                        call.receive<CreateProductRequest>()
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
                        return@post
                    }

                    val product = repository.createProduct(
                        name = name,
                        article = article,
                        category = category,
                        description = description,
                        price = request.price,
                        imageUrl = imageUrl
                    )

                    if (product == null) {

                        call.application.log.warn(
                            "Product creation rejected: duplicate article"
                        )

                        call.respond(
                            HttpStatusCode.Conflict,
                            ErrorResponse("Product article already exists")
                        )
                        return@post
                    }

                    call.application.log.info(
                        "Product created successfully"
                    )

                    call.respond(
                        HttpStatusCode.Created,
                        product.toResponse()
                    )
                }

                // Get all products

                get {

                    if (!call.requireRole(UserRole.MANAGER)) {
                        return@get
                    }

                    val includeArchived = call.request
                        .queryParameters["includeArchived"]
                        ?.equals("true", ignoreCase = true)
                        ?: false

                    val products = repository.findAll(
                        includeArchived = includeArchived
                    )

                    call.respond(
                        HttpStatusCode.OK,
                        products.map { it.toResponse() }
                    )
                }

                // Get product by ID

                get("/{id}") {

                    if (!call.requireRole(UserRole.MANAGER)) {
                        return@get
                    }

                    val id = runCatching {
                        UUID.fromString(call.parameters["id"])
                    }.getOrNull()

                    if (id == null) {
                        call.respond(
                            HttpStatusCode.BadRequest,
                            ErrorResponse("Invalid product ID")
                        )
                        return@get
                    }

                    val product = repository.findById(id)

                    if (product == null) {
                        call.respond(
                            HttpStatusCode.NotFound,
                            ErrorResponse("Product not found")
                        )
                        return@get
                    }

                    call.respond(
                        HttpStatusCode.OK,
                        product.toResponse()
                    )
                }
            }
        }
    }
}
