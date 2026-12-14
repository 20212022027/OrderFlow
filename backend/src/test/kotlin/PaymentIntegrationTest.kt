package com.orderflow

import com.orderflow.auth.LoginRequest
import com.orderflow.auth.LoginResponse
import com.orderflow.auth.PasswordHasher
import com.orderflow.orders.CreateOrderItemRequest
import com.orderflow.orders.CreateOrderRequest
import com.orderflow.orders.OrderResponse
import com.orderflow.payments.CreatePaymentRequest
import com.orderflow.payments.CreatePaymentResponse
import com.orderflow.payments.PaymentResponse
import com.orderflow.payments.PaymentSummaryResponse
import com.orderflow.products.CreateProductRequest
import com.orderflow.products.ProductResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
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
import kotlin.test.assertTrue

class PaymentIntegrationTest {

    private val testPassword = "IntegrationTest123!"

    private data class TestUser(
        val id: UUID = UUID.randomUUID(),
        val role: String
    ) {
        val accessCode: String
            get() = "TEST-$id"
    }

    @Test
    fun testPaymentManagementWorkflow() {

        val dbUrl =
            "jdbc:postgresql://localhost:5432/orderflow_test"

        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("DB_USER") == "orderflow_user")
        require(System.getenv("BOOTSTRAP_MANAGER") != "true")

        val dbUser = "orderflow_user"

        val dbPassword = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is missing")

        val marker = "PaymentTest-${UUID.randomUUID()}"

        val manager = TestUser(role = "MANAGER")
        val otherManager = TestUser(role = "MANAGER")
        val courier = TestUser(role = "COURIER")
        val otherCourier = TestUser(role = "COURIER")

        val users = listOf(
            manager,
            otherManager,
            courier,
            otherCourier
        )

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

