
package com.orderflow

import com.orderflow.auth.PasswordHasher
import io.ktor.client.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.server.config.*
import io.ktor.server.testing.*
import kotlinx.serialization.json.*
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.*

class CourierOrderIntegrationTest {

    @Test
    fun testCourierOrderWorkflow() = testApplication {

        val fixture = Fixture()

        environment {
            config = ApplicationConfig("application.conf")
        }

        startApplication()

        try {

            fixture.seed()

            val managerToken = client.login(fixture.manager)
            val courierToken = client.login(fixture.courier)
            val otherCourierToken = client.login(
                fixture.otherCourier
            )

            testOrderLifecycle(
                client,
                fixture,
                managerToken,
                courierToken,
                otherCourierToken
            )

            testFiltersAndPagination(
                client,
                fixture,
                managerToken,
                courierToken,
                otherCourierToken
            )

            testSecurityAndValidation(
                client,
                managerToken,
                courierToken
            )

        } finally {

            fixture.cleanup()
        }
    }

    // =========================================
    // Order lifecycle
    // =========================================

    private suspend fun testOrderLifecycle(
        client: HttpClient,
        fixture: Fixture,
        managerToken: String,
        courierToken: String,
        otherCourierToken: String
    ) {

        assertTrue(
            client.myOrders(courierToken).isEmpty()
        )

        val orderId = client.createOrder(
            managerToken,
            fixture
        )

        val path = "/courier/orders/$orderId"

        // Available order is not a personal order

        assertTrue(
            client.myOrders(courierToken).isEmpty()
        )

        client.api(
            path,
            courierToken,
            expected = 404..404
        )

        // Accept order

        client.action("$path/accept", courierToken)

        val acceptedOrders = client.myOrders(courierToken)

        assertEquals(1, acceptedOrders.size)

        val details = client.api(
            path,
            courierToken
        ).jsonObject

        assertEquals(
            orderId,
            details.getValue("id").jsonPrimitive.content
        )

        assertEquals(
            fixture.courier.toString(),
            details.getValue("courierId")
                .jsonPrimitive.content
        )

        assertEquals(
            "ACCEPTED",
            details.getValue("status")
                .jsonPrimitive.content
        )

        assertEquals(
            "Test Customer",
            details.getValue("customerName")
                .jsonPrimitive.content
        )

        assertEquals(
            "Test Delivery Address",
            details.getValue("deliveryAddress")
                .jsonPrimitive.content
        )

        assertEquals(
            250L,
            details.getValue("courierReward")
                .jsonPrimitive.long
        )

        assertEquals(
            2500L,
            details.getValue("totalAmount")
                .jsonPrimitive.long
        )

        val items = details.getValue("items").jsonArray

        assertEquals(2, items.size)

        val firstItem = items.first {
            it.jsonObject.getValue("productId")
                .jsonPrimitive.content ==
                    fixture.product.toString()
        }.jsonObject

        assertEquals(
            2,
            firstItem.getValue("quantity")
                .jsonPrimitive.int
        )

        assertEquals(
            1000L,
            firstItem.getValue("unitPrice")
                .jsonPrimitive.long
        )

        // Another courier cannot see this order

        assertTrue(
            client.myOrders(otherCourierToken).isEmpty()
        )

        client.api(
            path,
            otherCourierToken,
            expected = 404..404
        )

        // Release order

        client.action("$path/release", courierToken)

        assertTrue(
            client.myOrders(courierToken).isEmpty()
        )

        client.api(
            path,
            courierToken,
            expected = 404..404
        )

        // Another courier accepts the released order

        client.action("$path/accept", otherCourierToken)

        assertEquals(
            1,
            client.myOrders(otherCourierToken).size
        )

        client.api(
            path,
            courierToken,
            expected = 404..404
        )

        client.action("$path/release", otherCourierToken)

        // Original courier accepts again

        client.action("$path/accept", courierToken)

        client.action("$path/start", courierToken)

        assertEquals(
            "ON_THE_WAY",
            client.orderStatus(path, courierToken)
        )

        client.action("$path/complete", courierToken)

        assertEquals(
            "DELIVERED",
            client.orderStatus(path, courierToken)
        )

        println("Courier order lifecycle tests passed")
    }

