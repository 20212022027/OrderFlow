package com.example.orderflow.ui.manager.couriers

import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.model.CourierInfo
import com.example.orderflow.domain.model.CourierInput
import com.example.orderflow.domain.model.CreatedCourier
import com.example.orderflow.domain.model.UserRole
import com.example.orderflow.domain.repository.CourierRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CreateCourierViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val repository = FakeCourierRepository()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun validationMatchesServerAndSendsTrimmedValuesAtLengthLimits() = runTest {
        val viewModel = CreateCourierViewModel(repository)
        viewModel.updateForm { CourierInput("  ", "x".repeat(101), "1".repeat(31)) }
        viewModel.createCourier()
        advanceUntilIdle()

        assertTrue(repository.createCalls.isEmpty())
        val errors = viewModel.uiState.value.errors
        assertNotNull(errors.firstName)
        assertNotNull(errors.lastName)
        assertNotNull(errors.phoneNumber)

        repository.createResult.complete(ApiResult.Success(createdCourier))
        val input = CourierInput("x".repeat(100), "y".repeat(100), "+1 (202) 555-0100".padEnd(30, '1'))
        viewModel.updateForm { CourierInput(" ${input.firstName} ", " ${input.lastName} ", " ${input.phoneNumber} ") }
        viewModel.createCourier()
        advanceUntilIdle()

        assertEquals(listOf(input), repository.createCalls)
    }

    @Test
    fun pendingRequestBlocksDuplicateSavesEditsAndDiscard() = runTest {
        val viewModel = CreateCourierViewModel(repository)
        viewModel.updateForm { input }
        viewModel.createCourier()
        runCurrent()

        assertTrue(viewModel.uiState.value.isSaving)
        viewModel.createCourier()
        viewModel.updateForm { it.copy(firstName = "Changed") }
        viewModel.reset()
        assertEquals(input, viewModel.uiState.value.form)

        repository.createResult.complete(ApiResult.Success(createdCourier))
        advanceUntilIdle()

        viewModel.createCourier()
        assertFalse(viewModel.uiState.value.isSaving)
        assertSame(createdCourier, viewModel.uiState.value.createdCourier)
        assertEquals(listOf(input), repository.createCalls)

        assertTrue(viewModel.dismissCredentials())
        assertEquals(CreateCourierUiState(), viewModel.uiState.value)
        assertFalse(viewModel.dismissCredentials())
    }

    @Test
    fun ambiguousResultsBlockAnotherPostUntilTheFormIsClosed() = runTest {
        for (status in listOf(null, 201, 500, 503)) {
            val fake = FakeCourierRepository()
            fake.createResult.complete(ApiResult.Failure("Fake failure", status))
            val viewModel = CreateCourierViewModel(fake)
            viewModel.updateForm { input }
            viewModel.createCourier()
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.requiresListCheck)
            assertFalse(viewModel.uiState.value.isSaving)
            viewModel.updateForm { it.copy(firstName = "Changed") }
            viewModel.createCourier()
            advanceUntilIdle()

            assertEquals(listOf(input), fake.createCalls)
        }
    }

    @Test
    fun rejectedRequestsKeepTheFormEditableAndShowTheError() = runTest {
        val cases = listOf(
            Triple(400, "Fake bad request", "Invalid courier information. Check the fields."),
            Triple(401, "Fake expired session", "Fake expired session"),
            Triple(403, "Fake forbidden request", "Fake forbidden request"),
            Triple(409, "Fake conflict", "The courier could not be created. Please try again.")
        )
        for ((status, message, expectedError) in cases) {
            val fake = FakeCourierRepository()
            fake.createResult.complete(ApiResult.Failure(message, status))
            val viewModel = CreateCourierViewModel(fake)
            viewModel.updateForm { input }
            viewModel.createCourier()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertTrue(state.canSave)
            assertEquals(input, state.form)
            assertEquals(expectedError, state.errorMessage)
        }
    }

    @Test
    fun confirmedCreationReplacesAnInFlightRefreshAndShowsTheNewAccount() = runTest {
        val listViewModel = CourierListViewModel(repository)
        val staleResult = CompletableDeferred<ApiResult<List<CourierInfo>>>()
        repository.listResult = staleResult
        listViewModel.updateSearchQuery("Old search")
        listViewModel.updateFilter(CourierFilter.INACTIVE)
        listViewModel.refresh()
        runCurrent()

        repository.listResult = CompletableDeferred(ApiResult.Success(listOf(courierInfo)))
        listViewModel.refreshAfterCreation(CourierCreationResult.CREATED)
        advanceUntilIdle()
        staleResult.complete(ApiResult.Success(emptyList()))
        advanceUntilIdle()

        val state = listViewModel.uiState.value
        assertEquals("", state.searchQuery)
        assertEquals(CourierFilter.ALL, state.filter)
        assertEquals(listOf(courierInfo), state.filteredCouriers)
        assertEquals(1, state.totalCount)
        assertEquals(1, state.activeCount)
        assertEquals(0, state.inactiveCount)
    }

    @Test
    fun unconfirmedCreationRequiresSuccessfulReadBeforeAnotherFormCanOpen() = runTest {
        val viewModel = CourierListViewModel(repository)
        repository.listResult = CompletableDeferred(ApiResult.Failure("Fake GET failure"))
        viewModel.updateFilter(CourierFilter.INACTIVE)
        viewModel.refreshAfterCreation(CourierCreationResult.UNCONFIRMED)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.canAddCourier)
        repository.listResult = CompletableDeferred(ApiResult.Success(emptyList()))
        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.canAddCourier)
        assertEquals(CourierFilter.INACTIVE, viewModel.uiState.value.filter)
    }

    @Test
    fun manualCredentialsRequireMatchingConfirmationAndPreservePasswordWhitespace() = runTest {
        val vm = CreateCourierViewModel(repository)
        val password = "  test-password  "
        vm.updateForm { input.copy(accessCode = "  ManualCode01  ", password = password) }
        vm.updateConfirmation("different")
        vm.createCourier()
        advanceUntilIdle()
        assertTrue(repository.createCalls.isEmpty())
        assertNotNull(vm.uiState.value.errors.confirmation)
        repository.createResult.complete(ApiResult.Success(createdCourier))
        vm.updateConfirmation(password)
        vm.createCourier()
        advanceUntilIdle()
        assertEquals(listOf(input.copy(accessCode = "ManualCode01", password = password)), repository.createCalls)
        assertEquals("", vm.uiState.value.confirmation)
        assertNull(vm.uiState.value.form.password)
    }

    @Test
    fun invalidManualCredentialsDoNotReachRepository() = runTest {
        val vm = CreateCourierViewModel(repository)
        vm.updateForm { input.copy(accessCode = "invalid@code", password = "short") }
        vm.updateConfirmation("short")
        vm.createCourier()
        advanceUntilIdle()
        assertNotNull(vm.uiState.value.errors.accessCode)
        assertNotNull(vm.uiState.value.errors.password)
        assertTrue(repository.createCalls.isEmpty())
    }

    @Test
    fun generatedPasswordIsValidAndConfirmationIsFilled() = runTest {
        val vm = CreateCourierViewModel(repository)
        vm.generatePassword()
        val state = vm.uiState.value
        val password = requireNotNull(state.form.password)
        assertTrue(CourierAccountPolicy.validPassword(password))
        assertTrue(state.confirmation == password)
        assertFalse(state.toString().contains(password))
        vm.reset()
        assertNull(vm.uiState.value.form.password)
    }

    private class FakeCourierRepository : CourierRepository {
        override suspend fun edit(id: String, input: CourierEditInput): ApiResult<Boolean> = error("Unexpected account operation")
        override suspend fun reset(courier: CourierInfo, password: String?, reason: String?): ApiResult<CreatedCourier> = error("Unexpected account operation")
        override suspend fun change(id: String, action: CourierAccountAction, reason: String?): ApiResult<Boolean> = error("Unexpected account operation")
        override suspend fun activity(id: String, offset: Int): ApiResult<List<CourierActivity>> = error("Unexpected account operation")
        override suspend fun photo(id: String): ApiResult<ByteArray> = error("Unexpected account operation")
        override suspend fun uploadPhoto(id: String, bytes: ByteArray, mime: String): ApiResult<Boolean> = error("Unexpected account operation")
        override suspend fun removePhoto(id: String): ApiResult<Boolean> = error("Unexpected account operation")

        val createCalls = mutableListOf<CourierInput>()
        val createResult = CompletableDeferred<ApiResult<CreatedCourier>>()
        var listResult = CompletableDeferred<ApiResult<List<CourierInfo>>>()

        override suspend fun getCouriers(): ApiResult<List<CourierInfo>> = listResult.await()

        override suspend fun getCourier(courierId: String): ApiResult<CourierInfo> =
            error("Unexpected getCourier call")

        override suspend fun createCourier(input: CourierInput): ApiResult<CreatedCourier> {
            createCalls += input
            return createResult.await()
        }
    }

    private companion object {
        val input = CourierInput("Test", "Courier", "+1 202-555-0100")
        val createdCourier = CreatedCourier(
            userId = "test-courier-id",
            firstName = input.firstName,
            lastName = input.lastName,
            accessCode = "fake-access-code",
            temporaryPassword = "fake-temporary-password",
            role = UserRole.COURIER,
            mustChangePassword = true
        )
        val courierInfo = CourierInfo(
            id = createdCourier.userId,
            firstName = input.firstName,
            lastName = input.lastName,
            phoneNumber = input.phoneNumber,
            accessCode = createdCourier.accessCode,
            role = UserRole.COURIER,
            isActive = true,
            mustChangePassword = true
        )
    }
}
