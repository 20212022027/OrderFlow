
package com.example.orderflow.data.remote.dto

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName
import com.example.orderflow.domain.model.ProductInput

@Keep
data class ProductRequestDto(

    @SerializedName("name")
    val name: String,

    @SerializedName("article")
    val article: String,

    @SerializedName("category")
    val category: String,

    @SerializedName("description")
    val description: String,

    @SerializedName("price")
    val price: Long,

    @SerializedName("imageUrl")
    val imageUrl: String?
)

fun ProductInput.toRequestDto(): ProductRequestDto {

    return ProductRequestDto(
        name = name.trim(),
        article = article.trim(),
        category = category.trim(),
        description = description.trim(),
        price = price,
        imageUrl = imageUrl
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    )
}
