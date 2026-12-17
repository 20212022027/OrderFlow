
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
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.test.*

class NotificationIntegrationTest {

    @Test
    fun testNotificationWorkflow() = testApplication {

        val fixture = Fixture()

        environment {
            config = ApplicationConfig("application.conf")
        }

        startApplication()

        try {
            fixture.seed()

            val managerToken = client.login(fixture.manager)
            val courierToken = client.login(fixture.courier)

            val registration = "test-registration-token-${UUID.randomUUID()}"
            val pushBody = """{"token":"$registration"}"""
            suspend fun register(token: String?) = client.put("/notifications/push-device") {
                if (token != null) header(HttpHeaders.Authorization,"Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(pushBody)
            }.status
            suspend fun remove(token: String) = client.post("/notifications/push-device/remove") {
                header(HttpHeaders.Authorization,"Bearer $token")
                contentType(ContentType.Application.Json)
                setBody(pushBody)
            }.status
            assertEquals(HttpStatusCode.Unauthorized,register(null))
            assertEquals(HttpStatusCode.NoContent,register(courierToken))
            assertEquals(fixture.courier,fixture.pushOwner(registration))
            assertEquals(HttpStatusCode.NoContent,register(courierToken))
            assertEquals(fixture.courier,fixture.pushOwner(registration))
            assertEquals(HttpStatusCode.NoContent,register(managerToken))
            assertEquals(fixture.manager,fixture.pushOwner(registration))
            assertEquals(HttpStatusCode.NoContent,remove(courierToken))
            assertEquals(fixture.manager,fixture.pushOwner(registration))
            val renewedResponse = client.post("/auth/session/renew") { bearerAuth(managerToken) }
            assertEquals(HttpStatusCode.OK, renewedResponse.status)
            val renewed = Json.decodeFromString<com.orderflow.auth.LoginResponse>(renewedResponse.bodyAsText())
            assertEquals(com.orderflow.notifications.pushBinding(managerToken), com.orderflow.notifications.pushBinding(renewed.accessToken))
            assertEquals(HttpStatusCode.NoContent,remove(renewed.accessToken))
            assertNull(fixture.pushOwner(registration))
            testNotificationAccess(
                client, fixture, managerToken, courierToken
            )

            testOrderNotifications(
                client, fixture, managerToken, courierToken
            )

            testWithdrawalNotifications(
                client, fixture, managerToken, courierToken
            )

        } finally {
            fixture.cleanup()
        }
    }

    // =========================================
    // Notification API and security
    // =========================================

    private suspend fun testNotificationAccess(
        client: HttpClient,
        fixture: Fixture,
        managerToken: String,
        courierToken: String
    ) {

        val firstId = fixture.seedNotification(fixture.courier)
        val secondId = fixture.seedNotification(fixture.courier)
        val managerId = fixture.seedNotification(fixture.manager)

        val notifications = client.api(
            "/notifications",
            courierToken
        ).jsonArray

        assertEquals(2, notifications.size)

        assertEquals(
            setOf(firstId.toString(), secondId.toString()),
            notifications.map {
                it.jsonObject.getValue("id").jsonPrimitive.content
            }.toSet()
        )

        assertEquals(2L, client.unreadCount(courierToken))
        assertEquals(1L, client.unreadCount(managerToken))

        // Pagination

        assertEquals(
            1,
            client.api(
                "/notifications?limit=1&offset=0",
                courierToken
            ).jsonArray.size
        )

        assertEquals(
            0,
            client.api(
                "/notifications?limit=1&offset=2",
                courierToken
            ).jsonArray.size
        )

        // Invalid filters

        for (filter in listOf(
            "limit=101",
            "offset=-1",
            "unreadOnly=invalid"
        )) {
            client.api(
                "/notifications?$filter",
                courierToken,
                expect = 400..400
            )
        }

        // Unauthorized requests

        client.api(
            "/notifications",
            expect = 401..401
        )

        client.api(
            "/notifications/unread-count",
            expect = 401..401
        )

        client.api(
            "/notifications/$firstId/read",
            method = HttpMethod.Patch,
            expect = 401..401
        )

        // Cannot read another user's notification

        client.api(
            "/notifications/$managerId/read",
            courierToken,
            HttpMethod.Patch,
            expect = 404..404
        )

        // Mark one notification as read

        client.api(
            "/notifications/$firstId/read",
            courierToken,
            HttpMethod.Patch
        )

        assertEquals(1L, client.unreadCount(courierToken))

        val firstReadAt = fixture.readAt(firstId)
        assertNotNull(firstReadAt)

        // Repeated request preserves readAt

        client.api(
            "/notifications/$firstId/read",
            courierToken,
            HttpMethod.Patch
        )

        assertEquals(firstReadAt, fixture.readAt(firstId))

        val unread = client.api(
            "/notifications?unreadOnly=true",
            courierToken
        ).jsonArray

        assertEquals(1, unread.size)

        assertEquals(
            secondId.toString(),
            unread.first().jsonObject
                .getValue("id").jsonPrimitive.content
        )

        // Mark all notifications as read

        val result = client.api(
            "/notifications/read-all",
            courierToken,
            HttpMethod.Patch
        ).jsonObject

        assertEquals(
            1,
            result.getValue("updatedCount").jsonPrimitive.int
        )

        assertEquals(0L, client.unreadCount(courierToken))
        assertEquals(1L, client.unreadCount(managerToken))

        // Repeated mark-all request

        val repeated = client.api(
            "/notifications/read-all",
            courierToken,
            HttpMethod.Patch
        ).jsonObject

        assertEquals(
            0,
            repeated.getValue("updatedCount").jsonPrimitive.int
        )

        println("Notification access tests passed")
    }

    // =========================================
    // Orders, payments and earnings
    // =========================================

    private suspend fun testOrderNotifications(
        client: HttpClient,
        fixture: Fixture,
        managerToken: String,
        courierToken: String
    ) {

        val activeCouriers = fixture.activeUsers("COURIER")

        val orderId = client.createOrder(
            managerToken,
            fixture.product,
            200
        )

        val expected = activeCouriers.map {
            it to "NEW_ORDER"
        }.toMutableList()

        fixture.assertOrderEvents(orderId, expected)

        val courierPath = "/courier/orders/$orderId"
        val managerPath = "/manager/orders/$orderId"

        client.patch("$courierPath/accept", courierToken)

        expected.add(fixture.manager to "ORDER_ACCEPTED")

        // Duplicate acceptance must not create an event

        client.api(
            "$courierPath/accept",
            courierToken,
            HttpMethod.Patch,
            expect = 409..409
        )

        client.patch("$courierPath/release", courierToken)

        expected.add(fixture.manager to "ORDER_RELEASED")

        client.patch("$courierPath/accept", courierToken)

        expected.add(fixture.manager to "ORDER_ACCEPTED")

        client.patch("$courierPath/start", courierToken)
        expected.add(fixture.manager to "DELIVERY_STARTED")

        // Courier registers cash payment

        client.api(
            "$courierPath/payments",
            courierToken,
            HttpMethod.Post,
            """{"amount":500,"method":"CASH"}"""
        )

        expected.add(fixture.manager to "PAYMENT_RECEIVED")

        // Manager registers card payment

        client.api(
            "$managerPath/payments",
            managerToken,
            HttpMethod.Post,
            """{"amount":200,"method":"CARD"}"""
        )

        expected.add(fixture.courier to "PAYMENT_RECEIVED")

        // Overpayment must not create a notification

        client.api(
            "$managerPath/payments",
            managerToken,
            HttpMethod.Post,
            """{"amount":999999,"method":"CARD"}""",
            expect = 400..499
        )

        client.patch("$courierPath/complete", courierToken)

        expected.add(fixture.manager to "ORDER_DELIVERED")
        expected.add(fixture.courier to "EARNING_RECEIVED")

        // Duplicate delivery must not create an event

        client.api(
            "$courierPath/complete",
            courierToken,
            HttpMethod.Patch,
            expect = 409..409
        )

        fixture.assertOrderEvents(orderId, expected)

        // Cancel an assigned order

        val cancelId = client.createOrder(
            managerToken,
            fixture.product,
            0
        )

        client.patch(
            "/courier/orders/$cancelId/accept",
            courierToken
        )

        client.patch(
            "/manager/orders/$cancelId/cancel",
            managerToken
        )

        fixture.assertOrderEvents(
            cancelId,
            activeCouriers.map {
                it to "NEW_ORDER"
            } + listOf(
                fixture.manager to "ORDER_ACCEPTED",
                fixture.courier to "ORDER_CANCELLED"
            )
        )

        // Cancel an unassigned order

        val availableId = client.createOrder(
            managerToken,
            fixture.product,
            0
        )

        client.patch(
            "/manager/orders/$availableId/cancel",
            managerToken
        )

        fixture.assertOrderEvents(
            availableId,
            activeCouriers.map { it to "NEW_ORDER" }
        )

        println("Order, payment and earning tests passed")
    }

    // =========================================
    // Withdrawal notifications
    // =========================================

    private suspend fun testWithdrawalNotifications(
        client: HttpClient,
        fixture: Fixture,
        managerToken: String,
        courierToken: String
    ) {

        val requestedEvents = fixture.activeUsers("MANAGER")
            .map { it to "WITHDRAWAL_REQUESTED" }

        testCashWithdrawal(
            client, fixture,
            managerToken, courierToken,
            requestedEvents
        )

        testBankWithdrawal(
            client, fixture,
            managerToken, courierToken,
            requestedEvents
        )

        testClosedWithdrawals(
            client, fixture,
            managerToken, courierToken,
            requestedEvents
        )
    }

    private suspend fun testCashWithdrawal(
        client: HttpClient,
        fixture: Fixture,
        managerToken: String,
        courierToken: String,
        requestedEvents: List<Pair<UUID, String>>
    ) {

        val id = client.createWithdrawal(
            courierToken, 100, "CASH"
        )

        val managerPath = "/manager/withdrawals/$id"
        val courierPath = "/courier/wallet/withdrawals/$id"

        val date = OffsetDateTime.now().plusDays(1)
        val newDate = date.plusDays(1)

        client.patch(
            "$managerPath/schedule",
            managerToken,
            """{
                "scheduledAt":"$date",
                "meetingLocation":"Main Office"
            }"""
        )

        client.patch(
            "$courierPath/request-reschedule",
            courierToken,
            """{"reason":"Test reschedule"}"""
        )

        client.patch(
            "$managerPath/reschedule",
            managerToken,
            """{
                "scheduledAt":"$newDate",
                "meetingLocation":"Main Office",
                "reason":"New meeting date"
            }"""
        )

        client.patch(
            "$managerPath/start-cash-payment",
            managerToken
        )

        client.patch("$managerPath/confirm", managerToken)
        client.patch("$courierPath/confirm", courierToken)

        client.api(
            "$courierPath/confirm",
            courierToken,
            HttpMethod.Patch,
            expect = 409..409
        )

        fixture.assertWithdrawalEvents(
            id,
            requestedEvents + listOf(
                fixture.courier to "WITHDRAWAL_SCHEDULED",
                fixture.manager to "WITHDRAWAL_RESCHEDULE_REQUESTED",
                fixture.courier to "WITHDRAWAL_RESCHEDULED",
                fixture.courier to "WITHDRAWAL_AWAITING_CONFIRMATION",
                fixture.courier to "WITHDRAWAL_COMPLETED",
                fixture.manager to "WITHDRAWAL_COMPLETED"
            )
        )

        println("Cash withdrawal notification tests passed")
    }

    private suspend fun testBankWithdrawal(
        client: HttpClient,
        fixture: Fixture,
        managerToken: String,
        courierToken: String,
        requestedEvents: List<Pair<UUID, String>>
    ) {

        val id = client.createWithdrawal(
            courierToken, 50, "BANK_TRANSFER"
        )

        val managerPath = "/manager/withdrawals/$id"
        val courierPath = "/courier/wallet/withdrawals/$id"

        client.patch("$managerPath/process", managerToken)
        client.patch("$managerPath/confirm", managerToken)
        client.patch("$courierPath/confirm", courierToken)

        fixture.assertWithdrawalEvents(
            id,
            requestedEvents + listOf(
                fixture.courier to "WITHDRAWAL_AWAITING_CONFIRMATION",
                fixture.manager to "WITHDRAWAL_COMPLETED",
                fixture.courier to "WITHDRAWAL_COMPLETED"
            )
        )

        println("Bank withdrawal notification tests passed")
    }

    private suspend fun testClosedWithdrawals(
        client: HttpClient,
        fixture: Fixture,
        managerToken: String,
        courierToken: String,
        requestedEvents: List<Pair<UUID, String>>
    ) {

        // Manager rejects a request

        val rejected = client.createWithdrawal(
            courierToken, 20, "CASH"
        )

        client.patch(
            "/manager/withdrawals/$rejected/reject",
            managerToken,
            """{"reason":"Test rejection"}"""
        )

        fixture.assertWithdrawalEvents(
            rejected,
            requestedEvents + listOf(
                fixture.courier to "WITHDRAWAL_REJECTED"
            )
        )

        // Courier cancels an assigned request

        val assigned = client.createWithdrawal(
            courierToken, 20, "CASH"
        )

        val date = OffsetDateTime.now().plusDays(1)

        client.patch(
            "/manager/withdrawals/$assigned/schedule",
            managerToken,
            """{
                "scheduledAt":"$date",
                "meetingLocation":"Main Office"
            }"""
        )

        client.patch(
            "/courier/wallet/withdrawals/$assigned/cancel",
            courierToken,
            """{"reason":"Test cancellation"}"""
        )

        fixture.assertWithdrawalEvents(
            assigned,
            requestedEvents + listOf(
                fixture.courier to "WITHDRAWAL_SCHEDULED",
                fixture.manager to "WITHDRAWAL_CANCELLED"
            )
        )

        // Courier cancels an unassigned request

        val unassigned = client.createWithdrawal(
            courierToken, 20, "CASH"
        )

        val cancellationPath =
            "/courier/wallet/withdrawals/$unassigned/cancel"

        client.patch(
            cancellationPath,
            courierToken,
            """{"reason":"Test cancellation"}"""
        )

        client.api(
            cancellationPath,
            courierToken,
            HttpMethod.Patch,
            """{"reason":"Repeated cancellation"}""",
            expect = 409..409
        )

        val cancelledEvents = fixture.activeUsers("MANAGER")
            .map { it to "WITHDRAWAL_CANCELLED" }

        fixture.assertWithdrawalEvents(
            unassigned,
            requestedEvents + cancelledEvents
        )

        println("Withdrawal cancellation tests passed")
    }

    // =========================================
    // HTTP helpers
    // =========================================

    private suspend fun HttpClient.api(
        path: String,
        token: String? = null,
        method: HttpMethod = HttpMethod.Get,
        body: String? = null,
        expect: IntRange = 200..299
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
            response.status.value in expect,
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

    private suspend fun HttpClient.patch(
        path: String,
        token: String,
        body: String? = null
    ) = api(path, token, HttpMethod.Patch, body)

    private suspend fun HttpClient.login(
        userId: UUID
    ): String {

        val result = api(
            "/auth/login",
            method = HttpMethod.Post,
            body = """{
                "accessCode":"TEST-$userId",
                "password":"IntegrationTest123!"
            }"""
        ).jsonObject

        return result.getValue("accessToken")
            .jsonPrimitive.content
    }

    private suspend fun HttpClient.unreadCount(
        token: String
    ): Long {

        return api(
            "/notifications/unread-count",
            token
        ).jsonObject
            .getValue("unreadCount")
            .jsonPrimitive.long
    }

    private suspend fun HttpClient.createOrder(
        token: String,
        productId: UUID,
        reward: Long
    ): UUID {

        val result = api(
            "/manager/orders",
            token,
            HttpMethod.Post,
            """{
                "customerName":"Notification Test",
                "customerPhone":"+992900000000",
                "deliveryAddress":"Test Address",
                "courierReward":$reward,
                "items":[
                    {
                        "productId":"$productId",
                        "quantity":1
                    }
                ]
            }"""
        ).jsonObject

        return UUID.fromString(
            result.getValue("id").jsonPrimitive.content
        )
    }

    private suspend fun HttpClient.createWithdrawal(
        token: String,
        amount: Long,
        method: String
    ): UUID {

        val body = buildJsonObject {
            put("amount", amount)
            put("method", method)

            if (method == "BANK_TRANSFER") {
                put("transferDetails", "TEST BANK DETAILS")
            }
        }

        val result = api(
            "/courier/wallet/withdrawals",
            token,
            HttpMethod.Post,
            body.toString()
        ).jsonObject

        return UUID.fromString(
            result.getValue("withdrawal")
                .jsonObject
                .getValue("id")
                .jsonPrimitive.content
        )
    }

    // =========================================
    // Database fixture
    // =========================================

    private class Fixture {

        val manager = UUID.randomUUID()
        val otherManager = UUID.randomUUID()
        val courier = UUID.randomUUID()
        val otherCourier = UUID.randomUUID()
        val inactiveCourier = UUID.randomUUID()
        val product = UUID.randomUUID()

        private val userIds = listOf(
            manager,
            otherManager,
            courier,
            otherCourier,
            inactiveCourier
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

            require(System.getenv("DB_ENABLED") == "true")

            require(
                !System.getenv("BOOTSTRAP_MANAGER")
                    .equals("true", ignoreCase = true)
            )
        }

        private fun <T> db(
            block: (Connection) -> T
        ): T {

            return DriverManager.getConnection(
                dbUrl, dbUser, dbPassword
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
                        statement.setObject(index + 1, value)
                    }

                    statement.executeUpdate()
                }
        }

        fun pushOwner(token: String): UUID? = db { connection ->
            connection.prepareStatement("SELECT user_id FROM push_devices WHERE token=?").use { statement ->
                statement.setString(1,token)
                statement.executeQuery().use { rows -> if(rows.next()) rows.getObject(1,UUID::class.java) else null }
            }
        }

        fun seed() = db { connection ->

            connection.autoCommit = false

            try {

                val passwordHash = PasswordHasher.hash(
                    "IntegrationTest123!"
                )

                for (id in userIds) {

                    val role = if (
                        id == manager || id == otherManager
                    ) {
                        "MANAGER"
                    } else {
                        "COURIER"
                    }

                    execute(
                        connection,
                        """
                        INSERT INTO users (
                            id, first_name, last_name,
                            phone_number, access_code,
                            password_hash, role,
                            is_active, must_change_password
                        )
                        VALUES (
                            ?, ?, ?, ?, ?, ?, ?, ?, FALSE
                        )
                        """.trimIndent(),
                        id,
                        "Notification Test",
                        "User",
                        "+992900000000",
                        "TEST-$id",
                        passwordHash,
                        role,
                        id != inactiveCourier
                    )

                    if (role == "COURIER") {
                        execute(
                            connection,
                            "INSERT INTO wallets (courier_id) VALUES (?)",
                            id
                        )
                    }
                }

                execute(
                    connection,
                    """
                    INSERT INTO products (
                        id, name, article, category, price
                    )
                    VALUES (?, ?, ?, ?, ?)
                    """.trimIndent(),
                    product,
                    "Notification Test Product",
                    "TEST-$product",
                    "Test",
                    1000L
                )

                connection.commit()

            } catch (exception: Exception) {

                connection.rollback()
                throw exception
            }
        }

        fun seedNotification(userId: UUID): UUID {

            val notificationId = UUID.randomUUID()

            db { connection ->

                execute(
                    connection,
                    """
                    INSERT INTO notifications (
                        id, user_id, type, title, message
                    )
                    VALUES (?, ?, 'SYSTEM', 'Test', 'Test message')
                    """.trimIndent(),
                    notificationId,
                    userId
                )
            }

            return notificationId
        }

        fun readAt(id: UUID): OffsetDateTime? =
            db { connection ->

                connection.prepareStatement(
                    "SELECT read_at FROM notifications WHERE id = ?"
                ).use { statement ->

                    statement.setObject(1, id)

                    statement.executeQuery().use { result ->

                        check(result.next())

                        result.getObject(
                            "read_at",
                            OffsetDateTime::class.java
                        )
                    }
                }
            }

        fun activeUsers(role: String): List<UUID> =
            db { connection ->

                connection.prepareStatement(
                    """
                    SELECT id FROM users
                    WHERE role = ? AND is_active = TRUE
                    """.trimIndent()
                ).use { statement ->

                    statement.setString(1, role)

                    statement.executeQuery().use { result ->

                        buildList {
                            while (result.next()) {
                                add(
                                    result.getObject(
                                        "id", UUID::class.java
                                    )
                                )
                            }
                        }
                    }
                }
            }

        fun assertOrderEvents(
            orderId: UUID,
            expected: List<Pair<UUID, String>>
        ) {

            assertEvents(
                "order_id", orderId, expected
            )
        }

        fun assertWithdrawalEvents(
            withdrawalId: UUID,
            expected: List<Pair<UUID, String>>
        ) {

            assertEvents(
                "withdrawal_request_id",
                withdrawalId,
                expected
            )
        }

        private fun assertEvents(
            column: String,
            id: UUID,
            expected: List<Pair<UUID, String>>
        ) {

            require(
                column in setOf(
                    "order_id",
                    "withdrawal_request_id"
                )
            )

            val actual = db { connection ->

                connection.prepareStatement(
                    """
                    SELECT user_id, type
                    FROM notifications
                    WHERE $column = ?
                    """.trimIndent()
                ).use { statement ->

                    statement.setObject(1, id)

                    statement.executeQuery().use { result ->

                        buildList {

                            while (result.next()) {

                                add(
                                    result.getObject(
                                        "user_id", UUID::class.java
                                    ) to result.getString("type")
                                )
                            }
                        }
                    }
                }
            }

            assertEquals(
                expected.groupingBy { it }.eachCount(),
                actual.groupingBy { it }.eachCount(),
                "Unexpected notification events for $id"
            )
        }

        // Delete only records belonging to this test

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

                execute(
                    connection,
                    """
                    DELETE FROM notifications
                    WHERE withdrawal_request_id IN (
                        SELECT id FROM withdrawal_requests
                        WHERE courier_id = ?
                    )
                    """.trimIndent(),
                    courier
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
                    "DELETE FROM transactions WHERE courier_id = ?",
                    courier
                )

                execute(
                    connection,
                    """
                    DELETE FROM withdrawal_history
                    WHERE withdrawal_request_id IN (
                        SELECT id FROM withdrawal_requests
                        WHERE courier_id = ?
                    )
                    """.trimIndent(),
                    courier
                )

                execute(
                    connection,
                    "DELETE FROM withdrawal_requests WHERE courier_id = ?",
                    courier
                )

                execute(
                    connection,
                    """
                    DELETE FROM cash_settlements
                    WHERE payment_id IN (
                        SELECT p.id
                        FROM payments p
                        JOIN orders o ON o.id = p.order_id
                        WHERE o.manager_id = ?
                    )
                    """.trimIndent(),
                    manager
                )

                execute(
                    connection,
                    """
                    DELETE FROM payments
                    WHERE order_id IN (
                        SELECT id FROM orders WHERE manager_id = ?
                    )
                    """.trimIndent(),
                    manager
                )

                execute(
                    connection,
                    """
                    DELETE FROM order_items
                    WHERE order_id IN (
                        SELECT id FROM orders WHERE manager_id = ?
                    )
                    """.trimIndent(),
                    manager
                )

                execute(
                    connection,
                    "DELETE FROM orders WHERE manager_id = ?",
                    manager
                )

                execute(
                    connection,
                    "DELETE FROM products WHERE id = ?",
                    product
                )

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
