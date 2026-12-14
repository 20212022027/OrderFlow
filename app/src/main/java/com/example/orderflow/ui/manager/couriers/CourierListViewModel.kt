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

class CourierListViewModel(
    private val courierRepository: CourierRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(CourierListUiState())

    val uiState = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    fun refresh() {

        if (refreshJob?.isActive == true) {
            return
        }

        _uiState.update {

            it.copy(
                isLoading = true,
                errorMessage = null
            )
        }

        refreshJob = viewModelScope.launch {

            try {

                val result = courierRepository.getCouriers()
                ensureActive()

                when (result) {

                    is ApiResult.Success -> {

                        _uiState.update {

                            it.copy(
                                couriers = result.data,
                                isLoading = false,
                                hasLoaded = true,
                                errorMessage = null
                            )
                        }
                    }

                    is ApiResult.Failure -> {

                        showError(
                            message = result.message,
                            clearCouriers = result.statusCode == 401 || result.statusCode == 403
                        )
                    }
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {
                ensureActive()

                showError(
                    "Unable to load couriers"
                )
            }
        }
    }

    fun refreshAfterCreation(result: CourierCreationResult) {
        refreshJob?.cancel()
        refreshJob = null
        _uiState.update { state ->
            if (result == CourierCreationResult.CREATED) {
                state.copy(
                    searchQuery = "",
                    filter = CourierFilter.ALL,
                    creationResult = result
                )
            } else {
                state.copy(creationResult = result)
            }
        }
        refresh()
    }

    fun clearCreationResult() {
        _uiState.update { it.copy(creationResult = null) }
    }

    fun updateSearchQuery(query: String) {

        _uiState.update {

            it.copy(
                searchQuery = query
            )
        }
    }

    fun clearSearch() {

        _uiState.update {

            it.copy(
                searchQuery = ""
            )
        }
    }

    fun updateFilter(filter: CourierFilter) {

        _uiState.update {

            it.copy(
                filter = filter
            )
        }
    }

    private fun showError(message: String, clearCouriers: Boolean = false) {

        _uiState.update {

            it.copy(
                couriers = if (clearCouriers) emptyList() else it.couriers,
                hasLoaded = !clearCouriers && it.hasLoaded,
                isLoading = false,
                errorMessage = message
            )
        }
    }
}

class CourierListViewModelFactory(
    private val courierRepository: CourierRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (
            modelClass ==
            CourierListViewModel::class.java
        ) {

            return CourierListViewModel(
                courierRepository = courierRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}