    // =========================================
    // Filters and pagination
    // =========================================

    private suspend fun testFiltersAndPagination(
        client: HttpClient,
        fixture: Fixture,
        managerToken: String,
        courierToken: String,
        otherCourierToken: String
    ) {

        // Create an accepted order

        val acceptedId = client.createOrder(
            managerToken, fixture
        )

        client.action(
            "/courier/orders/$acceptedId/accept",
            courierToken
        )

        // Create an order in delivery

        val onTheWayId = client.createOrder(
            managerToken, fixture
        )

        client.action(
            "/courier/orders/$onTheWayId/accept",
            courierToken
        )

        client.action(
            "/courier/orders/$onTheWayId/start",
            courierToken
        )

        // Create a cancelled assigned order

        val cancelledId = client.createOrder(
            managerToken, fixture
        )

        client.action(
            "/courier/orders/$cancelledId/accept",
            courierToken
        )

        client.action(
            "/manager/orders/$cancelledId/cancel",
            managerToken
        )

        // Create an order belonging to another courier

        val otherId = client.createOrder(
            managerToken, fixture
        )

        client.action(
            "/courier/orders/$otherId/accept",
            otherCourierToken
        )

        // Create an unassigned order

        val availableId = client.createOrder(
            managerToken, fixture
        )

        val allOrders = client.myOrders(courierToken)

        assertEquals(4, allOrders.size)

        val ownIds = allOrders.map {
            it.jsonObject.getValue("id")
                .jsonPrimitive.content
        }

        assertFalse(otherId in ownIds)
        assertFalse(availableId in ownIds)

        // Verify each status filter

        val expectedStatuses = listOf(
            "ACCEPTED",
            "ON_THE_WAY",
            "DELIVERED",
            "CANCELLED"
        )

        for (status in expectedStatuses) {

            val filtered = client.myOrders(
                courierToken,
                "?status=$status"
            )

            assertEquals(1, filtered.size)

            assertEquals(
                status,
                filtered.first().jsonObject
                    .getValue("status")
                    .jsonPrimitive.content
            )
        }

        // Lowercase status is also accepted

        assertEquals(
            1,
            client.myOrders(
                courierToken,
                "?status=delivered"
            ).size
        )

        // Verify pagination

        val paginatedIds = mutableListOf<String>()

        for (offset in 0..3) {

            val page = client.myOrders(
                courierToken,
                "?limit=1&offset=$offset"
            )

            assertEquals(1, page.size)

            val order = page.first().jsonObject

            paginatedIds.add(
                order.getValue("id").jsonPrimitive.content
            )

            // Pagination must not truncate order items

            assertEquals(
                2,
                order.getValue("items").jsonArray.size
            )
        }

        assertEquals(ownIds, paginatedIds)

        assertEquals(
            4,
            paginatedIds.toSet().size
        )

        assertTrue(
            client.myOrders(
                courierToken,
                "?limit=1&offset=4"
            ).isEmpty()
        )

        // Cancelled orders remain visible to their courier

        assertEquals(
            "CANCELLED",
            client.orderStatus(
                "/courier/orders/$cancelledId",
                courierToken
            )
        )

        // Other courier's order is inaccessible

        client.api(
            "/courier/orders/$otherId",
            courierToken,
            expected = 404..404
        )

        client.api(
            "/courier/orders/$availableId",
            courierToken,
            expected = 404..404
        )

        // Existing available-orders endpoint still works

        val availableOrders = client.api(
            "/courier/orders/available",
            courierToken
        ).jsonArray

        val availableOrder = availableOrders.first {
            it.jsonObject.getValue("id")
                .jsonPrimitive.content == availableId
        }.jsonObject

        assertFalse("customerName" in availableOrder)
        assertFalse("customerPhone" in availableOrder)
        assertFalse("deliveryAddress" in availableOrder)

        println("Courier order filter and pagination tests passed")
    }

    // =========================================
    // Security and validation
    // =========================================

