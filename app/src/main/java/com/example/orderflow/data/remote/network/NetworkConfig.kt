
package com.example.orderflow.data.remote.network

import com.example.orderflow.BuildConfig

object NetworkConfig {

    val BASE_URL: String
        get() = BuildConfig.BASE_URL

    const val CONNECT_TIMEOUT_SECONDS = 15L

    const val READ_TIMEOUT_SECONDS = 30L

    const val WRITE_TIMEOUT_SECONDS = 30L
}
