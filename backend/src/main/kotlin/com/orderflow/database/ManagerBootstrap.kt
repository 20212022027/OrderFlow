package com.orderflow.database

import com.orderflow.auth.PasswordHasher
import javax.sql.DataSource

object ManagerBootstrap {

    fun createIfNeeded(dataSource: DataSource): Boolean {

        if (System.getenv("BOOTSTRAP_MANAGER") != "true") {
            return false
        }

        dataSource.connection.use { connection ->

            connection.autoCommit = false

            try {

                connection.createStatement().use { statement ->
                    statement.execute(
                        "LOCK TABLE users IN SHARE ROW EXCLUSIVE MODE"
                    )
                }

                val managerExists = connection.prepareStatement(
                    "SELECT EXISTS (SELECT 1 FROM users WHERE role = 'MANAGER')"
                ).use { statement ->
                    statement.executeQuery().use { result ->
                        result.next()
                        result.getBoolean(1)
                    }
                }

                if (managerExists) {
                    connection.commit()
                    return false
                }

                val firstName = requiredEnv("MANAGER_FIRST_NAME")
                val lastName = requiredEnv("MANAGER_LAST_NAME")
                val phoneNumber = requiredEnv("MANAGER_PHONE")
                val accessCode = requiredEnv("MANAGER_ACCESS_CODE")
                val password = requiredEnv("MANAGER_PASSWORD")

                require(password.length in 12..128) {
                    "Manager password must contain 12-128 characters"
                }

                require(accessCode.length in 6..50) {
                    "Access code must contain 6-50 characters"
                }

                val passwordHash = PasswordHasher.hash(password)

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
                    VALUES (?, ?, ?, ?, ?, 'MANAGER', TRUE, FALSE)
                """.trimIndent()

                connection.prepareStatement(sql).use { statement ->

                    statement.setString(1, firstName)
                    statement.setString(2, lastName)
                    statement.setString(3, phoneNumber)
                    statement.setString(4, accessCode)
                    statement.setString(5, passwordHash)

                    statement.executeUpdate()
                }

                connection.commit()
                return true

            } catch (e: Exception) {
                connection.rollback()
                throw e
            }
        }
    }

    private fun requiredEnv(name: String): String {
        return System.getenv(name)
            ?.takeIf { it.isNotBlank() }
            ?: error("$name is not configured")
    }
}
