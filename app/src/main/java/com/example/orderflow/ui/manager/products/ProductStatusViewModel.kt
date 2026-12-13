
package com.example.orderflow.ui.manager.products

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.Product
import com.example.orderflow.domain.repository.ProductRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProductStatusUiState(
    val productId: String? = null,
    val isChanging: Boolean = false,
    val errorMessage: String? = null,
    val updatedProduct: Product? = null
)

class ProductStatusViewModel(
    private val productRepository: ProductRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(ProductStatusUiState())

    val uiState = _uiState.asStateFlow()

    fun changeStatus(
        productId: String,
        archive: Boolean
    ) {

        if (
            _uiState.value.isChanging ||
            _uiState.value.updatedProduct != null
        ) {
            return
        }

        _uiState.value = ProductStatusUiState(
            productId = productId,
            isChanging = true
        )

        viewModelScope.launch {

            try {

                val result = if (archive) {

                    productRepository.archiveProduct(
                        productId
                    )

                } else {

                    productRepository.restoreProduct(
                        productId
                    )
                }

                when (result) {

                    is ApiResult.Success -> {

                        require(
                            result.data.id == productId
                        )

                        require(
                            result.data.isActive == !archive
                        )

                        _uiState.update {
                            it.copy(
                                isChanging = false,
                                updatedProduct = result.data
                            )
                        }
                    }

                    is ApiResult.Failure -> {

                        val message = when (
                            result.statusCode
                        ) {

                            404 ->
                                "Product was not found."

                            409 ->
                                "Product status conflict. Refresh product details."

                            null ->
                                "Unable to confirm the operation. Refresh product details before trying again."

                            else ->
                                result.message
                        }

                        showError(message)
                    }
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                showError(
                    "Unable to confirm the operation. Refresh product details before trying again."
                )
            }
        }
    }

    fun clearFeedback() {

        if (!_uiState.value.isChanging) {

            _uiState.value =
                ProductStatusUiState()
        }
    }

    private fun showError(message: String) {

        _uiState.update {
            it.copy(
                isChanging = false,
                errorMessage = message
            )
        }
    }
}


class ProductStatusViewModelFactory(
    private val productRepository: ProductRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (
            modelClass ==
            ProductStatusViewModel::class.java
        ) {

            return ProductStatusViewModel(
                productRepository = productRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}