                    for (user in users) {

                        val sql = """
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

                        connection.prepareStatement(sql)
                            .use { statement ->

                                statement.setObject(1, user.id)
                                statement.setString(2, marker)
                                statement.setString(3, user.role)
                                statement.setString(4, user.accessCode)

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

                // Authenticate users

                val managerToken =
                    client.login(manager.accessCode)

                val otherManagerToken =
                    client.login(otherManager.accessCode)

                val courierToken =
                    client.login(courier.accessCode)

                val otherCourierToken =
                    client.login(otherCourier.accessCode)

                // Create test product

                val productResponse = client.postJson(
                    "/manager/products",
                    CreateProductRequest(
                        name = "Payment Test Product",
                        article = marker,
                        category = "Test Category",
                        price = 1000
                    ),
                    managerToken
                )

                assertEquals(
                    HttpStatusCode.Created,
                    productResponse.status
                )

                val product =
                    Json.decodeFromString<ProductResponse>(
                        productResponse.bodyAsText()
                    )

                val orderRequest = CreateOrderRequest(
                    customerName = "Payment Test Customer",
                    customerPhone = "+992000000000",
                    deliveryAddress = "Test Address",
                    items = listOf(
                        CreateOrderItemRequest(
                            productId = product.id,
                            quantity = 3
                        )
                    ),
                    courierReward = 250
                )

                val order = client.createTestOrder(
                    orderRequest,
                    managerToken
                )

                assertEquals(3000L, order.totalAmount)

                val managerPath =
                    "/manager/orders/${order.id}"

                val courierPath =
                    "/courier/orders/${order.id}"

                // 1. Check unpaid order

                val initialSummary = client.getSummary(
                    managerPath,
                    managerToken
                )

                assertEquals(
                    "UNPAID",
                    initialSummary.paymentStatus
                )

                assertEquals(0L, initialSummary.paidAmount)
                assertEquals(3000L, initialSummary.remainingAmount)

                // 2. Manager registers cash payment

                val managerPayment = client.makePayment(
                    managerPath,
                    1000,
                    "CASH",
                    managerToken
                )

                assertEquals(
                    HttpStatusCode.Created,
                    managerPayment.status
                )

                val firstPayment =
                    Json.decodeFromString<CreatePaymentResponse>(
                        managerPayment.bodyAsText()
                    )

                assertEquals(
                    "PARTIALLY_PAID",
                    firstPayment.summary.paymentStatus
                )

                assertEquals(
                    1000L,
                    firstPayment.summary.paidAmount
                )

                assertEquals(
                    2000L,
                    firstPayment.summary.remainingAmount
                )

                // 3. Negative payment

                assertEquals(
                    HttpStatusCode.BadRequest,
                    client.makePayment(
                        managerPath,
                        -100,
                        "CASH",
                        managerToken
                    ).status
                )

                // 4. Zero payment

                assertEquals(
                    HttpStatusCode.BadRequest,
                    client.makePayment(
                        managerPath,
                        0,
                        "CASH",
                        managerToken
                    ).status
                )

                // 5. Invalid payment method

                assertEquals(
                    HttpStatusCode.BadRequest,
                    client.makePayment(
                        managerPath,
                        100,
                        "INVALID",
                        managerToken
                    ).status
                )

                // 6. Overpayment

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.makePayment(
                        managerPath,
                        3000,
                        "CARD",
                        managerToken
                    ).status
                )

                // 7. Other manager cannot register payment

                assertEquals(
                    HttpStatusCode.NotFound,
                    client.makePayment(
                        managerPath,
                        100,
                        "CASH",
                        otherManagerToken
                    ).status
                )

                // 8. Request without authentication

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.makePayment(
                        managerPath,
                        100,
                        "CASH",
                        null
                    ).status
                )

                // 9. Courier cannot use manager endpoint

                assertEquals(
                    HttpStatusCode.Forbidden,
                    client.makePayment(
                        managerPath,
                        100,
                        "CASH",
                        courierToken
                    ).status
                )

                // 10. Unassigned courier cannot register payment

                assertEquals(
                    HttpStatusCode.NotFound,
                    client.makePayment(
                        courierPath,
                        100,
                        "CASH",
                        courierToken
                    ).status
                )

                // 11. Paid order cannot be cancelled

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.orderAction(
                        "$managerPath/cancel",
                        managerToken
                    ).status
                )

                // 12. Courier accepts order

                assertEquals(
                    HttpStatusCode.OK,
                    client.orderAction(
                        "$courierPath/accept",
                        courierToken
                    ).status
                )

                // 13. Payment before delivery starts

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.makePayment(
                        courierPath,
                        100,
                        "CASH",
                        courierToken
                    ).status
                )

                // 14. Start delivery

                assertEquals(
                    HttpStatusCode.OK,
                    client.orderAction(
                        "$courierPath/start",
                        courierToken
                    ).status
                )

                // 15. Wrong courier cannot register payment

                assertEquals(
                    HttpStatusCode.NotFound,
                    client.makePayment(
                        courierPath,
                        100,
                        "CASH",
                        otherCourierToken
                    ).status
                )

                // 16. Courier registers cash payment

                val courierPayment = client.makePayment(
                    courierPath,
                    500,
                    "CASH",
                    courierToken
                )

                assertEquals(
                    HttpStatusCode.Created,
                    courierPayment.status
                )

                val courierResult =
                    Json.decodeFromString<CreatePaymentResponse>(
                        courierPayment.bodyAsText()
                    )

                assertEquals(
                    1500L,
                    courierResult.summary.paidAmount
                )

                assertEquals(
                    1500L,
                    courierResult.summary.remainingAmount
                )

                // 17. Concurrent payments

                val concurrentResults = coroutineScope {

                    val managerRequest = async {

                        client.makePayment(
                            managerPath,
                            1000,
                            "CARD",
                            managerToken
                        )
                    }

                    val courierRequest = async {

                        client.makePayment(
                            courierPath,
                            1000,
                            "CARD",
                            courierToken
                        )
                    }

                    listOf(
                        managerRequest.await(),
                        courierRequest.await()
                    )
                }

                assertEquals(
                    listOf(201, 409),
                    concurrentResults.map {
                        it.status.value
                    }.sorted()
                )

                val afterConcurrent = client.getSummary(
                    managerPath,
                    managerToken
                )

                assertEquals(2500L, afterConcurrent.paidAmount)
                assertEquals(500L, afterConcurrent.remainingAmount)

                // 18. Complete payment

                assertEquals(
                    HttpStatusCode.Created,
                    client.makePayment(
                        managerPath,
                        500,
                        "CARD",
                        managerToken
                    ).status
                )

                // 19. Verify fully paid order

                val finalSummary = client.getSummary(
                    managerPath,
                    managerToken
                )

                assertEquals(3000L, finalSummary.totalAmount)
                assertEquals(3000L, finalSummary.paidAmount)
                assertEquals(0L, finalSummary.remainingAmount)
                assertEquals(1500L, finalSummary.cashPaid)
                assertEquals(1500L, finalSummary.cardPaid)
                assertEquals("PAID", finalSummary.paymentStatus)

                // 20. Additional payment is rejected

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.makePayment(
                        managerPath,
                        100,
                        "CASH",
                        managerToken
                    ).status
                )

                // 21. Manager payment history

                val history = client.getHistory(
                    managerPath,
                    managerToken
                )

                assertEquals(4, history.size)
                assertEquals(3000L, history.sumOf { it.amount })

                // 22. Courier payment history and summary

                val courierHistory = client.getHistory(
                    courierPath,
                    courierToken
                )

                assertEquals(history, courierHistory)

                val courierSummary = client.getSummary(
                    courierPath,
                    courierToken
                )

                assertEquals(finalSummary, courierSummary)

                // 23. Other users cannot access payment data

                assertEquals(
                    HttpStatusCode.NotFound,
                    client.get("$managerPath/payments") {
                        bearerAuth(otherManagerToken)
                    }.status
                )

                assertEquals(
                    HttpStatusCode.NotFound,
                    client.get("$courierPath/payment-summary") {
                        bearerAuth(otherCourierToken)
                    }.status
                )

                // 24. Cash Settlement API is disabled

                assertEquals(
                    HttpStatusCode.NotFound,
                    client.get("/manager/cash-settlements") {
                        bearerAuth(managerToken)
                    }.status
                )

                // 25. Verify database financial data

                DriverManager.getConnection(
                    dbUrl, dbUser, dbPassword
                ).use { connection ->

                    val settlementSql = """
                        SELECT COUNT(*)
                        FROM cash_settlements cs
                        JOIN payments p
                            ON p.id = cs.payment_id
                        WHERE p.order_id = ?
                    """.trimIndent()

                    connection.prepareStatement(settlementSql)
                        .use { statement ->

                            statement.setObject(
                                1,
                                UUID.fromString(order.id)
                            )

                            statement.executeQuery().use {

                                assertTrue(it.next())
                                assertEquals(0L, it.getLong(1))
                            }
                        }

                    val walletSql = """
                        SELECT
                            total_earnings,
                            total_withdrawn,
                            reserved_balance
                        FROM wallets
                        WHERE courier_id = ?
                    """.trimIndent()

                    connection.prepareStatement(walletSql)
                        .use { statement ->

                            statement.setObject(1, courier.id)

                            statement.executeQuery().use {

                                assertTrue(it.next())

                                assertEquals(
                                    0L,
                                    it.getLong("total_earnings")
                                )

                                assertEquals(
                                    0L,
                                    it.getLong("total_withdrawn")
                                )

                                assertEquals(
                                    0L,
                                    it.getLong("reserved_balance")
                                )
                            }
                        }
                }

                // Batch 04.1: explicit overpayment, pre-paid delivery vs self pickup, shortfall approval.
                val pickup = client.createTestOrder(orderRequest.copy(courierReward = 0, deliveryMethod = "SELF_PICKUP"), managerToken)
                assertEquals("SELF_PICKUP", pickup.deliveryMethod)
                assertTrue(pickup.orderNumber.matches(Regex("ORD-[0-9]{6,}")))
                val pickupPath = "/manager/orders/${pickup.id}"
                assertEquals(HttpStatusCode.Conflict, client.orderAction("/courier/orders/${pickup.id}/accept", courierToken).status)
                val available = client.get("/courier/orders/available?limit=100") { bearerAuth(courierToken) }
                assertEquals(HttpStatusCode.OK, available.status)
                assertTrue(!available.bodyAsText().contains(pickup.id))
                val excess = client.postJson("$pickupPath/payments", CreatePaymentRequest(3300, "CASH", true), managerToken)
                assertEquals(HttpStatusCode.Created, excess.status)
                val extraSummary = client.getSummary(pickupPath,managerToken)
                assertEquals("OVERPAID", extraSummary.paymentStatus)
                assertEquals(3300L, extraSummary.paidAmount)
                assertEquals(300L, extraSummary.overpaidAmount)
                assertEquals(0L, extraSummary.remainingAmount)
                assertEquals(HttpStatusCode.Conflict, client.makePayment(pickupPath,1,"CASH",managerToken).status)
                assertEquals(HttpStatusCode.OK, client.postJson("$pickupPath/payment-issue", com.orderflow.payments.PaymentIssueRequest("PICKUP","Test collection"), managerToken).status)
                val prepaid = client.createTestOrder(orderRequest,managerToken)
                val prepaidPath = "/manager/orders/${prepaid.id}"
                assertEquals(HttpStatusCode.Created, client.makePayment(prepaidPath,3000,"CARD",managerToken).status)
                assertEquals(HttpStatusCode.OK, client.orderAction("/courier/orders/${prepaid.id}/accept",courierToken).status)
                val shortOrder = client.createTestOrder(orderRequest,managerToken)
                val sm = "/manager/orders/${shortOrder.id}"
                val sc = "/courier/orders/${shortOrder.id}"
                assertEquals(HttpStatusCode.OK,client.orderAction("$sc/accept",courierToken).status)
                assertEquals(HttpStatusCode.OK,client.orderAction("$sc/start",courierToken).status)
                assertEquals(HttpStatusCode.Created,client.makePayment(sc,2700,"CASH",courierToken).status)
                val report = com.orderflow.payments.PaymentIssueRequest("OPEN","Customer has insufficient funds")
                assertEquals(HttpStatusCode.Conflict,client.postJson("$sc/payment-issue",report,otherCourierToken).status)
                assertEquals(HttpStatusCode.OK,client.postJson("$sc/payment-issue",report,courierToken).status)
                assertEquals("OPEN",client.getSummary(sm,managerToken).paymentIssueStatus)
                assertEquals(HttpStatusCode.Conflict,client.orderAction("$sc/complete",courierToken).status)
                val acceptShort = com.orderflow.payments.PaymentIssueRequest("ACCEPTED","Approve short payment")
                assertEquals(HttpStatusCode.Conflict,client.postJson("$sm/payment-issue",acceptShort,otherManagerToken).status)
                assertEquals(HttpStatusCode.BadRequest,client.postJson("$sc/payment-issue",acceptShort,courierToken).status)
                assertEquals(HttpStatusCode.OK,client.postJson("$sm/payment-issue",com.orderflow.payments.PaymentIssueRequest("REQUIRE_FULL","Collect the balance"),managerToken).status)
                assertEquals(HttpStatusCode.Conflict,client.orderAction("$sc/complete",courierToken).status)
                assertEquals(HttpStatusCode.OK,client.postJson("$sc/payment-issue",report,courierToken).status)
                assertEquals(HttpStatusCode.OK,client.postJson("$sm/payment-issue",acceptShort,managerToken).status)
                val approved = client.getSummary(sm,managerToken)
                assertEquals("SHORT_PAYMENT_ACCEPTED",approved.paymentStatus)
                assertEquals(2700L,approved.paidAmount)
                assertEquals(300L,approved.approvedShortfall)
                assertEquals(0L,approved.remainingAmount)
                assertEquals(HttpStatusCode.Conflict,client.makePayment(sm,300,"CASH",managerToken).status)
                assertEquals(HttpStatusCode.OK,client.orderAction("$sc/complete",courierToken).status)
                DriverManager.getConnection(dbUrl,dbUser,dbPassword).use { c ->
                    c.prepareStatement("SELECT COUNT(*) FROM order_payment_issue_events WHERE order_id=?").use { q ->
                        q.setObject(1,UUID.fromString(shortOrder.id));q.executeQuery().use { r -> assertTrue(r.next());assertEquals(4L,r.getLong(1)) }
                    }
                    c.prepareStatement("SELECT COUNT(*) FROM notifications WHERE order_id=? AND user_id=? AND title='Payment issue'").use { q ->
                        q.setObject(1,UUID.fromString(shortOrder.id));q.setObject(2,manager.id);q.executeQuery().use { r -> assertTrue(r.next());assertEquals(2L,r.getLong(1)) }
                    }
                    c.prepareStatement("SELECT total_earnings FROM wallets WHERE courier_id=?").use { q ->
                        q.setObject(1,courier.id);q.executeQuery().use { r -> assertTrue(r.next());assertEquals(250L,r.getLong(1)) }
                    }
                }

                // 26. Payment for cancelled order

                val cancelledOrder = client.createTestOrder(
                    orderRequest,
                    managerToken
                )

                val cancelledPath =
                    "/manager/orders/${cancelledOrder.id}"

                assertEquals(
                    HttpStatusCode.OK,
                    client.orderAction(
                        "$cancelledPath/cancel",
                        managerToken
                    ).status
                )

                assertEquals(
                    HttpStatusCode.Conflict,
                    client.makePayment(
                        cancelledPath,
                        100,
                        "CASH",
                        managerToken
                    ).status
                )

                assertTrue(
                    client.getHistory(
                        cancelledPath,
                        managerToken
                    ).isEmpty()
                )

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
    DELETE FROM cash_settlements
    WHERE payment_id IN (
        SELECT p.id
        FROM payments p
        JOIN orders o
            ON o.id = p.order_id
        WHERE o.manager_id = ?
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
    """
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
                            "DELETE FROM products WHERE article = ?"
                        ).use { statement ->

                            statement.setString(1, marker)
                            statement.executeUpdate()
                        }

