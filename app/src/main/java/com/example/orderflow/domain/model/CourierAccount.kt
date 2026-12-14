package com.example.orderflow.domain.model

import java.security.SecureRandom
import java.util.Base64

enum class CourierAccountStatus { ACTIVE, SUSPENDED, ARCHIVED }

enum class CourierAccountAction(val path: String, val title: String, val reasonRequired: Boolean) {
    SUSPEND("suspend", "Suspend", true),
    UNSUSPEND("unsuspend", "Unsuspend", false),
    ARCHIVE("archive", "Archive", true),
    RESTORE("restore", "Restore", false)
}

object CourierAccountPolicy {
    fun validCode(value: String) = value.length in 8..50 && Regex("[A-Za-z0-9_-]+").matches(value)
    fun validPassword(value: String) = value.length in 12..128 && value.isNotBlank()
    fun actions(status: CourierAccountStatus): List<CourierAccountAction> = when (status) {
        CourierAccountStatus.ACTIVE -> listOf(CourierAccountAction.SUSPEND, CourierAccountAction.ARCHIVE)
        CourierAccountStatus.SUSPENDED -> listOf(CourierAccountAction.UNSUSPEND, CourierAccountAction.ARCHIVE)
        CourierAccountStatus.ARCHIVED -> listOf(CourierAccountAction.RESTORE)
    }
    fun generate(bytes: Int): String = Base64.getUrlEncoder().withoutPadding()
        .encodeToString(ByteArray(bytes).also { SecureRandom().nextBytes(it) })
}

data class CourierEditInput(val firstName: String, val lastName: String, val phoneNumber: String,
                            val accessCode: String, val reason: String? = null)
data class CourierActivity(val id: String, val managerId: String?, val action: String,
                           val details: String, val reason: String?, val createdAt: String)
