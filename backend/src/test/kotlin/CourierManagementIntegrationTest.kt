package com.orderflow

import com.orderflow.auth.ChangePasswordRequest
import com.orderflow.auth.LoginRequest
import com.orderflow.auth.LoginResponse
import com.orderflow.auth.PasswordHasher
import com.orderflow.users.CourierResponse
import com.orderflow.users.CourierLifecycleRequest
import com.orderflow.users.CourierLifecycleResponse
import com.orderflow.users.CourierActivityResponse
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import io.ktor.client.call.body
import io.ktor.client.request.put
import io.ktor.client.request.delete
import com.orderflow.users.CreateCourierRequest
import com.orderflow.users.CreateCourierResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.config.ApplicationConfig
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.*
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.*
import com.orderflow.users.EditCourierRequest
import com.orderflow.users.EditCourierResponse
import io.ktor.client.request.patch
import java.time.OffsetDateTime
import com.orderflow.users.ResetCourierPasswordRequest
import com.orderflow.users.ResetCourierPasswordResponse

class CourierManagementIntegrationTest {

    private val dbUrl =
        "jdbc:postgresql://localhost:5432/orderflow_test"

    private val dbUser = "orderflow_user"

    @Test
    fun testCourierManagementWorkflow() {

        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("BOOTSTRAP_MANAGER") != "true")

        val dbPassword = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is missing")

        val marker = "Test-" + UUID.randomUUID()

        val managerCode =
            "test-" + UUID.randomUUID()

        val managerPassword =
            "IntegrationTest123!"

        val newCourierPassword =
            "NewTestPassword456!"

