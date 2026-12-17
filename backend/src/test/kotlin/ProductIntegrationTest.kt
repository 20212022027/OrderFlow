package com.orderflow

import com.orderflow.auth.LoginRequest
import com.orderflow.auth.LoginResponse
import com.orderflow.auth.PasswordHasher
import com.orderflow.products.CreateProductRequest
import com.orderflow.products.ProductResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.put
import io.ktor.client.request.delete
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProductIntegrationTest {

    @Test
    fun testProductManagementWorkflow() {

        val dbUrl =
            "jdbc:postgresql://localhost:5432/orderflow_test"

        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("DB_USER") == "orderflow_user")
        require(System.getenv("BOOTSTRAP_MANAGER") != "true")

        val dbUser = "orderflow_user"
        val dbPassword = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is missing")

        val uniqueId = UUID.randomUUID().toString()

        val marker = "Test-$uniqueId"
        val article = "PRD-$uniqueId"
        val managerCode = "M-$uniqueId"
        val courierCode = "C-$uniqueId"
        val password = "IntegrationTest123!"

        testApplication {

            environment {
                config = ApplicationConfig("application.conf")
            }

            startApplication()

            try {

                // Create test users

                DriverManager.getConnection(
                    dbUrl, dbUser, dbPassword
                ).use { connection ->

                    val sql = """
                        INSERT INTO users (
                            first_name,
                            last_name,
                            phone_number,
                            access_code,
                            password_hash,
                            role,
                            must_change_password
                        )
                        VALUES (?, ?, '000', ?, ?, ?, FALSE)
                    """.trimIndent()

                    connection.prepareStatement(sql).use { statement ->

                        for ((code, role) in listOf(
                            managerCode to "MANAGER",
                            courierCode to "COURIER"
                        )) {
                            statement.setString(1, marker)
                            statement.setString(2, role)
                            statement.setString(3, code)
                            statement.setString(
                                4,
                                PasswordHasher.hash(password)
                            )
                            statement.setString(5, role)

                            statement.executeUpdate()
                        }
                    }
                }

                val managerToken = client.login(
                    managerCode, password
                )

                val courierToken = client.login(
                    courierCode, password
                )

                val productRequest = CreateProductRequest(
                    name = "Test Product",
                    article = article,
                    category = "Test Category",
                    description = "Integration test product",
                    price = 850,
                    imageUrl = "https://example.com/product.png"
                )

                val path = "/manager/products"

                // 1. Create product

                val creation = client.sendJson(
                    HttpMethod.Post,
                    path,
                    productRequest,
                    managerToken
                )

                assertEquals(
                    HttpStatusCode.Created,
                    creation.status
                )

                val product =
                    Json.decodeFromString<ProductResponse>(
                        creation.bodyAsText()
                    )

                assertEquals(article, product.article)
                assertEquals(850L, product.price)
                assertTrue(product.isActive)

                val productPath = "$path/${product.id}"

                // Real product photo upload, role separation, and deletion.
                val image = java.awt.image.BufferedImage(8,8,java.awt.image.BufferedImage.TYPE_INT_RGB)
                val png = java.io.ByteArrayOutputStream().use { out -> javax.imageio.ImageIO.write(image,"png",out);out.toByteArray() }
                assertEquals(HttpStatusCode.NotFound,client.get("$productPath/photo"){bearerAuth(managerToken)}.status)
                assertEquals(HttpStatusCode.Forbidden,client.put("$productPath/photo"){bearerAuth(courierToken);contentType(ContentType.Image.PNG);setBody(png)}.status)
                assertEquals(HttpStatusCode.OK,client.put("$productPath/photo"){bearerAuth(managerToken);contentType(ContentType.Image.PNG);setBody(png)}.status)
                assertEquals(HttpStatusCode.OK,client.get("$productPath/photo"){bearerAuth(managerToken)}.status)
                assertTrue(Json.decodeFromString<ProductResponse>(client.get(productPath){bearerAuth(managerToken)}.bodyAsText()).photoUpdatedAt!=null)
                assertEquals(HttpStatusCode.OK,client.delete("$productPath/photo"){bearerAuth(managerToken)}.status)
                assertEquals(HttpStatusCode.NotFound,client.get("$productPath/photo"){bearerAuth(managerToken)}.status)
                assertEquals(null,Json.decodeFromString<ProductResponse>(client.get(productPath){bearerAuth(managerToken)}.bodyAsText()).photoUpdatedAt)

                // 2. Duplicate article

                val duplicate = client.sendJson(
                    HttpMethod.Post,
                    path,
                    productRequest,
                    managerToken
                )

                assertEquals(
                    HttpStatusCode.Conflict,
                    duplicate.status
                )

                // 3. Negative price

                val invalidPrice = client.sendJson(
                    HttpMethod.Post,
                    path,
                    productRequest.copy(price = -100),
                    managerToken
                )

                assertEquals(
                    HttpStatusCode.BadRequest,
                    invalidPrice.status
                )

                // 4. Get products

                val listResponse = client.get(path) {
                    bearerAuth(managerToken)
                }

                assertEquals(
                    HttpStatusCode.OK,
                    listResponse.status
                )

                val products =
                    Json.decodeFromString<List<ProductResponse>>(
                        listResponse.bodyAsText()
                    )

                assertTrue(products.any {
                    it.id == product.id
                })

                // 5. Get product by ID

                val singleProduct = client.get(productPath) {
                    bearerAuth(managerToken)
                }

                assertEquals(
                    HttpStatusCode.OK,
                    singleProduct.status
                )

                // 6. Update product

                val update = client.sendJson(
                    HttpMethod.Put,
                    productPath,
                    productRequest.copy(
                        name = "Updated Test Product",
                        price = 1050
                    ),
                    managerToken
                )

                assertEquals(
                    HttpStatusCode.OK,
                    update.status
                )

                val updatedProduct =
                    Json.decodeFromString<ProductResponse>(
                        update.bodyAsText()
                    )

                assertEquals(1050L, updatedProduct.price)
                assertEquals(
                    "Updated Test Product",
                    updatedProduct.name
                )

                // 7. Archive product

                val archive = client.patch(
                    "$productPath/archive"
                ) {
                    bearerAuth(managerToken)
                }

                assertEquals(
                    HttpStatusCode.OK,
                    archive.status
                )

                val archivedProduct =
                    Json.decodeFromString<ProductResponse>(
                        archive.bodyAsText()
                    )

                assertFalse(archivedProduct.isActive)

                // 8. Archived product is hidden

                val activeResponse = client.get(path) {
                    bearerAuth(managerToken)
                }

                assertEquals(
                    HttpStatusCode.OK,
                    activeResponse.status
                )

                val activeProducts =
                    Json.decodeFromString<List<ProductResponse>>(
                        activeResponse.bodyAsText()
                    )

                assertFalse(activeProducts.any {
                    it.id == product.id
                })

                val allResponse = client.get(
                    "$path?includeArchived=true"
                ) {
                    bearerAuth(managerToken)
                }

                assertEquals(
                    HttpStatusCode.OK,
                    allResponse.status
                )

                val allProducts =
                    Json.decodeFromString<List<ProductResponse>>(
                        allResponse.bodyAsText()
                    )

                assertTrue(allProducts.any {
                    it.id == product.id && !it.isActive
                })

                // 9. Restore product

                val restore = client.patch(
                    "$productPath/restore"
                ) {
                    bearerAuth(managerToken)
                }

                assertEquals(
                    HttpStatusCode.OK,
                    restore.status
                )

                val restoredProduct =
                    Json.decodeFromString<ProductResponse>(
                        restore.bodyAsText()
                    )

                assertTrue(restoredProduct.isActive)

                // 10. Request without JWT

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get(path).status
                )

                // 11. Courier access denied

                val courierAccess = client.get(path) {
                    bearerAuth(courierToken)
                }

                assertEquals(
                    HttpStatusCode.Forbidden,
                    courierAccess.status
                )

                // 12. Product not found

                val missingProduct = client.get(
                    "$path/${UUID.randomUUID()}"
                ) {
                    bearerAuth(managerToken)
                }

                assertEquals(
                    HttpStatusCode.NotFound,
                    missingProduct.status
                )

            } finally {

                // Remove test data

                DriverManager.getConnection(
                    dbUrl, dbUser, dbPassword
                ).use { connection ->

                    connection.prepareStatement(
                        "DELETE FROM products WHERE article = ?"
                    ).use {
                        it.setString(1, article)
                        it.executeUpdate()
                    }

                    connection.prepareStatement(
                        "DELETE FROM users WHERE first_name = ?"
                    ).use {
                        it.setString(1, marker)
                        it.executeUpdate()
                    }
                }
            }
        }
    }

    private suspend fun HttpClient.login(
        accessCode: String,
        password: String
    ): String {

        val response = sendJson(
            HttpMethod.Post,
            "/auth/login",
            LoginRequest(accessCode, password)
        )

        assertEquals(
            HttpStatusCode.OK,
            response.status
        )

        return Json.decodeFromString<LoginResponse>(
            response.bodyAsText()
        ).accessToken
    }

    private suspend inline fun <reified T> HttpClient.sendJson(
        httpMethod: HttpMethod,
        path: String,
        payload: T,
        token: String? = null
    ): HttpResponse = request(path) {

        method = httpMethod

        contentType(ContentType.Application.Json)

        if (token != null) {
            bearerAuth(token)
        }

        setBody(Json.encodeToString(payload))
    }
}
