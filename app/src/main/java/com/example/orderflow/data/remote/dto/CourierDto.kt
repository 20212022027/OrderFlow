
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.example.orderflow.domain.model.CourierInput
import com.example.orderflow.domain.model.CreatedCourier
import com.example.orderflow.domain.model.UserRole

@Keep
data class CreateCourierRequestDto(

    @SerializedName("firstName")
    val firstName: String,

    @SerializedName("lastName")
    val lastName: String,

    @SerializedName("phoneNumber")
    val phoneNumber: String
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
        phoneNumber = phoneNumber.trim()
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
