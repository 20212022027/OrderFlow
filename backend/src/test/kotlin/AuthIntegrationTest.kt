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

    @Test
    fun ownerManagesStaffAndSharesBusinessScope() {
        val url="jdbc:postgresql://localhost:5432/orderflow_test"
        require(System.getenv("DB_URL")==url && System.getenv("DB_ENABLED")=="true" && System.getenv("BOOTSTRAP_MANAGER")!="true")
        val password=System.getenv("DB_PASSWORD") ?: error("DB_PASSWORD missing")
        val marker="StaffTest-"+UUID.randomUUID()
        val ownerId=UUID.randomUUID(); val outsiderId=UUID.randomUUID(); val productId=UUID.randomUUID()
        val ownerCode="owner-"+UUID.randomUUID();val outsiderCode="outside-"+UUID.randomUUID()
        val secret="IntegrationOwner2026!"
        fun db()=DriverManager.getConnection(url,"orderflow_user",password).also{c->c.createStatement().use{q->q.executeQuery("SELECT current_database()").use{r->check(r.next()&&r.getString(1)=="orderflow_test")}}}
        testApplication {
            environment{config=ApplicationConfig("application.conf")};startApplication()
            try {
                db().use{c->
                    for((id,code) in listOf(ownerId to ownerCode,outsiderId to outsiderCode))c.prepareStatement("INSERT INTO users(id,first_name,last_name,phone_number,access_code,password_hash,role,must_change_password) VALUES(?,?,'Manager','000',?,?,'MANAGER',FALSE)").use{q->q.setObject(1,id);q.setString(2,marker);q.setString(3,code);q.setString(4,PasswordHasher.hash(secret));q.executeUpdate()}
                    c.prepareStatement("INSERT INTO products(id,name,article,category,price) VALUES(?,?,?,'Test',1000)").use{q->q.setObject(1,productId);q.setString(2,marker);q.setString(3,marker);q.executeUpdate()}
                }
                suspend fun login(code:String,pwd:String):LoginResponse {val r=client.postJson("/auth/login",LoginRequest(code,pwd));assertEquals(HttpStatusCode.OK,r.status);return Json.decodeFromString(r.bodyAsText())}
                val owner=login(ownerCode,secret);val outsider=login(outsiderCode,secret)
                val new=client.postJson("/manager/staff",com.orderflow.users.StaffInput(marker,"Staff","000"),owner.accessToken)
                assertEquals(HttpStatusCode.Created,new.status)
                val staff=Json.decodeFromString<com.orderflow.users.StaffResult>(new.bodyAsText())
                assertTrue(staff.account.displayId.matches(Regex("MGR-[0-9]{4,}")));assertFalse(staff.account.owner)
                val temporary=checkNotNull(staff.temporaryPassword)
                val initial=login(staff.account.accessCode,temporary);assertTrue(initial.mustChangePassword)
                assertEquals(HttpStatusCode.Forbidden,client.getWithToken("/manager/orders",initial.accessToken).status)
                val personal="StaffPersonal2026!"
                assertEquals(HttpStatusCode.OK,client.postJson("/auth/change-password",ChangePasswordRequest(temporary,personal),initial.accessToken).status)
                val active=login(staff.account.accessCode,personal);assertFalse(active.mustChangePassword)
                val staffList=Json.decodeFromString<com.orderflow.users.StaffList>(client.getWithToken("/manager/staff",active.accessToken).bodyAsText())
                assertFalse(staffList.canManage);assertTrue(staffList.accounts.isEmpty())
                assertEquals(HttpStatusCode.Forbidden,client.postJson("/manager/staff",com.orderflow.users.StaffInput(marker,"Forbidden","000"),active.accessToken).status)
                val customers=client.postJson("/manager/customers",com.orderflow.business.CustomerInput(marker,"000","Test address"),owner.accessToken)
                assertEquals(HttpStatusCode.Created,customers.status)
                val customer=Json.decodeFromString<com.orderflow.business.CustomerRecord>(customers.bodyAsText())
                val orderResponse=client.postJson("/manager/orders",com.orderflow.orders.CreateOrderRequest(marker,"000","Test address",listOf(com.orderflow.orders.CreateOrderItemRequest(productId.toString(),1)),100,customerId=customer.id),active.accessToken)
                assertEquals(HttpStatusCode.Created,orderResponse.status)
                val order=Json.decodeFromString<com.orderflow.orders.OrderResponse>(orderResponse.bodyAsText())
                assertEquals(ownerId.toString(),order.managerId);assertTrue(order.orderNumber.matches(Regex("ORD-[0-9]{6,}")))
                assertEquals(HttpStatusCode.OK,client.getWithToken("/manager/orders/${order.id}",owner.accessToken).status)
                assertEquals(HttpStatusCode.NotFound,client.getWithToken("/manager/orders/${order.id}",outsider.accessToken).status)
                val paymentResponse=client.postJson("/manager/orders/${order.id}/payments",com.orderflow.payments.CreatePaymentRequest(100,"CASH"),active.accessToken)
                assertEquals(HttpStatusCode.Created,paymentResponse.status)
                val payment=Json.decodeFromString<com.orderflow.payments.CreatePaymentResponse>(paymentResponse.bodyAsText()).payment
                assertEquals(staff.account.id,payment.receivedByUserId)
                val requested=com.orderflow.users.DisplayIdRequest(listOf(ownerId.toString(),staff.account.id,productId.toString(),customer.id,order.id,payment.id))
                val labels=Json.decodeFromString<com.orderflow.users.DisplayIdResponse>(client.postJson("/auth/display-ids",requested,active.accessToken).bodyAsText()).labels
                assertEquals(6,labels.size);assertEquals(order.orderNumber,labels[order.id]);assertTrue(labels.getValue(payment.id).startsWith("PAY-"))
                val foreign=Json.decodeFromString<com.orderflow.users.DisplayIdResponse>(client.postJson("/auth/display-ids",requested,outsider.accessToken).bodyAsText()).labels
                assertFalse(foreign.containsKey(order.id));assertFalse(foreign.containsKey(customer.id));assertFalse(foreign.containsKey(payment.id))
                val path="/manager/staff/${staff.account.id}/action"
                assertEquals(HttpStatusCode.NotFound,client.postJson(path,com.orderflow.users.StaffAction("SUSPEND"),outsider.accessToken).status)
                assertEquals(HttpStatusCode.NotFound,client.postJson("/manager/staff/$ownerId/action",com.orderflow.users.StaffAction("SUSPEND"),owner.accessToken).status)
                assertEquals(HttpStatusCode.OK,client.postJson(path,com.orderflow.users.StaffAction("SUSPEND"),owner.accessToken).status)
                assertEquals(HttpStatusCode.Unauthorized,client.getWithToken("/manager/orders",active.accessToken).status)
                assertEquals(HttpStatusCode.OK,client.postJson(path,com.orderflow.users.StaffAction("UNSUSPEND"),owner.accessToken).status)
                val activeAgain=login(staff.account.accessCode,personal)
                val reset=client.postJson(path,com.orderflow.users.StaffAction("RESET_PASSWORD"),owner.accessToken);assertEquals(HttpStatusCode.OK,reset.status)
                assertEquals(HttpStatusCode.Unauthorized,client.getWithToken("/auth/me",activeAgain.accessToken).status)
                val resetPassword=checkNotNull(Json.decodeFromString<com.orderflow.users.StaffResult>(reset.bodyAsText()).temporaryPassword)
                assertTrue(login(staff.account.accessCode,resetPassword).mustChangePassword)
                assertEquals(HttpStatusCode.OK,client.postJson(path,com.orderflow.users.StaffAction("ARCHIVE"),owner.accessToken).status)
                assertEquals(HttpStatusCode.Unauthorized,client.postJson("/auth/login",LoginRequest(staff.account.accessCode,resetPassword)).status)
                assertEquals(HttpStatusCode.OK,client.postJson(path,com.orderflow.users.StaffAction("RESTORE"),owner.accessToken).status)
                assertTrue(login(staff.account.accessCode,resetPassword).mustChangePassword)
            } finally {
                db().use{c->
                    for(sql in listOf("DELETE FROM notifications WHERE order_id IN(SELECT id FROM orders WHERE manager_id=?)","DELETE FROM payments WHERE order_id IN(SELECT id FROM orders WHERE manager_id=?)","DELETE FROM order_items WHERE order_id IN(SELECT id FROM orders WHERE manager_id=?)","DELETE FROM orders WHERE manager_id=?","DELETE FROM customers WHERE manager_id=?","DELETE FROM users WHERE business_owner_id=?","DELETE FROM users WHERE id=?"))c.prepareStatement(sql).use{q->q.setObject(1,ownerId);q.executeUpdate()}
                    c.prepareStatement("DELETE FROM users WHERE id=?").use{q->q.setObject(1,outsiderId);q.executeUpdate()}
                    c.prepareStatement("DELETE FROM products WHERE id=?").use{q->q.setObject(1,productId);q.executeUpdate()}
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
