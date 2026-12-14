package com.example.orderflow.domain.model

data class CourierInfo(
    val id: String,
    val firstName: String,
    val lastName: String,
    val phoneNumber: String,
    val accessCode: String,
    val role: UserRole,
    val isActive: Boolean,
    val mustChangePassword: Boolean,
    val profileImageUrl: String? = null,
    val accountStatus: CourierAccountStatus = if (isActive) CourierAccountStatus.ACTIVE else CourierAccountStatus.SUSPENDED,
    val createdAt: String? = null,
    val lastLoginAt: String? = null,
    val archivedAt: String? = null
) {

    val fullName: String
        get() = "$firstName $lastName".trim()
}