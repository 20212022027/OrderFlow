package com.example.orderflow.domain.model

data class User(
    val id: String,
    val firstName: String,
    val lastName: String,
    val phoneNumber: String,
    val accessCode: String,
    val role: UserRole,
    val isActive: Boolean = true,
    val profileImageUrl: String? = null
)
