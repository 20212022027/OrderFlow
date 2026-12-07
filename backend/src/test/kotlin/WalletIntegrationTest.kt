package com.orderflow

import com.orderflow.auth.LoginRequest
import com.orderflow.auth.LoginResponse
import com.orderflow.auth.PasswordHasher
import com.orderflow.orders.CreateOrderItemRequest
import com.orderflow.orders.CreateOrderRequest
import com.orderflow.orders.OrderResponse
import com.orderflow.products.CreateProductRequest
import com.orderflow.products.ProductResponse
import com.orderflow.wallet.TransactionResponse
import com.orderflow.wallet.WalletResponse
import com.orderflow.withdrawals.CloseWithdrawalRequest
import com.orderflow.withdrawals.CreateWithdrawalRequest
import com.orderflow.withdrawals.CreateWithdrawalResponse
import com.orderflow.withdrawals.ManagerWalletResponse
import com.orderflow.withdrawals.ManagerWithdrawalResponse
import com.orderflow.withdrawals.RequestRescheduleRequest
import com.orderflow.withdrawals.RescheduleWithdrawalRequest
import com.orderflow.withdrawals.ScheduleWithdrawalRequest
import com.orderflow.withdrawals.WithdrawalDetailsResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import java.sql.DriverManager
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

@OptIn(ExperimentalSerializationApi::class)
class WalletIntegrationTest {

    private val testPassword = "IntegrationTest123!"

    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private val dbUrl =
        "jdbc:postgresql://localhost:5432/orderflow_test"

    private val dbUser = "orderflow_user"

    private data class TestUser(
        val id: UUID = UUID.randomUUID(),
        val role: String
    ) {

        val accessCode: String
            get() = "TEST-$id"
    }

