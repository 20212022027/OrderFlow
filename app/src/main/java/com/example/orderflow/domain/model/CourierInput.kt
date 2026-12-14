
package com.example.orderflow.domain.model

data class CourierInput(
    val firstName: String,
    val lastName: String,
    val phoneNumber: String,
    val accessCode: String? = null,
    val password: String? = null
) {
    override fun toString(): String = "CourierInput(redacted)"
}
