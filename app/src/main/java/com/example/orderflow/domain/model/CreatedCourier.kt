
package com.example.orderflow.domain.model

class CreatedCourier(
    val userId: String,
    val firstName: String,
    val lastName: String,
    val accessCode: String,
    val temporaryPassword: String,
    val role: UserRole,
    val mustChangePassword: Boolean
)
