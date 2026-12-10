
package com.example.orderflow.data.remote.api

import com.example.orderflow.data.remote.dto.ProductDto
import com.example.orderflow.data.remote.dto.ProductRequestDto
import retrofit2.Response
import retrofit2.http.*

interface ProductApi {

    @GET("manager/products")
    suspend fun getProducts(
        @Header("Authorization") authorization: String,
        @Query("includeArchived")
        includeArchived: Boolean = false
    ): Response<List<ProductDto>>

    @GET("manager/products/{id}")
    suspend fun getProduct(
        @Header("Authorization") authorization: String,
        @Path("id") productId: String
    ): Response<ProductDto>

    @POST("manager/products")
    suspend fun createProduct(
        @Header("Authorization") authorization: String,
        @Body request: ProductRequestDto
    ): Response<ProductDto>

    @PUT("manager/products/{id}")
    suspend fun updateProduct(
        @Header("Authorization") authorization: String,
        @Path("id") productId: String,
        @Body request: ProductRequestDto
    ): Response<ProductDto>

    @PATCH("manager/products/{id}/archive")
    suspend fun archiveProduct(
        @Header("Authorization") authorization: String,
        @Path("id") productId: String
    ): Response<ProductDto>

    @PATCH("manager/products/{id}/restore")
    suspend fun restoreProduct(
        @Header("Authorization") authorization: String,
        @Path("id") productId: String
    ): Response<ProductDto>
}
