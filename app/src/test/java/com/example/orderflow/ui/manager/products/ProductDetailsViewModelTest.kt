package com.example.orderflow.ui.manager.products

import com.example.orderflow.domain.model.ApiResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProductDetailsViewModelTest : ProductViewModelTestBase() {

    @Test
    fun productDetailsAreLoadedSuccessfully() = runTest {

        repository.onGetProduct = {
            ApiResult.Success(product)
        }

        val viewModel = ProductDetailsViewModel(repository)

        viewModel.loadProduct(product.id)
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(listOf(product.id), repository.detailsCalls)
        assertEquals(product.id, state.productId)
        assertEquals(product, state.product)
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }

    @Test
    fun notFoundErrorRemovesPreviouslyLoadedProduct() = runTest {

        repository.onGetProduct = {
            ApiResult.Success(product)
        }

        val viewModel = ProductDetailsViewModel(repository)

        viewModel.loadProduct(product.id)
        advanceUntilIdle()

        repository.onGetProduct = {
            ApiResult.Failure("Not found", 404)
        }

        viewModel.loadProduct(product.id)
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertNull(state.product)
        assertFalse(state.isLoading)
        assertEquals(
            "Product was not found",
            state.errorMessage
        )
    }

    @Test
    fun networkFailurePreservesPreviouslyLoadedProduct() = runTest {

        repository.onGetProduct = {
            ApiResult.Success(product)
        }

        val viewModel = ProductDetailsViewModel(repository)

        viewModel.loadProduct(product.id)
        advanceUntilIdle()

        repository.onGetProduct = {
            ApiResult.Failure("Connection unavailable")
        }

        viewModel.loadProduct(product.id)
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(product, state.product)
        assertFalse(state.isLoading)
        assertEquals(
            "Connection unavailable",
            state.errorMessage
        )
    }

    @Test
    fun switchingProductsCancelsPreviousRequest() = runTest {

        val secondProduct = product.copy(
            id = "product-2",
            name = "Kitchen Spray"
        )

        repository.onGetProduct = { id ->

            if (id == product.id) {
                delay(1000)
                ApiResult.Success(product)
            } else {
                ApiResult.Success(secondProduct)
            }
        }

        val viewModel = ProductDetailsViewModel(repository)

        viewModel.loadProduct(product.id)
        runCurrent()

        viewModel.loadProduct(secondProduct.id)

        assertNull(viewModel.uiState.value.product)

        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(
            listOf(product.id, secondProduct.id),
            repository.detailsCalls
        )

        assertEquals(secondProduct.id, state.productId)
        assertEquals(secondProduct, state.product)
        assertFalse(state.isLoading)
        assertNull(state.errorMessage)
    }

    @Test
    fun responseWithIncorrectProductIdIsRejected() = runTest {

        repository.onGetProduct = {
            ApiResult.Success(
                product.copy(id = "wrong-id")
            )
        }

        val viewModel = ProductDetailsViewModel(repository)

        viewModel.loadProduct(product.id)
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertNull(state.product)
        assertFalse(state.isLoading)
        assertEquals(
            "Unable to load product details",
            state.errorMessage
        )
    }
}