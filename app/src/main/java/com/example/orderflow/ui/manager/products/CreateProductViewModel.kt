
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

data class CreateProductUiState(
    val form: ProductFormData = ProductFormData(),
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val createdProduct: Product? = null
)

class CreateProductViewModel(
    private val productRepository: ProductRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(CreateProductUiState())

    val uiState = _uiState.asStateFlow()

    fun updateForm(
        transform: (ProductFormData) -> ProductFormData
    ) {

        _uiState.update { state ->

            if (state.isSaving) {

                state

            } else {

                state.copy(
                    form = transform(state.form),
                    errorMessage = null
                )
            }
        }
    }

    fun createProduct() {

        val current = _uiState.value

        if (
            current.isSaving ||
            current.createdProduct != null
        ) {
            return
        }

        val validationError =
            current.form.validationError()

        if (validationError != null) {

            _uiState.update {
                it.copy(
                    errorMessage = validationError
                )
            }

            return
        }

        val input = current.form.toProductInput()

        _uiState.update {
            it.copy(
                isSaving = true,
                errorMessage = null
            )
        }

        viewModelScope.launch {

            try {

                when (
                    val result =
                        productRepository.createProduct(input)
                ) {

                    is ApiResult.Success -> {

                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                createdProduct = result.data
                            )
                        }
                    }

                    is ApiResult.Failure -> {

                        val message = when (
                            result.statusCode
                        ) {

                            400 ->
                                "Invalid product information. Check the fields."

                            409 ->
                                "This article already exists. Check the product catalog."

                            null ->
                                "Unable to confirm creation. Check the catalog before trying again."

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
                    "Unable to confirm creation. Check the catalog before trying again."
                )
            }
        }
    }

    fun reset() {

        if (!_uiState.value.isSaving) {

            _uiState.value =
                CreateProductUiState()
        }
    }

    private fun showError(message: String) {

        _uiState.update {
            it.copy(
                isSaving = false,
                errorMessage = message
            )
        }
    }
}


class CreateProductViewModelFactory(
    private val productRepository: ProductRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (
            modelClass ==
            CreateProductViewModel::class.java
        ) {

            return CreateProductViewModel(
                productRepository = productRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}