    private suspend fun testSecurityAndValidation(
        client: HttpClient,
        managerToken: String,
        courierToken: String
    ) {

        val orderId = client.myOrders(courierToken)
            .first().jsonObject
            .getValue("id").jsonPrimitive.content

        val path = "/courier/orders/$orderId"

        // Unauthorized

        client.api(
            "/courier/orders",
            expected = 401..401
        )

        client.api(
            path,
            expected = 401..401
        )

        // Incorrect role

        client.api(
            "/courier/orders",
            managerToken,
            expected = 403..403
        )

        client.api(
            path,
            managerToken,
            expected = 403..403
        )

        // Invalid filters

        val invalidQueries = listOf(
            "?status=AVAILABLE",
            "?status=INVALID",
            "?status=",
            "?limit=0",
            "?limit=101",
            "?limit=abc",
            "?offset=-1",
            "?offset=abc"
        )

        for (query in invalidQueries) {

            client.api(
                "/courier/orders$query",
                courierToken,
                expected = 400..400
            )
        }

        // Invalid UUID

        client.api(
            "/courier/orders/invalid-id",
            courierToken,
            expected = 400..400
        )

        // Nonexistent order

        client.api(
            "/courier/orders/${UUID.randomUUID()}",
            courierToken,
            expected = 404..404
        )

        println("Courier order security tests passed")
    }

    // =========================================
    // HTTP helpers
    // =========================================

