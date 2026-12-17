
package com.example.orderflow.ui.manager.products

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.repository.ProductRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ProductListViewModel(
    private val productRepository: ProductRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(ProductListUiState())

    val uiState = _uiState.asStateFlow()

    private var refreshJob: Job? = null

    fun refresh() = refreshInternal(false)
    fun poll() = refreshInternal(true)
    private fun refreshInternal(silent: Boolean) {

        if (refreshJob?.isActive == true) {
            return
        }

        _uiState.update {
            it.copy(
                isLoading = !silent || !it.hasLoaded,
                errorMessage = if(silent) it.errorMessage else null
            )
        }

        refreshJob = viewModelScope.launch {

            try {

                when (
                    val result =
                        productRepository.getProducts(
                            includeArchived = true
                        )
                ) {

                    is ApiResult.Success -> {

                        _uiState.update {

                            it.copy(
                                isLoading = false,
                                products = result.data,
                                errorMessage = null,
                                hasLoaded = true
                            )
                        }
                    }

                    is ApiResult.Failure -> {

                        if(!silent || !_uiState.value.hasLoaded || result.statusCode in setOf(401,403)) showError(result.message)
                    }
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                if(!silent || !_uiState.value.hasLoaded) showError(
                    "Unable to load products"
                )
            }
        }
    }

    fun updateSearchQuery(query: String) {

        _uiState.update {
            it.copy(searchQuery = query)
        }
    }

    fun updateFilter(filter: ProductFilter) {

        _uiState.update {
            it.copy(filter = filter)
        }
    }

    fun clearSearch() {

        _uiState.update {
            it.copy(searchQuery = "")
        }
    }

    private fun showError(message: String) {

        _uiState.update {
            it.copy(
                isLoading = false,
                errorMessage = message
            )
        }
    }
}


class ProductListViewModelFactory(
    private val productRepository: ProductRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (
            modelClass ==
            ProductListViewModel::class.java
        ) {

            return ProductListViewModel(
                productRepository = productRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}
