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
class CreateProductViewModelTest : ProductViewModelTestBase() {

    @Test
    fun invalidFormDoesNotSendRequest() = runTest {

        val viewModel = CreateProductViewModel(repository)

        viewModel.createProduct()
        advanceUntilIdle()

        assertTrue(repository.createCalls.isEmpty())
        assertFalse(viewModel.uiState.value.isSaving)
        assertEquals(
            "Product name is required",
            viewModel.uiState.value.errorMessage
        )
    }

    @Test
    fun validProductIsCreatedSuccessfully() = runTest {

        repository.onCreateProduct = {
            ApiResult.Success(product)
        }

        val viewModel = CreateProductViewModel(repository)

        viewModel.updateForm { validForm }
        viewModel.createProduct()
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(
            listOf(validForm.toProductInput()),
            repository.createCalls
        )

        assertEquals(product, state.createdProduct)
        assertFalse(state.isSaving)
        assertNull(state.errorMessage)
    }

    @Test
    fun repeatedSaveAndFormChangesAreBlockedDuringRequest() = runTest {

        repository.onCreateProduct = {
            delay(1000)
            ApiResult.Success(product)
        }

        val viewModel = CreateProductViewModel(repository)

        viewModel.updateForm { validForm }
        viewModel.createProduct()

        runCurrent()

        assertTrue(viewModel.uiState.value.isSaving)

        viewModel.createProduct()

        viewModel.updateForm {
            it.copy(name = "Changed name")
        }

        viewModel.reset()

        assertEquals(validForm, viewModel.uiState.value.form)

        advanceUntilIdle()

        viewModel.createProduct()
        advanceUntilIdle()

        assertEquals(1, repository.createCalls.size)
        assertEquals(product, viewModel.uiState.value.createdProduct)

        viewModel.reset()

        assertEquals(
            CreateProductUiState(),
            viewModel.uiState.value
        )
    }

    @Test
    fun backendErrorsAreDisplayedCorrectly() = runTest {

        val errors = listOf(
            400 to "Invalid product information. Check the fields.",
            409 to "This article already exists. Check the product catalog.",
            null to "Unable to confirm creation. Check the catalog before trying again.",
            500 to "Server error"
        )

        for ((statusCode, expectedMessage) in errors) {

            repository.onCreateProduct = {
                ApiResult.Failure("Server error", statusCode)
            }

            val viewModel = CreateProductViewModel(repository)

            viewModel.updateForm { validForm }
            viewModel.createProduct()
            advanceUntilIdle()

            val state = viewModel.uiState.value

            assertEquals(expectedMessage, state.errorMessage)
            assertFalse(state.isSaving)
            assertNull(state.createdProduct)
            assertEquals(validForm, state.form)
        }

        assertEquals(4, repository.createCalls.size)
    }

    @Test
    fun networkExceptionDoesNotAutomaticallyRetryCreation() = runTest {

        repository.onCreateProduct = {
            throw IOException("Connection lost")
        }

        val viewModel = CreateProductViewModel(repository)

        viewModel.updateForm { validForm }
        viewModel.createProduct()
        advanceUntilIdle()

        val state = viewModel.uiState.value

        assertEquals(1, repository.createCalls.size)
        assertFalse(state.isSaving)
        assertNull(state.createdProduct)
        assertEquals(validForm, state.form)

        assertEquals(
            "Unable to confirm creation. Check the catalog before trying again.",
            state.errorMessage
        )
    }
}