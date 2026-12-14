package com.orderflow.users

import java.sql.Connection
import java.util.UUID

// Acquire before locks on orders or wallets. Lifecycle changes lock the same row.
internal fun Connection.lockActiveCourier(courierId: UUID, authVersion: Long): Boolean =
    prepareStatement("""
        SELECT id FROM users WHERE id = ? AND role = 'COURIER'
          AND is_active = TRUE AND must_change_password = FALSE AND auth_version = ?
        FOR NO KEY UPDATE
    """.trimIndent()).use { s ->
        s.setObject(1, courierId)
        s.setLong(2, authVersion)
        s.executeQuery().use { it.next() }
    }
