
package com.example.orderflow.ui.manager.products

import com.example.orderflow.domain.model.Product

enum class ProductFilter(val label: String) {
    ACTIVE("Active"),
    ARCHIVED("Archived"),
    ALL("All")
}

data class ProductListUiState(
    val isLoading: Boolean = true,
    val products: List<Product> = emptyList(),
    val searchQuery: String = "",
    val filter: ProductFilter = ProductFilter.ACTIVE,
    val errorMessage: String? = null,
    val hasLoaded: Boolean = false
) {

    val activeCount: Int
        get() = products.count { it.isActive }

    val archivedCount: Int
        get() = products.count { !it.isActive }

    val filteredProducts: List<Product>
        get() {

            val query = searchQuery.trim()

            return products
                .filter { product ->

                    when (filter) {

                        ProductFilter.ACTIVE ->
                            product.isActive

                        ProductFilter.ARCHIVED ->
                            !product.isActive

                        ProductFilter.ALL ->
                            true
                    }
                }
                .filter { product ->

                    query.isBlank() ||

                            product.name.contains(
                                query,
                                ignoreCase = true
                            ) ||

                            product.article.contains(
                                query,
                                ignoreCase = true
                            ) ||

                            product.category.contains(
                                query,
                                ignoreCase = true
                            )
                }
                .sortedWith(
                    compareBy(String.CASE_INSENSITIVE_ORDER) {
                            product: Product -> product.name
                    }
                )
        }
}
