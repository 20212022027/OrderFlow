package com.orderflow

import com.orderflow.auth.ChangePasswordRequest
import com.orderflow.auth.LoginRequest
import com.orderflow.auth.LoginResponse
import com.orderflow.auth.PasswordHasher
import com.orderflow.auth.ProfileResponse
import com.orderflow.users.CreateCourierRequest
import com.orderflow.users.CreateCourierResponse
import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.delete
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
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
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

                assertEquals(HttpStatusCode.Forbidden, client.getWithToken("/auth/profile", oldToken).status)
                assertEquals(HttpStatusCode.Forbidden, client.postJson("/auth/profile/change-password",
                    ChangePasswordRequest(courier.temporaryPassword, newPassword), oldToken).status)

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

                // Profile access is tied to the authenticated user, with no secret fields.
                assertEquals(HttpStatusCode.Unauthorized, client.get("/auth/profile").status)
                assertEquals(HttpStatusCode.Unauthorized, client.get("/auth/profile/photo").status)
                val managerProfileResponse = client.getWithToken("/auth/profile", managerToken)
                assertEquals(HttpStatusCode.OK, managerProfileResponse.status)
                val managerProfileBody = managerProfileResponse.bodyAsText()
                assertFalse(managerProfileBody.contains("password", ignoreCase = true))
                val managerProfile = Json.decodeFromString<ProfileResponse>(managerProfileBody)
                assertEquals(manager.userId, managerProfile.userId)
                assertEquals("MANAGER", managerProfile.role)
                assertEquals(managerCode, managerProfile.accessCode)
                assertEquals(marker, managerProfile.firstName)
                assertTrue(managerProfile.lastLoginAt != null)
                assertFalse(managerProfile.hasPhoto)
                val courierProfile = Json.decodeFromString<ProfileResponse>(client.getWithToken("/auth/profile", newAuth.accessToken).bodyAsText())
                assertEquals(courier.userId, courierProfile.userId)
                assertEquals("COURIER", courierProfile.role)
                assertEquals(courier.accessCode, courierProfile.accessCode)
                assertFalse(courierProfile.hasPhoto)

                // Manager photo is bounded and belongs only to this account.
                val png = ByteArrayOutputStream().use { out ->
                    assertTrue(ImageIO.write(BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", out))
                    out.toByteArray()
                }
                assertEquals(HttpStatusCode.NotFound, client.getWithToken("/auth/profile/photo", managerToken).status)
                assertEquals(HttpStatusCode.UnsupportedMediaType, client.put("/auth/profile/photo") {
                    bearerAuth(managerToken); contentType(ContentType.Text.Plain); setBody("invalid")
                }.status)
                assertEquals(HttpStatusCode.BadRequest, client.put("/auth/profile/photo") {
                    bearerAuth(managerToken); contentType(ContentType.Image.PNG); setBody(byteArrayOf(1, 2, 3))
                }.status)
                assertEquals(HttpStatusCode.Forbidden, client.put("/auth/profile/photo") {
                    bearerAuth(newAuth.accessToken); contentType(ContentType.Image.PNG); setBody(png)
                }.status)
                assertEquals(HttpStatusCode.OK, client.put("/auth/profile/photo") {
                    bearerAuth(managerToken); contentType(ContentType.Image.PNG); setBody(png)
                }.status)
                assertTrue(Json.decodeFromString<ProfileResponse>(client.getWithToken("/auth/profile", managerToken).bodyAsText()).hasPhoto)
                assertEquals(HttpStatusCode.OK, client.getWithToken("/auth/profile/photo", managerToken).status)
                assertEquals(HttpStatusCode.NotFound, client.getWithToken("/auth/profile/photo", newAuth.accessToken).status)
                assertEquals(HttpStatusCode.OK, client.put("/manager/couriers/${courier.userId}/photo") {
                    bearerAuth(managerToken); contentType(ContentType.Image.PNG); setBody(png)
                }.status)
                assertTrue(Json.decodeFromString<ProfileResponse>(client.getWithToken("/auth/profile", newAuth.accessToken).bodyAsText()).hasPhoto)
                assertEquals(HttpStatusCode.OK, client.getWithToken("/auth/profile/photo", newAuth.accessToken).status)
                assertEquals(HttpStatusCode.Forbidden, client.delete("/auth/profile/photo") { bearerAuth(newAuth.accessToken) }.status)
                assertEquals(HttpStatusCode.OK, client.delete("/auth/profile/photo") { bearerAuth(managerToken) }.status)
                assertFalse(Json.decodeFromString<ProfileResponse>(client.getWithToken("/auth/profile", managerToken).bodyAsText()).hasPhoto)
                assertEquals(HttpStatusCode.NotFound, client.getWithToken("/auth/profile/photo", managerToken).status)

                // Voluntary password changes preserve the forced-change flow and revoke previous JWTs.
                val personal = "PersonalTestPassword789!"
                assertEquals(HttpStatusCode.Forbidden, client.postJson("/auth/profile/change-password", ChangePasswordRequest("incorrect", personal), newAuth.accessToken).status)
                assertEquals(HttpStatusCode.BadRequest, client.postJson("/auth/profile/change-password", ChangePasswordRequest(newPassword, newPassword), newAuth.accessToken).status)
                assertEquals(HttpStatusCode.Forbidden, client.postJson("/auth/change-password", ChangePasswordRequest(newPassword, personal), newAuth.accessToken).status)
                assertEquals(HttpStatusCode.OK, client.postJson("/auth/profile/change-password", ChangePasswordRequest(newPassword, personal), newAuth.accessToken).status)
                assertEquals(HttpStatusCode.Unauthorized, client.getWithToken("/auth/profile", newAuth.accessToken).status)
                assertEquals(HttpStatusCode.Unauthorized, client.postJson("/auth/login", LoginRequest(courier.accessCode, newPassword)).status)
                val changed = client.postJson("/auth/login", LoginRequest(courier.accessCode, personal))
                assertEquals(HttpStatusCode.OK, changed.status)
                assertFalse(Json.decodeFromString<LoginResponse>(changed.bodyAsText()).mustChangePassword)
                assertEquals(HttpStatusCode.OK, client.getWithToken("/auth/profile", managerToken).status)
                val managerNewPassword = "ManagerPersonalTest456!"
                assertEquals(HttpStatusCode.OK, client.postJson("/auth/profile/change-password", ChangePasswordRequest(managerPassword, managerNewPassword), managerToken).status)
                assertEquals(HttpStatusCode.Unauthorized, client.getWithToken("/auth/profile", managerToken).status)
                assertEquals(HttpStatusCode.Unauthorized, client.postJson("/auth/login", LoginRequest(managerCode, managerPassword)).status)
                val managerChanged = client.postJson("/auth/login", LoginRequest(managerCode, managerNewPassword))
                assertEquals(HttpStatusCode.OK, managerChanged.status)
                assertFalse(Json.decodeFromString<LoginResponse>(managerChanged.bodyAsText()).mustChangePassword)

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
