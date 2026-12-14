package com.example.orderflow.data.remote.api

import com.example.orderflow.data.remote.dto.CourierResponseDto
import com.example.orderflow.data.remote.dto.CreateCourierRequestDto
import com.example.orderflow.data.remote.dto.CreateCourierResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

interface CourierApi {

    @GET("manager/couriers")
    suspend fun getCouriers(

        @Header("Authorization")
        authorization: String

    ): Response<List<CourierResponseDto>>

    @GET("manager/couriers/{id}")
    suspend fun getCourier(

        @Header("Authorization")
        authorization: String,

        @Path("id")
        courierId: String

    ): Response<CourierResponseDto>

    @POST("manager/couriers")
    suspend fun createCourier(

        @Header("Authorization")
        authorization: String,

        @Body
        request: CreateCourierRequestDto

    ): Response<CreateCourierResponseDto>
}