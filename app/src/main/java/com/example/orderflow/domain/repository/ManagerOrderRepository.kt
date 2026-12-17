
package com.example.orderflow.domain.repository

import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.OrderDetails
import com.example.orderflow.domain.model.OrderInput
import com.example.orderflow.domain.model.OrderStatus

interface ManagerOrderRepository {
    suspend fun editItems(order:OrderDetails,items:List<com.example.orderflow.domain.model.OrderItemInput>,courierReward:Long):ApiResult<Unit> = ApiResult.Failure("Order editing is unavailable")


    suspend fun getOrders(
        status: OrderStatus? = null,
        limit: Int = 50,
        offset: Int = 0
    ): ApiResult<List<OrderDetails>>

    suspend fun getOrder(
        orderId: String
    ): ApiResult<OrderDetails>

    suspend fun createOrder(
        input: OrderInput
    ): ApiResult<OrderDetails>

    suspend fun cancelOrder(
        orderId: String
    ): ApiResult<Unit>
}
