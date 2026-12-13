package com.example.orderflow.ui.manager.products

import com.example.orderflow.domain.model.ProductInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProductFormDataTest {

    private val validForm = ProductFormData(
        name = "Dishwashing Gel",
        article = "TEST-001",
        category = "Household",
        price = "15.50"
    )

    @Test
    fun validFormWithoutOptionalFieldsHasNoError() {
        assertNull(validForm.validationError())
    }

    @Test
    fun blankProductNameIsRejected() {
        val form = validForm.copy(
            name = "   "
        )

        assertEquals(
            "Product name is required",
            form.validationError()
        )
    }

    @Test
    fun blankArticleIsRejected() {
        val form = validForm.copy(
            article = "   "
        )

        assertEquals(
            "Article is required",
            form.validationError()
        )
    }

    @Test
    fun blankCategoryIsRejected() {
        val form = validForm.copy(
            category = "   "
        )

        assertEquals(
            "Category is required",
            form.validationError()
        )
    }

    @Test
    fun validPricesAreConvertedToCents() {
        val prices = mapOf(
            "15" to 1500L,
            "15.50" to 1550L,
            "15,50" to 1550L,
            "18.75" to 1875L,
            "0.01" to 1L,
            "0.1" to 10L,
            "1.99" to 199L,
            " 15.50 " to 1550L,
            "1000" to 100000L
        )

        prices.forEach { (price, expected) ->

            val form = validForm.copy(
                price = price
            )

            assertEquals(
                "Incorrect conversion for price: $price",
                expected,
                form.priceInCents()
            )

            assertNull(form.validationError())
        }
    }

    @Test
    fun invalidPricesAreRejected() {
        val invalidPrices = listOf(
            "",
            " ",
            "0",
            "0.00",
            "-15",
            "15.555",
            "abc",
            "15.",
            ".50",
            "1e3",
            "10..50",
            "10,5.0",
            "$15",
            "1 000"
        )

        invalidPrices.forEach { price ->

            val form = validForm.copy(
                price = price
            )

            assertNull(
                "Invalid price was accepted: $price",
                form.priceInCents()
            )
        }
    }

    @Test
    fun priceOverflowIsHandledCorrectly() {
        val maximumPrice = validForm.copy(
            price = "92233720368547758.07"
        )

        val overflowPrice = validForm.copy(
            price = "92233720368547758.08"
        )

        assertEquals(
            Long.MAX_VALUE,
            maximumPrice.priceInCents()
        )

        assertNull(
            overflowPrice.priceInCents()
        )
    }

    @Test
    fun invalidPriceReturnsCorrectValidationError() {
        val form = validForm.copy(
            price = "-10"
        )

        assertEquals(
            "Enter a valid positive price with up to 2 decimal places",
            form.validationError()
        )
    }

    @Test
    fun validImageUrlsAreAccepted() {
        val validUrls = listOf(
            "https://example.com/image.png",
            "http://example.com/image.jpg",
            "https://example.com/products/image.webp",
            "  https://example.com/image.png  "
        )

        validUrls.forEach { url ->

            val form = validForm.copy(
                imageUrl = url
            )

            assertNull(
                "Valid URL was rejected: $url",
                form.validationError()
            )
        }
    }

    @Test
    fun invalidImageUrlsAreRejected() {
        val invalidUrls = listOf(
            "not-a-url",
            "example.com/image.png",
            "ftp://example.com/image.png",
            "file:///image.png",
            "https://",
            "https:///image.png",
            "https://example.com/my image.png"
        )

        invalidUrls.forEach { url ->

            val form = validForm.copy(
                imageUrl = url
            )

            assertEquals(
                "Invalid URL was accepted: $url",
                "Enter a valid image URL",
                form.validationError()
            )
        }
    }

    @Test
    fun blankOptionalFieldsAreHandledCorrectly() {
        val form = validForm.copy(
            description = "   ",
            imageUrl = "   "
        )

        assertNull(form.validationError())

        val input = form.toProductInput()

        assertEquals("", input.description)
        assertNull(input.imageUrl)
    }

    @Test
    fun formIsConvertedToProductInputCorrectly() {
        val form = ProductFormData(
            name = "  Dishwashing Gel  ",
            article = "  TEST-001  ",
            category = "  Household  ",
            price = "  18,75  ",
            description = "  Test description  ",
            imageUrl = "  https://example.com/image.png  "
        )

        val expected = ProductInput(
            name = "Dishwashing Gel",
            article = "TEST-001",
            category = "Household",
            price = 1875L,
            description = "Test description",
            imageUrl = "https://example.com/image.png"
        )

        assertEquals(
            expected,
            form.toProductInput()
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun invalidFormCannotBeConvertedToProductInput() {
        validForm.copy(
            name = ""
        ).toProductInput()
    }
}