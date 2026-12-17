
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.example.orderflow.domain.model.Product

@Keep
data class ProductDto(

    @SerializedName("id")
    val id: String?,

    @SerializedName("name")
    val name: String?,

    @SerializedName("article")
    val article: String?,

    @SerializedName("category")
    val category: String?,

    @SerializedName("description")
    val description: String?,

    @SerializedName("price")
    val price: Long?,

    @SerializedName("imageUrl")
    val imageUrl: String?,

    @SerializedName("isActive")
    val isActive: Boolean?,
    @SerializedName("photoUpdatedAt") val photoUpdatedAt: String? = null
)

fun ProductDto.toDomain(): Product {

    return Product(
        id = requireNotNull(id),
        name = requireNotNull(name),
        article = requireNotNull(article),
        category = requireNotNull(category),
        description = requireNotNull(description),
        price = requireNotNull(price),
        imageUrl = imageUrl,
        isActive = requireNotNull(isActive),
        photoUpdatedAt = photoUpdatedAt
    )
}
