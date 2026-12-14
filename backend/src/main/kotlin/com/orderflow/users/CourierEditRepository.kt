package com.orderflow.users

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.SQLException
import java.util.UUID
import javax.sql.DataSource

enum class CourierEditResult {
    UPDATED,
    UNCHANGED,
    NOT_FOUND,
    ARCHIVED,
    DUPLICATE_ACCESS_CODE
}

class CourierEditRepository(
    private val dataSource: DataSource
) {

    suspend fun updateCourier(
        courierId: UUID,
        managerId: UUID,
        reason: String? = null,
        firstName: String,
        lastName: String,
        phoneNumber: String,
        accessCode: String
    ): CourierEditResult =
        withContext(Dispatchers.IO) {

            dataSource.connection.use { connection ->

                connection.autoCommit = false

                try {

                    val lockSql = """
                        SELECT
                            first_name,
                            last_name,
                            phone_number,
                            access_code,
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

                                    CurrentCourier(
                                        firstName =
                                            result.getString("first_name"),
                                        lastName =
                                            result.getString("last_name"),
                                        phoneNumber =
                                            result.getString("phone_number"),
                                        accessCode =
                                            result.getString("access_code"),
                                        accountStatus =
                                            result.getString("account_status")
                                    )

                                } else {

                                    null
                                }
                            }
                        }

                    if (current == null) {

                        connection.rollback()

                        return@withContext CourierEditResult.NOT_FOUND
                    }

                    if (current.accountStatus == "ARCHIVED") {

                        connection.rollback()

                        return@withContext CourierEditResult.ARCHIVED
                    }

                    val accessCodeChanged =
                        current.accessCode != accessCode

                    val dataChanged =
                        current.firstName != firstName ||
                                current.lastName != lastName ||
                                current.phoneNumber != phoneNumber ||
                                accessCodeChanged

                    if (!dataChanged) {

                        connection.rollback()

                        return@withContext CourierEditResult.UNCHANGED
                    }

                    val sql = """
                        UPDATE users
                        SET first_name = ?,
                            last_name = ?,
                            phone_number = ?,
                            access_code = ?,
                            auth_version = auth_version + ?,
                            updated_at = NOW()
                        WHERE id = ?
                          AND role = 'COURIER'
                    """.trimIndent()

                    connection.prepareStatement(sql)
                        .use { statement ->

                            statement.setString(1, firstName)
                            statement.setString(2, lastName)
                            statement.setString(3, phoneNumber)
                            statement.setString(4, accessCode)

                            statement.setLong(
                                5,
                                if (accessCodeChanged) 1L else 0L
                            )

                            statement.setObject(6, courierId)

                            check(
                                statement.executeUpdate() == 1
                            ) {
                                "Courier update failed"
                            }
                        }

                    val changedFields = buildList {
                        if (current.firstName != firstName) add("firstName")
                        if (current.lastName != lastName) add("lastName")
                        if (current.phoneNumber != phoneNumber) add("phoneNumber")
                        if (accessCodeChanged) add("accessCode")
                    }.joinToString(",")
                    connection.recordCourierActivity(courierId, managerId, "EDITED", changedFields, reason)
                    connection.commit()

                    CourierEditResult.UPDATED

                } catch (e: SQLException) {

                    connection.rollback()

                    if (e.sqlState == "23505") {

                        CourierEditResult.DUPLICATE_ACCESS_CODE

                    } else {

                        throw e
                    }

                } catch (e: Exception) {

                    connection.rollback()

                    throw e
                }
            }
        }

    private data class CurrentCourier(
        val firstName: String,
        val lastName: String,
        val phoneNumber: String,
        val accessCode: String,
        val accountStatus: String
    )
}