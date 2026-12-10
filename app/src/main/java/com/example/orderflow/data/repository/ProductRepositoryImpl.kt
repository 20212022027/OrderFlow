
package com.example.orderflow.data.repository

import com.example.orderflow.data.remote.api.ProductApi
import com.example.orderflow.data.remote.dto.toDomain
import com.example.orderflow.data.remote.dto.toRequestDto
import com.example.orderflow.data.remote.network.AuthorizedApiExecutor
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.Product
import com.example.orderflow.domain.model.ProductInput
import com.example.orderflow.domain.repository.ProductRepository

class ProductRepositoryImpl(
    private val productApi: ProductApi,
    private val apiExecutor: AuthorizedApiExecutor
) : ProductRepository {

    override suspend fun getProducts(
        includeArchived: Boolean
    ): ApiResult<List<Product>> {

        return apiExecutor.execute(
            request = { authorization ->
                productApi.getProducts(
                    authorization,
                    includeArchived
                )
            },
            transform = { products ->
                products.map { it.toDomain() }
            }
        )
    }

    override suspend fun getProduct(
        productId: String
    ): ApiResult<Product> {

        return apiExecutor.execute(
            request = { authorization ->
                productApi.getProduct(
                    authorization,
                    productId
                )
            },
            transform = { it.toDomain() }
        )
    }

    override suspend fun createProduct(
        input: ProductInput
    ): ApiResult<Product> {

        return apiExecutor.execute(
            request = { authorization ->
                productApi.createProduct(
                    authorization,
                    input.toRequestDto()
                )
            },
            transform = { it.toDomain() }
        )
    }

    override suspend fun updateProduct(
        productId: String,
        input: ProductInput
    ): ApiResult<Product> {

        return apiExecutor.execute(
            request = { authorization ->
                productApi.updateProduct(
                    authorization,
                    productId,
                    input.toRequestDto()
                )
            },
            transform = { it.toDomain() }
        )
    }

    override suspend fun archiveProduct(
        productId: String
    ): ApiResult<Product> {

        return apiExecutor.execute(
            request = { authorization ->
                productApi.archiveProduct(
                    authorization,
                    productId
                )
            },
            transform = { it.toDomain() }
        )
    }

    override suspend fun restoreProduct(
        productId: String
    ): ApiResult<Product> {

        return apiExecutor.execute(
            request = { authorization ->
                productApi.restoreProduct(
                    authorization,
                    productId
                )
            },
            transform = { it.toDomain() }
        )
    }
}
