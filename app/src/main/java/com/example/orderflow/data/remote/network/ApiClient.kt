package com.example.orderflow.data.remote.network

import com.example.orderflow.data.remote.api.ManagerFinanceApi
import com.example.orderflow.data.remote.api.NotificationsApi
import com.example.orderflow.data.remote.api.ProfileApi
import com.example.orderflow.data.remote.api.ManagerOrderApi
import com.example.orderflow.data.remote.api.CourierApi
import com.example.orderflow.data.remote.api.CourierOperationsApi
import com.example.orderflow.data.remote.api.ProductApi
import com.example.orderflow.data.remote.api.ManagerPaymentApi
import com.example.orderflow.data.remote.api.AuthApi
import com.example.orderflow.data.remote.api.SystemApi
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okio.BufferedSink
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object ApiClient {

    private val httpClient: OkHttpClient by lazy {

        OkHttpClient.Builder()

            .connectTimeout(
                NetworkConfig.CONNECT_TIMEOUT_SECONDS,
                TimeUnit.SECONDS
            )

            .readTimeout(
                NetworkConfig.READ_TIMEOUT_SECONDS,
                TimeUnit.SECONDS
            )

            .writeTimeout(
                NetworkConfig.WRITE_TIMEOUT_SECONDS,
                TimeUnit.SECONDS
            )

            .followRedirects(false)

            .followSslRedirects(false)

            .build()
    }

    private val retrofit: Retrofit by lazy {

        val baseUrl = NetworkConfig.BASE_URL

        require(baseUrl.isNotBlank()) {
            "Backend URL is not configured"
        }

        Retrofit.Builder()

            .baseUrl(baseUrl)

            .client(httpClient)

            .addConverterFactory(
                GsonConverterFactory.create()
            )

            .build()
    }

    val authApi: AuthApi by lazy {
        retrofit.create(AuthApi::class.java)
    }

    val systemApi: SystemApi by lazy {
        retrofit.create(SystemApi::class.java)
    }

    val productApi: ProductApi by lazy {
        retrofit.create(ProductApi::class.java)
    }

    private val courierRetrofit: Retrofit by lazy {

        val courierHttpClient = httpClient.newBuilder()
            .retryOnConnectionFailure(false)
            .addInterceptor { chain ->
                val request = chain.request()
                val body = request.body
                if (request.method !in setOf("POST", "PATCH", "PUT") || body == null) {
                    return@addInterceptor chain.proceed(request)
                }

                // Once sent, creation must not be replayed after a failed response.
                val oneShotBody = object : RequestBody() {
                    override fun contentType() = body.contentType()
                    override fun contentLength() = body.contentLength()
                    override fun isOneShot() = true
                    override fun writeTo(sink: BufferedSink) = body.writeTo(sink)
                }
                chain.proceed(request.newBuilder().method(request.method, oneShotBody).build())
            }
            .build()

        retrofit.newBuilder()
            .client(courierHttpClient)
            .build()
    }

    val courierApi: CourierApi by lazy { courierRetrofit.create(CourierApi::class.java) }
    val courierOperationsApi: CourierOperationsApi by lazy { courierRetrofit.create(CourierOperationsApi::class.java) }

    val staffApi by lazy { courierRetrofit.create(com.example.orderflow.data.remote.api.StaffApi::class.java) }

    val businessApi: com.example.orderflow.data.remote.api.BusinessApi by lazy { courierRetrofit.create(com.example.orderflow.data.remote.api.BusinessApi::class.java) }

    val profileApi: ProfileApi by lazy { courierRetrofit.create(ProfileApi::class.java) }

    val notificationsApi: NotificationsApi by lazy { courierRetrofit.create(NotificationsApi::class.java) }

    val managerOrderApi: ManagerOrderApi by lazy {

        retrofit.create(ManagerOrderApi::class.java)
    }

    val managerPaymentApi: ManagerPaymentApi by lazy {

        courierRetrofit.create(ManagerPaymentApi::class.java)
    }

    val managerFinanceApi: ManagerFinanceApi by lazy {

        retrofit.create(ManagerFinanceApi::class.java)
    }
}
