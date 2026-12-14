package com.orderflow.users

import com.orderflow.auth.PasswordHasher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.sql.DataSource

sealed class CourierPasswordResetResult {

    class Success(
        val courierId: UUID,
        val accessCode: String,
        val temporaryPassword: String
    ) : CourierPasswordResetResult()

    object NotFound : CourierPasswordResetResult()

    object Archived : CourierPasswordResetResult()

    object SamePassword : CourierPasswordResetResult()
}

class CourierPasswordResetRepository(
    private val dataSource: DataSource
) {

    private val random = SecureRandom()

    private fun generatePassword(): String {

        val bytes = ByteArray(18)

        random.nextBytes(bytes)

        return Base64.getUrlEncoder()
            .withoutPadding()
            .encodeToString(bytes)
    }

    suspend fun resetPassword(
        courierId: UUID,
        managerId: UUID,
        reason: String? = null,
        customPassword: String? = null
    ): CourierPasswordResetResult {

        val temporaryPassword =
            customPassword ?: generatePassword()

        require(
            CourierCredentialsPolicy.isValidPassword(
                temporaryPassword
            )
        ) {
            "Invalid password"
        }

        val newHash = withContext(Dispatchers.Default) {

            PasswordHasher.hash(temporaryPassword)
        }

        return withContext(Dispatchers.IO) {

            dataSource.connection.use { connection ->

                connection.autoCommit = false

                try {

                    val lockSql = """
                        SELECT
                            access_code,
                            password_hash,
                            account_status
                        FROM users
                        WHERE id = ?
                          AND role = 'COURIER'
                        FOR UPDATE
                    """.trimIndent()

                    val current = connection
                        .prepareStatement(lockSql)
                        .use { statement ->

                            statement.setObject(1, courierId)

                            statement.executeQuery().use { result ->

                                if (result.next()) {

                                    CurrentAccount(
                                        accessCode =
                                            result.getString(
                                                "access_code"
                                            ),
                                        passwordHash =
                                            result.getString(
                                                "password_hash"
                                            ),
                                        accountStatus =
                                            result.getString(
                                                "account_status"
                                            )
                                    )

                                } else {

                                    null
                                }
                            }
                        }

                    if (current == null) {

                        connection.rollback()

                        return@withContext CourierPasswordResetResult.NotFound
                    }

                    if (current.accountStatus == "ARCHIVED") {

                        connection.rollback()

                        return@withContext CourierPasswordResetResult.Archived
                    }

                    val samePassword =
                        withContext(Dispatchers.Default) {

                            PasswordHasher.verify(
                                temporaryPassword,
                                current.passwordHash
                            )
                        }

                    if (samePassword) {

                        connection.rollback()

                        return@withContext CourierPasswordResetResult.SamePassword
                    }

                    val updateSql = """
                        UPDATE users
                        SET password_hash = ?,
                            must_change_password = TRUE,
                            auth_version = auth_version + 1,
                            updated_at = NOW()
                        WHERE id = ?
                          AND role = 'COURIER'
                    """.trimIndent()

                    connection.prepareStatement(updateSql)
                        .use { statement ->

                            statement.setString(1, newHash)

                            statement.setObject(2, courierId)

                            check(
                                statement.executeUpdate() == 1
                            ) {
                                "Password reset failed"
                            }
                        }

                    connection.recordCourierActivity(courierId, managerId, "PASSWORD_RESET", reason = reason)
                    connection.commit()

                    CourierPasswordResetResult.Success(
                        courierId = courierId,
                        accessCode = current.accessCode,
                        temporaryPassword = temporaryPassword
                    )

                } catch (e: Exception) {

                    connection.rollback()

                    throw e
                }
            }
        }
    }

    private class CurrentAccount(
        val accessCode: String,
        val passwordHash: String,
        val accountStatus: String
    )
}