        testApplication {

            environment {
                config = ApplicationConfig("application.conf")
            }

            startApplication()

            try {

                val managerId = withDatabase(dbPassword) {

                    createManager(
                        connection = it,
                        marker = marker,
                        accessCode = managerCode,
                        password = managerPassword
                    )
                }

                val manager = login(
                    client,
                    managerCode,
                    managerPassword
                )

                assertEquals("MANAGER", manager.role)

                val managerToken = manager.accessToken
                val rejectedInput = CreateCourierRequest(marker, "Rejected", "555-0199")

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.postJson("/manager/couriers", rejectedInput).status
                )
                for (invalidPhone in listOf("   ", "1".repeat(31))) {
                    assertEquals(
                        HttpStatusCode.BadRequest,
                        client.postJson(
                            "/manager/couriers",
                            CreateCourierRequest(
                                firstName = marker,
                                lastName = "Rejected",
                                phoneNumber = invalidPhone
                            ),
                            managerToken
                        ).status
                    )
                }

                // Create two couriers in reverse sorting order

                val zuluCourier = createCourier(
                    client,
                    managerToken,
                    marker,
                    "Zulu"
                )

                val alphaCourier = createCourier(
                    client,
                    managerToken,
                    marker,
                    "alpha"
                )

                assertNotEquals(
                    zuluCourier.userId,
                    alphaCourier.userId
                )

                // Verify wallet creation and deactivate one test courier

                withDatabase(dbPassword) { connection ->

                    verifyWallet(connection, zuluCourier.userId)
                    verifyWallet(connection, alphaCourier.userId)

                    connection.prepareStatement(
                        """
                        UPDATE users
                        SET is_active = FALSE
                        WHERE id = ?
                          AND role = 'COURIER'
                        """.trimIndent()
                    ).use {

                        it.setObject(
                            1,
                            UUID.fromString(zuluCourier.userId)
                        )

                        assertEquals(1, it.executeUpdate())
                    }
                }

                // Verify manager list and details

                verifyCourierList(
                    client = client,
                    token = managerToken,
                    managerId = managerId,
                    alphaId = alphaCourier.userId,
                    zuluId = zuluCourier.userId,
                    dbPassword = dbPassword
                )

                verifyCourierDetails(
                    client,
                    managerToken,
                    alphaCourier.userId,
                    dbPassword
                )

                verifyCourierDetails(
                    client,
                    managerToken,
                    zuluCourier.userId,
                    dbPassword
                )

                // Verify invalid and missing IDs

                assertEquals(
                    HttpStatusCode.BadRequest,
                    client.getWithToken(
                        "/manager/couriers/invalid-id",
                        managerToken
                    ).status
                )

                assertEquals(
                    HttpStatusCode.NotFound,
                    client.getWithToken(
                        "/manager/couriers/${UUID.randomUUID()}",
                        managerToken
                    ).status
                )

                assertEquals(
                    HttpStatusCode.NotFound,
                    client.getWithToken(
                        "/manager/couriers/$managerId",
                        managerToken
                    ).status
                )

                // Verify requests without authentication

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get("/manager/couriers").status
                )

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get(
                        "/manager/couriers/${alphaCourier.userId}"
                    ).status
                )

                // Activate the courier session by changing password

                val courierAuth = login(
                    client,
                    alphaCourier.accessCode,
                    alphaCourier.temporaryPassword
                )

                assertEquals("COURIER", courierAuth.role)
                assertTrue(courierAuth.mustChangePassword)

                val passwordChange = client.postJson(
                    "/auth/change-password",
                    ChangePasswordRequest(
                        alphaCourier.temporaryPassword,
                        newCourierPassword
                    ),
                    courierAuth.accessToken
                )

                assertEquals(
                    HttpStatusCode.OK,
                    passwordChange.status
                )

                val activeCourier = login(
                    client,
                    alphaCourier.accessCode,
                    newCourierPassword
                )

                assertFalse(activeCourier.mustChangePassword)
                assertEquals(
                    HttpStatusCode.Forbidden,
                    client.postJson(
                        "/manager/couriers",
                        rejectedInput,
                        activeCourier.accessToken
                    ).status
                )

                // Verify courier cannot access manager endpoints

                assertEquals(
                    HttpStatusCode.Forbidden,
                    client.getWithToken(
                        "/manager/couriers",
                        activeCourier.accessToken
                    ).status
                )

                assertEquals(
                    HttpStatusCode.Forbidden,
                    client.getWithToken(
                        "/manager/couriers/${alphaCourier.userId}",
                        activeCourier.accessToken
                    ).status
                )

                // Verify updated password-change state

                verifyCourierDetails(
                    client,
                    managerToken,
                    alphaCourier.userId,
                    dbPassword
                )

            } finally {

                withDatabase(dbPassword) {

                    cleanupTestData(it, marker)
                }
            }
        }
    }

    @Test
    fun testCustomCourierCredentials() {

        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("BOOTSTRAP_MANAGER") == "false")

        val dbPassword = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is missing")

        val marker = "Test-" + UUID.randomUUID()

        val managerCode = "test-" + UUID.randomUUID()
        val managerPassword = UUID.randomUUID().toString()

        val customCode = "courier-" + UUID.randomUUID()
        val customPassword = UUID.randomUUID().toString()

        testApplication {

            environment {
                config = ApplicationConfig("application.conf")
            }

            startApplication()

            try {

                withDatabase(dbPassword) {

                    createManager(
                        connection = it,
                        marker = marker,
                        accessCode = managerCode,
                        password = managerPassword
                    )
                }

                val manager = login(
                    client,
                    managerCode,
                    managerPassword
                )

                val token = manager.accessToken

                suspend fun create(
                    code: String?,
                    password: String?
                ): HttpResponse {

                    return client.postJson(
                        "/manager/couriers",
                        CreateCourierRequest(
                            firstName = marker,
                            lastName = "Custom Courier",
                            phoneNumber = "000",
                            accessCode = code,
                            password = password
                        ),
                        token
                    )
                }

                // 1. Manual credentials

                val manualResponse = create(
                    customCode,
                    customPassword
                )

                assertEquals(
                    HttpStatusCode.Created,
                    manualResponse.status
                )

                assertTrue(
                    manualResponse.headers["Cache-Control"]
                        .orEmpty()
                        .contains("no-store")
                )

                val manualCourier =
                    Json.decodeFromString<CreateCourierResponse>(
                        manualResponse.bodyAsText()
                    )

                assertEquals(
                    customCode,
                    manualCourier.accessCode
                )

                assertTrue(
                    customPassword ==
                            manualCourier.temporaryPassword
                )

                assertEquals("COURIER", manualCourier.role)
                assertTrue(manualCourier.mustChangePassword)

                // 2. Database and wallet verification

                withDatabase(dbPassword) { connection ->

                    verifyWallet(
                        connection,
                        manualCourier.userId
                    )

                    connection.prepareStatement(
                        """
                    SELECT
                        access_code,
                        password_hash,
                        account_status,
                        auth_version,
                        must_change_password
                    FROM users
                    WHERE id = ?
                    """.trimIndent()
                    ).use { statement ->

                        statement.setObject(
                            1,
                            UUID.fromString(manualCourier.userId)
                        )

                        statement.executeQuery().use { result ->

                            assertTrue(result.next())

                            assertEquals(
                                customCode,
                                result.getString("access_code")
                            )

                            val storedHash =
                                result.getString("password_hash")

                            assertTrue(
                                storedHash != customPassword
                            )

                            assertTrue(
                                PasswordHasher.verify(
                                    customPassword,
                                    storedHash
                                )
                            )

                            assertEquals(
                                "ACTIVE",
                                result.getString("account_status")
                            )

                            assertEquals(
                                0L,
                                result.getLong("auth_version")
                            )

                            assertTrue(
                                result.getBoolean(
                                    "must_change_password"
                                )
                            )
                        }
                    }
                }

                // 3. Duplicate courier access code

                assertEquals(
                    HttpStatusCode.Conflict,
                    create(
                        customCode,
                        customPassword
                    ).status
                )

                // 4. Duplicate manager access code

                assertEquals(
                    HttpStatusCode.Conflict,
                    create(
                        managerCode,
                        customPassword
                    ).status
                )

                // 5. Invalid access codes

                val invalidCodes = listOf(
                    "",
                    "1234567",
                    "a".repeat(51),
                    "invalid code",
                    "invalid@code",
                    "invalid.code"
                )

                for (invalidCode in invalidCodes) {

                    assertEquals(
                        HttpStatusCode.BadRequest,
                        create(
                            invalidCode,
                            customPassword
                        ).status
                    )
                }

                // 6. Invalid passwords

                val invalidPasswords = listOf(
                    "",
                    "a".repeat(11),
                    "a".repeat(129),
                    " ".repeat(12)
                )

                for (invalidPassword in invalidPasswords) {

                    assertEquals(
                        HttpStatusCode.BadRequest,
                        create(
                            customCode,
                            invalidPassword
                        ).status
                    )
                }

                // 7. Fully automatic generation

                val automaticResponse = create(null, null)

                assertEquals(
                    HttpStatusCode.Created,
                    automaticResponse.status
                )

                val automaticCourier =
                    Json.decodeFromString<CreateCourierResponse>(
                        automaticResponse.bodyAsText()
                    )

                assertTrue(
                    automaticCourier.accessCode.length in 8..50
                )

                assertTrue(
                    automaticCourier.temporaryPassword.length
                            in 12..128
                )

                assertNotEquals(
                    customCode,
                    automaticCourier.accessCode
                )

                // 8. Manual code + automatic password

                val mixedCode = "mixed-" + UUID.randomUUID()

                val mixedCodeResponse = create(
                    mixedCode,
                    null
                )

                assertEquals(
                    HttpStatusCode.Created,
                    mixedCodeResponse.status
                )

                val mixedCodeCourier =
                    Json.decodeFromString<CreateCourierResponse>(
                        mixedCodeResponse.bodyAsText()
                    )

                assertEquals(
                    mixedCode,
                    mixedCodeCourier.accessCode
                )

                assertTrue(
                    mixedCodeCourier.temporaryPassword.length
                            in 12..128
                )

                // 9. Automatic code + manual password

                val mixedPasswordResponse = create(
                    null,
                    customPassword
                )

                assertEquals(
                    HttpStatusCode.Created,
                    mixedPasswordResponse.status
                )

                val mixedPasswordCourier =
                    Json.decodeFromString<CreateCourierResponse>(
                        mixedPasswordResponse.bodyAsText()
                    )

                assertTrue(
                    customPassword ==
                            mixedPasswordCourier.temporaryPassword
                )

                // 10. Login using custom credentials

                val courierAuth = login(
                    client,
                    customCode,
                    customPassword
                )

                assertEquals("COURIER", courierAuth.role)

                assertTrue(
                    courierAuth.mustChangePassword
                )

                // 11. Login using incorrect password

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.postJson(
                        "/auth/login",
                        LoginRequest(
                            customCode,
                            UUID.randomUUID().toString()
                        )
                    ).status
                )

                // 12. Archived access code remains reserved

                withDatabase(dbPassword) { connection ->

                    connection.prepareStatement(
                        """
                    UPDATE users
                    SET is_active = FALSE,
                        archived_at = NOW()
                    WHERE id = ?
                    """.trimIndent()
                    ).use { statement ->

                        statement.setObject(
                            1,
                            UUID.fromString(manualCourier.userId)
                        )

                        assertEquals(
                            1,
                            statement.executeUpdate()
                        )
                    }
                }

                assertEquals(
                    HttpStatusCode.Conflict,
                    create(
                        customCode,
                        customPassword
                    ).status
                )

                // 13. Verify all created accounts and wallets

                withDatabase(dbPassword) { connection ->

                    verifyWallet(
                        connection,
                        automaticCourier.userId
                    )

                    verifyWallet(
                        connection,
                        mixedCodeCourier.userId
                    )

                    verifyWallet(
                        connection,
                        mixedPasswordCourier.userId
                    )

                    connection.prepareStatement(
                        """
                    SELECT COUNT(*)
                    FROM users
                    WHERE first_name = ?
                      AND role = 'COURIER'
                    """.trimIndent()
                    ).use { statement ->

                        statement.setString(1, marker)

                        statement.executeQuery().use { result ->

                            assertTrue(result.next())

                            assertEquals(
                                4,
                                result.getInt(1)
                            )
                        }
                    }
                }

            } finally {

                withDatabase(dbPassword) {

                    cleanupTestData(it, marker)
                }
            }
        }
    }

    @Test
    fun testEditCourierWorkflow() {

        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("BOOTSTRAP_MANAGER") == "false")

        val dbPassword = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is missing")

        val marker = "Test-" + UUID.randomUUID()

        val managerCode = "test-" + UUID.randomUUID()
        val managerPassword = UUID.randomUUID().toString()

        testApplication {

            environment {
                config = ApplicationConfig("application.conf")
            }

            startApplication()

            try {

                val managerId = withDatabase(dbPassword) {

                    createManager(
                        connection = it,
                        marker = marker,
                        accessCode = managerCode,
                        password = managerPassword
                    )
                }

                val manager = login(
                    client,
                    managerCode,
                    managerPassword
                )

                val token = manager.accessToken

                val courier = createCourier(
                    client,
                    token,
                    marker,
                    "Original"
                )

                val anotherCourier = createCourier(
                    client,
                    token,
                    marker,
                    "Another"
                )

                val courierId =
                    UUID.fromString(courier.userId)

                val originalCode = courier.accessCode

                val newCode =
                    "edited-" + UUID.randomUUID()

                val newPassword =
                    UUID.randomUUID().toString()

                val initialAuth = login(
                    client,
                    originalCode,
                    courier.temporaryPassword
                )

                assertEquals(
                    HttpStatusCode.OK,
                    client.postJson(
                        "/auth/change-password",
                        ChangePasswordRequest(
                            courier.temporaryPassword,
                            newPassword
                        ),
                        initialAuth.accessToken
                    ).status
                )

                val courierAuth = login(
                    client,
                    originalCode,
                    newPassword
                )

                // Database state without exposing credentials

                class CourierState(
                    val firstName: String,
                    val lastName: String,
                    val phoneNumber: String,
                    val accessCode: String,
                    val passwordHash: String,
                    val authVersion: Long,
                    val accountStatus: String,
                    val walletId: UUID,
                    val updatedAt: OffsetDateTime,
                    val createdAt: OffsetDateTime
                )

                fun state(): CourierState {

                    return withDatabase(dbPassword) { connection ->

                        connection.prepareStatement(
                            """
                        SELECT
                            u.first_name,
                            u.last_name,
                            u.phone_number,
                            u.access_code,
                            u.password_hash,
                            u.auth_version,
                            u.account_status,
                            u.updated_at,
                            u.created_at,
                            w.id AS wallet_id
                        FROM users u
                        JOIN wallets w
                          ON w.courier_id = u.id
                        WHERE u.id = ?
                        """.trimIndent()
                        ).use { statement ->

                            statement.setObject(1, courierId)

                            statement.executeQuery().use { result ->

                                assertTrue(result.next())

                                CourierState(
                                    firstName =
                                        result.getString("first_name"),
                                    lastName =
                                        result.getString("last_name"),
                                    phoneNumber =
                                        result.getString("phone_number"),
                                    accessCode =
                                        result.getString("access_code"),
                                    passwordHash =
                                        result.getString("password_hash"),
                                    authVersion =
                                        result.getLong("auth_version"),
                                    accountStatus =
                                        result.getString("account_status"),
                                    walletId = result.getObject(
                                        "wallet_id",
                                        UUID::class.java
                                    ),
                                    updatedAt = result.getObject(
                                        "updated_at",
                                        OffsetDateTime::class.java
                                    ),
                                    createdAt = result.getObject(
                                        "created_at",
                                        OffsetDateTime::class.java
                                    )
                                )
                            }
                        }
                    }
                }

                suspend fun edit(
                    request: EditCourierRequest,
                    targetId: String = courier.userId,
                    bearer: String? = token
                ): HttpResponse {

                    return client.patch(
                        "/manager/couriers/$targetId"
                    ) {

                        contentType(ContentType.Application.Json)

                        if (bearer != null) {
                            bearerAuth(bearer)
                        }

                        setBody(Json.encodeToString(request))
                    }
                }

                fun input(
                    firstName: String = "Edited Courier",
                    lastName: String = "Updated",
                    phone: String = "555-0100",
                    code: String = newCode
                ): EditCourierRequest {

                    return EditCourierRequest(
                        firstName = firstName,
                        lastName = lastName,
                        phoneNumber = phone,
                        accessCode = code
                    )
                }

                val before = state()

                // 1. Authorization protection

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    edit(
                        input(),
                        bearer = null
                    ).status
                )

                assertEquals(
                    HttpStatusCode.Forbidden,
                    edit(
                        input(),
                        bearer = courierAuth.accessToken
                    ).status
                )

                // 2. Invalid and missing IDs

                assertEquals(
                    HttpStatusCode.BadRequest,
                    edit(
                        input(),
                        targetId = "invalid-id"
                    ).status
                )

                assertEquals(
                    HttpStatusCode.NotFound,
                    edit(
                        input(),
                        targetId = UUID.randomUUID().toString()
                    ).status
                )

                // 3. Manager account protection

                assertEquals(
                    HttpStatusCode.NotFound,
                    edit(
                        input(),
                        targetId = managerId
                    ).status
                )

                // 4. Invalid input

                val invalidRequests = listOf(
                    input(firstName = ""),
                    input(firstName = "a".repeat(101)),
                    input(lastName = " "),
                    input(lastName = "a".repeat(101)),
                    input(phone = ""),
                    input(phone = "1".repeat(31)),
                    input(code = "123"),
                    input(code = "invalid@code"),
                    input(code = "a".repeat(51))
                )

                for (request in invalidRequests) {

                    assertEquals(
                        HttpStatusCode.BadRequest,
                        edit(request).status
                    )
                }

                // 5. Duplicate access codes

                assertEquals(
                    HttpStatusCode.Conflict,
                    edit(
                        input(code = anotherCourier.accessCode)
                    ).status
                )

                assertEquals(
                    HttpStatusCode.Conflict,
                    edit(
                        input(code = managerCode)
                    ).status
                )

                val afterRejected = state()

                assertEquals(
                    before.firstName,
                    afterRejected.firstName
                )

                assertEquals(
                    before.lastName,
                    afterRejected.lastName
                )

                assertEquals(
                    before.phoneNumber,
                    afterRejected.phoneNumber
                )

                assertEquals(
                    before.accessCode,
                    afterRejected.accessCode
                )

                assertEquals(
                    before.updatedAt,
                    afterRejected.updatedAt
                )

                assertEquals(
                    before.authVersion,
                    afterRejected.authVersion
                )

                // 6. Edit personal information

                // Keep original first_name for test cleanup.

                val personalResponse = edit(
                    input(
                        firstName = marker,
                        code = originalCode
                    )
                )

                assertEquals(
                    HttpStatusCode.OK,
                    personalResponse.status
                )

                assertTrue(
                    Json.decodeFromString<EditCourierResponse>(
                        personalResponse.bodyAsText()
                    ).changed
                )

                val personalState = state()

                assertEquals(
                    "Updated",
                    personalState.lastName
                )

                assertEquals(
                    "555-0100",
                    personalState.phoneNumber
                )

                assertEquals(
                    before.authVersion,
                    personalState.authVersion
                )

                // 7. Edit access code

                val codeResponse = edit(
                    input(firstName = marker)
                )

                assertEquals(
                    HttpStatusCode.OK,
                    codeResponse.status
                )

                val edited = state()

                assertEquals(newCode, edited.accessCode)

                assertEquals(
                    before.authVersion + 1L,
                    edited.authVersion
                )

                // 8. Password and wallet preservation

                assertTrue(
                    before.passwordHash == edited.passwordHash
                )

                assertTrue(
                    PasswordHasher.verify(
                        newPassword,
                        edited.passwordHash
                    )
                )

                assertEquals(
                    before.walletId,
                    edited.walletId
                )

                assertEquals(
                    before.createdAt,
                    edited.createdAt
                )

                assertEquals(
                    "ACTIVE",
                    edited.accountStatus
                )

                // 9. No changes

                val unchangedResponse = edit(
                    input(firstName = marker)
                )

                assertEquals(
                    HttpStatusCode.OK,
                    unchangedResponse.status
                )

                assertFalse(
                    Json.decodeFromString<EditCourierResponse>(
                        unchangedResponse.bodyAsText()
                    ).changed
                )

                val unchanged = state()

                assertEquals(
                    edited.updatedAt,
                    unchanged.updatedAt
                )

                assertEquals(
                    edited.authVersion,
                    unchanged.authVersion
                )

                // 10. Reject old access code

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.postJson(
                        "/auth/login",
                        LoginRequest(
                            originalCode,
                            newPassword
                        )
                    ).status
                )

                // 11. Login with new access code

                val newAuth = login(
                    client,
                    newCode,
                    newPassword
                )

                assertEquals(
                    courier.userId,
                    newAuth.userId
                )

                assertFalse(newAuth.mustChangePassword)

                // 12. Suspend test courier directly in SQL

                withDatabase(dbPassword) { connection ->

                    connection.prepareStatement(
                        """
                    UPDATE users
                    SET is_active = FALSE
                    WHERE id = ?
                    """.trimIndent()
                    ).use { statement ->

                        statement.setObject(1, courierId)

                        assertEquals(
                            1,
                            statement.executeUpdate()
                        )
                    }
                }

                assertEquals(
                    "SUSPENDED",
                    state().accountStatus
                )

                // 13. Edit suspended courier

                assertEquals(
                    HttpStatusCode.OK,
                    edit(
                        input(
                            firstName = marker,
                            lastName = "Suspended Edited"
                        )
                    ).status
                )

                assertEquals(
                    "Suspended Edited",
                    state().lastName
                )

                assertEquals(
                    "SUSPENDED",
                    state().accountStatus
                )

                // 14. Archive test courier directly in SQL

                withDatabase(dbPassword) { connection ->

                    connection.prepareStatement(
                        """
                    UPDATE users
                    SET is_active = FALSE,
                        archived_at = NOW()
                    WHERE id = ?
                    """.trimIndent()
                    ).use { statement ->

                        statement.setObject(1, courierId)

                        assertEquals(
                            1,
                            statement.executeUpdate()
                        )
                    }
                }

                // 15. Reject archived courier editing

                assertEquals(
                    HttpStatusCode.Conflict,
                    edit(
                        input(
                            firstName = marker,
                            lastName = "Rejected Edit"
                        )
                    ).status
                )

                val archived = state()

                assertEquals(
                    "ARCHIVED",
                    archived.accountStatus
                )

                assertEquals(
                    "Suspended Edited",
                    archived.lastName
                )

                assertEquals(
                    before.walletId,
                    archived.walletId
                )

                // 16. Verify courier details

                verifyCourierDetails(
                    client,
                    token,
                    courier.userId,
                    dbPassword
                )

                // 17. Edit first name on another active courier

                val renamedFirstName = "$marker-Renamed"

                try {

                    assertEquals(
                        HttpStatusCode.OK,
                        edit(
                            input(
                                firstName = renamedFirstName,
                                lastName = "Another",
                                code = anotherCourier.accessCode
                            ),
                            targetId = anotherCourier.userId
                        ).status
                    )

                    withDatabase(dbPassword) { connection ->

                        connection.prepareStatement(
                            "SELECT first_name FROM users WHERE id = ?"
                        ).use { statement ->

                            statement.setObject(
                                1,
                                UUID.fromString(anotherCourier.userId)
                            )

                            statement.executeQuery().use { result ->

                                assertTrue(result.next())

                                assertEquals(
                                    renamedFirstName,
                                    result.getString("first_name")
                                )
                            }
                        }
                    }

                } finally {

                    // Restore test marker for cleanup only.

                    withDatabase(dbPassword) { connection ->

                        connection.prepareStatement(
                            """
                        UPDATE users
                        SET first_name = ?
                        WHERE id = ?
                        """.trimIndent()
                        ).use { statement ->

                            statement.setString(1, marker)

                            statement.setObject(
                                2,
                                UUID.fromString(anotherCourier.userId)
                            )

                            statement.executeUpdate()
                        }
                    }
                }

            } finally {

                withDatabase(dbPassword) {

                    cleanupTestData(it, marker)
                }
            }
        }
    }

    @Test
    fun testCourierSessionInvalidation() {

        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("BOOTSTRAP_MANAGER") == "false")

        val dbPassword = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is missing")

        val marker = "Test-" + UUID.randomUUID()

        val managerCode = "test-" + UUID.randomUUID()
        val managerPassword = UUID.randomUUID().toString()

        val newPassword = UUID.randomUUID().toString()
        val newAccessCode = "edited-" + UUID.randomUUID()

        testApplication {

            environment {
                config = ApplicationConfig("application.conf")
            }

            startApplication()

            try {

                withDatabase(dbPassword) {

                    createManager(
                        connection = it,
                        marker = marker,
                        accessCode = managerCode,
                        password = managerPassword
                    )
                }

                val manager = login(
                    client,
                    managerCode,
                    managerPassword
                )

                val managerToken = manager.accessToken

                val courier = createCourier(
                    client,
                    managerToken,
                    marker,
                    "Session Test"
                )

                val courierId = UUID.fromString(courier.userId)

                fun readAuthVersion(): Long {

                    return withDatabase(dbPassword) { connection ->

                        connection.prepareStatement(
                            """
                        SELECT auth_version
                        FROM users
                        WHERE id = ?
                        """.trimIndent()
                        ).use { statement ->

                            statement.setObject(1, courierId)

                            statement.executeQuery().use { result ->

                                assertTrue(result.next())

                                result.getLong("auth_version")
                            }
                        }
                    }
                }

                suspend fun verifyToken(
                    token: String,
                    expectedStatus: HttpStatusCode
                ) {

                    assertEquals(
                        expectedStatus,
                        client.getWithToken(
                            "/auth/me",
                            token
                        ).status
                    )
                }

                // 1. Initial courier login

                val temporaryAuth = login(
                    client,
                    courier.accessCode,
                    courier.temporaryPassword
                )

                assertTrue(temporaryAuth.mustChangePassword)

                assertEquals(0L, readAuthVersion())

                val initialJwt = com.auth0.jwt.JWT.decode(
                    temporaryAuth.accessToken
                )

                assertEquals(
                    0L,
                    initialJwt.getClaim("auth_version").asLong()
                )

                verifyToken(
                    temporaryAuth.accessToken,
                    HttpStatusCode.OK
                )

                // 2. Reject legacy JWT without auth_version

                val secret = java.util.Base64.getDecoder().decode(
                    System.getenv("JWT_SECRET")
                        ?: error("JWT_SECRET is missing")
                )

                val now = System.currentTimeMillis()

                val legacyToken = com.auth0.jwt.JWT.create()
                    .withIssuer("orderflow-backend")
                    .withAudience("orderflow-app")
                    .withSubject(courier.userId)
                    .withClaim("must_change_password", true)
                    .withIssuedAt(java.util.Date(now))
                    .withExpiresAt(
                        java.util.Date(now + 3_600_000)
                    )
                    .sign(
                        com.auth0.jwt.algorithms.Algorithm
                            .HMAC256(secret)
                    )

                verifyToken(
                    legacyToken,
                    HttpStatusCode.Unauthorized
                )

                // 3. Change temporary password

                assertEquals(
                    HttpStatusCode.OK,
                    client.postJson(
                        "/auth/change-password",
                        ChangePasswordRequest(
                            courier.temporaryPassword,
                            newPassword
                        ),
                        temporaryAuth.accessToken
                    ).status
                )

                assertEquals(1L, readAuthVersion())

                verifyToken(
                    temporaryAuth.accessToken,
                    HttpStatusCode.Unauthorized
                )

                // 4. Login after password change

                val activeAuth = login(
                    client,
                    courier.accessCode,
                    newPassword
                )

                assertFalse(activeAuth.mustChangePassword)

                verifyToken(
                    activeAuth.accessToken,
                    HttpStatusCode.OK
                )

                // 5. Manager changes courier access code

                val editResponse = client.patch(
                    "/manager/couriers/${courier.userId}"
                ) {

                    contentType(ContentType.Application.Json)

                    bearerAuth(managerToken)

                    setBody(
                        Json.encodeToString(
                            EditCourierRequest(
                                firstName = marker,
                                lastName = "Session Test",
                                phoneNumber = "000",
                                accessCode = newAccessCode
                            )
                        )
                    )
                }

                assertEquals(
                    HttpStatusCode.OK,
                    editResponse.status
                )

                assertEquals(2L, readAuthVersion())

                verifyToken(
                    activeAuth.accessToken,
                    HttpStatusCode.Unauthorized
                )

                // 6. Login with new access code

                val updatedAuth = login(
                    client,
                    newAccessCode,
                    newPassword
                )

                verifyToken(
                    updatedAuth.accessToken,
                    HttpStatusCode.OK
                )

                // 7. Suspend test account directly in SQL

                withDatabase(dbPassword) { connection ->

                    connection.prepareStatement(
                        """
                    UPDATE users
                    SET is_active = FALSE,
                        auth_version = auth_version + 1
                    WHERE id = ?
                    """.trimIndent()
                    ).use { statement ->

                        statement.setObject(1, courierId)

                        assertEquals(
                            1,
                            statement.executeUpdate()
                        )
                    }
                }

                assertEquals(3L, readAuthVersion())

                verifyToken(
                    updatedAuth.accessToken,
                    HttpStatusCode.Unauthorized
                )

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.postJson(
                        "/auth/login",
                        LoginRequest(
                            newAccessCode,
                            newPassword
                        )
                    ).status
                )

                // 8. Unsuspend test account directly in SQL

                withDatabase(dbPassword) { connection ->

                    connection.prepareStatement(
                        """
                    UPDATE users
                    SET is_active = TRUE,
                        auth_version = auth_version + 1
                    WHERE id = ?
                    """.trimIndent()
                    ).use { statement ->

                        statement.setObject(1, courierId)

                        assertEquals(
                            1,
                            statement.executeUpdate()
                        )
                    }
                }

                assertEquals(4L, readAuthVersion())

                // Old tokens must remain invalid

                for (oldToken in listOf(
                    temporaryAuth.accessToken,
                    activeAuth.accessToken,
                    updatedAuth.accessToken
                )) {

                    verifyToken(
                        oldToken,
                        HttpStatusCode.Unauthorized
                    )
                }

                // 9. New login after unsuspension

                val restoredAuth = login(
                    client,
                    newAccessCode,
                    newPassword
                )

                verifyToken(
                    restoredAuth.accessToken,
                    HttpStatusCode.OK
                )

                val restoredJwt = com.auth0.jwt.JWT.decode(
                    restoredAuth.accessToken
                )

                assertEquals(
                    4L,
                    restoredJwt.getClaim("auth_version").asLong()
                )

                // 10. Manager session remains unaffected

                verifyToken(
                    managerToken,
                    HttpStatusCode.OK
                )

            } finally {

                withDatabase(dbPassword) {

                    cleanupTestData(it, marker)
                }
            }
        }
    }

    @Test
    fun testCourierPasswordReset() {

        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("BOOTSTRAP_MANAGER") == "false")

        val dbPassword = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is missing")

        val marker = "Test-" + UUID.randomUUID()

        val managerCode = "test-" + UUID.randomUUID()
        val managerPassword = UUID.randomUUID().toString()

        val personalPassword = UUID.randomUUID().toString()
        val resetPassword = UUID.randomUUID().toString()

        testApplication {

            environment {
                config = ApplicationConfig("application.conf")
            }

            startApplication()

            try {

                val managerId = withDatabase(dbPassword) {

                    createManager(
                        connection = it,
                        marker = marker,
                        accessCode = managerCode,
                        password = managerPassword
                    )
                }

                val manager = login(
                    client,
                    managerCode,
                    managerPassword
                )

                val managerToken = manager.accessToken

                val courier = createCourier(
                    client,
                    managerToken,
                    marker,
                    "Reset Test"
                )

                val courierId = UUID.fromString(courier.userId)

                class AccountState(
                    val accessCode: String,
                    val passwordHash: String,
                    val authVersion: Long,
                    val accountStatus: String,
                    val mustChangePassword: Boolean,
                    val walletId: UUID,
                    val totalEarnings: Long,
                    val totalWithdrawn: Long,
                    val reservedBalance: Long,
                    val createdAt: OffsetDateTime,
                    val updatedAt: OffsetDateTime
                )

                fun state(): AccountState {

                    return withDatabase(dbPassword) { connection ->

                        connection.prepareStatement(
                            """
                        SELECT
                            u.access_code,
                            u.password_hash,
                            u.auth_version,
                            u.account_status,
                            u.must_change_password,
                            u.created_at,
                            u.updated_at,
                            w.id AS wallet_id,
                            w.total_earnings,
                            w.total_withdrawn,
                            w.reserved_balance
                        FROM users u
                        JOIN wallets w
                          ON w.courier_id = u.id
                        WHERE u.id = ?
                        """.trimIndent()
                        ).use { statement ->

                            statement.setObject(1, courierId)

                            statement.executeQuery().use { result ->

                                assertTrue(result.next())

                                AccountState(
                                    accessCode =
                                        result.getString("access_code"),
                                    passwordHash =
                                        result.getString("password_hash"),
                                    authVersion =
                                        result.getLong("auth_version"),
                                    accountStatus =
                                        result.getString("account_status"),
                                    mustChangePassword =
                                        result.getBoolean("must_change_password"),
                                    walletId = result.getObject(
                                        "wallet_id",
                                        UUID::class.java
                                    ),
                                    totalEarnings =
                                        result.getLong("total_earnings"),
                                    totalWithdrawn =
                                        result.getLong("total_withdrawn"),
                                    reservedBalance =
                                        result.getLong("reserved_balance"),
                                    createdAt = result.getObject(
                                        "created_at",
                                        OffsetDateTime::class.java
                                    ),
                                    updatedAt = result.getObject(
                                        "updated_at",
                                        OffsetDateTime::class.java
                                    )
                                )
                            }
                        }
                    }
                }

                suspend fun reset(
                    password: String?,
                    targetId: String = courier.userId,
                    bearer: String? = managerToken
                ): HttpResponse {

                    return client.postJson(
                        "/manager/couriers/$targetId/reset-password",
                        ResetCourierPasswordRequest(password),
                        bearer
                    )
                }

                suspend fun verifyToken(
                    token: String,
                    expectedStatus: HttpStatusCode
                ) {

                    assertEquals(
                        expectedStatus,
                        client.getWithToken(
                            "/auth/me",
                            token
                        ).status
                    )
                }

                suspend fun rejectLogin(password: String) {

                    assertEquals(
                        HttpStatusCode.Unauthorized,
                        client.postJson(
                            "/auth/login",
                            LoginRequest(
                                courier.accessCode,
                                password
                            )
                        ).status
                    )
                }

                suspend fun verifyResetResponse(
                    response: HttpResponse
                ): ResetCourierPasswordResponse {

                    assertEquals(
                        HttpStatusCode.OK,
                        response.status
                    )

                    assertTrue(
                        response.headers["Cache-Control"]
                            .orEmpty()
                            .contains("no-store")
                    )

                    val credentials =
                        Json.decodeFromString<ResetCourierPasswordResponse>(
                            response.bodyAsText()
                        )

                    assertEquals(
                        courier.userId,
                        credentials.userId
                    )

                    assertTrue(
                        courier.accessCode == credentials.accessCode
                    )

                    assertTrue(credentials.mustChangePassword)

                    assertTrue(
                        credentials.temporaryPassword.length in 12..128
                    )

                    return credentials
                }

                // 1. Initial login and password change

                val temporaryAuth = login(
                    client,
                    courier.accessCode,
                    courier.temporaryPassword
                )

                assertEquals(
                    HttpStatusCode.OK,
                    client.postJson(
                        "/auth/change-password",
                        ChangePasswordRequest(
                            courier.temporaryPassword,
                            personalPassword
                        ),
                        temporaryAuth.accessToken
                    ).status
                )

                val activeAuth = login(
                    client,
                    courier.accessCode,
                    personalPassword
                )

                assertFalse(activeAuth.mustChangePassword)

                val before = state()

                // 2. Authorization protection

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    reset(
                        resetPassword,
                        bearer = null
                    ).status
                )

                assertEquals(
                    HttpStatusCode.Forbidden,
                    reset(
                        resetPassword,
                        bearer = activeAuth.accessToken
                    ).status
                )

                // 3. Invalid and missing IDs

                assertEquals(
                    HttpStatusCode.BadRequest,
                    reset(
                        resetPassword,
                        targetId = "invalid-id"
                    ).status
                )

                assertEquals(
                    HttpStatusCode.NotFound,
                    reset(
                        resetPassword,
                        targetId = UUID.randomUUID().toString()
                    ).status
                )

                // 4. Manager account protection

                assertEquals(
                    HttpStatusCode.NotFound,
                    reset(
                        resetPassword,
                        targetId = managerId
                    ).status
                )

                // 5. Invalid passwords

                for (invalidPassword in listOf(
                    "",
                    "a".repeat(11),
                    "a".repeat(129),
                    " ".repeat(12)
                )) {

                    assertEquals(
                        HttpStatusCode.BadRequest,
                        reset(invalidPassword).status
                    )
                }

                // 6. Same password protection

                assertEquals(
                    HttpStatusCode.BadRequest,
                    reset(personalPassword).status
                )

                val afterRejected = state()

                assertTrue(
                    before.passwordHash == afterRejected.passwordHash
                )

                assertEquals(
                    before.authVersion,
                    afterRejected.authVersion
                )

                assertEquals(
                    before.updatedAt,
                    afterRejected.updatedAt
                )

                verifyToken(
                    activeAuth.accessToken,
                    HttpStatusCode.OK
                )

                // 7. Manual password reset

                val manualReset = verifyResetResponse(
                    reset(resetPassword)
                )

                assertTrue(
                    resetPassword == manualReset.temporaryPassword
                )

                val afterManual = state()

                assertEquals(
                    before.authVersion + 1L,
                    afterManual.authVersion
                )

                assertTrue(afterManual.mustChangePassword)

                assertEquals(
                    "ACTIVE",
                    afterManual.accountStatus
                )

                // 8. Verify password hash

                assertTrue(
                    afterManual.passwordHash != resetPassword
                )

                assertTrue(
                    PasswordHasher.verify(
                        resetPassword,
                        afterManual.passwordHash
                    )
                )

                assertFalse(
                    PasswordHasher.verify(
                        personalPassword,
                        afterManual.passwordHash
                    )
                )

                // 9. Reject old passwords and tokens

                rejectLogin(personalPassword)
                rejectLogin(courier.temporaryPassword)

                verifyToken(
                    activeAuth.accessToken,
                    HttpStatusCode.Unauthorized
                )

                verifyToken(
                    temporaryAuth.accessToken,
                    HttpStatusCode.Unauthorized
                )

                // 10. Login using reset password

                val resetAuth = login(
                    client,
                    courier.accessCode,
                    resetPassword
                )

                assertTrue(resetAuth.mustChangePassword)

                verifyToken(
                    resetAuth.accessToken,
                    HttpStatusCode.OK
                )

                // 11. Automatic password reset

                val automaticReset = verifyResetResponse(
                    reset(null)
                )

                assertTrue(
                    automaticReset.temporaryPassword != resetPassword
                )

                val afterAutomatic = state()

                assertEquals(
                    afterManual.authVersion + 1L,
                    afterAutomatic.authVersion
                )

                assertTrue(afterAutomatic.mustChangePassword)

                assertTrue(
                    PasswordHasher.verify(
                        automaticReset.temporaryPassword,
                        afterAutomatic.passwordHash
                    )
                )

                rejectLogin(resetPassword)

                verifyToken(
                    resetAuth.accessToken,
                    HttpStatusCode.Unauthorized
                )

                val automaticAuth = login(
                    client,
                    courier.accessCode,
                    automaticReset.temporaryPassword
                )

                assertTrue(automaticAuth.mustChangePassword)

                verifyToken(
                    automaticAuth.accessToken,
                    HttpStatusCode.OK
                )

                // 12. Suspend test account directly in SQL

                withDatabase(dbPassword) { connection ->

                    connection.prepareStatement(
                        """
                    UPDATE users
                    SET is_active = FALSE,
                        auth_version = auth_version + 1
                    WHERE id = ?
                    """.trimIndent()
                    ).use { statement ->

                        statement.setObject(1, courierId)

                        assertEquals(
                            1,
                            statement.executeUpdate()
                        )
                    }
                }

                val suspended = state()

                assertEquals(
                    "SUSPENDED",
                    suspended.accountStatus
                )

                // 13. Reset suspended courier password

                val suspendedPassword =
                    UUID.randomUUID().toString()

                verifyResetResponse(
                    reset(suspendedPassword)
                )

                val afterSuspendedReset = state()

                assertEquals(
                    "SUSPENDED",
                    afterSuspendedReset.accountStatus
                )

                assertEquals(
                    suspended.authVersion + 1L,
                    afterSuspendedReset.authVersion
                )

                assertTrue(
                    afterSuspendedReset.mustChangePassword
                )

                assertTrue(
                    PasswordHasher.verify(
                        suspendedPassword,
                        afterSuspendedReset.passwordHash
                    )
                )

                // Password is valid, but account remains blocked

                rejectLogin(suspendedPassword)

                verifyToken(
                    automaticAuth.accessToken,
                    HttpStatusCode.Unauthorized
                )

                // 14. Archive test account directly in SQL

                withDatabase(dbPassword) { connection ->

                    connection.prepareStatement(
                        """
                    UPDATE users
                    SET is_active = FALSE,
                        archived_at = NOW(),
                        auth_version = auth_version + 1
                    WHERE id = ?
                    """.trimIndent()
                    ).use { statement ->

                        statement.setObject(1, courierId)

                        assertEquals(
                            1,
                            statement.executeUpdate()
                        )
                    }
                }

                val archived = state()

                assertEquals(
                    "ARCHIVED",
                    archived.accountStatus
                )

                // 15. Reject archived courier reset

                assertEquals(
                    HttpStatusCode.Conflict,
                    reset(UUID.randomUUID().toString()).status
                )

                assertEquals(
                    HttpStatusCode.Conflict,
                    reset(null).status
                )

                val finalState = state()

                assertTrue(
                    archived.passwordHash == finalState.passwordHash
                )

                assertEquals(
                    archived.authVersion,
                    finalState.authVersion
                )

                assertEquals(
                    archived.updatedAt,
                    finalState.updatedAt
                )

                // 16. Account and wallet preservation

                assertTrue(
                    before.accessCode == finalState.accessCode
                )

                assertEquals(
                    before.walletId,
                    finalState.walletId
                )

                assertEquals(
                    before.createdAt,
                    finalState.createdAt
                )

                assertEquals(
                    before.totalEarnings,
                    finalState.totalEarnings
                )

                assertEquals(
                    before.totalWithdrawn,
                    finalState.totalWithdrawn
                )

                assertEquals(
                    before.reservedBalance,
                    finalState.reservedBalance
                )

                // 17. Safe courier details response

                verifyCourierDetails(
                    client,
                    managerToken,
                    courier.userId,
                    dbPassword
                )

                // 18. Manager session remains unaffected

                verifyToken(
                    managerToken,
                    HttpStatusCode.OK
                )

            } finally {

                withDatabase(dbPassword) {

                    cleanupTestData(it, marker)
                }
            }
        }
    }

    @Test
    fun testCourierLifecycleAndOrderSnapshots() {
        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("BOOTSTRAP_MANAGER") == "false")
        val dbPassword = System.getenv("DB_PASSWORD") ?: error("DB_PASSWORD is missing")
        val marker = "Test-" + UUID.randomUUID()
        val managerCode = "test-" + UUID.randomUUID()
        val managerPassword = UUID.randomUUID().toString()
        val password = UUID.randomUUID().toString()
        val orderId = UUID.randomUUID()
        val withdrawalId = UUID.randomUUID()
        val raceOrderId = UUID.randomUUID()
        testApplication {
            environment { config = ApplicationConfig("application.conf") }
            startApplication()
            try {
                val managerId = withDatabase(dbPassword) { createManager(it, marker, managerCode, managerPassword) }
                val token = login(client, managerCode, managerPassword).accessToken
                val courier = createCourier(client, token, marker, "Original")
                val id = UUID.fromString(courier.userId)
                val temporary = login(client, courier.accessCode, courier.temporaryPassword)
                assertEquals(HttpStatusCode.OK, client.postJson("/auth/change-password",
                    ChangePasswordRequest(courier.temporaryPassword, password), temporary.accessToken).status)
                var courierToken = login(client, courier.accessCode, password).accessToken
                suspend fun lifecycle(action: String, reason: String? = "Integration test", bearer: String? = token,
                                      target: String = courier.userId): HttpResponse = client.postJson(
                    "/manager/couriers/$target/$action", CourierLifecycleRequest(reason), bearer)
                suspend fun detail(): CourierResponse {
                    val response = client.getWithToken("/manager/couriers/${courier.userId}", token)
                    assertEquals(HttpStatusCode.OK, response.status)
                    return Json.decodeFromString(response.bodyAsText())
                }
                suspend fun action(action: String, bearer: String = courierToken): HttpResponse = client.patch("/courier/orders/$orderId/$action") {
                    bearerAuth(bearer)
                }
                suspend fun managerOrder(): com.orderflow.orders.OrderResponse {
                    val response = client.getWithToken("/manager/orders/$orderId", token)
                    assertEquals(HttpStatusCode.OK, response.status)
                    return Json.decodeFromString(response.bodyAsText())
                }
                fun execute(sql: String, vararg args: Any) = withDatabase(dbPassword) { c ->
                    c.prepareStatement(sql).use { s -> args.forEachIndexed { i, value -> s.setObject(i + 1, value) }; s.executeUpdate() }
                }
                fun version(): Long = withDatabase(dbPassword) { c ->
                    c.prepareStatement("SELECT auth_version FROM users WHERE id = ?").use { s ->
                        s.setObject(1, id); s.executeQuery().use { r -> assertTrue(r.next()); r.getLong(1) }
                    }
                }
                val initial = detail()
                assertEquals("ACTIVE", initial.accountStatus)
                assertNotNull(initial.lastLoginAt)
                assertNull(initial.archivedAt)
                val v = version()
                assertEquals(HttpStatusCode.Unauthorized, lifecycle("suspend", bearer = null).status)
                assertEquals(HttpStatusCode.Forbidden, lifecycle("suspend", bearer = courierToken).status)
                assertEquals(HttpStatusCode.NotFound, lifecycle("suspend", target = managerId).status)
                assertEquals(HttpStatusCode.BadRequest, lifecycle("suspend", reason = null).status)
                assertEquals(v, version())
                assertEquals(HttpStatusCode.OK, lifecycle("suspend").status)
                assertEquals("SUSPENDED", detail().accountStatus)
                assertEquals(v + 1, version())
                val repeated = lifecycle("suspend")
                assertEquals(HttpStatusCode.OK, repeated.status)
                assertFalse(Json.decodeFromString<CourierLifecycleResponse>(repeated.bodyAsText()).changed)
                assertEquals(v + 1, version())
                assertEquals(HttpStatusCode.Unauthorized, client.getWithToken("/auth/me", courierToken).status)
                assertEquals(HttpStatusCode.Unauthorized, client.postJson("/auth/login", LoginRequest(courier.accessCode, password)).status)
                assertEquals(initial.lastLoginAt, detail().lastLoginAt)
                assertEquals(HttpStatusCode.OK, lifecycle("unsuspend", reason = null).status)
                assertEquals(v + 2, version())
                assertEquals(HttpStatusCode.Unauthorized, client.getWithToken("/auth/me", courierToken).status)
                courierToken = login(client, courier.accessCode, password).accessToken

                // Real order actions; SQL fixture is isolated from production and has zero reward.
                assertEquals(1, execute("""
                    INSERT INTO orders(id, order_number, customer_name, customer_phone, delivery_address, courier_reward, manager_id)
                    VALUES (?, ?, 'Test customer', '000', 'Test address', 0, ?)
                """.trimIndent(), orderId, "test-$orderId", UUID.fromString(managerId)))
                assertEquals(HttpStatusCode.OK, action("accept").status)
                assertEquals(marker, managerOrder().courierFirstName)
                assertEquals("Original", managerOrder().courierLastName)
                assertEquals(HttpStatusCode.Conflict, lifecycle("archive").status)
                val edited = client.patch("/manager/couriers/${courier.userId}") {
                    bearerAuth(token); contentType(ContentType.Application.Json)
                    setBody(Json.encodeToString(EditCourierRequest(marker, "Renamed", "000", courier.accessCode)))
                }
                assertEquals(HttpStatusCode.OK, edited.status)
                assertEquals("Original", managerOrder().courierLastName)
                assertEquals(HttpStatusCode.OK, action("release").status)
                assertNull(managerOrder().courierFirstName)
                assertNull(managerOrder().courierLastName)
                assertEquals(HttpStatusCode.OK, action("accept").status)
                assertEquals("Renamed", managerOrder().courierLastName)
                val myOrder = client.getWithToken("/courier/orders/$orderId", courierToken)
                assertEquals(HttpStatusCode.OK, myOrder.status)
                assertEquals("Renamed", Json.decodeFromString<com.orderflow.orders.OrderResponse>(myOrder.bodyAsText()).courierLastName)
                assertEquals(HttpStatusCode.OK, action("start").status)
                assertEquals(HttpStatusCode.Conflict, lifecycle("archive").status)
                assertEquals(HttpStatusCode.OK, action("complete").status)
                assertEquals("DELIVERED", managerOrder().status)

                // Independently check financial blockers.
                assertEquals(1, execute("UPDATE wallets SET total_earnings = 100 WHERE courier_id = ?", id))
                assertEquals(HttpStatusCode.Conflict, lifecycle("archive").status)
                assertEquals(1, execute("UPDATE wallets SET total_earnings = 0 WHERE courier_id = ?", id))
                assertEquals(1, execute("""
                    INSERT INTO withdrawal_requests(id, courier_id, wallet_id, amount, method, status)
                    SELECT ?, courier_id, id, 1, 'CASH', 'PENDING' FROM wallets WHERE courier_id = ?
                """.trimIndent(), withdrawalId, id))
                assertEquals(HttpStatusCode.Conflict, lifecycle("archive").status)
                assertEquals(1, execute("UPDATE withdrawal_requests SET status = 'CANCELLED' WHERE id = ?", withdrawalId))

                val beforeArchive = version()
                assertEquals(HttpStatusCode.OK, lifecycle("archive").status)
                val archived = detail()
                assertEquals("ARCHIVED", archived.accountStatus)
                assertNotNull(archived.archivedAt)
                assertEquals(beforeArchive + 1, version())
                assertEquals(HttpStatusCode.Unauthorized, client.getWithToken("/auth/me", courierToken).status)
                assertEquals(HttpStatusCode.Conflict, lifecycle("unsuspend").status)
                assertEquals(HttpStatusCode.OK, lifecycle("restore", reason = null).status)
                val restored = detail()
                assertEquals("ACTIVE", restored.accountStatus)
                assertNull(restored.archivedAt)
                assertEquals(initial.id, restored.id)
                assertEquals(initial.createdAt, restored.createdAt)
                assertEquals(initial.accessCode, restored.accessCode)
                assertEquals(beforeArchive + 2, version())
                assertEquals(HttpStatusCode.Unauthorized, client.getWithToken("/auth/me", courierToken).status)
                courierToken = login(client, courier.accessCode, password).accessToken
                assertEquals(HttpStatusCode.OK, client.getWithToken("/auth/me", courierToken).status)
                assertEquals("Renamed", managerOrder().courierLastName)
                withDatabase(dbPassword) { verifyWallet(it, courier.userId) }
                val history = client.getWithToken("/manager/couriers/${courier.userId}/activity", token)
                assertEquals(HttpStatusCode.OK, history.status)
                val events = Json.decodeFromString<List<CourierActivityResponse>>(history.bodyAsText())
                assertEquals(setOf("CREATED", "EDITED", "SUSPENDED", "UNSUSPENDED", "ARCHIVED", "RESTORED"), events.map { it.action }.toSet())
                assertEquals(6, events.size)
                assertTrue(events.all { it.managerId == managerId })
                assertTrue(events.any { it.action == "EDITED" && it.details == "lastName" })
                assertTrue(events.any { it.action == "ARCHIVED" && it.reason == "Integration test" })
                assertEquals(HttpStatusCode.Forbidden, client.getWithToken("/manager/couriers/${courier.userId}/activity", courierToken).status)
                assertEquals(HttpStatusCode.OK, client.getWithToken("/auth/me", token).status)

                // Accept vs. archive must serialize on the same user row.
                assertEquals(1, execute("""
                    INSERT INTO orders(id, order_number, customer_name, customer_phone, delivery_address, courier_reward, manager_id)
                    VALUES (?, ?, 'Test customer', '000', 'Test address', 0, ?)
                """.trimIndent(), raceOrderId, "test-$raceOrderId", UUID.fromString(managerId)))
                val (acceptStatus, archiveStatus) = coroutineScope {
                    val accept = async { client.patch("/courier/orders/$raceOrderId/accept") { bearerAuth(courierToken) }.status }
                    val archive = async { lifecycle("archive").status }
                    accept.await() to archive.await()
                }
                if (acceptStatus == HttpStatusCode.OK) {
                    assertEquals(HttpStatusCode.Conflict, archiveStatus)
                    assertEquals("ACTIVE", detail().accountStatus)
                } else {
                    assertTrue(acceptStatus in setOf(HttpStatusCode.Unauthorized, HttpStatusCode.Conflict))
                    assertEquals(HttpStatusCode.OK, archiveStatus)
                    assertEquals("ARCHIVED", detail().accountStatus)
                }
            } finally {
                withDatabase(dbPassword) { c ->
                    for ((sql, id) in listOf(
                        "DELETE FROM notifications WHERE order_id = ?" to raceOrderId,
                        "DELETE FROM orders WHERE id = ?" to raceOrderId,
                        "DELETE FROM notifications WHERE order_id = ?" to orderId,
                        "DELETE FROM orders WHERE id = ?" to orderId,
                        "DELETE FROM withdrawal_requests WHERE id = ?" to withdrawalId
                    )) { c.prepareStatement(sql).use { s -> s.setObject(1, id); s.executeUpdate() } }
                    cleanupTestData(c, marker)
                }
            }
        }
    }

    @Test
    fun testCourierPhotoAndActivity() {
        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("BOOTSTRAP_MANAGER") == "false")
        val dbPassword = System.getenv("DB_PASSWORD") ?: error("DB_PASSWORD is missing")
        val marker = "Test-" + UUID.randomUUID()
        val managerCode = "test-" + UUID.randomUUID()
        val managerPassword = UUID.randomUUID().toString()
        testApplication {
            environment { config = ApplicationConfig("application.conf") }
            startApplication()
            try {
                val managerId = withDatabase(dbPassword) { createManager(it, marker, managerCode, managerPassword) }
                val token = login(client, managerCode, managerPassword).accessToken
                val courier = createCourier(client, token, marker, "Photo")
                val other = createCourier(client, token, marker, "Other")
                suspend fun activate(c: CreateCourierResponse): String {
                    val temp = login(client, c.accessCode, c.temporaryPassword)
                    val password = UUID.randomUUID().toString()
                    assertEquals(HttpStatusCode.OK, client.postJson("/auth/change-password", ChangePasswordRequest(c.temporaryPassword, password), temp.accessToken).status)
                    return login(client, c.accessCode, password).accessToken
                }
                val courierToken = activate(courier)
                val otherToken = activate(other)
                val image = java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_RGB)
                val output = java.io.ByteArrayOutputStream()
                assertTrue(javax.imageio.ImageIO.write(image, "png", output))
                val png = output.toByteArray()
                val path = "/manager/couriers/${courier.userId}/photo"
                val readPath = "/couriers/${courier.userId}/photo"
                suspend fun upload(bytes: ByteArray, mime: ContentType = ContentType.Image.PNG, bearer: String? = token): HttpResponse =
                    client.put(path) { if (bearer != null) bearerAuth(bearer); contentType(mime); setBody(bytes) }
                assertEquals(HttpStatusCode.Unauthorized, upload(png, bearer = null).status)
                assertEquals(HttpStatusCode.Forbidden, upload(png, bearer = courierToken).status)
                assertEquals(HttpStatusCode.UnsupportedMediaType, upload(png, ContentType.Text.Plain).status)
                assertEquals(HttpStatusCode.BadRequest, upload(byteArrayOf(1, 2, 3)).status)
                assertEquals(HttpStatusCode.BadRequest, upload(png, ContentType.Image.JPEG).status)
                assertEquals(HttpStatusCode.PayloadTooLarge, upload(ByteArray(2 * 1024 * 1024 + 1)).status)
                assertEquals(HttpStatusCode.OK, upload(png).status)
                val photo = client.getWithToken(readPath, token)
                assertEquals(HttpStatusCode.OK, photo.status)
                assertTrue(photo.headers["Cache-Control"].orEmpty().contains("no-store"))
                assertEquals(ContentType.Image.PNG, photo.contentType()?.withoutParameters())
                val decoded = javax.imageio.ImageIO.read(java.io.ByteArrayInputStream(photo.body<ByteArray>()))
                assertEquals(4, decoded.width)
                assertEquals(4, decoded.height)
                assertEquals(HttpStatusCode.OK, client.getWithToken(readPath, courierToken).status)
                assertEquals(HttpStatusCode.Forbidden, client.getWithToken(readPath, otherToken).status)
                assertEquals(HttpStatusCode.Unauthorized, client.get(readPath).status)
                val detail = Json.decodeFromString<CourierResponse>(client.getWithToken("/manager/couriers/${courier.userId}", token).bodyAsText())
                assertEquals(readPath, detail.profileImageUrl)
                assertNotNull(detail.lastLoginAt)
                val reset = client.postJson("/manager/couriers/${courier.userId}/reset-password", ResetCourierPasswordRequest(reason = "Test reset"), token)
                assertEquals(HttpStatusCode.OK, reset.status)
                val resetResult = Json.decodeFromString<ResetCourierPasswordResponse>(reset.bodyAsText())
                assertEquals(HttpStatusCode.OK, client.postJson("/manager/couriers/${courier.userId}/archive", CourierLifecycleRequest("Test archive"), token).status)
                assertEquals(HttpStatusCode.Conflict, upload(png).status)
                assertEquals(HttpStatusCode.OK, client.getWithToken(readPath, token).status)
                assertEquals(HttpStatusCode.OK, client.postJson("/manager/couriers/${courier.userId}/restore", CourierLifecycleRequest(), token).status)
                assertEquals(HttpStatusCode.OK, client.delete(path) { bearerAuth(token) }.status)
                assertEquals(HttpStatusCode.NotFound, client.getWithToken(readPath, token).status)
                val history = client.getWithToken("/manager/couriers/${courier.userId}/activity", token)
                assertEquals(HttpStatusCode.OK, history.status)
                val json = history.bodyAsText()
                val events = Json.decodeFromString<List<CourierActivityResponse>>(json)
                assertEquals(setOf("CREATED", "PHOTO_UPDATED", "PASSWORD_RESET", "ARCHIVED", "RESTORED", "PHOTO_REMOVED"), events.map { it.action }.toSet())
                assertEquals(6, events.size)
                assertTrue(events.all { it.managerId == managerId })
                assertFalse(json.contains(resetResult.temporaryPassword))
                assertFalse(json.contains(courier.temporaryPassword))
                val paginated = client.getWithToken("/manager/couriers/${courier.userId}/activity?limit=1&offset=1", token)
                assertEquals(HttpStatusCode.OK, paginated.status)
                assertEquals(1, Json.decodeFromString<List<CourierActivityResponse>>(paginated.bodyAsText()).size)
            } finally {
                withDatabase(dbPassword) { cleanupTestData(it, marker) }
            }
        }
    }

    private fun createManager(
        connection: Connection,
        marker: String,
        accessCode: String,
        password: String
    ): String {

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
            VALUES (?, 'Manager', '000', ?, ?,
                    'MANAGER', FALSE)
            RETURNING id
        """.trimIndent()

        return connection.prepareStatement(sql).use {

            it.setString(1, marker)
            it.setString(2, accessCode)
            it.setString(3, PasswordHasher.hash(password))

            it.executeQuery().use { result ->

                assertTrue(result.next())

                result.getObject(
                    "id",
                    UUID::class.java
                ).toString()
            }
        }
    }

    private suspend fun login(
        client: HttpClient,
        accessCode: String,
        password: String
    ): LoginResponse {

        val response = client.postJson(
            "/auth/login",
            LoginRequest(accessCode, password)
        )

        assertEquals(HttpStatusCode.OK, response.status)

        return Json.decodeFromString<LoginResponse>(
            response.bodyAsText()
        )
    }

    private suspend fun createCourier(
        client: HttpClient,
        token: String,
        firstName: String,
        lastName: String
    ): CreateCourierResponse {

        val response = client.postJson(
            "/manager/couriers",
            CreateCourierRequest(
                firstName = firstName,
                lastName = lastName,
                phoneNumber = "000"
            ),
            token
        )

        assertEquals(
            HttpStatusCode.Created,
            response.status
        )

        val courier =
            Json.decodeFromString<CreateCourierResponse>(
                response.bodyAsText()
            )

        assertEquals(firstName, courier.firstName)
        assertEquals(lastName, courier.lastName)
        assertEquals("COURIER", courier.role)
        assertTrue(courier.accessCode.isNotBlank())
        assertTrue(courier.temporaryPassword.isNotBlank())
        assertTrue(courier.mustChangePassword)

        return courier
    }

    private suspend fun verifyCourierList(
        client: HttpClient,
        token: String,
        managerId: String,
        alphaId: String,
        zuluId: String,
        dbPassword: String
    ) {

        val response = client.getWithToken(
            "/manager/couriers",
            token
        )

        assertEquals(HttpStatusCode.OK, response.status)

        assertTrue(
            response.headers["Cache-Control"]
                .orEmpty()
                .contains("no-store")
        )

        val couriers = Json.parseToJsonElement(
            response.bodyAsText()
        ).jsonArray.map { it.jsonObject }

        assertTrue(
            couriers.all {
                it["role"] == JsonPrimitive("COURIER")
            }
        )

        couriers.forEach {
            verifySafeResponse(it)
        }

        val ids = couriers.map {
            it.getValue("id").jsonPrimitive.content
        }

        assertFalse(managerId in ids)

        assertEquals(1, ids.count { it == alphaId })
        assertEquals(1, ids.count { it == zuluId })

        assertTrue(
            ids.indexOf(alphaId) < ids.indexOf(zuluId)
        )

        val alpha = couriers.single {
            it["id"] == JsonPrimitive(alphaId)
        }

        val zulu = couriers.single {
            it["id"] == JsonPrimitive(zuluId)
        }

        assertEquals(
            JsonPrimitive(true),
            alpha["isActive"]
        )

        assertEquals(
            JsonPrimitive(false),
            zulu["isActive"]
        )

        withDatabase(dbPassword) { connection ->

            verifyAgainstDatabase(connection, alpha)
            verifyAgainstDatabase(connection, zulu)
        }
    }

    private suspend fun verifyCourierDetails(
        client: HttpClient,
        token: String,
        courierId: String,
        dbPassword: String
    ) {

        val response = client.getWithToken(
            "/manager/couriers/$courierId",
            token
        )

        assertEquals(HttpStatusCode.OK, response.status)

        assertTrue(
            response.headers["Cache-Control"]
                .orEmpty()
                .contains("no-store")
        )

        val courier = Json.parseToJsonElement(
            response.bodyAsText()
        ).jsonObject

        assertEquals(
            JsonPrimitive(courierId),
            courier["id"]
        )

        verifySafeResponse(courier)

        withDatabase(dbPassword) {

            verifyAgainstDatabase(it, courier)
        }
    }

    private fun verifySafeResponse(
        courier: JsonObject
    ) {

        val requiredFields = setOf(
            "id",
            "firstName",
            "lastName",
            "phoneNumber",
            "accessCode",
            "role",
            "isActive",
            "mustChangePassword",
            "accountStatus",
            "createdAt"
        )

        val allowedFields =
            requiredFields + setOf("profileImageUrl", "lastLoginAt", "archivedAt")

        assertTrue(
            courier.keys.containsAll(requiredFields)
        )

        assertTrue(
            courier.keys.all { it in allowedFields }
        )

        assertFalse("passwordHash" in courier)
        assertFalse("temporaryPassword" in courier)
        assertFalse("password_hash" in courier)
        assertFalse("password" in courier)
    }

    private fun verifyAgainstDatabase(
        connection: Connection,
        courier: JsonObject
    ) {

        val courierId = UUID.fromString(
            courier.getValue("id").jsonPrimitive.content
        )

        val sql = """
            SELECT
                id,
                first_name,
                last_name,
                phone_number,
                access_code,
                role,
                is_active,
                must_change_password,
                profile_image_url, account_status, created_at, last_login_at, archived_at
            FROM users
            WHERE id = ?
              AND role = 'COURIER'
        """.trimIndent()

        connection.prepareStatement(sql).use {

            it.setObject(1, courierId)

            it.executeQuery().use { result ->

                assertTrue(result.next())

                assertEquals(
                    JsonPrimitive(result.getString("first_name")),
                    courier["firstName"]
                )

                assertEquals(
                    JsonPrimitive(result.getString("last_name")),
                    courier["lastName"]
                )

                assertEquals(
                    JsonPrimitive(result.getString("phone_number")),
                    courier["phoneNumber"]
                )

                assertEquals(
                    JsonPrimitive(result.getString("access_code")),
                    courier["accessCode"]
                )

                assertEquals(
                    JsonPrimitive(result.getString("role")),
                    courier["role"]
                )

                assertEquals(
                    JsonPrimitive(result.getBoolean("is_active")),
                    courier["isActive"]
                )

                assertEquals(
                    JsonPrimitive(
                        result.getBoolean("must_change_password")
                    ),
                    courier["mustChangePassword"]
                )

                assertEquals(JsonPrimitive(result.getString("account_status")), courier["accountStatus"])
                for ((column, key) in listOf("created_at" to "createdAt", "last_login_at" to "lastLoginAt", "archived_at" to "archivedAt")) {
                    val value = result.getObject(column, OffsetDateTime::class.java)?.toString()
                    assertEquals(value?.let { JsonPrimitive(it) } ?: JsonNull, courier[key] ?: JsonNull)
                }
                val expectedImage =
                    result.getString("profile_image_url")
                        ?.let { JsonPrimitive(it) }
                        ?: JsonNull

                assertEquals(
                    expectedImage,
                    courier["profileImageUrl"] ?: JsonNull
                )
            }
        }
    }

    private fun verifyWallet(
        connection: Connection,
        courierId: String
    ) {

        val sql = """
            SELECT COUNT(*)
            FROM wallets
            WHERE courier_id = ?
        """.trimIndent()

        connection.prepareStatement(sql).use {

            it.setObject(
                1,
                UUID.fromString(courierId)
            )

            it.executeQuery().use { result ->

                assertTrue(result.next())

                assertEquals(1, result.getInt(1))
            }
        }
    }

    private fun cleanupTestData(
        connection: Connection,
        marker: String
    ) {

        connection.prepareStatement(
            """
            DELETE FROM wallets
            WHERE courier_id IN (
                SELECT id
                FROM users
                WHERE first_name = ?
            )
            """.trimIndent()
        ).use {

            it.setString(1, marker)
            it.executeUpdate()
        }

        connection.prepareStatement(
            """
            DELETE FROM users
            WHERE first_name = ?
            """.trimIndent()
        ).use {

            it.setString(1, marker)
            it.executeUpdate()
        }
    }

    private fun <T> withDatabase(
        password: String,
        block: (Connection) -> T
    ): T {

        return DriverManager.getConnection(
            dbUrl,
            dbUser,
            password
        ).use { connection ->

            connection.createStatement().use { statement ->

                statement.executeQuery(
                    "SELECT current_database()"
                ).use { result ->

                    check(result.next())

                    check(
                        result.getString(1) == "orderflow_test"
                    )
                }
            }

            block(connection)
        }
    }

    private suspend inline fun <reified T> HttpClient.postJson(
        path: String,
        payload: T,
        token: String? = null
    ): HttpResponse = post(path) {

        contentType(ContentType.Application.Json)

        if (token != null) {
            bearerAuth(token)
        }

        setBody(Json.encodeToString(payload))
    }

    private suspend fun HttpClient.getWithToken(
        path: String,
        token: String
    ): HttpResponse = get(path) {

        bearerAuth(token)
    }
}