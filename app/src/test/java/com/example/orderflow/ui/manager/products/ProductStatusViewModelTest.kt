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
class ProductStatusViewModelTest : ProductViewModelTestBase() {

    @Test
    fun productIsArchivedSuccessfully() = runTest {

        val archivedProduct = product.copy(
            isActive = false
        )

        repository.onArchiveProduct = {
            ApiResult.Success(archivedProduct)
        }

        val viewModel = ProductStatusViewModel(repository)

        viewModel.changeStatus(
            productId = product.id,
            archive = true
        )

        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(
            listOf(product.id),
            repository.archiveCalls
        )

        assertTrue(repository.restoreCalls.isEmpty())
        assertEquals(product.id, state.productId)
        assertEquals(archivedProduct, state.updatedProduct)
        assertFalse(state.isChanging)
        assertNull(state.errorMessage)
    }

    @Test
    fun productIsRestoredSuccessfully() = runTest {

        repository.onRestoreProduct = {
            ApiResult.Success(product)
        }

        val viewModel = ProductStatusViewModel(repository)

        viewModel.changeStatus(
            productId = product.id,
            archive = false
        )

        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(
            listOf(product.id),
            repository.restoreCalls
        )

        assertTrue(repository.archiveCalls.isEmpty())
        assertEquals(product, state.updatedProduct)
        assertFalse(state.isChanging)
        assertNull(state.errorMessage)
    }

    @Test
    fun repeatedStatusChangesAreBlockedUntilFeedbackIsCleared() = runTest {

        repository.onArchiveProduct = {
            delay(1000)

            ApiResult.Success(
                product.copy(isActive = false)
            )
        }

        repository.onRestoreProduct = {
            ApiResult.Success(product)
        }

        val viewModel = ProductStatusViewModel(repository)

        viewModel.changeStatus(product.id, true)

        runCurrent()

        assertTrue(viewModel.uiState.value.isChanging)

        viewModel.changeStatus(product.id, true)
        viewModel.changeStatus(product.id, false)
        viewModel.clearFeedback()

        assertTrue(viewModel.uiState.value.isChanging)

        advanceUntilIdle()

        viewModel.changeStatus(product.id, true)
        advanceUntilIdle()

        assertEquals(1, repository.archiveCalls.size)
        assertTrue(repository.restoreCalls.isEmpty())

        viewModel.clearFeedback()

        assertEquals(
            ProductStatusUiState(),
            viewModel.uiState.value
        )

        viewModel.changeStatus(product.id, false)
        advanceUntilIdle()

        assertEquals(1, repository.restoreCalls.size)
        assertEquals(product, viewModel.uiState.value.updatedProduct)
    }

    @Test
    fun backendErrorsAreDisplayedCorrectly() = runTest {

        val errors = listOf(
            404 to "Product was not found.",
            409 to "Product status conflict. Refresh product details.",
            null to "Unable to confirm the operation. Refresh product details before trying again.",
            500 to "Server error"
        )

        for ((statusCode, expectedMessage) in errors) {

            repository.onArchiveProduct = {
                ApiResult.Failure("Server error", statusCode)
            }

            val viewModel = ProductStatusViewModel(repository)

            viewModel.changeStatus(product.id, true)
            advanceUntilIdle()

            val state = viewModel.uiState.value

            assertFalse(state.isChanging)
            assertNull(state.updatedProduct)
            assertEquals(product.id, state.productId)
            assertEquals(expectedMessage, state.errorMessage)
        }

        assertEquals(4, repository.archiveCalls.size)
    }

    @Test
    fun incorrectResponsesAndNetworkExceptionAreRejected() = runTest {

        val handlers:
                List<suspend (String) -> ApiResult<com.example.orderflow.domain.model.Product>> =
            listOf(
                {
                    ApiResult.Success(
                        product.copy(
                            id = "wrong-id",
                            isActive = false
                        )
                    )
                },
                {
                    ApiResult.Success(product)
                },
                {
                    throw IOException("Connection lost")
                }
            )

        for (handler in handlers) {

            repository.onArchiveProduct = handler

            val viewModel = ProductStatusViewModel(repository)

            viewModel.changeStatus(product.id, true)
            advanceUntilIdle()

            val state = viewModel.uiState.value

            assertFalse(state.isChanging)
            assertNull(state.updatedProduct)

            assertEquals(
                "Unable to confirm the operation. Refresh product details before trying again.",
                state.errorMessage
            )
        }

        assertEquals(3, repository.archiveCalls.size)
    }
}