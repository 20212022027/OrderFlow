package com.example.orderflow.ui.manager.couriers

import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.model.CourierInfo
import com.example.orderflow.domain.model.CourierInput
import com.example.orderflow.domain.model.CreatedCourier
import com.example.orderflow.domain.model.UserRole
import com.example.orderflow.domain.repository.CourierRepository
import kotlinx.coroutines.CancellationException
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CourierReadTest {
    private val repository = FakeCourierRepository()
    private val alpha = courier("alpha", "Ada", "North", "555-0101")
    private val bravo = courier("bravo", "Ben", "South", "555-0102", active = false)

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun searchMatchesNamesAndPhoneAndCombinesWithStatusWithoutChangingCounts() {
        val state = CourierListUiState(couriers = listOf(bravo, alpha))
        assertEquals(listOf(alpha, bravo), state.filteredCouriers)
        for (query in listOf(" aDa ", "nOrTh", "ADA NORTH", "0101")) {
            assertEquals(listOf(alpha), state.copy(searchQuery = query).filteredCouriers)
        }
        assertEquals(listOf(alpha), state.copy(filter = CourierFilter.ACTIVE).filteredCouriers)
        assertEquals(listOf(bravo), state.copy(filter = CourierFilter.INACTIVE).filteredCouriers)
        val filtered = state.copy(searchQuery = "north", filter = CourierFilter.INACTIVE)
        assertTrue(filtered.filteredCouriers.isEmpty())
        assertEquals(2, filtered.totalCount)
        assertEquals(1, filtered.activeCount)
        assertEquals(1, filtered.inactiveCount)
    }

    @Test
    fun listKeepsSearchAndFilterThroughTemporaryErrorAndRetry() = runTest {
        val vm = CourierListViewModel(repository)
        repository.list = { ApiResult.Success(listOf(alpha, bravo)) }
        vm.refresh()
        advanceUntilIdle()
        vm.updateSearchQuery("south")
        vm.updateFilter(CourierFilter.INACTIVE)

        repository.list = { ApiResult.Failure("Offline") }
        vm.refresh()
        advanceUntilIdle()
        assertEquals("Offline", vm.uiState.value.errorMessage)
        assertEquals(listOf(bravo), vm.uiState.value.filteredCouriers)
        assertFalse(vm.uiState.value.isLoading)

        repository.list = { ApiResult.Success(listOf(alpha)) }
        vm.refresh()
        advanceUntilIdle()
        val state = vm.uiState.value
        assertNull(state.errorMessage)
        assertEquals("south", state.searchQuery)
        assertEquals(CourierFilter.INACTIVE, state.filter)
        assertTrue(state.filteredCouriers.isEmpty())
        assertEquals(1, state.totalCount)
    }

    @Test
    fun listDropsOldRowsWhenAccessIsLost() = runTest {
        val vm = CourierListViewModel(repository)
        for (status in listOf(401, 403)) {
            repository.list = { ApiResult.Success(listOf(alpha)) }
            vm.refresh()
            advanceUntilIdle()
            repository.list = { ApiResult.Failure("Access lost", status) }
            vm.refresh()
            advanceUntilIdle()
            val state = vm.uiState.value
            assertTrue(state.couriers.isEmpty())
            assertFalse(state.hasLoaded)
            assertEquals("Access lost", state.errorMessage)
        }
    }

    @Test
    fun cancelledListRequestCannotPublishAfterCreationRefreshStarts() = runTest {
        val vm = CourierListViewModel(repository)
        repository.list = {
            try {
                CompletableDeferred<ApiResult<List<CourierInfo>>>().await()
            } catch (_: CancellationException) {
                ApiResult.Success(listOf(bravo))
            }
        }
        vm.refresh()
        runCurrent()
        val fresh = CompletableDeferred<ApiResult<List<CourierInfo>>>()
        repository.list = { fresh.await() }

        vm.refreshAfterCreation(CourierCreationResult.CREATED)
        runCurrent()
        assertTrue(vm.uiState.value.isLoading)
        assertTrue(vm.uiState.value.couriers.isEmpty())

        fresh.complete(ApiResult.Success(listOf(alpha)))
        advanceUntilIdle()
        assertEquals(listOf(alpha), vm.uiState.value.couriers)
    }

    @Test
    fun switchingDetailIdClearsPreviouslyDisplayedCourierAndRejectsWrongResponse() = runTest {
        val vm = CourierDetailsViewModel(repository)
        repository.details = { ApiResult.Success(alpha) }
        vm.loadCourier(alpha.id)
        advanceUntilIdle()
        assertEquals(alpha, vm.uiState.value.courier)

        vm.loadCourier(bravo.id)
        assertNull(vm.uiState.value.courier)
        assertEquals(bravo.id, vm.uiState.value.requestedId)
        advanceUntilIdle()
        assertEquals("Invalid courier response", vm.uiState.value.errorMessage)
        assertNull(vm.uiState.value.courier)
    }

    @Test
    fun switchingDetailIdIgnoresCancelledResultAndCoalescesRepeatedLoad() = runTest {
        val vm = CourierDetailsViewModel(repository)
        val ids = mutableListOf<String>()
        val fresh = CompletableDeferred<ApiResult<CourierInfo>>()
        repository.details = { id ->
            ids += id
            if (id == alpha.id) {
                try {
                    CompletableDeferred<ApiResult<CourierInfo>>().await()
                } catch (_: CancellationException) {
                    ApiResult.Success(alpha)
                }
            } else {
                fresh.await()
            }
        }

        vm.loadCourier(alpha.id)
        runCurrent()
        vm.loadCourier(bravo.id)
        vm.loadCourier(bravo.id)
        runCurrent()
        assertEquals(listOf(alpha.id, bravo.id), ids)
        assertNull(vm.uiState.value.courier)
        assertTrue(vm.uiState.value.isLoading)
        fresh.complete(ApiResult.Success(bravo))
        advanceUntilIdle()
        assertEquals(bravo, vm.uiState.value.courier)
    }

    @Test
    fun detailRefreshKeepsSameCourierForNetworkErrorButClearsItFor404401And403() = runTest {
        val vm = CourierDetailsViewModel(repository)
        repository.details = { ApiResult.Success(alpha) }
        vm.loadCourier(alpha.id)
        advanceUntilIdle()

        repository.details = { ApiResult.Failure("Offline") }
        vm.refresh()
        advanceUntilIdle()
        assertEquals(alpha, vm.uiState.value.courier)
        assertEquals("Offline", vm.uiState.value.errorMessage)

        for ((status, expected) in listOf(404 to null, 401 to "Session expired", 403 to "Access denied")) {
            repository.details = { ApiResult.Success(alpha) }
            vm.refresh()
            advanceUntilIdle()
            assertEquals(alpha, vm.uiState.value.courier)
            assertNull(vm.uiState.value.errorMessage)

            repository.details = { ApiResult.Failure("Request rejected", status) }
            vm.refresh()
            advanceUntilIdle()
            val state = vm.uiState.value
            assertEquals(status == 404, state.isNotFound)
            assertEquals(expected, state.errorMessage)
            assertNull(state.courier)
            assertFalse(state.isLoading)
        }
    }

    private class FakeCourierRepository : CourierRepository {
        override suspend fun edit(id: String, input: CourierEditInput): ApiResult<Boolean> = error("Unexpected account operation")
        override suspend fun reset(courier: CourierInfo, password: String?, reason: String?): ApiResult<CreatedCourier> = error("Unexpected account operation")
        override suspend fun change(id: String, action: CourierAccountAction, reason: String?): ApiResult<Boolean> = error("Unexpected account operation")
        override suspend fun activity(id: String, offset: Int): ApiResult<List<CourierActivity>> = error("Unexpected account operation")
        override suspend fun photo(id: String): ApiResult<ByteArray> = error("Unexpected account operation")
        override suspend fun uploadPhoto(id: String, bytes: ByteArray, mime: String): ApiResult<Boolean> = error("Unexpected account operation")
        override suspend fun removePhoto(id: String): ApiResult<Boolean> = error("Unexpected account operation")

        var list: suspend () -> ApiResult<List<CourierInfo>> = { error("Unexpected list request") }
        var details: suspend (String) -> ApiResult<CourierInfo> = { error("Unexpected detail request") }

        override suspend fun getCouriers(): ApiResult<List<CourierInfo>> = list()
        override suspend fun getCourier(courierId: String): ApiResult<CourierInfo> = details(courierId)
        override suspend fun createCourier(input: CourierInput): ApiResult<CreatedCourier> =
            error("Unexpected create request")
    }

    private fun courier(id: String, first: String, last: String, phone: String, active: Boolean = true) =
        CourierInfo(id, first, last, phone, "fake-code", UserRole.COURIER, active, false)
}
