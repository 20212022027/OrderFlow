package com.example.orderflow.ui.manager.products

import com.example.orderflow.domain.model.ApiResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class ProductListViewModelTest : ProductViewModelTestBase() {

    @Test
    fun refreshLoadsActiveAndArchivedProducts() = runTest {

        val archived = product.copy(
            id = "product-2",
            isActive = false
        )

        repository.onGetProducts = {
            ApiResult.Success(listOf(product, archived))
        }

        val viewModel = ProductListViewModel(repository)

        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(listOf(true), repository.listCalls)
        assertEquals(listOf(product, archived), state.products)
        assertEquals(1, state.activeCount)
        assertEquals(1, state.archivedCount)
        assertFalse(state.isLoading)
        assertTrue(state.hasLoaded)
        assertNull(state.errorMessage)
    }

    @Test
    fun searchAndFilterAreUpdatedCorrectly() = runTest {

        val viewModel = ProductListViewModel(repository)

        viewModel.updateSearchQuery("Gel")
        viewModel.updateFilter(ProductFilter.ARCHIVED)

        assertEquals("Gel", viewModel.uiState.value.searchQuery)
        assertEquals(
            ProductFilter.ARCHIVED,
            viewModel.uiState.value.filter
        )

        viewModel.clearSearch()

        assertEquals("", viewModel.uiState.value.searchQuery)
        assertEquals(
            ProductFilter.ARCHIVED,
            viewModel.uiState.value.filter
        )
    }

    @Test
    fun refreshFailurePreservesPreviouslyLoadedProducts() = runTest {

        repository.onGetProducts = {
            ApiResult.Success(listOf(product))
        }

        val viewModel = ProductListViewModel(repository)

        viewModel.refresh()
        advanceUntilIdle()

        repository.onGetProducts = {
            ApiResult.Failure("Network unavailable")
        }

        viewModel.refresh()
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(listOf(product), state.products)
        assertTrue(state.hasLoaded)
        assertFalse(state.isLoading)
        assertEquals("Network unavailable", state.errorMessage)
    }

    @Test
    fun repeatedRefreshDoesNotStartDuplicateRequest() = runTest {

        repository.onGetProducts = {
            delay(1000)
            ApiResult.Success(listOf(product))
        }

        val viewModel = ProductListViewModel(repository)

        viewModel.refresh()
        runCurrent()

        assertTrue(viewModel.uiState.value.isLoading)

        viewModel.refresh()
        viewModel.refresh()

        advanceUntilIdle()

        assertEquals(1, repository.listCalls.size)
        assertFalse(viewModel.uiState.value.isLoading)
        assertEquals(
            listOf(product),
            viewModel.uiState.value.products
        )
    }

    @Test
    fun unexpectedExceptionIsHandledAndRetryWorks() = runTest {

        repository.onGetProducts = {
            throw IOException("Connection failed")
        }

        val viewModel = ProductListViewModel(repository)

        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.hasLoaded)
        assertEquals(
            "Unable to load products",
            viewModel.uiState.value.errorMessage
        )

        repository.onGetProducts = {
            ApiResult.Success(listOf(product))
        }

        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.hasLoaded)
        assertNull(viewModel.uiState.value.errorMessage)
        assertEquals(
            listOf(product),
            viewModel.uiState.value.products
        )
        assertEquals(2, repository.listCalls.size)
    }
}