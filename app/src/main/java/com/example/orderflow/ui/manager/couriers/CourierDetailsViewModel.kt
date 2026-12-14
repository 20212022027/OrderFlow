package com.example.orderflow.ui.manager.couriers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.repository.CourierRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CourierDetailsViewModel(
    private val courierRepository: CourierRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(CourierDetailsUiState())

    val uiState = _uiState.asStateFlow()

    private var loadJob: Job? = null

    fun loadCourier(courierId: String) {

        if (
            loadJob?.isActive == true &&
            _uiState.value.requestedId == courierId
        ) {
            return
        }

        loadJob?.cancel()

        val previousCourier =
            _uiState.value.courier?.takeIf {
                it.id == courierId
            }

        _uiState.value = CourierDetailsUiState(
            requestedId = courierId,
            courier = previousCourier,
            isLoading = true
        )

        loadJob = viewModelScope.launch {

            try {

                val result =
                    courierRepository.getCourier(courierId)

                ensureActive()

                when (result) {

                    is ApiResult.Success -> {

                        if (result.data.id != courierId) {

                            showError(
                                "Invalid courier response"
                            )

                            return@launch
                        }

                        _uiState.update {

                            it.copy(
                                courier = result.data,
                                isLoading = false,
                                errorMessage = null,
                                isNotFound = false
                            )
                        }
                    }

                    is ApiResult.Failure -> {

                        when (result.statusCode) {

                            404 -> {

                                _uiState.update {

                                    it.copy(
                                        courier = null,
                                        isLoading = false,
                                        errorMessage = null,
                                        isNotFound = true
                                    )
                                }
                            }

                            403 -> {

                                _uiState.update {

                                    it.copy(
                                        courier = null,
                                        isLoading = false,
                                        errorMessage = "Access denied"
                                    )
                                }
                            }

                            401 -> {

                                _uiState.update {

                                    it.copy(
                                        courier = null,
                                        isLoading = false,
                                        errorMessage = "Session expired"
                                    )
                                }
                            }

                            else -> {

                                showError(result.message)
                            }
                        }
                    }
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                ensureActive()

                showError(
                    "Unable to load courier details"
                )
            }
        }
    }

    fun refresh() {

        val courierId =
            _uiState.value.requestedId ?: return

        loadCourier(courierId)
    }

    private fun showError(message: String) {

        _uiState.update {

            it.copy(
                isLoading = false,
                errorMessage = message,
                isNotFound = false
            )
        }
    }
}

class CourierDetailsViewModelFactory(
    private val courierRepository: CourierRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (
            modelClass ==
            CourierDetailsViewModel::class.java
        ) {

            return CourierDetailsViewModel(
                courierRepository = courierRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}