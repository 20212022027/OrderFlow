package com.example.orderflow.di

import android.content.Context
import com.example.orderflow.data.local.SecureTokenStorage
import com.example.orderflow.data.remote.network.ApiClient
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor
import com.example.orderflow.data.repository.AuthRepositoryImpl
import com.example.orderflow.data.repository.NotificationsRepository
import com.example.orderflow.data.repository.ProductRepositoryImpl
import com.example.orderflow.domain.repository.AuthRepository
import com.example.orderflow.domain.repository.ProductRepository
import com.example.orderflow.data.repository.CourierRepositoryImpl
import com.example.orderflow.domain.repository.CourierRepository
import com.example.orderflow.data.repository.ManagerOrderRepositoryImpl
import com.example.orderflow.domain.repository.ManagerOrderRepository
import com.example.orderflow.data.repository.ManagerPaymentRepositoryImpl
import com.example.orderflow.domain.repository.ManagerPaymentRepository
import com.example.orderflow.data.repository.ManagerFinanceRepositoryImpl
import com.example.orderflow.domain.repository.ManagerFinanceRepository
import kotlinx.coroutines.flow.StateFlow
import com.example.orderflow.data.repository.CourierOperationsRepositoryImpl
import com.example.orderflow.domain.repository.CourierOperationsRepository

class AppContainer(context: Context) {

    private val appContext =
        context.applicationContext

    private val tokenStorage by lazy {

        SecureTokenStorage(appContext)
    }

    private val apiExecutor by lazy {

        AuthorizedApiExecutor(
            tokenStorage = tokenStorage
        )
    }

    val authRepository: AuthRepository by lazy {

        AuthRepositoryImpl(
            authApi = ApiClient.authApi,
            tokenStorage = tokenStorage,
            unregisterPush = { kotlinx.coroutines.withTimeoutOrNull(4_000) { com.example.orderflow.push.PushClient.unregister(appContext,it) }; Unit }
        )
    }

    val productRepository: ProductRepository by lazy {

        ProductRepositoryImpl(
            productApi = ApiClient.productApi,
            apiExecutor = apiExecutor
        )
    }

    val courierRepository: CourierRepository by lazy {

        CourierRepositoryImpl(
            courierApi = ApiClient.courierApi,
            apiExecutor = apiExecutor
        )
    }

    val managerOrderRepository: ManagerOrderRepository by lazy {

        ManagerOrderRepositoryImpl(
            orderApi = ApiClient.managerOrderApi,
            apiExecutor = apiExecutor
        )
    }

    val managerPaymentRepository: ManagerPaymentRepository by lazy {

        ManagerPaymentRepositoryImpl(
            paymentApi = ApiClient.managerPaymentApi,
            apiExecutor = apiExecutor
        )
    }

    val managerFinanceRepository: ManagerFinanceRepository by lazy {

        ManagerFinanceRepositoryImpl(
            financeApi = ApiClient.managerFinanceApi,
            apiExecutor = apiExecutor
        )
    }

    val courierOperationsRepository: CourierOperationsRepository by lazy {
        CourierOperationsRepositoryImpl(ApiClient.courierOperationsApi, apiExecutor)
    }

    val staffRepository by lazy { com.example.orderflow.data.repository.StaffRepository(ApiClient.staffApi,apiExecutor) }

    val businessRepository by lazy { com.example.orderflow.data.repository.BusinessRepository(ApiClient.businessApi,apiExecutor) }

    val productPhotoRepository by lazy { com.example.orderflow.data.repository.ProductPhotoRepository(ApiClient.productApi, apiExecutor) }

    val profileRepository by lazy { com.example.orderflow.data.repository.ProfileRepository(ApiClient.profileApi, apiExecutor) }

    val notificationsRepository by lazy { NotificationsRepository(ApiClient.notificationsApi, apiExecutor) }

    val sessionRenewal by lazy { com.example.orderflow.data.local.SessionRenewal(tokenStorage, ApiClient.authApi) }

    val sessionInvalidated: StateFlow<Boolean>
        get() = tokenStorage.sessionInvalidated
}