    @Test
    fun testWalletManagementWorkflow() {

        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_USER") == dbUser)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("BOOTSTRAP_MANAGER") != "true")

        val dbPassword = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is missing")

        val marker = "WalletTest-${UUID.randomUUID()}"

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

                // 1. Create test users and wallets

                DriverManager.getConnection(
                    dbUrl,
                    dbUser,
                    dbPassword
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
                                statement.setString(4, user.accessCode)

                                statement.setString(
                                    5,
                                    PasswordHasher.hash(testPassword)
                                )

                                statement.setString(6, user.role)

                                assertEquals(
                                    1,
                                    statement.executeUpdate()
                                )
                            }

                        if (user.role == "COURIER") {

                            connection.prepareStatement(
                                """
                                INSERT INTO wallets (courier_id)
                                VALUES (?)
                                """.trimIndent()
                            ).use { statement ->

                                statement.setObject(1, user.id)

                                assertEquals(
                                    1,
                                    statement.executeUpdate()
                                )
                            }
                        }
                    }
                }

                // 2. Authenticate users

                val managerToken =
                    client.login(manager.accessCode)

                val otherManagerToken =
                    client.login(otherManager.accessCode)

                val courierToken =
                    client.login(courier.accessCode)

                val otherCourierToken =
                    client.login(otherCourier.accessCode)

                suspend fun testEarningWorkflow() {

                    // 3. Check empty wallet

                    client.checkWallet(
                        courierToken,
                        earnings = 0,
                        withdrawn = 0,
                        reserved = 0
                    )

                    // 4. Create test product

                    val product = expect(
                        client.postJson(
                            "/manager/products",
                            managerToken,
                            CreateProductRequest(
                                name = "Wallet Test Product",
                                article = marker,
                                category = "Test",
                                price = 2000
                            )
                        ),
                        201
                    ).decode<ProductResponse>()

                    // 5. Create delivery order

                    val order = expect(
                        client.postJson(
                            "/manager/orders",
                            managerToken,
                            CreateOrderRequest(
                                customerName = "Wallet Test Customer",
                                customerPhone = "+992000000000",
                                deliveryAddress = "Test Address",
                                items = listOf(
                                    CreateOrderItemRequest(
                                        productId = product.id,
                                        quantity = 1
                                    )
                                ),
                                courierReward = 1000
                            )
                        ),
                        201
                    ).decode<OrderResponse>()

                    val orderPath =
                        "/courier/orders/${order.id}"

                    // 6. Deliver order and earn $10

                    expect(
                        client.action(
                            "$orderPath/accept",
                            courierToken
                        ),
                        200
                    )

                    expect(
                        client.action(
                            "$orderPath/start",
                            courierToken
                        ),
                        200
                    )

                    client.checkWallet(
                        courierToken, 0, 0, 0
                    )

                    expect(
                        client.action(
                            "$orderPath/complete",
                            courierToken
                        ),
                        200
                    )

                    client.checkWallet(
                        courierToken, 1000, 0, 0
                    )

                    // 7. Check earning transaction

                    val earnings = expect(
                        client.get(
                            "/courier/wallet/transactions?type=EARNING"
                        ) {
                            bearerAuth(courierToken)
                        },
                        200
                    ).decode<List<TransactionResponse>>()

                    assertEquals(1, earnings.size)
                    assertEquals(1000L, earnings.first().amount)
                    assertEquals(order.id, earnings.first().orderId)
                    assertEquals("EARNING", earnings.first().type)

                    // 8. Check wallet authorization

                    expect(
                        client.get("/courier/wallet") {
                            bearerAuth(managerToken)
                        },
                        403
                    )

                    expect(
                        client.get("/courier/wallet"),
                        401
                    )

                    expect(
                        client.get("/manager/wallets") {
                            bearerAuth(courierToken)
                        },
                        403
                    )

                    client.checkWallet(
                        otherCourierToken, 0, 0, 0
                    )

                    // 9. Validate withdrawal requests

                    expect(
                        client.withdraw(courierToken, -100),
                        400
                    )

                    expect(
                        client.withdraw(courierToken, 0),
                        400
                    )

                    expect(
                        client.withdraw(courierToken, 1001),
                        409
                    )

                    expect(
                        client.withdraw(
                            courierToken,
                            100,
                            "INVALID"
                        ),
                        400
                    )

                    expect(
                        client.withdraw(
                            courierToken,
                            100,
                            "BANK_TRANSFER"
                        ),
                        400
                    )

                    expect(
                        client.withdraw(otherCourierToken, 1),
                        409
                    )

                    client.checkWallet(
                        courierToken, 1000, 0, 0
                    )

                }

                testEarningWorkflow()

                // 10. Concurrent withdrawal requests

                val parallelRequests = coroutineScope {

                    listOf(

                        async {
                            client.withdraw(
                                courierToken,
                                700
                            )
                        },

                        async {
                            client.withdraw(
                                courierToken,
                                700
                            )
                        }

                    ).awaitAll()
                }

                assertEquals(
                    listOf(201, 409),
                    parallelRequests.map {
                        it.status.value
                    }.sorted()
                )

                val successfulRequest =
                    parallelRequests.first {
                        it.status.value == 201
                    }.decode<CreateWithdrawalResponse>()

                val parallelId =
                    successfulRequest.withdrawal.id

                client.checkWallet(
                    courierToken, 1000, 0, 700
                )

                // 11. Cancel successful parallel request

                val cancelBody = json.encodeToString(
                    CloseWithdrawalRequest(
                        reason = "Concurrent request test"
                    )
                )

                expect(
                    client.action(
                        "/courier/wallet/withdrawals/$parallelId/cancel",
                        courierToken,
                        cancelBody
                    ),
                    200
                )

                expect(
                    client.action(
                        "/courier/wallet/withdrawals/$parallelId/cancel",
                        courierToken,
                        cancelBody
                    ),
                    409
                )

                client.checkWallet(
                    courierToken, 1000, 0, 0
                )

                // 12. Create cash withdrawal for $4

                val cash = expect(
                    client.withdraw(
                        courierToken,
                        400,
                        "CASH"
                    ),
                    201
                ).decode<CreateWithdrawalResponse>()

                val cashId = cash.withdrawal.id

                assertEquals(
                    "PENDING",
                    cash.withdrawal.status
                )

                assertEquals(400L, cash.reservedBalance)
                assertEquals(600L, cash.availableBalance)

                // 13. Create bank withdrawal for $3

                val bank = expect(
                    client.withdraw(
                        courierToken,
                        300,
                        "BANK_TRANSFER",
                        "TEST BANK ACCOUNT"
                    ),
                    201
                ).decode<CreateWithdrawalResponse>()

                val bankId = bank.withdrawal.id

                val cashCourierPath =
                    "/courier/wallet/withdrawals/$cashId"

                val cashManagerPath =
                    "/manager/withdrawals/$cashId"

                val bankCourierPath =
                    "/courier/wallet/withdrawals/$bankId"

                val bankManagerPath =
                    "/manager/withdrawals/$bankId"

                client.checkWallet(
                    courierToken, 1000, 0, 700
                )

                // 14. Check withdrawal privacy

                expect(
                    client.get(cashCourierPath) {
                        bearerAuth(otherCourierToken)
                    },
                    404
                )

                expect(
                    client.action(
                        "$cashCourierPath/cancel",
                        otherCourierToken,
                        cancelBody
                    ),
                    409
                )

                val pendingRequests = expect(
                    client.get(
                        "/courier/wallet/withdrawals?status=PENDING"
                    ) {
                        bearerAuth(courierToken)
                    },
                    200
                ).decode<List<WithdrawalDetailsResponse>>()

                assertEquals(
                    setOf(cashId, bankId),
                    pendingRequests.map { it.id }.toSet()
                )

                // 15. Check manager withdrawal list

                val managerRequests = expect(
                    client.get(
                        "/manager/withdrawals?status=PENDING&courierId=${courier.id}"
                    ) {
                        bearerAuth(managerToken)
                    },
                    200
                ).decode<List<ManagerWithdrawalResponse>>()

                assertEquals(2, managerRequests.size)

                val bankListItem = managerRequests.first {
                    it.withdrawal.id == bankId
                }

                assertNull(
                    bankListItem.withdrawal.transferDetails
                )

                val bankManagerDetails = expect(
                    client.get(bankManagerPath) {
                        bearerAuth(managerToken)
                    },
                    200
                ).decode<ManagerWithdrawalResponse>()

                assertEquals(
                    "TEST BANK ACCOUNT",
                    bankManagerDetails.withdrawal.transferDetails
                )

                // 16. Check manager wallet

                val managerWallets = expect(
                    client.get(
                        "/manager/wallets?courierId=${courier.id}"
                    ) {
                        bearerAuth(managerToken)
                    },
                    200
                ).decode<List<ManagerWalletResponse>>()

                assertEquals(1, managerWallets.size)

                assertEquals(
                    700L,
                    managerWallets.first().reservedBalance
                )

                assertEquals(
                    300L,
                    managerWallets.first().availableBalance
                )

                suspend fun testCashWorkflow(): String {

                    // 17. Schedule cash withdrawal

                    val firstSchedule =
                        OffsetDateTime.now().plusDays(2)

                    val scheduleBody = json.encodeToString(
                        ScheduleWithdrawalRequest(
                            scheduledAt = firstSchedule.toString(),
                            meetingLocation = "Test Office",
                            managerNote = "Test meeting"
                        )
                    )

                    val pastScheduleBody = json.encodeToString(
                        ScheduleWithdrawalRequest(
                            scheduledAt = OffsetDateTime.now()
                                .minusDays(1)
                                .toString()
                        )
                    )

                    expect(
                        client.action(
                            "$cashManagerPath/schedule",
                            managerToken,
                            pastScheduleBody
                        ),
                        400
                    )

                    expect(
                        client.action(
                            "$bankManagerPath/schedule",
                            managerToken,
                            scheduleBody
                        ),
                        409
                    )

                    expect(
                        client.action(
                            "$cashManagerPath/schedule",
                            managerToken,
                            scheduleBody
                        ),
                        200
                    )

                    assertEquals(
                        "SCHEDULED",
                        client.getWithdrawal(
                            cashCourierPath,
                            courierToken
                        ).status
                    )

                    // 18. Request reschedule

                    val rescheduleRequestBody =
                        json.encodeToString(
                            RequestRescheduleRequest(
                                reason = "Cannot attend meeting"
                            )
                        )

                    expect(
                        client.action(
                            "$cashCourierPath/request-reschedule",
                            courierToken,
                            rescheduleRequestBody
                        ),
                        200
                    )

                    assertEquals(
                        "RESCHEDULE_REQUESTED",
                        client.getWithdrawal(
                            cashCourierPath,
                            courierToken
                        ).status
                    )

                    // 19. Reschedule meeting

                    val secondSchedule =
                        firstSchedule.plusDays(2)

                    val rescheduleBody = json.encodeToString(
                        RescheduleWithdrawalRequest(
                            scheduledAt = secondSchedule.toString(),
                            meetingLocation = "Second Office",
                            managerNote = "New meeting",
                            reason = "Courier requested reschedule"
                        )
                    )

                    expect(
                        client.action(
                            "$cashManagerPath/reschedule",
                            otherManagerToken,
                            rescheduleBody
                        ),
                        409
                    )

                    expect(
                        client.action(
                            "$cashManagerPath/reschedule",
                            managerToken,
                            rescheduleBody
                        ),
                        200
                    )

                    val rescheduled = client.getWithdrawal(
                        cashCourierPath,
                        courierToken
                    )

                    assertEquals(
                        "RESCHEDULED",
                        rescheduled.status
                    )

                    assertEquals(
                        "Second Office",
                        rescheduled.meetingLocation
                    )

                    assertEquals(
                        "Cannot attend meeting",
                        rescheduled.rescheduleReason
                    )

                    // PostgreSQL stores microsecond precision

                    val actualSchedule = OffsetDateTime.parse(
                        rescheduled.scheduledAt!!
                    ).toInstant()

                    val expectedSchedule =
                        secondSchedule.toInstant()

                    assertTrue(
                        java.time.Duration.between(
                            expectedSchedule,
                            actualSchedule
                        ).abs() <
                                java.time.Duration.ofMillis(1)
                    )

                    client.checkWallet(
                        courierToken, 1000, 0, 700
                    )

                    // 20. Reject premature confirmation

                    expect(
                        client.action(
                            "$cashManagerPath/confirm",
                            managerToken
                        ),
                        409
                    )

                    expect(
                        client.action(
                            "$cashCourierPath/confirm",
                            courierToken
                        ),
                        409
                    )

                    // 21. Start cash payment

                    expect(
                        client.action(
                            "$cashManagerPath/start-cash-payment",
                            managerToken
                        ),
                        200
                    )

                    assertEquals(
                        "PROCESSING",
                        client.getWithdrawal(
                            cashCourierPath,
                            courierToken
                        ).status
                    )

                    // 22. Block cancellation during payment

                    expect(
                        client.action(
                            "$cashCourierPath/cancel",
                            courierToken,
                            cancelBody
                        ),
                        409
                    )

                    expect(
                        client.action(
                            "$cashManagerPath/reject",
                            managerToken,
                            cancelBody
                        ),
                        409
                    )

                    // 23. Manager confirms cash payment

                    expect(
                        client.action(
                            "$cashManagerPath/confirm",
                            managerToken
                        ),
                        200
                    )

                    val awaitingConfirmation =
                        client.getWithdrawal(
                            cashCourierPath,
                            courierToken
                        )

                    assertEquals(
                        "AWAITING_CONFIRMATION",
                        awaitingConfirmation.status
                    )

                    assertNotNull(
                        awaitingConfirmation.managerConfirmedAt
                    )

                    assertNull(
                        awaitingConfirmation.courierConfirmedAt
                    )

                    client.checkWallet(
                        courierToken, 1000, 0, 700
                    )

                    // 24. Concurrent confirmation requests

                    val confirmations = coroutineScope {

                        listOf(

                            async {
                                client.action(
                                    "$cashCourierPath/confirm",
                                    courierToken
                                )
                            },

                            async {
                                client.action(
                                    "$cashCourierPath/confirm",
                                    courierToken
                                )
                            }

                        ).awaitAll()
                    }

                    assertEquals(
                        listOf(200, 409),
                        confirmations.map {
                            it.status.value
                        }.sorted()
                    )

                    val completedCash =
                        client.getWithdrawal(
                            cashCourierPath,
                            courierToken
                        )

                    assertEquals(
                        "COMPLETED",
                        completedCash.status
                    )

                    assertNotNull(
                        completedCash.managerConfirmedAt
                    )

                    assertNotNull(
                        completedCash.courierConfirmedAt
                    )

                    assertNotNull(
                        completedCash.completedAt
                    )

                    client.checkWallet(
                        courierToken, 1000, 400, 300
                    )

                    return scheduleBody
                }

                val scheduleBody = testCashWorkflow()

                suspend fun testBankWorkflow(): Pair<String, String> {

                    // 25. Process bank withdrawal

                    expect(
                        client.action(
                            "$bankManagerPath/process",
                            managerToken
                        ),
                        200
                    )

                    expect(
                        client.action(
                            "$bankManagerPath/process",
                            otherManagerToken
                        ),
                        409
                    )

                    expect(
                        client.action(
                            "$bankCourierPath/cancel",
                            courierToken,
                            cancelBody
                        ),
                        409
                    )

                    expect(
                        client.action(
                            "$bankManagerPath/reject",
                            managerToken,
                            cancelBody
                        ),
                        409
                    )

                    // 26. Confirm bank payment

                    expect(
                        client.action(
                            "$bankManagerPath/confirm",
                            otherManagerToken
                        ),
                        409
                    )

                    expect(
                        client.action(
                            "$bankManagerPath/confirm",
                            managerToken
                        ),
                        200
                    )

                    expect(
                        client.action(
                            "$bankCourierPath/confirm",
                            otherCourierToken
                        ),
                        409
                    )

                    expect(
                        client.action(
                            "$bankCourierPath/confirm",
                            courierToken
                        ),
                        200
                    )

                    val completedBank = client.getWithdrawal(
                        bankCourierPath,
                        courierToken
                    )

                    assertEquals(
                        "COMPLETED",
                        completedBank.status
                    )

                    client.checkWallet(
                        courierToken, 1000, 700, 0
                    )

                    // 27. Reject pending withdrawal

                    val rejectRequest = expect(
                        client.withdraw(
                            courierToken,
                            200,
                            "BANK_TRANSFER",
                            "TEST BANK ACCOUNT"
                        ),
                        201
                    ).decode<CreateWithdrawalResponse>()

                    val rejectId =
                        rejectRequest.withdrawal.id

                    client.checkWallet(
                        courierToken, 1000, 700, 200
                    )

                    val rejectBody = json.encodeToString(
                        CloseWithdrawalRequest(
                            reason = "Invalid account information"
                        )
                    )

                    expect(
                        client.action(
                            "/manager/withdrawals/$rejectId/reject",
                            managerToken,
                            rejectBody
                        ),
                        200
                    )

                    val rejected = client.getWithdrawal(
                        "/courier/wallet/withdrawals/$rejectId",
                        courierToken
                    )

                    assertEquals("REJECTED", rejected.status)

                    assertEquals(
                        "Invalid account information",
                        rejected.rejectionReason
                    )

                    client.checkWallet(
                        courierToken, 1000, 700, 0
                    )

                    // 28. Cancel scheduled cash withdrawal

                    val cancelRequest = expect(
                        client.withdraw(courierToken, 100),
                        201
                    ).decode<CreateWithdrawalResponse>()

                    val cancelId =
                        cancelRequest.withdrawal.id

                    expect(
                        client.action(
                            "/manager/withdrawals/$cancelId/schedule",
                            managerToken,
                            scheduleBody
                        ),
                        200
                    )

                    expect(
                        client.action(
                            "/courier/wallet/withdrawals/$cancelId/cancel",
                            courierToken,
                            cancelBody
                        ),
                        200
                    )

                    assertEquals(
                        "CANCELLED",
                        client.getWithdrawal(
                            "/courier/wallet/withdrawals/$cancelId",
                            courierToken
                        ).status
                    )

                    client.checkWallet(
                        courierToken, 1000, 700, 0
                    )

                    // 29. Protect completed withdrawals

                    expect(
                        client.action(
                            "$cashCourierPath/cancel",
                            courierToken,
                            cancelBody
                        ),
                        409
                    )

                    expect(
                        client.action(
                            "$bankManagerPath/reject",
                            managerToken,
                            rejectBody
                        ),
                        409
                    )

                    return Pair(rejectId, cancelId)
                }

                val (rejectId, cancelId) = testBankWorkflow()

                // 30. Verify all financial transactions

                val transactions = expect(
                    client.get(
                        "/courier/wallet/transactions"
                    ) {
                        bearerAuth(courierToken)
                    },
                    200
                ).decode<List<TransactionResponse>>()

                assertEquals(3, transactions.size)

                assertEquals(
                    1000L,
                    transactions
                        .filter { it.type == "EARNING" }
                        .sumOf { it.amount }
                )

                val withdrawals = transactions.filter {
                    it.type == "WITHDRAWAL"
                }

                assertEquals(2, withdrawals.size)

                assertEquals(
                    700L,
                    withdrawals.sumOf { it.amount }
                )

                assertEquals(
                    setOf(cashId, bankId),
                    withdrawals.map {
                        it.withdrawalRequestId
                    }.toSet()
                )

                // 31. Verify withdrawal history in PostgreSQL

                assertEquals(
                    listOf(
                        "PENDING",
                        "SCHEDULED",
                        "RESCHEDULE_REQUESTED",
                        "RESCHEDULED",
                        "PROCESSING",
                        "AWAITING_CONFIRMATION",
                        "COMPLETED"
                    ),
                    readHistory(dbPassword, cashId)
                )

                assertEquals(
                    listOf(
                        "PENDING",
                        "PROCESSING",
                        "AWAITING_CONFIRMATION",
                        "COMPLETED"
                    ),
                    readHistory(dbPassword, bankId)
                )

                assertEquals(
                    listOf(
                        "PENDING",
                        "REJECTED"
                    ),
                    readHistory(dbPassword, rejectId)
                )

                assertEquals(
                    listOf(
                        "PENDING",
                        "SCHEDULED",
                        "CANCELLED"
                    ),
                    readHistory(dbPassword, cancelId)
                )

                // 32. Final wallet verification

                client.checkWallet(
                    courierToken, 1000, 700, 0
                )

                client.checkWallet(
                    otherCourierToken, 0, 0, 0
                )

            } finally {

                // 33. Clean up test data

                DriverManager.getConnection(
                    dbUrl,
                    dbUser,
                    dbPassword
                ).use { connection ->

                    connection.autoCommit = false

                    try {

                        fun delete(
                            sql: String,
                            id: UUID
                        ) {

                            connection.prepareStatement(sql)
                                .use { statement ->

                                    statement.setObject(1, id)
                                    statement.executeUpdate()
                                }
                        }
                        delete(
                            """
                            DELETE FROM notifications
                            WHERE order_id IN (
                            SELECT id FROM orders
                            WHERE manager_id = ?
                            )
                            """.trimIndent(),
                            manager.id
                        )

                        for (user in users) {

                            delete(
                                """
                                DELETE FROM withdrawal_history
                                WHERE withdrawal_request_id IN (
                                    SELECT id
                                    FROM withdrawal_requests
                                    WHERE courier_id = ?
                                )
                                """.trimIndent(),
                                user.id
                            )

                            delete(
                                """
                                DELETE FROM transactions
                                WHERE courier_id = ?
                                """.trimIndent(),
                                user.id
                            )

                            delete(
                                """
                                DELETE FROM notifications
                                WHERE withdrawal_request_id IN (
                                    SELECT id
                                    FROM withdrawal_requests
                                    WHERE courier_id = ?
                                )
                                """.trimIndent(),
                                user.id
                            )

                            delete(
                                """
                                DELETE FROM withdrawal_requests
                                WHERE courier_id = ?
                                """.trimIndent(),
                                user.id
                            )
                        }

                        delete(
                            """
                            DELETE FROM cash_settlements
                            WHERE payment_id IN (
                                SELECT p.id
                                FROM payments p
                                JOIN orders o ON o.id = p.order_id
                                WHERE o.manager_id = ?
                            )
                            """.trimIndent(),
                            manager.id
                        )

                        delete(
                            """
                            DELETE FROM payments
                            WHERE order_id IN (
                                SELECT id FROM orders
                                WHERE manager_id = ?
                            )
                            """.trimIndent(),
                            manager.id
                        )

                        delete(
                            """
                            DELETE FROM order_items
                            WHERE order_id IN (
                                SELECT id FROM orders
                                WHERE manager_id = ?
                            )
                            """.trimIndent(),
                            manager.id
                        )

                        delete(
                            "DELETE FROM orders WHERE manager_id = ?",
                            manager.id
                        )

                        connection.prepareStatement(
                            "DELETE FROM products WHERE article = ?"
                        ).use { statement ->

                            statement.setString(1, marker)
                            statement.executeUpdate()
                        }

                        for (user in users) {

                            delete(
                                "DELETE FROM wallets WHERE courier_id = ?",
                                user.id
                            )
                        }

                        for (user in users) {

                            delete(
                                "DELETE FROM users WHERE id = ?",
                                user.id
                            )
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

        return expect(
            postJson(
                "/auth/login",
                null,
                LoginRequest(
                    accessCode,
                    testPassword
                )
            ),
            200
        ).decode<LoginResponse>().accessToken
    }

    private suspend fun HttpClient.withdraw(
        token: String,
        amount: Long,
        method: String = "CASH",
        details: String? = null
    ): HttpResponse {

        return postJson(
            "/courier/wallet/withdrawals",
            token,
            CreateWithdrawalRequest(
                amount = amount,
                method = method,
                transferDetails = details
            )
        )
    }

    private suspend fun HttpClient.action(
        path: String,
        token: String,
        body: String? = null
    ): HttpResponse {

        return patch(path) {

            bearerAuth(token)

            if (body != null) {

                contentType(ContentType.Application.Json)
                setBody(body)
            }
        }
    }

    private suspend fun HttpClient.getWithdrawal(
        path: String,
        token: String
    ): WithdrawalDetailsResponse {

        return expect(
            get(path) {
                bearerAuth(token)
            },
            200
        ).decode<WithdrawalDetailsResponse>()
    }

    private suspend fun HttpClient.checkWallet(
        token: String,
        earnings: Long,
        withdrawn: Long,
        reserved: Long
    ) {

        val wallet = expect(
            get("/courier/wallet") {
                bearerAuth(token)
            },
            200
        ).decode<WalletResponse>()

        assertEquals(
            earnings,
            wallet.totalEarnings
        )

        assertEquals(
            withdrawn,
            wallet.totalWithdrawn
        )

        assertEquals(
            reserved,
            wallet.reservedBalance
        )

        assertEquals(
            earnings - withdrawn,
            wallet.balance
        )

        assertEquals(
            earnings - withdrawn - reserved,
            wallet.availableBalance
        )

        assertEquals(
            "USD",
            wallet.currency
        )
    }

    private fun readHistory(
        dbPassword: String,
        withdrawalId: String
    ): List<String> {

        val sql = """
            SELECT new_status
            FROM withdrawal_history
            WHERE withdrawal_request_id = ?
            ORDER BY created_at, id
        """.trimIndent()

        return DriverManager.getConnection(
            dbUrl,
            dbUser,
            dbPassword
        ).use { connection ->

            connection.prepareStatement(sql)
                .use { statement ->

                    statement.setObject(
                        1,
                        UUID.fromString(withdrawalId)
                    )

                    statement.executeQuery().use { result ->

                        val statuses =
                            mutableListOf<String>()

                        while (result.next()) {

                            statuses.add(
                                result.getString("new_status")
                            )
                        }

                        statuses
                    }
                }
        }
    }

    private suspend fun expect(
        response: HttpResponse,
        expectedStatus: Int
    ): HttpResponse {

        if (response.status.value != expectedStatus) {

            fail(
                "Expected HTTP $expectedStatus, " +
                        "received ${response.status.value}. " +
                        "Response: ${response.bodyAsText()}"
            )
        }

        return response
    }

    private suspend inline fun <reified T>
            HttpResponse.decode(): T {

        return json.decodeFromString<T>(
            bodyAsText()
        )
    }

    private suspend inline fun <reified T>
            HttpClient.postJson(
        path: String,
        token: String?,
        payload: T
    ): HttpResponse {

        return post(path) {

            contentType(ContentType.Application.Json)

            if (token != null) {
                bearerAuth(token)
            }

            setBody(
                json.encodeToString(payload)
            )
        }
    }
}
