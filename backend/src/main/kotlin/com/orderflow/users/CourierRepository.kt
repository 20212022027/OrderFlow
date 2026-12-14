package com.orderflow.users

import com.orderflow.auth.PasswordHasher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.sql.DataSource

class CreatedCourier(
    val id: UUID,
    val accessCode: String,
    val temporaryPassword: String
)

class CourierRepository(
    private val dataSource: DataSource
) {

    private val random = SecureRandom()

    private fun generateRandomValue(size: Int): String {

        val bytes = ByteArray(size)

        random.nextBytes(bytes)

        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(bytes)
    }

    suspend fun createCourier(
        firstName: String,
        lastName: String,
        phoneNumber: String,
        managerId: UUID,
        reason: String? = null,
        customAccessCode: String? = null,
        customPassword: String? = null
    ): CreatedCourier? {

        val accessCode =
            customAccessCode ?: generateRandomValue(9)

        val temporaryPassword =
            customPassword ?: generateRandomValue(18)

        require(
            CourierCredentialsPolicy.isValidAccessCode(accessCode)
        ) {
            "Invalid access code"
        }

        require(
            CourierCredentialsPolicy.isValidPassword(temporaryPassword)
        ) {
            "Invalid password"
        }

        val passwordHash = withContext(Dispatchers.Default) {

            PasswordHasher.hash(temporaryPassword)
        }

        return withContext(Dispatchers.IO) {

            dataSource.connection.use { connection ->

                connection.autoCommit = false

                try {

                    val sql = """
                        INSERT INTO users (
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
                            ?, ?, ?, ?, ?,
                            'COURIER', TRUE, TRUE
                        )
                        ON CONFLICT (access_code) DO NOTHING
                        RETURNING id
                    """.trimIndent()

                    val courierId = connection
                        .prepareStatement(sql)
                        .use { statement ->

                            statement.setString(1, firstName)
                            statement.setString(2, lastName)
                            statement.setString(3, phoneNumber)
                            statement.setString(4, accessCode)
                            statement.setString(5, passwordHash)

                            statement.executeQuery().use { result ->

                                if (result.next()) {

                                    result.getObject(
                                        "id",
                                        UUID::class.java
                                    )

                                } else {

                                    null
                                }
                            }
                        }

                    if (courierId == null) {

                        connection.rollback()

                        null

                    } else {

                        connection.prepareStatement(
                            """
                            INSERT INTO wallets (courier_id)
                            VALUES (?)
                            """.trimIndent()
                        ).use { statement ->

                            statement.setObject(1, courierId)

                            check(
                                statement.executeUpdate() == 1
                            ) {
                                "Courier wallet creation failed"
                            }
                        }

                        connection.recordCourierActivity(courierId, managerId, "CREATED", reason = reason)
                        connection.commit()

                        CreatedCourier(
                            id = courierId,
                            accessCode = accessCode,
                            temporaryPassword = temporaryPassword
                        )
                    }

                } catch (e: Exception) {

                    connection.rollback()

                    throw e
                }
            }
        }
    }
}