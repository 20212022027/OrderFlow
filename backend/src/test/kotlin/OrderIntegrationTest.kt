package com.orderflow

import com.orderflow.business.*
import com.orderflow.auth.LoginRequest
import com.orderflow.auth.LoginResponse
import com.orderflow.auth.PasswordHasher
import com.orderflow.orders.AvailableOrderResponse
import com.orderflow.orders.CreateOrderItemRequest
import com.orderflow.orders.CreateOrderRequest
import com.orderflow.orders.OrderResponse
import com.orderflow.products.CreateProductRequest
import com.orderflow.products.ProductResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import com.orderflow.orders.EditOrderItem
import com.orderflow.orders.EditOrderRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OrderIntegrationTest {

    private val testPassword = "IntegrationTest123!"

    private data class TestUser(
        val id: UUID = UUID.randomUUID(),
        val role: String
    ) {
        val accessCode: String
            get() = "TEST-$id"
    }

    @Test
    fun testOrderManagementWorkflow() {

        val dbUrl =
            "jdbc:postgresql://localhost:5432/orderflow_test"

        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("DB_USER") == "orderflow_user")
        require(System.getenv("BOOTSTRAP_MANAGER") != "true")

        val dbUser = "orderflow_user"

        val dbPassword = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is missing")

        val marker = "OrderTest-${UUID.randomUUID()}"

        val manager = TestUser(role = "MANAGER")
        val otherManager = TestUser(role = "MANAGER")
        val courier1 = TestUser(role = "COURIER")
        val courier2 = TestUser(role = "COURIER")

        val users = listOf(
            manager,
            otherManager,
            courier1,
            courier2
        )

        testApplication {

            environment {
                config = ApplicationConfig("application.conf")
            }

            startApplication()

            try {

                // Create test users and wallets

                DriverManager.getConnection(
                    dbUrl, dbUser, dbPassword
                ).use { connection ->

                    for (user in users) {

                        val userSql = """
                            INSERT INTO users (
                                id,
                                first_name,
                                last_name,
                                phone_number,
                                access_code,
                                password_hash,
                                role,
                                must_change_password
                            )
                            VALUES (
                                ?, ?, ?, '000',
                                ?, ?, ?, FALSE
                            )
                        """.trimIndent()

                        connection.prepareStatement(userSql)
                            .use { statement ->

                                statement.setObject(1, user.id)
                                statement.setString(2, marker)
                                statement.setString(3, user.role)
                                statement.setString(
                                    4,
                                    user.accessCode
                                )
                                statement.setString(
                                    5,
                                    PasswordHasher.hash(testPassword)
                                )
                                statement.setString(6, user.role)

                                statement.executeUpdate()
                            }

                        if (user.role == "COURIER") {

                            connection.prepareStatement(
                                """
                                INSERT INTO wallets (courier_id)
                                VALUES (?)
                                """.trimIndent()
                            ).use { statement ->

                                statement.setObject(1, user.id)
                                statement.executeUpdate()
                            }
                        }
                    }
                }

                // Authenticate test users

                val managerToken = client.login(
                    manager.accessCode
                )

                val otherManagerToken = client.login(
                    otherManager.accessCode
                )

                val courierToken1 = client.login(
                    courier1.accessCode
                )

                val courierToken2 = client.login(
                    courier2.accessCode
                )

                val customerInput=CustomerInput(marker,"+992000000000","Test Address","Test note")
                val customerCreated=client.post("/manager/customers"){bearerAuth(managerToken);contentType(ContentType.Application.Json);setBody(Json.encodeToString(CustomerInput.serializer(),customerInput))}
                assertEquals(HttpStatusCode.Created,customerCreated.status)
                val customer=Json.decodeFromString<CustomerRecord>(customerCreated.bodyAsText())
                assertEquals(HttpStatusCode.Conflict,client.post("/manager/customers"){bearerAuth(managerToken);contentType(ContentType.Application.Json);setBody(Json.encodeToString(CustomerInput.serializer(),customerInput))}.status)
                assertEquals(HttpStatusCode.Forbidden,client.get("/manager/customers"){bearerAuth(courierToken1)}.status)
                assertEquals(HttpStatusCode.NotFound,client.get("/manager/customers/${customer.id}/history"){bearerAuth(otherManagerToken)}.status)
                assertTrue(Json.decodeFromString<List<CustomerRecord>>(client.get("/manager/customers?q=$marker"){bearerAuth(managerToken)}.bodyAsText()).any{it.id==customer.id})

                // Create two products

                val product1 = client.createTestProduct(
                    name = "Test Product 1",
                    article = "$marker-P1",
                    price = 850,
                    token = managerToken
                )

                val product2 = client.createTestProduct(
                    name = "Test Product 2",
                    article = "$marker-P2",
                    price = 675,
                    token = managerToken
                )

                val orderRequest = CreateOrderRequest(
                    customerName = "Test Customer",
                    customerPhone = "+992000000000",
                    deliveryAddress = "Test Address",
                    items = listOf(
                        CreateOrderItemRequest(
                            productId = product1.id,
                            quantity = 2
                        ),
                        CreateOrderItemRequest(
                            productId = product2.id,
                            quantity = 1
                        )
                    ),
                    courierReward = 250,
                    notes = "Integration test",
                    customerId = customer.id
                )

                // 1. Create order

                val order = client.createTestOrder(
                    request = orderRequest,
                    token = managerToken
                )

                assertEquals("AVAILABLE", order.status)
                assertEquals(2375L, order.totalAmount)
                assertEquals(250L, order.courierReward)
                assertEquals(2, order.items.size)
                assertNull(order.courierId)

                val history=Json.decodeFromString<CustomerHistory>(client.get("/manager/customers/${customer.id}/history"){bearerAuth(managerToken)}.bodyAsText())
                assertEquals(1L,history.count);assertEquals(2375L,history.total);assertEquals(2375L,history.outstanding);assertEquals(order.id,history.orders.single().id)
                val edited=client.patch("/manager/customers/${customer.id}"){bearerAuth(managerToken);contentType(ContentType.Application.Json);setBody(Json.encodeToString(CustomerInput.serializer(),customerInput.copy(address="New address")))}
                assertEquals(HttpStatusCode.OK,edited.status)
                val snapshot=Json.decodeFromString<OrderResponse>(client.get("/manager/orders/${order.id}"){bearerAuth(managerToken)}.bodyAsText())
                assertEquals("Test Address",snapshot.deliveryAddress)
                val archived=client.patch("/manager/customers/${customer.id}/status"){bearerAuth(managerToken);contentType(ContentType.Application.Json);setBody("{\"active\":false}")}
                assertEquals(HttpStatusCode.OK,archived.status)
                val rejected=client.post("/manager/orders"){bearerAuth(managerToken);contentType(ContentType.Application.Json);setBody(Json.encodeToString(CreateOrderRequest.serializer(),orderRequest))}
                assertEquals(HttpStatusCode.Conflict,rejected.status)
                val restored=client.patch("/manager/customers/${customer.id}/status"){bearerAuth(managerToken);contentType(ContentType.Application.Json);setBody("{\"active\":true}")}
                assertEquals(HttpStatusCode.OK,restored.status)
                val day=java.time.LocalDate.now(java.time.ZoneOffset.UTC)
                val reportPath="?from=${day}T00:00:00Z&to=${day.plusDays(1)}T00:00:00Z"
                val report=Json.decodeFromString<Analytics>(client.get("/manager/analytics$reportPath"){bearerAuth(managerToken)}.bodyAsText())
                assertEquals(2375L,report.total);assertEquals(2125L,report.expectedShare);assertEquals(1L,report.statuses["AVAILABLE"])
                assertEquals(HttpStatusCode.Forbidden,client.get("/manager/analytics$reportPath"){bearerAuth(courierToken1)}.status)
                assertEquals(HttpStatusCode.OK,client.get("/manager/financial-history$reportPath"){bearerAuth(managerToken)}.status)
                assertEquals(HttpStatusCode.Forbidden,client.get("/manager/financial-history$reportPath"){bearerAuth(courierToken1)}.status)
                val orderId = order.id

                val managerPath =
                    "/manager/orders/$orderId"

                val courierPath =
                    "/courier/orders/$orderId"

                // 2. Manager order list

                val managerOrders = client.get(
                    "/manager/orders?status=AVAILABLE"
                ) {
                    bearerAuth(managerToken)
                }

                assertEquals(
                    HttpStatusCode.OK,
                    managerOrders.status
                )

                val orders =
                    Json.decodeFromString<List<OrderResponse>>(
                        managerOrders.bodyAsText()
                    )

                assertTrue(orders.any {
                    it.id == orderId
                })

                // 3. Get order details

                val details = client.get(managerPath) {
                    bearerAuth(managerToken)
                }

                assertEquals(
                    HttpStatusCode.OK,
                    details.status
                )

                val orderDetails =
                    Json.decodeFromString<OrderResponse>(
                        details.bodyAsText()
                    )

                assertEquals(2375L, orderDetails.totalAmount)
                assertEquals(2, orderDetails.items.size)

                // 4. Other manager cannot access order

                assertEquals(
                    HttpStatusCode.NotFound,
                    client.get(managerPath) {
                        bearerAuth(otherManagerToken)
                    }.status
                )

                // 5. Request without authentication

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get("/manager/orders").status
                )

                // 6. Courier cannot access manager API

                assertEquals(
                    HttpStatusCode.Forbidden,
                    client.get("/manager/orders") {
                        bearerAuth(courierToken1)
                    }.status
                )

                // 7. Available orders

                val availableResponse = client.get(
                    "/courier/orders/available"
                ) {
                    bearerAuth(courierToken1)
                }

                assertEquals(
                    HttpStatusCode.OK,
                    availableResponse.status
                )

                val availableOrders =
                    Json.decodeFromString<
                            List<AvailableOrderResponse>
                            >(availableResponse.bodyAsText())

                assertTrue(availableOrders.any {
                    it.id == orderId
                })

                // 8. Two couriers accept concurrently

                val acceptResults = coroutineScope {

                    val first = async {
                        client.orderAction(
                            "$courierPath/accept",
                            courierToken1
                        )
                    }

                    val second = async {
                        client.orderAction(
                            "$courierPath/accept",
                            courierToken2
                        )
                    }

                    listOf(first.await(), second.await())
                }

                assertEquals(
                    listOf(200, 409),
                    acceptResults.map {
                        it.status.value
                    }.sorted()
                )

                val firstWon =
                    acceptResults[0].status ==
                            HttpStatusCode.OK

                val winnerToken =
                    if (firstWon) courierToken1
                    else courierToken2

                val loserToken =
                    if (firstWon) courierToken2
                    else courierToken1

                val winnerId =
                    if (firstWon) courier1.id
                    else courier2.id

                val loserId =
                    if (firstWon) courier2.id
                    else courier1.id

                // 9. Accepted order is hidden

                val afterAccept = client.get(
                    "/courier/orders/available"
                ) {
                    bearerAuth(winnerToken)
                }

                assertEquals(
                    HttpStatusCode.OK,
                    afterAccept.status
                )

                val remainingOrders =
                    Json.decodeFromString<
                            List<AvailableOrderResponse>
                            >(afterAccept.bodyAsText())

                assertFalse(remainingOrders.any {
                    it.id == orderId
                })

                // 10. Wrong courier cannot release order

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.orderAction(
                        "$courierPath/release",
                        loserToken
                    ).status
                )

                // 11. Assigned courier releases order

                assertEquals(
                    HttpStatusCode.OK,
                    client.orderAction(
                        "$courierPath/release",
                        winnerToken
                    ).status
                )

                // 12. Accept order again

                assertEquals(
                    HttpStatusCode.OK,
                    client.orderAction(
                        "$courierPath/accept",
                        winnerToken
                    ).status
                )

                // 13. Start delivery

                assertEquals(
                    HttpStatusCode.OK,
                    client.orderAction(
                        "$courierPath/start",
                        winnerToken
                    ).status
                )

                // 14. Release after delivery starts

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.orderAction(
                        "$courierPath/release",
                        winnerToken
                    ).status
                )

                // 15. Wrong courier cannot complete delivery

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.orderAction(
                        "$courierPath/complete",
                        loserToken
                    ).status
                )

                // 16. Complete delivery

                assertEquals(
                    HttpStatusCode.OK,
                    client.orderAction(
                        "$courierPath/complete",
                        winnerToken
                    ).status
                )

                // 17. Duplicate completion

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.orderAction(
                        "$courierPath/complete",
                        winnerToken
                    ).status
                )

                // 18. Check delivered order

                val deliveredResponse =
                    client.get(managerPath) {
                        bearerAuth(managerToken)
                    }

                assertEquals(
                    HttpStatusCode.OK,
                    deliveredResponse.status
                )

                val deliveredOrder =
                    Json.decodeFromString<OrderResponse>(
                        deliveredResponse.bodyAsText()
                    )

                assertEquals(
                    "DELIVERED",
                    deliveredOrder.status
                )

                assertEquals(
                    winnerId.toString(),
                    deliveredOrder.courierId
                )

                // 19. Verify wallet and transaction

                DriverManager.getConnection(
                    dbUrl, dbUser, dbPassword
                ).use { connection ->

                    val walletSql = """
                        SELECT total_earnings
                        FROM wallets
                        WHERE courier_id = ?
                    """.trimIndent()

                    connection.prepareStatement(walletSql)
                        .use { statement ->

                            statement.setObject(1, winnerId)

                            statement.executeQuery().use {

                                assertTrue(it.next())

                                assertEquals(
                                    250L,
                                    it.getLong("total_earnings")
                                )
                            }

                            statement.setObject(1, loserId)

                            statement.executeQuery().use {

                                assertTrue(it.next())

                                assertEquals(
                                    0L,
                                    it.getLong("total_earnings")
                                )
                            }
                        }

                    val transactionSql = """
                        SELECT courier_id, amount
                        FROM transactions
                        WHERE order_id = ?
                          AND type = 'EARNING'
                    """.trimIndent()

                    connection.prepareStatement(transactionSql)
                        .use { statement ->

                            statement.setObject(
                                1,
                                UUID.fromString(orderId)
                            )

                            statement.executeQuery().use {

                                assertTrue(it.next())

                                assertEquals(
                                    250L,
                                    it.getLong("amount")
                                )

                                assertEquals(
                                    winnerId,
                                    it.getObject(
                                        "courier_id",
                                        UUID::class.java
                                    )
                                )

                                assertFalse(it.next())
                            }
                        }
                }

                // 20. Delivered order cannot be cancelled

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.orderAction(
                        "$managerPath/cancel",
                        managerToken
                    ).status
                )

                // 21. Create and cancel another order

                val cancelOrder = client.createTestOrder(
                    orderRequest,
                    managerToken
                )

                val cancelPath =
                    "/manager/orders/${cancelOrder.id}/cancel"

                assertEquals(
                    HttpStatusCode.OK,
                    client.orderAction(
                        cancelPath,
                        managerToken
                    ).status
                )

                // 22. Duplicate cancellation

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.orderAction(
                        cancelPath,
                        managerToken
                    ).status
                )

                // 23. Paid order cannot be cancelled

                val paidOrder = client.createTestOrder(
                    orderRequest,
                    managerToken
                )

                DriverManager.getConnection(
                    dbUrl, dbUser, dbPassword
                ).use { connection ->

                    val paymentSql = """
                        INSERT INTO payments (
                            order_id,
                            amount,
                            method,
                            received_by_user_id
                        )
                        VALUES (?, ?, 'CARD', ?)
                    """.trimIndent()

                    connection.prepareStatement(paymentSql)
                        .use { statement ->

                            statement.setObject(
                                1,
                                UUID.fromString(paidOrder.id)
                            )

                            statement.setLong(2, 100L)

                            statement.setObject(
                                3,
                                manager.id
                            )

                            statement.executeUpdate()
                        }
                }

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.orderAction(
                        "/manager/orders/${paidOrder.id}/cancel",
                        managerToken
                    ).status
                )

                val audit=Json.decodeFromString<List<AuditEvent>>(client.get("/manager/financial-history$reportPath&type=PAYMENT"){bearerAuth(managerToken)}.bodyAsText())
                val paymentEvent=audit.single{it.orderId==paidOrder.id}
                assertEquals(100L,paymentEvent.amount);assertEquals(manager.id.toString(),paymentEvent.actorId);assertEquals("CARD",paymentEvent.detail)
                val earningEvents=Json.decodeFromString<List<AuditEvent>>(client.get("/manager/financial-history$reportPath&type=EARNING"){bearerAuth(managerToken)}.bodyAsText())
                assertEquals(250L,earningEvents.single{it.orderId==order.id}.amount)
                val updatedReport=Json.decodeFromString<Analytics>(client.get("/manager/analytics$reportPath"){bearerAuth(managerToken)}.bodyAsText())
                assertEquals(4750L,updatedReport.total);assertEquals(100L,updatedReport.paid);assertEquals(100L,updatedReport.card);assertEquals(250L,updatedReport.earnedRewards)
                assertEquals(2375L,updatedReport.products.sumOf{it.value})

                // Edit before delivery, release accepted courier, preserve order identity and reject stale edits.
                val editable = client.createTestOrder(orderRequest,managerToken)
                val editPath="/manager/orders/${editable.id}/items"
                val previous=editable.items.map{EditOrderItem(it.productId,it.quantity)}
                val changed=previous.mapIndexed{i,item->if(i==0)item.copy(quantity=item.quantity+1)else item}
                suspend fun edit(input:EditOrderRequest,token:String=managerToken)=client.put(editPath){bearerAuth(token);contentType(ContentType.Application.Json);setBody(Json.encodeToString(EditOrderRequest.serializer(),input))}
                val input=EditOrderRequest(previous,changed,"AVAILABLE",null,editable.courierReward,editable.courierReward+10)
                assertEquals(HttpStatusCode.Forbidden,edit(input,courierToken1).status)
                assertEquals(HttpStatusCode.Conflict,edit(input,otherManagerToken).status)
                assertEquals(HttpStatusCode.OK,edit(input).status)
                assertEquals(HttpStatusCode.Conflict,edit(input).status)
                assertEquals(HttpStatusCode.OK,client.orderAction("/courier/orders/${editable.id}/accept",courierToken1).status)
                val accepted=EditOrderRequest(changed,changed,"ACCEPTED",courier1.id.toString(),editable.courierReward+10,editable.courierReward+20)
                assertEquals(HttpStatusCode.Conflict,edit(accepted.copy(expectedCourierReward=editable.courierReward)).status)
                assertEquals(HttpStatusCode.BadRequest,edit(accepted.copy(courierReward=-1)).status)
                assertEquals(HttpStatusCode.Conflict,edit(accepted.copy(courierReward=Long.MAX_VALUE)).status)
                assertEquals(HttpStatusCode.Conflict,edit(accepted.copy(courierReward=2000L)).status)
                assertEquals(HttpStatusCode.Conflict,edit(accepted.copy(courierReward=646L)).status)
                assertEquals(HttpStatusCode.OK,edit(accepted).status)
                val after=Json.decodeFromString<OrderResponse>(client.get("/manager/orders/${editable.id}"){bearerAuth(managerToken)}.bodyAsText())
                assertEquals("AVAILABLE",after.status);assertNull(after.courierId);assertEquals(editable.orderNumber,after.orderNumber);assertEquals(editable.courierReward+20,after.courierReward)
                assertEquals(HttpStatusCode.OK,client.orderAction("/courier/orders/${editable.id}/accept",courierToken2).status)
                assertEquals(HttpStatusCode.OK,client.orderAction("/courier/orders/${editable.id}/start",courierToken2).status)
                assertEquals(HttpStatusCode.Conflict,edit(EditOrderRequest(changed,previous,"ACCEPTED",courier2.id.toString(),after.courierReward,after.courierReward+10)).status)

                // 20% of 2375 cents is exactly 475 cents.
                val aboveLimit = client.post("/manager/orders") {
                    bearerAuth(managerToken); contentType(ContentType.Application.Json)
                    setBody(Json.encodeToString(CreateOrderRequest.serializer(), orderRequest.copy(courierReward = 476L)))
                }
                assertEquals(HttpStatusCode.BadRequest, aboveLimit.status)
                val atLimit = client.createTestOrder(orderRequest.copy(courierReward = 475L), managerToken)
                assertEquals(475L, atLimit.courierReward)

            } finally {

                // Clean up test data

                DriverManager.getConnection(
                    dbUrl, dbUser, dbPassword
                ).use { connection ->

                    connection.autoCommit = false

                    try {

                        val cleanupQueries = listOf(
                            """
                            DELETE FROM notifications
                            WHERE order_id IN (
                            SELECT id FROM orders
                            WHERE manager_id = ?
                            )
                            """,

                            """
                            DELETE FROM transactions
                            WHERE order_id IN (
                                SELECT id FROM orders
                                WHERE manager_id = ?
                            )
                            """,

                            """
                            DELETE FROM payments
                            WHERE order_id IN (
                                SELECT id FROM orders
                                WHERE manager_id = ?
                            )
                            """,

                            """
                            DELETE FROM order_items
                            WHERE order_id IN (
                                SELECT id FROM orders
                                WHERE manager_id = ?
                            )
                            """,

                            """
                            DELETE FROM orders
                            WHERE manager_id = ?
                            """,
                            "DELETE FROM customers WHERE manager_id = ?"
                        )

                        for (sql in cleanupQueries) {

                            connection.prepareStatement(sql)
                                .use { statement ->

                                    statement.setObject(
                                        1,
                                        manager.id
                                    )

                                    statement.executeUpdate()
                                }
                        }

                        connection.prepareStatement(
                            """
                            DELETE FROM products
                            WHERE article IN (?, ?)
                            """.trimIndent()
                        ).use { statement ->

                            statement.setString(
                                1,
                                "$marker-P1"
                            )

                            statement.setString(
                                2,
                                "$marker-P2"
                            )

                            statement.executeUpdate()
                        }

                        for (user in users) {

                            connection.prepareStatement(
                                """
                                DELETE FROM wallets
                                WHERE courier_id = ?
                                """.trimIndent()
                            ).use { statement ->

                                statement.setObject(1, user.id)
                                statement.executeUpdate()
                            }

                            connection.prepareStatement(
                                "DELETE FROM users WHERE id = ?"
                            ).use { statement ->

                                statement.setObject(1, user.id)
                                statement.executeUpdate()
                            }
                        }

                        connection.commit()

                    } catch (e: Exception) {

                        connection.rollback()

                        throw e
                    }
                }
            }
        }
    }

    private suspend fun HttpClient.login(
        accessCode: String
    ): String {

        val response = postJson(
            "/auth/login",
            LoginRequest(
                accessCode,
                testPassword
            )
        )

        assertEquals(
            HttpStatusCode.OK,
            response.status
        )

        return Json.decodeFromString<LoginResponse>(
            response.bodyAsText()
        ).accessToken
    }

    private suspend fun HttpClient.createTestProduct(
        name: String,
        article: String,
        price: Long,
        token: String
    ): ProductResponse {

        val response = postJson(
            "/manager/products",
            CreateProductRequest(
                name = name,
                article = article,
                category = "Test Category",
                price = price
            ),
            token
        )

        assertEquals(
            HttpStatusCode.Created,
            response.status
        )

        return Json.decodeFromString<ProductResponse>(
            response.bodyAsText()
        )
    }

    private suspend fun HttpClient.createTestOrder(
        request: CreateOrderRequest,
        token: String
    ): OrderResponse {

        val response = postJson(
            "/manager/orders",
            request,
            token
        )

        assertEquals(
            HttpStatusCode.Created,
            response.status
        )

        return Json.decodeFromString<OrderResponse>(
            response.bodyAsText()
        )
    }

    private suspend fun HttpClient.orderAction(
        path: String,
        token: String
    ): HttpResponse {

        return patch(path) {
            bearerAuth(token)
        }
    }

    private suspend inline fun <reified T> HttpClient.postJson(
        path: String,
        payload: T,
        token: String? = null
    ): HttpResponse {

        return post(path) {

            contentType(ContentType.Application.Json)

            if (token != null) {
                bearerAuth(token)
            }

            setBody(Json.encodeToString(payload))
        }
    }
}