    private suspend fun HttpClient.api(
        path: String,
        token: String? = null,
        method: HttpMethod = HttpMethod.Get,
        body: String? = null,
        expected: IntRange = 200..299
    ): JsonElement {

        val response = request(path) {

            this.method = method

            if (token != null) {

                header(
                    HttpHeaders.Authorization,
                    "Bearer $token"
                )
            }

            if (body != null) {

                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }

        val text = response.bodyAsText()

        assertTrue(
            response.status.value in expected,
            "$method $path: ${response.status.value} $text"
        )

        return if (
            response.status.value in 200..299 &&
            text.isNotBlank()
        ) {

            Json.parseToJsonElement(text)

        } else {

            JsonNull
        }
    }

    private suspend fun HttpClient.login(
        userId: UUID
    ): String {

        return api(
            "/auth/login",
            method = HttpMethod.Post,
            body = """{
                "accessCode":"TEST-$userId",
                "password":"IntegrationTest123!"
            }"""
        ).jsonObject
            .getValue("accessToken")
            .jsonPrimitive.content
    }

    private suspend fun HttpClient.myOrders(
        token: String,
        query: String = ""
    ): JsonArray {

        return api(
            "/courier/orders$query",
            token
        ).jsonArray
    }

    private suspend fun HttpClient.orderStatus(
        path: String,
        token: String
    ): String {

        return api(
            path,
            token
        ).jsonObject
            .getValue("status")
            .jsonPrimitive.content
    }

    private suspend fun HttpClient.action(
        path: String,
        token: String
    ) {

        api(
            path,
            token,
            HttpMethod.Patch
        )
    }

    private suspend fun HttpClient.createOrder(
        token: String,
        fixture: Fixture
    ): String {

        val body = """
            {
                "customerName":"Test Customer",
                "customerPhone":"+992900000000",
                "deliveryAddress":"Test Delivery Address",
                "courierReward":250,
                "items":[
                    {
                        "productId":"${fixture.product}",
                        "quantity":2
                    },
                    {
                        "productId":"${fixture.secondProduct}",
                        "quantity":1
                    }
                ]
            }
        """.trimIndent()

        return api(
            "/manager/orders",
            token,
            HttpMethod.Post,
            body
        ).jsonObject
            .getValue("id")
            .jsonPrimitive.content
    }

    // =========================================
    // Database fixture
    // =========================================

    private class Fixture {

        val manager = UUID.randomUUID()
        val courier = UUID.randomUUID()
        val otherCourier = UUID.randomUUID()

        val product = UUID.randomUUID()
        val secondProduct = UUID.randomUUID()

        private val userIds = listOf(
            manager,
            courier,
            otherCourier
        )

        private val productIds = listOf(
            product,
            secondProduct
        )

        private val dbUrl = requireNotNull(
            System.getenv("DB_URL")
        )

        private val dbUser = requireNotNull(
            System.getenv("DB_USER")
        )

        private val dbPassword = requireNotNull(
            System.getenv("DB_PASSWORD")
        )

        init {

            require(
                dbUrl ==
                        "jdbc:postgresql://localhost:5432/orderflow_test"
            ) {
                "Integration tests require orderflow_test"
            }

            require(
                System.getenv("DB_ENABLED") == "true"
            )

            require(
                !System.getenv("BOOTSTRAP_MANAGER")
                    .equals("true", ignoreCase = true)
            )
        }

        private fun <T> db(
            block: (Connection) -> T
        ): T {

            return DriverManager.getConnection(
                dbUrl,
                dbUser,
                dbPassword
            ).use(block)
        }

        private fun execute(
            connection: Connection,
            sql: String,
            vararg parameters: Any
        ): Int {

            return connection.prepareStatement(sql)
                .use { statement ->

                    parameters.forEachIndexed { index, value ->

                        statement.setObject(
                            index + 1,
                            value
                        )
                    }

                    statement.executeUpdate()
                }
        }

        fun seed() = db { connection ->

            connection.autoCommit = false

            try {

                val passwordHash = PasswordHasher.hash(
                    "IntegrationTest123!"
                )

                for (id in userIds) {

                    val role = if (id == manager) {
                        "MANAGER"
                    } else {
                        "COURIER"
                    }

                    execute(
                        connection,
                        """
                        INSERT INTO users (
                            id,
                            first_name,
                            last_name,
                            phone_number,
                            access_code,
                            password_hash,
                            role,
                            is_active,
                            must_change_password
                        )
                        VALUES (
                            ?, ?, ?, ?, ?, ?, ?,
                            TRUE, FALSE
                        )
                        """.trimIndent(),
                        id,
                        "Courier Order Test",
                        "User",
                        "+992900000000",
                        "TEST-$id",
                        passwordHash,
                        role
                    )

                    if (role == "COURIER") {

                        execute(
                            connection,
                            """
                            INSERT INTO wallets (courier_id)
                            VALUES (?)
                            """.trimIndent(),
                            id
                        )
                    }
                }

                for ((index, id) in productIds.withIndex()) {

                    val price = if (index == 0) {
                        1000L
                    } else {
                        500L
                    }

                    execute(
                        connection,
                        """
                        INSERT INTO products (
                            id, name, article, category, price
                        )
                        VALUES (?, ?, ?, ?, ?)
                        """.trimIndent(),
                        id,
                        "Courier Test Product ${index + 1}",
                        "TEST-$id",
                        "Test",
                        price
                    )
                }

                connection.commit()

            } catch (exception: Exception) {

                connection.rollback()
                throw exception
            }
        }

        fun cleanup() = db { connection ->

            connection.autoCommit = false

            try {

                execute(
                    connection,
                    """
                    DELETE FROM notifications
                    WHERE order_id IN (
                        SELECT id FROM orders
                        WHERE manager_id = ?
                    )
                    """.trimIndent(),
                    manager
                )

                for (id in userIds) {

                    execute(
                        connection,
                        "DELETE FROM notifications WHERE user_id = ?",
                        id
                    )
                }

                execute(
                    connection,
                    """
                    DELETE FROM transactions
                    WHERE order_id IN (
                        SELECT id FROM orders
                        WHERE manager_id = ?
                    )
                    """.trimIndent(),
                    manager
                )

                execute(
                    connection,
                    """
                    DELETE FROM order_items
                    WHERE order_id IN (
                        SELECT id FROM orders
                        WHERE manager_id = ?
                    )
                    """.trimIndent(),
                    manager
                )

                execute(
                    connection,
                    "DELETE FROM orders WHERE manager_id = ?",
                    manager
                )

                for (id in productIds) {

                    execute(
                        connection,
                        "DELETE FROM products WHERE id = ?",
                        id
                    )
                }

                for (id in userIds) {

                    execute(
                        connection,
                        "DELETE FROM wallets WHERE courier_id = ?",
                        id
                    )

                    execute(
                        connection,
                        "DELETE FROM users WHERE id = ?",
                        id
                    )
                }

                connection.commit()

            } catch (exception: Exception) {

                connection.rollback()
                throw exception
            }
        }
    }
}
