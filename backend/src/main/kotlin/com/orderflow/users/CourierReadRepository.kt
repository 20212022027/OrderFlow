package com.orderflow.users

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

@Serializable
data class CourierResponse(
    val id: String,
    val firstName: String,
    val lastName: String,
    val phoneNumber: String,
    val accessCode: String,
    val role: String,
    val isActive: Boolean,
    val mustChangePassword: Boolean,
    val profileImageUrl: String?,
    val accountStatus: String,
    val createdAt: String,
    val lastLoginAt: String?,
    val archivedAt: String?
)

class CourierReadRepository(
    private val dataSource: DataSource
) {

    suspend fun getCouriers():
            List<CourierResponse> =
        withContext(Dispatchers.IO) {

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
                    profile_image_url,
                    account_status, created_at, last_login_at, archived_at
                FROM users
                WHERE role = 'COURIER'
                ORDER BY
                    LOWER(first_name),
                    LOWER(last_name),
                    id
            """.trimIndent()

            dataSource.connection.use { connection ->

                connection.prepareStatement(sql).use { statement ->

                    statement.executeQuery().use { result ->

                        buildList {
                            while (result.next()) {
                                add(mapCourier(result))
                            }
                        }
                    }
                }
            }
        }

    suspend fun getCourier(
        courierId: UUID
    ): CourierResponse? =
        withContext(Dispatchers.IO) {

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
                    profile_image_url,
                    account_status, created_at, last_login_at, archived_at
                FROM users
                WHERE id = ?
                  AND role = 'COURIER'
            """.trimIndent()

            dataSource.connection.use { connection ->

                connection.prepareStatement(sql).use { statement ->

                    statement.setObject(1, courierId)

                    statement.executeQuery().use { result ->

                        if (result.next()) {

                            mapCourier(result)

                        } else {

                            null
                        }
                    }
                }
            }
        }

    private fun mapCourier(
        result: ResultSet
    ): CourierResponse {

        return CourierResponse(

            id = result.getObject(
                "id",
                UUID::class.java
            ).toString(),

            firstName =
                result.getString("first_name"),

            lastName =
                result.getString("last_name"),

            phoneNumber =
                result.getString("phone_number"),

            accessCode =
                result.getString("access_code"),

            role =
                result.getString("role"),

            isActive =
                result.getBoolean("is_active"),

            mustChangePassword =
                result.getBoolean("must_change_password"),

            profileImageUrl =
                result.getString("profile_image_url"),
            accountStatus = result.getString("account_status"),
            createdAt = result.getObject("created_at", OffsetDateTime::class.java).toString(),
            lastLoginAt = result.getObject("last_login_at", OffsetDateTime::class.java)?.toString(),
            archivedAt = result.getObject("archived_at", OffsetDateTime::class.java)?.toString()
        )
    }
}