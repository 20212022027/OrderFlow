
package com.example.orderflow.domain.model

data class AuthSession(
    val userId: String,
    val role: UserRole,
    val mustChangePassword: Boolean
)
