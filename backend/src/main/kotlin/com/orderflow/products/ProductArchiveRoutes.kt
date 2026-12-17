package com.orderflow.products

import com.orderflow.auth.ErrorResponse
import com.orderflow.auth.JwtServiceKey
import com.orderflow.auth.requireRole
import com.orderflow.database.DatabaseKey
import com.orderflow.users.UserRole
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.Application
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.log
import io.ktor.server.auth.authenticate
import io.ktor.server.response.respond
import io.ktor.server.routing.patch
import io.ktor.server.routing.routing
import java.util.UUID

fun Application.configureProductArchiveRoutes() {

    val dataSource = attributes.getOrNull(DatabaseKey)
        ?: return

    if (attributes.getOrNull(JwtServiceKey) == null) {
        return
    }

    val repository = ProductRepository(dataSource)

    routing {
        authenticate("orderflow-jwt") {

            patch("/manager/products/{id}/archive") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@patch
                }

                call.changeProductStatus(
                    repository,
                    false
                )
            }

            patch("/manager/products/{id}/restore") {

                if (!call.requireRole(UserRole.MANAGER)) {
                    return@patch
                }

                call.changeProductStatus(
                    repository,
                    true
                )
            }
        }
    }
}

private suspend fun ApplicationCall.changeProductStatus(
    repository: ProductRepository,
    isActive: Boolean
) {

    val id = runCatching {
        UUID.fromString(parameters["id"])
    }.getOrNull()

    if (id == null) {
        respond(
            HttpStatusCode.BadRequest,
            ErrorResponse("Invalid product ID")
        )
        return
    }

    val product = repository.setProductActive(
        id = id,
        isActive = isActive
    )

    if (product == null) {
        respond(
            HttpStatusCode.NotFound,
            ErrorResponse("Product not found")
        )
        return
    }

    if (isActive) {
        application.log.info(
            "Product restored successfully"
        )
    } else {
        application.log.info(
            "Product archived successfully"
        )
    }

    respond(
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
