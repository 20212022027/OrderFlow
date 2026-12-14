package com.example.orderflow.data.remote.api

import com.example.orderflow.data.remote.dto.CourierResponseDto
import com.example.orderflow.data.remote.dto.CreateCourierRequestDto
import com.example.orderflow.data.remote.dto.CreateCourierResponseDto
import com.example.orderflow.data.remote.dto.*
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.PATCH
import retrofit2.http.PUT
import retrofit2.http.DELETE
import retrofit2.http.Query
import retrofit2.http.Streaming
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

    @PATCH("manager/couriers/{id}")
    suspend fun edit(@Header("Authorization") auth: String, @Path("id") id: String,
                     @Body body: CourierEditDto): Response<CourierChangeDto>

    @POST("manager/couriers/{id}/reset-password")
    suspend fun reset(@Header("Authorization") auth: String, @Path("id") id: String,
                      @Body body: CourierResetDto): Response<CourierResetResponseDto>

    @POST("manager/couriers/{id}/{action}")
    suspend fun change(@Header("Authorization") auth: String, @Path("id") id: String,
                       @Path("action") action: String, @Body body: CourierReasonDto): Response<CourierChangeDto>

    @GET("manager/couriers/{id}/activity")
    suspend fun activity(@Header("Authorization") auth: String, @Path("id") id: String,
                         @Query("limit") limit: Int, @Query("offset") offset: Int): Response<List<CourierActivityDto>>

    @Streaming
    @GET("couriers/{id}/photo")
    suspend fun photo(@Header("Authorization") auth: String, @Path("id") id: String): Response<ResponseBody>

    @PUT("manager/couriers/{id}/photo")
    suspend fun uploadPhoto(@Header("Authorization") auth: String, @Path("id") id: String,
                            @Body body: RequestBody): Response<CourierChangeDto>

    @DELETE("manager/couriers/{id}/photo")
    suspend fun removePhoto(@Header("Authorization") auth: String, @Path("id") id: String): Response<CourierChangeDto>
}
