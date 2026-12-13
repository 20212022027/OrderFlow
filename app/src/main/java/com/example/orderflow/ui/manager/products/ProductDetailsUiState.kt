
package com.example.orderflow.ui.manager.products

import com.example.orderflow.domain.model.Product

data class ProductDetailsUiState(
    val productId: String? = null,
    val isLoading: Boolean = true,
    val product: Product? = null,
    val errorMessage: String? = null
)
