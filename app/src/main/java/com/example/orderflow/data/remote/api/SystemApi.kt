
package com.example.orderflow.data.remote.api

import com.example.orderflow.data.remote.dto.HealthResponseDto
import retrofit2.Response
import retrofit2.http.GET

interface SystemApi {

    @GET("health")
    suspend fun getHealth(): Response<HealthResponseDto>
}
