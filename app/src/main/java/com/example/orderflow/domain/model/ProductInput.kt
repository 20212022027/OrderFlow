
package com.example.orderflow.domain.model

data class ProductInput(
    val name: String,
    val article: String,
    val category: String,
    val description: String = "",
    val price: Long,
    val imageUrl: String? = null
)
