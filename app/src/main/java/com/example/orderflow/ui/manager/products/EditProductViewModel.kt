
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
import java.math.BigDecimal

data class EditProductUiState(
    val productId: String? = null,
    val originalForm: ProductFormData = ProductFormData(),
    val form: ProductFormData = ProductFormData(),
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val updatedProduct: Product? = null
) {

    val hasChanges: Boolean
        get() = form != originalForm
}

class EditProductViewModel(
    private val productRepository: ProductRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(EditProductUiState())

    val uiState = _uiState.asStateFlow()

    fun initialize(product: Product) {

        val current = _uiState.value

        if (
            current.productId == product.id ||
            current.isSaving
        ) {
            return
        }

        val form = ProductFormData(
            name = product.name,
            article = product.article,
            category = product.category,

            price = BigDecimal
                .valueOf(product.price, 2)
                .toPlainString(),

            description = product.description,
            imageUrl = product.imageUrl.orEmpty()
        )

        _uiState.value = EditProductUiState(
            productId = product.id,
            originalForm = form,
            form = form
        )
    }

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

    fun updateProduct() {

        val current = _uiState.value
        val productId = current.productId ?: return

        if (
            current.isSaving ||
            !current.hasChanges ||
            current.updatedProduct != null
        ) {
            return
        }

        val validationError =
            current.form.validationError()

        if (validationError != null) {

            showError(validationError)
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
                        productRepository.updateProduct(
                            productId,
                            input
                        )
                ) {

                    is ApiResult.Success -> {

                        require(
                            result.data.id == productId
                        )

                        _uiState.update {
                            it.copy(
                                isSaving = false,
                                updatedProduct = result.data
                            )
                        }
                    }

                    is ApiResult.Failure -> {

                        val message = when (
                            result.statusCode
                        ) {

                            400 ->
                                "Invalid product information. Check the fields."

                            404 ->
                                "Product was not found."

                            409 ->
                                "Product update conflict. Check the article and product status."

                            null ->
                                "Unable to confirm the update. Refresh product details before trying again."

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
                    "Unable to confirm the update. Refresh product details before trying again."
                )
            }
        }
    }

    fun reset() {

        if (!_uiState.value.isSaving) {

            _uiState.value =
                EditProductUiState()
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


class EditProductViewModelFactory(
    private val productRepository: ProductRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (
            modelClass ==
            EditProductViewModel::class.java
        ) {

            return EditProductViewModel(
                productRepository = productRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}
