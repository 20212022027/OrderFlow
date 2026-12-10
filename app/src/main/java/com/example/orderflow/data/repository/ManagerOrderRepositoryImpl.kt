
package com.example.orderflow.data.repository

import com.example.orderflow.data.remote.api.ManagerOrderApi
import com.example.orderflow.data.remote.dto.toDomain
import com.example.orderflow.data.remote.dto.toRequestDto
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.OrderDetails
import com.example.orderflow.domain.model.OrderInput
import com.example.orderflow.domain.model.OrderStatus
import com.example.orderflow.domain.repository.ManagerOrderRepository

class ManagerOrderRepositoryImpl(
    private val orderApi: ManagerOrderApi,
    private val apiExecutor: AuthorizedApiExecutor
) : ManagerOrderRepository {

    override suspend fun getOrders(
        status: OrderStatus?,
        limit: Int,
        offset: Int
    ): ApiResult<List<OrderDetails>> {

        return apiExecutor.execute(
            request = { authorization ->
                orderApi.getOrders(
                    authorization = authorization,
                    status = status?.name,
                    limit = limit,
                    offset = offset
                )
            },
            transform = { orders ->
                orders.map { it.toDomain() }
            }
        )
    }

    override suspend fun getOrder(
        orderId: String
    ): ApiResult<OrderDetails> {

        return apiExecutor.execute(
            request = { authorization ->
                orderApi.getOrder(
                    authorization,
                    orderId
                )
            },
            transform = { it.toDomain() }
        )
    }

    override suspend fun createOrder(
        input: OrderInput
    ): ApiResult<OrderDetails> {

        return apiExecutor.execute(
            request = { authorization ->
                orderApi.createOrder(
                    authorization,
                    input.toRequestDto()
                )
            },
            transform = { it.toDomain() }
        )
    }

    override suspend fun cancelOrder(
        orderId: String
    ): ApiResult<Unit> {

        return apiExecutor.execute(
            request = { authorization ->
                orderApi.cancelOrder(
                    authorization,
                    orderId
                )
            },
            transform = { response ->

                require(response.orderId == orderId)
                require(response.status == "CANCELLED")

                Unit
            }
        )
    }
}
