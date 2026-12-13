
package com.example.orderflow.ui.manager.products

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.repository.ProductRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ProductDetailsViewModel(
    private val productRepository: ProductRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(ProductDetailsUiState())

    val uiState = _uiState.asStateFlow()

    private var loadJob: Job? = null

    fun loadProduct(productId: String) {

        val current = _uiState.value

        if (
            current.productId == productId &&
            loadJob?.isActive == true
        ) {
            return
        }

        loadJob?.cancel()

        val previousProduct = if (
            current.productId == productId
        ) {
            current.product
        } else {
            null
        }

        _uiState.value = ProductDetailsUiState(
            productId = productId,
            isLoading = true,
            product = previousProduct
        )

        loadJob = viewModelScope.launch {

            try {

                val result =
                    productRepository.getProduct(productId)

                ensureActive()

                when (result) {

                    is ApiResult.Success -> {

                        require(result.data.id == productId)

                        _uiState.value = ProductDetailsUiState(
                            productId = productId,
                            isLoading = false,
                            product = result.data
                        )
                    }

                    is ApiResult.Failure -> {

                        val message = if (
                            result.statusCode == 404
                        ) {
                            "Product was not found"
                        } else {
                            result.message
                        }

                        _uiState.value = _uiState.value.copy(
                            isLoading = false,

                            product = if (
                                result.statusCode == 404
                            ) {
                                null
                            } else {
                                previousProduct
                            },

                            errorMessage = message
                        )
                    }
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    errorMessage =
                        "Unable to load product details"
                )
            }
        }
    }

    fun cancelLoading() {

        loadJob?.cancel()
        loadJob = null
    }
}


class ProductDetailsViewModelFactory(
    private val productRepository: ProductRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (
            modelClass ==
            ProductDetailsViewModel::class.java
        ) {

            return ProductDetailsViewModel(
                productRepository = productRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}
