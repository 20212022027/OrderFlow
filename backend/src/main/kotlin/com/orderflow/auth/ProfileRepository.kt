package com.orderflow.auth

import com.orderflow.users.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.time.OffsetDateTime
import java.util.UUID
import javax.sql.DataSource

@Serializable
data class ProfileResponse(
    val userId: String, val role: String, val firstName: String, val lastName: String,
    val phoneNumber: String, val accessCode: String, val createdAt: String,
    val lastLoginAt: String?, val hasPhoto: Boolean
)

internal class ProfileRepository(private val dataSource: DataSource) {
    suspend fun get(user: AuthenticatedUser): ProfileResponse? = withContext(Dispatchers.IO) {
        dataSource.connection.use { c ->
            c.prepareStatement("""
                SELECT id, role, first_name, last_name, phone_number, access_code, created_at, last_login_at,
                    CASE WHEN role = 'MANAGER' THEN EXISTS (SELECT 1 FROM manager_profile_photos p WHERE p.manager_id = users.id)
                         ELSE EXISTS (SELECT 1 FROM courier_profile_photos p WHERE p.courier_id = users.id) END AS has_photo
                FROM users WHERE id = ? AND auth_version = ? AND is_active AND NOT must_change_password
            """.trimIndent()).use { s ->
                s.setObject(1, user.id); s.setLong(2, user.authVersion)
                s.executeQuery().use { r ->
                    if (!r.next()) null else ProfileResponse(
                        r.getObject("id", UUID::class.java).toString(), r.getString("role"), r.getString("first_name"), r.getString("last_name"),
                        r.getString("phone_number"), r.getString("access_code"), r.getObject("created_at", OffsetDateTime::class.java).toString(),
                        r.getObject("last_login_at", OffsetDateTime::class.java)?.toString(), r.getBoolean("has_photo")
                    )
                }
            }
        }
    }

    suspend fun photo(user: AuthenticatedUser): ByteArray? = withContext(Dispatchers.IO) {
        val sql = if (user.role == UserRole.MANAGER) "SELECT p.image_bytes FROM manager_profile_photos p JOIN users u ON u.id = p.manager_id WHERE u.id = ? AND u.auth_version = ? AND u.is_active AND NOT u.must_change_password AND u.role = 'MANAGER'"
        else "SELECT p.image_bytes FROM courier_profile_photos p JOIN users u ON u.id = p.courier_id WHERE u.id = ? AND u.auth_version = ? AND u.is_active AND NOT u.must_change_password AND u.role = 'COURIER'"
        dataSource.connection.use { c ->
            c.prepareStatement(sql).use { s ->
                s.setObject(1, user.id); s.setLong(2, user.authVersion)
                s.executeQuery().use { r -> if (r.next()) r.getBytes(1) else null }
            }
        }
    }

    // Only the current manager can mutate their own photo; couriers keep manager-controlled photos.
    suspend fun updateManagerPhoto(user: AuthenticatedUser, bytes: ByteArray?): Boolean = withContext(Dispatchers.IO) {
        if (user.role != UserRole.MANAGER || user.mustChangePassword) return@withContext false
        dataSource.connection.use { c ->
            c.autoCommit = false
            try {
                val allowed = c.prepareStatement("SELECT id FROM users WHERE id = ? AND role = 'MANAGER' AND is_active AND NOT must_change_password AND auth_version = ? FOR UPDATE").use { s ->
                    s.setObject(1, user.id); s.setLong(2, user.authVersion)
                    s.executeQuery().use { it.next() }
                }
                if (!allowed) { c.rollback(); return@withContext false }
                if (bytes == null) {
                    c.prepareStatement("DELETE FROM manager_profile_photos WHERE manager_id = ?").use { s -> s.setObject(1, user.id); s.executeUpdate() }
                } else {
                    c.prepareStatement("""
                        INSERT INTO manager_profile_photos(manager_id, image_bytes) VALUES (?, ?)
                        ON CONFLICT(manager_id) DO UPDATE SET image_bytes = EXCLUDED.image_bytes, updated_at = NOW()
                    """.trimIndent()).use { s -> s.setObject(1, user.id); s.setBytes(2, bytes); check(s.executeUpdate() == 1) }
                }
                c.commit(); true
            } catch (e: Exception) { c.rollback(); throw e }
        }
    }
}
