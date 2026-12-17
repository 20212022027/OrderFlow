package com.orderflow.users

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.sql.ResultSet
import java.util.UUID
import javax.sql.DataSource

enum class UserRole {
    MANAGER,
    COURIER
}

data class UserRecord(
    val id: UUID,
    val firstName: String,
    val lastName: String,
    val phoneNumber: String,
    val accessCode: String,
    val passwordHash: String,
    val role: UserRole,
    val isActive: Boolean,
    val mustChangePassword: Boolean,
    val profileImageUrl: String?,
    val authVersion: Long,
    val businessOwnerId: UUID? = null
)

class UserRepository(
    private val dataSource: DataSource
) {

    suspend fun findByAccessCode(
        accessCode: String
    ): UserRecord? = withContext(Dispatchers.IO) {

        val sql = """
            SELECT
                id,
                first_name,
                last_name,
                phone_number,
                access_code,
                password_hash,
                role,
                is_active,
                must_change_password,
                profile_image_url,
                auth_version, business_owner_id
            FROM users
            WHERE access_code = ?
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use { statement ->

                statement.setString(1, accessCode)

                statement.executeQuery().use { result ->
                    if (result.next()) {
                        mapUser(result)
                    } else {
                        null
                    }
                }
            }
        }
    }

    suspend fun findById(
        id: UUID
    ): UserRecord? = withContext(Dispatchers.IO) {

        val sql = """
            SELECT
                id,
                first_name,
                last_name,
                phone_number,
                access_code,
                password_hash,
                role,
                is_active,
                must_change_password,
                profile_image_url,
                auth_version, business_owner_id
            FROM users
            WHERE id = ?
        """.trimIndent()

        dataSource.connection.use { connection ->
            connection.prepareStatement(sql).use { statement ->

                statement.setObject(1, id)

                statement.executeQuery().use { result ->
                    if (result.next()) {
                        mapUser(result)
                    } else {
                        null
                    }
                }
            }
        }
    }

    suspend fun recordSuccessfulLogin(user: UserRecord): Boolean = withContext(Dispatchers.IO) {
        dataSource.connection.use { connection ->
            connection.prepareStatement("""
                UPDATE users SET last_login_at = GREATEST(last_login_at, clock_timestamp())
                WHERE id = ? AND is_active = TRUE AND auth_version = ?
                  AND password_hash = ? AND access_code = ? AND must_change_password = ?
            """.trimIndent()).use { statement ->
                statement.setObject(1, user.id)
                statement.setLong(2, user.authVersion)
                statement.setString(3, user.passwordHash)
                statement.setString(4, user.accessCode)
                statement.setBoolean(5, user.mustChangePassword)
                statement.executeUpdate() == 1
            }
        }
    }

    private fun mapUser(result: ResultSet): UserRecord {

        return UserRecord(
            id = result.getObject("id", UUID::class.java),
            firstName = result.getString("first_name"),
            lastName = result.getString("last_name"),
            phoneNumber = result.getString("phone_number"),
            accessCode = result.getString("access_code"),
            passwordHash = result.getString("password_hash"),
            role = UserRole.valueOf(result.getString("role")),
            isActive = result.getBoolean("is_active"),
            mustChangePassword =
                result.getBoolean("must_change_password"),
            profileImageUrl =
                result.getString("profile_image_url"),
            authVersion =
                result.getLong("auth_version"),
            businessOwnerId = result.getObject("business_owner_id", UUID::class.java)
        )
    }
}