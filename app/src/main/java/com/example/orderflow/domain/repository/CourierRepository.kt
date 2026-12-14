package com.example.orderflow.domain.repository

import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.model.CourierInfo
import com.example.orderflow.domain.model.CourierInput
import com.example.orderflow.domain.model.CreatedCourier

interface CourierRepository {

    suspend fun getCouriers():
            ApiResult<List<CourierInfo>>

    suspend fun getCourier(
        courierId: String
    ): ApiResult<CourierInfo>

    suspend fun createCourier(
        input: CourierInput
    ): ApiResult<CreatedCourier>

    suspend fun edit(id: String, input: CourierEditInput): ApiResult<Boolean>
    suspend fun reset(courier: CourierInfo, password: String?, reason: String?): ApiResult<CreatedCourier>
    suspend fun change(id: String, action: CourierAccountAction, reason: String?): ApiResult<Boolean>
    suspend fun activity(id: String, offset: Int): ApiResult<List<CourierActivity>>
    suspend fun photo(id: String): ApiResult<ByteArray>
    suspend fun uploadPhoto(id: String, bytes: ByteArray, mime: String): ApiResult<Boolean>
    suspend fun removePhoto(id: String): ApiResult<Boolean>
}
