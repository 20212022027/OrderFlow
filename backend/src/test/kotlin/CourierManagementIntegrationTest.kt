package com.orderflow

import com.orderflow.auth.ChangePasswordRequest
import com.orderflow.auth.LoginRequest
import com.orderflow.auth.LoginResponse
import com.orderflow.auth.PasswordHasher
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
                            rejectedInput.copy(phoneNumber = invalidPhone),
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
            "mustChangePassword"
        )

        val allowedFields =
            requiredFields + "profileImageUrl"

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
                profile_image_url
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