                        for (user in users) {

                            connection.prepareStatement(
                                "DELETE FROM wallets WHERE courier_id = ?"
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
            LoginRequest(accessCode, testPassword)
        )

        assertEquals(
            HttpStatusCode.OK,
            response.status
        )

        return Json.decodeFromString<LoginResponse>(
            response.bodyAsText()
        ).accessToken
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

    private suspend fun HttpClient.makePayment(
        path: String,
        amount: Long,
        method: String,
        token: String?
    ): HttpResponse {

        return postJson(
            "$path/payments",
            CreatePaymentRequest(
                amount = amount,
                method = method
            ),
            token
        )
    }

    private suspend fun HttpClient.getSummary(
        path: String,
        token: String
    ): PaymentSummaryResponse {

        val response = get("$path/payment-summary") {
            bearerAuth(token)
        }

        assertEquals(
            HttpStatusCode.OK,
            response.status
        )

        return Json.decodeFromString<PaymentSummaryResponse>(
            response.bodyAsText()
        )
    }

    private suspend fun HttpClient.getHistory(
        path: String,
        token: String
    ): List<PaymentResponse> {

        val response = get("$path/payments") {
            bearerAuth(token)
        }

        assertEquals(
            HttpStatusCode.OK,
            response.status
        )

        return Json.decodeFromString<List<PaymentResponse>>(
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
