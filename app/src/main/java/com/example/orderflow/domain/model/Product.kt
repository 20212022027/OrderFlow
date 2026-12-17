package com.example.orderflow.domain.model

data class Product(
    val id: String,
    val name: String,
    val article: String,
    val category: String,
    val description: String = "",
    val price: Long,
    val imageUrl: String? = null,
    val isActive: Boolean = true,
    val photoUpdatedAt: String? = null
)
