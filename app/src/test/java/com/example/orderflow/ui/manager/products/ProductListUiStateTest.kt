package com.example.orderflow.ui.manager.products

import com.example.orderflow.domain.model.Product
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductListUiStateTest {

    private val apple = Product(
        id = "product-1",
        name = "apple Soap",
        article = "HG-002",
        category = "Household",
        price = 1500L,
        isActive = true
    )

    private val banana = Product(
        id = "product-2",
        name = "Banana Gel",
        article = "CL-003",
        category = "Cleaning",
        price = 2000L,
        isActive = false
    )

    private val citrus = Product(
        id = "product-3",
        name = "citrus Spray",
        article = "HG-004",
        category = "Household",
        price = 2500L,
        isActive = false
    )

    private val zebra = Product(
        id = "product-4",
        name = "Zebra Cloth",
        article = "CL-001",
        category = "Cleaning",
        price = 500L,
        isActive = true
    )

    private val products = listOf(
        zebra,
        citrus,
        banana,
        apple
    )

    private val state = ProductListUiState(
        isLoading = false,
        products = products,
        filter = ProductFilter.ALL,
        hasLoaded = true
    )

    @Test
    fun defaultStateIsCorrect() {
        val initialState = ProductListUiState()

        assertTrue(initialState.isLoading)
        assertTrue(initialState.products.isEmpty())
        assertEquals("", initialState.searchQuery)
        assertEquals(ProductFilter.ACTIVE, initialState.filter)
        assertNull(initialState.errorMessage)
        assertEquals(false, initialState.hasLoaded)
    }

    @Test
    fun activeFilterReturnsOnlyActiveProducts() {
        val result = state.copy(
            filter = ProductFilter.ACTIVE
        ).filteredProducts

        assertEquals(
            listOf(apple, zebra),
            result
        )
    }

    @Test
    fun archivedFilterReturnsOnlyArchivedProducts() {
        val result = state.copy(
            filter = ProductFilter.ARCHIVED
        ).filteredProducts

        assertEquals(
            listOf(banana, citrus),
            result
        )
    }

    @Test
    fun allFilterReturnsProductsSortedByName() {
        val result = state.copy(
            filter = ProductFilter.ALL
        ).filteredProducts

        assertEquals(
            listOf(apple, banana, citrus, zebra),
            result
        )
    }

    @Test
    fun searchByNameIgnoresCase() {
        val result = state.copy(
            searchQuery = "SoAP"
        ).filteredProducts

        assertEquals(listOf(apple), result)
    }

    @Test
    fun searchByArticleIgnoresCase() {
        val result = state.copy(
            searchQuery = "hg-"
        ).filteredProducts

        assertEquals(
            listOf(apple, citrus),
            result
        )
    }

    @Test
    fun searchByCategoryIgnoresCase() {
        val result = state.copy(
            searchQuery = "cLeAn"
        ).filteredProducts

        assertEquals(
            listOf(banana, zebra),
            result
        )
    }

    @Test
    fun searchQueryIsTrimmed() {
        val result = state.copy(
            searchQuery = "  apple  "
        ).filteredProducts

        assertEquals(listOf(apple), result)
    }

    @Test
    fun blankSearchReturnsAllFilteredProducts() {
        val result = state.copy(
            searchQuery = "   "
        ).filteredProducts

        assertEquals(
            listOf(apple, banana, citrus, zebra),
            result
        )
    }

    @Test
    fun unmatchedSearchReturnsEmptyList() {
        val result = state.copy(
            searchQuery = "Unknown product"
        ).filteredProducts

        assertTrue(result.isEmpty())
    }

    @Test
    fun searchAndStatusFilterWorkTogether() {
        val activeResult = state.copy(
            searchQuery = "Cleaning",
            filter = ProductFilter.ACTIVE
        ).filteredProducts

        val archivedResult = state.copy(
            searchQuery = "Cleaning",
            filter = ProductFilter.ARCHIVED
        ).filteredProducts

        assertEquals(listOf(zebra), activeResult)
        assertEquals(listOf(banana), archivedResult)
    }

    @Test
    fun productCountsAreIndependentOfSearchAndFilter() {
        val filteredState = state.copy(
            searchQuery = "Unknown product",
            filter = ProductFilter.ARCHIVED
        )

        assertEquals(2, filteredState.activeCount)
        assertEquals(2, filteredState.archivedCount)
        assertTrue(filteredState.filteredProducts.isEmpty())
    }

    @Test
    fun emptyCatalogReturnsZeroCountsAndEmptyList() {
        ProductFilter.entries.forEach { filter ->

            val emptyState = ProductListUiState(
                isLoading = false,
                filter = filter,
                hasLoaded = true
            )

            assertEquals(0, emptyState.activeCount)
            assertEquals(0, emptyState.archivedCount)
            assertTrue(emptyState.filteredProducts.isEmpty())
        }
    }
}