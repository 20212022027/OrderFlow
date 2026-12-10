
package com.example.orderflow.domain.repository

import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.Product
import com.example.orderflow.domain.model.ProductInput

interface ProductRepository {

    suspend fun getProducts(
        includeArchived: Boolean = false
    ): ApiResult<List<Product>>

    suspend fun getProduct(
        productId: String
    ): ApiResult<Product>

    suspend fun createProduct(
        input: ProductInput
    ): ApiResult<Product>

    suspend fun updateProduct(
        productId: String,
        input: ProductInput
    ): ApiResult<Product>

    suspend fun archiveProduct(
        productId: String
    ): ApiResult<Product>

    suspend fun restoreProduct(
        productId: String
    ): ApiResult<Product>
}
