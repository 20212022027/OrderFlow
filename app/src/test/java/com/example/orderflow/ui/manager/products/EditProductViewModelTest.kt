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
class EditProductViewModelTest : ProductViewModelTestBase() {

    @Test
    fun initializationPopulatesFormAndBlocksUnchangedSave() = runTest {

        val viewModel = EditProductViewModel(repository)

        viewModel.initialize(product)

        val state = viewModel.uiState.value

        assertEquals(product.id, state.productId)
        assertEquals(validForm, state.form)
        assertEquals(state.originalForm, state.form)
        assertEquals("15.50", state.form.price)
        assertFalse(state.hasChanges)

        viewModel.updateProduct()
        advanceUntilIdle()

        assertTrue(repository.updateCalls.isEmpty())
    }

    @Test
    fun invalidChangesDoNotSendRequest() = runTest {

        val viewModel = EditProductViewModel(repository)

        viewModel.initialize(product)

        viewModel.updateForm {
            it.copy(price = "-15")
        }

        viewModel.updateProduct()
        advanceUntilIdle()

        assertTrue(repository.updateCalls.isEmpty())
        assertTrue(viewModel.uiState.value.hasChanges)
        assertFalse(viewModel.uiState.value.isSaving)

        assertEquals(
            "Enter a valid positive price with up to 2 decimal places",
            viewModel.uiState.value.errorMessage
        )
    }

    @Test
    fun updatePreservesIdAndBlocksDuplicateRequests() = runTest {

        val updated = product.copy(
            name = "Updated Gel",
            price = 1875L
        )

        repository.onUpdateProduct = { _, _ ->
            delay(1000)
            ApiResult.Success(updated)
        }

        val viewModel = EditProductViewModel(repository)

        viewModel.initialize(product)

        val editedForm = validForm.copy(
            name = "Updated Gel",
            price = "18.75"
        )

        viewModel.updateForm { editedForm }

        assertTrue(viewModel.uiState.value.hasChanges)

        viewModel.updateProduct()
        runCurrent()

        assertTrue(viewModel.uiState.value.isSaving)

        viewModel.updateProduct()
        viewModel.reset()

        viewModel.updateForm {
            it.copy(name = "Unexpected change")
        }

        assertEquals(editedForm, viewModel.uiState.value.form)

        advanceUntilIdle()

        viewModel.updateProduct()
        advanceUntilIdle()

        assertEquals(
            listOf(product.id to editedForm.toProductInput()),
            repository.updateCalls
        )

        assertEquals(
            updated,
            viewModel.uiState.value.updatedProduct
        )

        assertFalse(viewModel.uiState.value.isSaving)
        assertNull(viewModel.uiState.value.errorMessage)

        viewModel.reset()

        assertEquals(
            EditProductUiState(),
            viewModel.uiState.value
        )
    }

    @Test
    fun backendErrorsPreserveUnsavedChanges() = runTest {

        val errors = listOf(
            400 to "Invalid product information. Check the fields.",
            404 to "Product was not found.",
            409 to "Product update conflict. Check the article and product status.",
            null to "Unable to confirm the update. Refresh product details before trying again.",
            500 to "Server error"
        )

        val editedForm = validForm.copy(
            name = "Updated Gel"
        )

        for ((statusCode, expectedMessage) in errors) {

            repository.onUpdateProduct = { _, _ ->
                ApiResult.Failure("Server error", statusCode)
            }

            val viewModel = EditProductViewModel(repository)

            viewModel.initialize(product)
            viewModel.updateForm { editedForm }
            viewModel.updateProduct()

            advanceUntilIdle()

            val state = viewModel.uiState.value

            assertEquals(expectedMessage, state.errorMessage)
            assertEquals(editedForm, state.form)
            assertTrue(state.hasChanges)
            assertFalse(state.isSaving)
            assertNull(state.updatedProduct)
        }

        assertEquals(5, repository.updateCalls.size)
    }

    @Test
    fun incorrectResponseIdAndNetworkExceptionAreHandled() = runTest {

        val handlers:
                List<suspend (String, com.example.orderflow.domain.model.ProductInput) ->
                ApiResult<com.example.orderflow.domain.model.Product>> =
            listOf(
                { _, _ ->
                    ApiResult.Success(
                        product.copy(id = "wrong-id")
                    )
                },
                { _, _ ->
                    throw IOException("Connection lost")
                }
            )

        for (handler in handlers) {

            repository.onUpdateProduct = handler

            val viewModel = EditProductViewModel(repository)

            viewModel.initialize(product)

            viewModel.updateForm {
                it.copy(name = "Updated Gel")
            }

            viewModel.updateProduct()
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.updatedProduct)
            assertFalse(viewModel.uiState.value.isSaving)

            assertEquals(
                "Unable to confirm the update. Refresh product details before trying again.",
                viewModel.uiState.value.errorMessage
            )
        }

        assertEquals(2, repository.updateCalls.size)
    }
}