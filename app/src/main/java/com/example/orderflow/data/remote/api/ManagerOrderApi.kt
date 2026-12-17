
package com.example.orderflow.data.remote.api

import com.example.orderflow.data.remote.dto.CreateOrderRequestDto
import com.example.orderflow.data.remote.dto.OrderActionResponseDto
import com.example.orderflow.data.remote.dto.OrderDto
import retrofit2.Response
import retrofit2.http.*

@androidx.annotation.Keep data class EditOrderItemDto(val productId:String,val quantity:Int)
@androidx.annotation.Keep data class EditOrderItemsDto(val expectedItems:List<EditOrderItemDto>,val items:List<EditOrderItemDto>,val expectedStatus:String,val expectedCourierId:String?,val expectedCourierReward:Long,val courierReward:Long)

interface ManagerOrderApi {
    @PUT("manager/orders/{id}/items")
    suspend fun editItems(@Header("Authorization") auth:String,@Path("id") id:String,@Body input:EditOrderItemsDto):Response<OrderActionResponseDto>


    @GET("manager/orders")
    suspend fun getOrders(
        @Header("Authorization") authorization: String,
        @Query("status") status: String? = null,
        @Query("limit") limit: Int = 50,
        @Query("offset") offset: Int = 0
    ): Response<List<OrderDto>>

    @GET("manager/orders/{id}")
    suspend fun getOrder(
        @Header("Authorization") authorization: String,
        @Path("id") orderId: String
    ): Response<OrderDto>

    @POST("manager/orders")
    suspend fun createOrder(
        @Header("Authorization") authorization: String,
        @Body request: CreateOrderRequestDto
    ): Response<OrderDto>

    @PATCH("manager/orders/{id}/cancel")
    suspend fun cancelOrder(
        @Header("Authorization") authorization: String,
        @Path("id") orderId: String
    ): Response<OrderActionResponseDto>
}
