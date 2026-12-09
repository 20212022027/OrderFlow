
package com.example.orderflow.data.local

class StoredSession(
    val accessToken: String,
    val expiresAt: Long
) {

    fun isExpired(): Boolean {
        return System.currentTimeMillis() >= expiresAt
    }
}
