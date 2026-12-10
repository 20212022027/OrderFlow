
package com.example.orderflow.domain.repository

import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.CourierInput
import com.example.orderflow.domain.model.CreatedCourier

interface CourierRepository {

    suspend fun createCourier(
        input: CourierInput
    ): ApiResult<CreatedCourier>
}
