package com.example.orderflow.data.repository

import com.example.orderflow.data.remote.api.CourierApi
import com.example.orderflow.data.remote.dto.toDomain
import com.example.orderflow.data.remote.dto.toRequestDto
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.CourierInfo
import com.example.orderflow.domain.model.CourierInput
import com.example.orderflow.domain.model.CreatedCourier
import com.example.orderflow.domain.repository.CourierRepository

class CourierRepositoryImpl(
    private val courierApi: CourierApi,
    private val apiExecutor: AuthorizedApiExecutor
) : CourierRepository {

    override suspend fun getCouriers():
            ApiResult<List<CourierInfo>> {

        return apiExecutor.execute(

            request = { authorization ->

                courierApi.getCouriers(
                    authorization = authorization
                )
            },

            transform = { couriers ->

                couriers.map {
                    it.toDomain()
                }
            }
        )
    }

    override suspend fun getCourier(
        courierId: String
    ): ApiResult<CourierInfo> {

        return apiExecutor.execute(

            request = { authorization ->

                courierApi.getCourier(
                    authorization = authorization,
                    courierId = courierId
                )
            },

            transform = { courier ->

                courier.toDomain().also {
                    require(it.id == courierId)
                }
            }
        )
    }

    override suspend fun createCourier(
        input: CourierInput
    ): ApiResult<CreatedCourier> {

        return apiExecutor.execute(

            request = { authorization ->

                courierApi.createCourier(
                    authorization = authorization,
                    request = input.toRequestDto()
                )
            },

            transform = { courier ->

                courier.toDomain()
            }
        )
    }
}