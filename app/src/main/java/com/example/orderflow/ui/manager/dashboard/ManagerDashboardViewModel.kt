
package com.example.orderflow.ui.manager.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.OrderDetails
import com.example.orderflow.domain.model.OrderStatus
import com.example.orderflow.domain.repository.ManagerOrderRepository
import com.example.orderflow.domain.repository.ManagerPaymentRepository
import com.example.orderflow.domain.repository.ProductRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ManagerDashboardViewModel(
    private val orderRepository: ManagerOrderRepository,
    private val productRepository: ProductRepository,
    private val paymentRepository: ManagerPaymentRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(ManagerDashboardUiState())

    val uiState = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    fun poll() {
        // Avoid repeating up to 50 per-order payment requests every few seconds.
        if(refreshJob?.isActive==true)return
        val previous=_uiState.value.data
        if(previous==null){refresh();return}
        refreshJob=viewModelScope.launch {
            when(val r=orderRepository.getOrders(limit=50,offset=0)){
                is ApiResult.Success->{val orders=r.data;if(orders!=previous.orders) {
                    _uiState.value=_uiState.value.copy(data=previous.copy(orders=orders,totalOrderValue=orders.filter{it.status!=OrderStatus.CANCELLED}.sumOf{it.totalAmount}),financialData=_uiState.value.financialData)
                }}
                is ApiResult.Failure->if(r.statusCode in setOf(401,403)) showError(r.message)
            }
        }
    }
    fun refresh() = refreshInternal(false)
    fun pollFinancial() = refreshInternal(true)
    private fun refreshInternal(silent:Boolean) {

        if (refreshJob?.isActive == true) {
            return
        }

        val preserve=silent && _uiState.value.data!=null
        if(!preserve) _uiState.value = _uiState.value.copy(
            isLoading = true,
            errorMessage = null,
            financialErrorMessage = null
        )

        refreshJob = viewModelScope.launch {

            try {

                val orders = when (
                    val result = orderRepository.getOrders(
                        limit = 50,
                        offset = 0
                    )
                ) {

                    is ApiResult.Success -> result.data

                    is ApiResult.Failure -> {
                        if(!preserve||result.statusCode in setOf(401,403)) showError(result.message)
                        return@launch
                    }
                }

                val products = when (
                    val result = productRepository.getProducts(
                        includeArchived = false
                    )
                ) {

                    is ApiResult.Success -> result.data

                    is ApiResult.Failure -> {
                        if(!preserve||result.statusCode in setOf(401,403)) showError(result.message)
                        return@launch
                    }
                }

                val totalOrderValue = orders
                    .filter {
                        it.status != OrderStatus.CANCELLED
                    }
                    .fold(0L) { total, order ->

                        Math.addExact(
                            total,
                            order.totalAmount
                        )
                    }

                val dashboardData = ManagerDashboardData(
                    orders = orders,

                    activeProductCount = products.count {
                        it.isActive
                    },

                    totalOrderValue = totalOrderValue
                )

                // Display order statistics immediately

                if(!preserve) _uiState.value = ManagerDashboardUiState(
                    isLoading = true,
                    data = dashboardData
                )

                // Load financial statistics

                when (
                    val result = loadFinancialData(orders)
                ) {

                    is ApiResult.Success -> {

                        _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            data = dashboardData,
                            financialErrorMessage = null,
                            financialData = result.data
                        )
                    }

                    is ApiResult.Failure -> {

                        if(!preserve||result.statusCode in setOf(401,403)) _uiState.value = _uiState.value.copy(
                            isLoading = false,
                            financialData = null,
                            financialErrorMessage =
                                result.message
                        )
                    }
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                if(!preserve) showError(
                    "Unable to load dashboard data"
                )
            }
        }
    }


    private suspend fun loadFinancialData(
        orders: List<OrderDetails>
    ): ApiResult<ManagerDashboardFinancialData> {

        return try {

            val activeOrders = orders.filter {
                it.status != OrderStatus.CANCELLED
            }

            var totalOrderValue = 0L
            var paidAmount = 0L
            var remainingAmount = 0L
            var overpaidAmount = 0L
            var approvedShortfall = 0L

            var cashPaid = 0L
            var cardPaid = 0L

            var courierRewards = 0L
            var earnedCourierRewards = 0L

            for (order in activeOrders) {

                val summary = when (
                    val result =
                        paymentRepository.getPaymentSummary(
                            order.id
                        )
                ) {

                    is ApiResult.Success -> result.data

                    is ApiResult.Failure -> {

                        return ApiResult.Failure(
                            message = result.message,
                            statusCode = result.statusCode
                        )
                    }
                }

                // Verify order and payment consistency

                if (
                    summary.totalAmount != order.totalAmount
                ) {

                    return ApiResult.Failure(
                        message =
                            "Order data has changed. Please refresh."
                    )
                }

                totalOrderValue = Math.addExact(
                    totalOrderValue,
                    summary.totalAmount
                )

                paidAmount = Math.addExact(
                    paidAmount,
                    summary.paidAmount
                )

                remainingAmount = Math.addExact(
                    remainingAmount,
                    summary.remainingAmount
                )

                overpaidAmount = Math.addExact(overpaidAmount, summary.overpaidAmount)
                approvedShortfall = Math.addExact(approvedShortfall, summary.approvedShortfall)

                cashPaid = Math.addExact(
                    cashPaid,
                    summary.cashPaid
                )

                cardPaid = Math.addExact(
                    cardPaid,
                    summary.cardPaid
                )

                courierRewards = Math.addExact(
                    courierRewards,
                    order.courierReward
                )

                if (
                    order.status == OrderStatus.DELIVERED
                ) {

                    earnedCourierRewards = Math.addExact(
                        earnedCourierRewards,
                        order.courierReward
                    )
                }
            }

            // Verify final financial calculations

            require(
                Math.addExact(
                    Math.addExact(paidAmount - overpaidAmount, approvedShortfall),
                    remainingAmount
                ) == totalOrderValue
            )

            require(
                Math.addExact(
                    cashPaid,
                    cardPaid
                ) == paidAmount
            )

            ApiResult.Success(
                data = ManagerDashboardFinancialData(
                    orderCount = activeOrders.size,
                    totalOrderValue = totalOrderValue,
                    paidAmount = paidAmount,
                    remainingAmount = remainingAmount,
                    cashPaid = cashPaid,
                    cardPaid = cardPaid,
                    courierRewards = courierRewards,

                    earnedCourierRewards =
                        earnedCourierRewards,
                    overpaidAmount = overpaidAmount,
                    approvedShortfall = approvedShortfall
                )
            )

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            ApiResult.Failure(
                message =
                    "Unable to calculate financial overview"
            )
        }
    }


    private fun showError(message: String) {

        _uiState.value = _uiState.value.copy(
            isLoading = false,
            errorMessage = message
        )
    }
}


class ManagerDashboardViewModelFactory(
    private val orderRepository: ManagerOrderRepository,
    private val productRepository: ProductRepository,
    private val paymentRepository: ManagerPaymentRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (
            modelClass ==
            ManagerDashboardViewModel::class.java
        ) {

            return ManagerDashboardViewModel(
                orderRepository = orderRepository,
                productRepository = productRepository,
                paymentRepository = paymentRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}
