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
import kotlinx.serialization.json.Json
import java.sql.DriverManager
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AuthIntegrationTest {

    @Test
    fun testAuthenticationWorkflow() {

        val dbUrl =
            "jdbc:postgresql://localhost:5432/orderflow_test"

        require(System.getenv("DB_URL") == dbUrl)
        require(System.getenv("DB_ENABLED") == "true")
        require(System.getenv("BOOTSTRAP_MANAGER") != "true")

        val dbUser = "orderflow_user"
        val dbPassword = System.getenv("DB_PASSWORD")
            ?: error("DB_PASSWORD is missing")

        val marker = "Test-" + UUID.randomUUID()
        val managerCode = "test-" + UUID.randomUUID()
        val managerPassword = "IntegrationTest123!"
        val newPassword = "NewTestPassword456!"

        testApplication {

            environment {
                config = ApplicationConfig("application.conf")
            }

            startApplication()

            try {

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
                        VALUES (?, 'Manager', '000', ?, ?,
                                'MANAGER', FALSE)
                    """.trimIndent()

                    connection.prepareStatement(sql).use {
                        it.setString(1, marker)
                        it.setString(2, managerCode)
                        it.setString(
                            3,
                            PasswordHasher.hash(managerPassword)
                        )
                        it.executeUpdate()
                    }
                }

                // 1. Manager login

                val login = client.postJson(
                    "/auth/login",
                    LoginRequest(managerCode, managerPassword)
                )

                assertEquals(HttpStatusCode.OK, login.status)

                val manager = Json.decodeFromString<LoginResponse>(
                    login.bodyAsText()
                )

                assertEquals("MANAGER", manager.role)

                val managerToken = manager.accessToken

                // 2. Wrong password

                val wrongLogin = client.postJson(
                    "/auth/login",
                    LoginRequest(managerCode, "WrongPassword")
                )

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    wrongLogin.status
                )

                // 3. Request without token

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.get("/auth/me").status
                )

                // 4. Manager access

                assertEquals(
                    HttpStatusCode.OK,
                    client.getWithToken(
                        "/manager/access", managerToken
                    ).status
                )

                // 5. Manager cannot access courier API

                assertEquals(
                    HttpStatusCode.Forbidden,
                    client.getWithToken(
                        "/courier/access", managerToken
                    ).status
                )

                // 6. Create courier

                val creation = client.postJson(
                    "/manager/couriers",
                    CreateCourierRequest(
                        marker,
                        "Courier",
                        "000"
                    ),
                    managerToken
                )

                assertEquals(
                    HttpStatusCode.Created,
                    creation.status
                )

                val courier =
                    Json.decodeFromString<CreateCourierResponse>(
                        creation.bodyAsText()
                    )

                assertEquals("COURIER", courier.role)
                assertTrue(courier.mustChangePassword)

                // 7. Courier login

                val courierLogin = client.postJson(
                    "/auth/login",
                    LoginRequest(
                        courier.accessCode,
                        courier.temporaryPassword
                    )
                )

                assertEquals(
                    HttpStatusCode.OK,
                    courierLogin.status
                )

                val courierAuth =
                    Json.decodeFromString<LoginResponse>(
                        courierLogin.bodyAsText()
                    )

                val oldToken = courierAuth.accessToken

                // 8. Access before password change

                assertEquals(
                    HttpStatusCode.Forbidden,
                    client.getWithToken(
                        "/courier/access", oldToken
                    ).status
                )

                // 9. Change temporary password

                val passwordChange = client.postJson(
                    "/auth/change-password",
                    ChangePasswordRequest(
                        courier.temporaryPassword,
                        newPassword
                    ),
                    oldToken
                )

                assertEquals(
                    HttpStatusCode.OK,
                    passwordChange.status
                )

                // 10. Old token is invalid

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.getWithToken(
                        "/auth/me", oldToken
                    ).status
                )

                // 11. Old password is invalid

                assertEquals(
                    HttpStatusCode.Unauthorized,
                    client.postJson(
                        "/auth/login",
                        LoginRequest(
                            courier.accessCode,
                            courier.temporaryPassword
                        )
                    ).status
                )

                // 12. Login with new password

                val newLogin = client.postJson(
                    "/auth/login",
                    LoginRequest(
                        courier.accessCode,
                        newPassword
                    )
                )

                assertEquals(HttpStatusCode.OK, newLogin.status)

                val newAuth =
                    Json.decodeFromString<LoginResponse>(
                        newLogin.bodyAsText()
                    )

                assertFalse(newAuth.mustChangePassword)

                // 13. Courier access

                assertEquals(
                    HttpStatusCode.OK,
                    client.getWithToken(
                        "/courier/access",
                        newAuth.accessToken
                    ).status
                )

                // 14. Courier cannot access manager API

                assertEquals(
                    HttpStatusCode.Forbidden,
                    client.getWithToken(
                        "/manager/access",
                        newAuth.accessToken
                    ).status
                )

            } finally {

                DriverManager.getConnection(
                    dbUrl, dbUser, dbPassword
                ).use { connection ->

                    connection.prepareStatement(
                        """
                        DELETE FROM wallets
                        WHERE courier_id IN (
                            SELECT id FROM users
                            WHERE first_name = ?
                        )
                        """.trimIndent()
                    ).use {
                        it.setString(1, marker)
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
