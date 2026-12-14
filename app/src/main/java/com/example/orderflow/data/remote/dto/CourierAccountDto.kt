package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.example.orderflow.domain.model.*

@Keep class CourierEditDto(val firstName: String, val lastName: String, val phoneNumber: String,
                           val accessCode: String, val reason: String?)
@Keep class CourierReasonDto(val reason: String?)
@Keep class CourierResetDto(val password: String?, val reason: String?)
@Keep class CourierChangeDto(val changed: Boolean?, val accountStatus: String? = null, val message: String? = null)
@Keep class CourierResetResponseDto(val userId: String?, val accessCode: String?,
                                     val temporaryPassword: String?, val mustChangePassword: Boolean?)
@Keep class CourierActivityDto(val id: String?, val managerId: String?, val action: String?,
                               val details: String?, val reason: String?, val createdAt: String?)

fun CourierActivityDto.toDomain() = CourierActivity(requireNotNull(id), managerId,
    requireNotNull(action), requireNotNull(details), reason, requireNotNull(createdAt))
