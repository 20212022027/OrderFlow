package com.example.orderflow.domain.model

data class AccountProfile(
    val id: String, val role: UserRole, val firstName: String, val lastName: String,
    val phoneNumber: String, val accessCode: String, val createdAt: Long, val lastLoginAt: Long?, val hasPhoto: Boolean
)

object ProfileRules {
    fun validPasswordChange(current: String, next: String, confirmation: String): Boolean =
        current.isNotBlank() && current.length <= 128 && next.isNotBlank() && next.length in 12..128 && next != current && next == confirmation
    fun canChangePhoto(role: UserRole) = role == UserRole.MANAGER
    fun badgeLabel(count: Long?): String? = count?.takeIf { it > 0 }?.let { if (it > 99) "99+" else it.toString() }
    fun shouldPollPage(offset: Int, busy: Boolean) = offset == 0 && !busy
}
