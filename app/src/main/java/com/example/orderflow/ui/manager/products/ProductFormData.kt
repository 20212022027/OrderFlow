
package com.example.orderflow.ui.manager.products

import com.example.orderflow.domain.model.ProductInput
import java.math.BigDecimal
import java.net.URI

data class ProductFormData(
    val name: String = "",
    val article: String = "",
    val category: String = "",
    val price: String = "",
    val description: String = "",
    val imageUrl: String = ""
) {

    fun validationError(): String? {

        if (name.isBlank()) {
            return "Product name is required"
        }

        if (article.isBlank()) {
            return "Article is required"
        }

        if (category.isBlank()) {
            return "Category is required"
        }

        if (priceInCents() == null) {
            return "Enter a valid positive price with up to 2 decimal places"
        }

        if (imageUrl.isNotBlank()) {

            val validUrl = runCatching {

                val uri = URI(imageUrl.trim())

                uri.scheme?.lowercase() in
                        listOf("http", "https") &&
                        !uri.host.isNullOrBlank()

            }.getOrDefault(false)

            if (!validUrl) {
                return "Enter a valid image URL"
            }
        }

        return null
    }

    fun priceInCents(): Long? {

        val normalizedPrice = price
            .trim()
            .replace(',', '.')

        if (
            !normalizedPrice.matches(
                Regex("[0-9]+(\\.[0-9]{1,2})?")
            )
        ) {
            return null
        }

        return try {

            BigDecimal(normalizedPrice)
                .movePointRight(2)
                .longValueExact()
                .takeIf { it > 0 }

        } catch (e: Exception) {

            null
        }
    }

    fun toProductInput(): ProductInput {

        require(validationError() == null)

        return ProductInput(
            name = name.trim(),
            article = article.trim(),
            category = category.trim(),
            description = description.trim(),
            price = requireNotNull(priceInCents()),
            imageUrl = imageUrl.trim()
                .takeIf { it.isNotEmpty() }
        )
    }
}
