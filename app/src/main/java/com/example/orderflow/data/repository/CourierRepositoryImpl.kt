package com.example.orderflow.data.repository

import com.example.orderflow.data.remote.api.CourierApi
import com.example.orderflow.data.remote.dto.*
import com.example.orderflow.domain.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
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

    override suspend fun edit(id: String, input: CourierEditInput): ApiResult<Boolean> =
        apiExecutor.execute({ auth -> courierApi.edit(auth, id, CourierEditDto(input.firstName.trim(),
            input.lastName.trim(), input.phoneNumber.trim(), input.accessCode.trim(), input.reason)) },
            { requireNotNull(it.changed) })

    override suspend fun reset(courier: CourierInfo, password: String?, reason: String?): ApiResult<CreatedCourier> =
        apiExecutor.execute({ auth -> courierApi.reset(auth, courier.id, CourierResetDto(password, reason)) }, { result ->
            require(result.userId == courier.id && result.mustChangePassword == true)
            CreatedCourier(courier.id, courier.firstName, courier.lastName,
                requireNotNull(result.accessCode).also { require(it.isNotBlank()) },
                requireNotNull(result.temporaryPassword).also { require(CourierAccountPolicy.validPassword(it)) },
                UserRole.COURIER, true)
        })

    override suspend fun change(id: String, action: CourierAccountAction, reason: String?): ApiResult<Boolean> =
        apiExecutor.execute({ auth -> courierApi.change(auth, id, action.path, CourierReasonDto(reason)) },
            { requireNotNull(it.changed) })

    override suspend fun activity(id: String, offset: Int): ApiResult<List<CourierActivity>> =
        apiExecutor.execute({ auth -> courierApi.activity(auth, id, 50, offset) }, { rows -> rows.map { it.toDomain() } })

    override suspend fun photo(id: String): ApiResult<ByteArray> = withContext(Dispatchers.IO) {
        apiExecutor.execute({ auth -> courierApi.photo(auth, id) }, { body ->
            body.use {
                require(it.contentLength() <= 2_097_152L)
                val source = it.source()
                require(!source.request(2_097_153L))
                source.readByteArray()
            }
        })
    }

    override suspend fun uploadPhoto(id: String, bytes: ByteArray, mime: String): ApiResult<Boolean> =
        apiExecutor.execute({ auth -> courierApi.uploadPhoto(auth, id, bytes.toRequestBody(mime.toMediaType())) },
            { requireNotNull(it.changed) })

    override suspend fun removePhoto(id: String): ApiResult<Boolean> =
        apiExecutor.execute({ auth -> courierApi.removePhoto(auth, id) }, { requireNotNull(it.changed) })
}
