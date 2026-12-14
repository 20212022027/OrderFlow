
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.example.orderflow.domain.model.CourierInput
import com.example.orderflow.domain.model.CreatedCourier
import com.example.orderflow.domain.model.UserRole
import com.example.orderflow.domain.model.CourierInfo
import com.example.orderflow.domain.model.CourierAccountStatus

@Keep
class CreateCourierRequestDto(

    @SerializedName("firstName")
    val firstName: String,

    @SerializedName("lastName")
    val lastName: String,

    @SerializedName("phoneNumber")
    val phoneNumber: String,
    @SerializedName("accessCode") val accessCode: String? = null,
    @SerializedName("password") val password: String? = null
)

@Keep
class CreateCourierResponseDto(

    @SerializedName("userId")
    val userId: String?,

    @SerializedName("firstName")
    val firstName: String?,

    @SerializedName("lastName")
    val lastName: String?,

    @SerializedName("accessCode")
    val accessCode: String?,

    @SerializedName("temporaryPassword")
    val temporaryPassword: String?,

    @SerializedName("role")
    val role: String?,

    @SerializedName("mustChangePassword")
    val mustChangePassword: Boolean?
)

fun CourierInput.toRequestDto(): CreateCourierRequestDto {

    return CreateCourierRequestDto(
        firstName = firstName.trim(),
        lastName = lastName.trim(),
        phoneNumber = phoneNumber.trim(),
        accessCode = accessCode?.trim(),
        password = password
    )
}

fun CreateCourierResponseDto.toDomain(): CreatedCourier {

    require(role == "COURIER")
    require(mustChangePassword == true)

    return CreatedCourier(
        userId = requireNotNull(userId),
        firstName = requireNotNull(firstName),
        lastName = requireNotNull(lastName),
        accessCode = requireNotNull(accessCode).also {
            require(it.isNotBlank())
        },
        temporaryPassword =
            requireNotNull(temporaryPassword).also {
                require(it.isNotBlank())
            },
        role = UserRole.COURIER,
        mustChangePassword = true
    )
}

@Keep
data class CourierResponseDto(

    @SerializedName("id")
    val id: String?,

    @SerializedName("firstName")
    val firstName: String?,

    @SerializedName("lastName")
    val lastName: String?,

    @SerializedName("phoneNumber")
    val phoneNumber: String?,

    @SerializedName("accessCode")
    val accessCode: String?,

    @SerializedName("role")
    val role: String?,

    @SerializedName("isActive")
    val isActive: Boolean?,

    @SerializedName("mustChangePassword")
    val mustChangePassword: Boolean?,

    @SerializedName("profileImageUrl")
    val profileImageUrl: String?,
    @SerializedName("accountStatus") val accountStatus: String? = null,
    @SerializedName("createdAt") val createdAt: String? = null,
    @SerializedName("lastLoginAt") val lastLoginAt: String? = null,
    @SerializedName("archivedAt") val archivedAt: String? = null
)

fun CourierResponseDto.toDomain(): CourierInfo {

    require(role == "COURIER")

    return CourierInfo(

        id = requireNotNull(id).also {
            require(it.isNotBlank())
        },

        firstName = requireNotNull(firstName),

        lastName = requireNotNull(lastName),

        phoneNumber = requireNotNull(phoneNumber),

        accessCode = requireNotNull(accessCode).also {
            require(it.isNotBlank())
        },

        role = UserRole.COURIER,

        isActive = requireNotNull(isActive),

        mustChangePassword =
            requireNotNull(mustChangePassword),

        profileImageUrl = profileImageUrl,
        accountStatus = CourierAccountStatus.valueOf(requireNotNull(accountStatus)).also {
            require((it == CourierAccountStatus.ACTIVE) == isActive)
        },
        createdAt = requireNotNull(createdAt),
        lastLoginAt = lastLoginAt,
        archivedAt = archivedAt
    )
}
