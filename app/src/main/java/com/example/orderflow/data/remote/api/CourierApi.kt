
package com.example.orderflow.data.remote.api

import com.example.orderflow.data.remote.dto.CreateCourierRequestDto
import com.example.orderflow.data.remote.dto.CreateCourierResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST

interface CourierApi {

    @POST("manager/couriers")
    suspend fun createCourier(
        @Header("Authorization")
        authorization: String,

        @Body
        request: CreateCourierRequestDto

    ): Response<CreateCourierResponseDto>
}
