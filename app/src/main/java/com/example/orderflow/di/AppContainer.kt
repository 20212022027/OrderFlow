
package com.example.orderflow.di

import android.content.Context
import com.example.orderflow.data.local.SecureTokenStorage
import com.example.orderflow.data.remote.network.ApiClient
import com.example.orderflow.data.repository.AuthRepositoryImpl
import com.example.orderflow.domain.repository.AuthRepository

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    private val tokenStorage by lazy {
        SecureTokenStorage(appContext)
    }

    val authRepository: AuthRepository by lazy {

        AuthRepositoryImpl(
            authApi = ApiClient.authApi,
            tokenStorage = tokenStorage
        )
    }
}
