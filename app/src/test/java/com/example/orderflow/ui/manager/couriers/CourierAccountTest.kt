package com.example.orderflow.ui.manager.couriers

import com.example.orderflow.data.remote.dto.*
import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.repository.CourierRepository
import com.google.gson.Gson
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Before
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CourierAccountTest {
    @Before fun setup() { Dispatchers.setMain(StandardTestDispatcher()) }
    @After fun teardown() { Dispatchers.resetMain() }

    private val active = CourierInfo("active", "Ada", "North", "000", "active-code", UserRole.COURIER, true, false)
    private val suspended = active.copy(id = "suspended", isActive = false, accountStatus = CourierAccountStatus.SUSPENDED)
    private val archived = suspended.copy(id = "archived", accountStatus = CourierAccountStatus.ARCHIVED)

    @Test fun statusFiltersSeparateArchivedAndSuspended() {
        val state = CourierListUiState(couriers = listOf(active, suspended, archived))
        assertEquals(1, state.activeCount)
        assertEquals(1, state.suspendedCount)
        assertEquals(1, state.archivedCount)
        assertEquals(listOf(suspended), state.copy(filter = CourierFilter.SUSPENDED).filteredCouriers)
        assertEquals(listOf(archived), state.copy(filter = CourierFilter.ARCHIVED).filteredCouriers)
    }

    @Test fun allowedActionsMatchAccountLifecycle() {
        assertEquals(listOf(CourierAccountAction.SUSPEND, CourierAccountAction.ARCHIVE), CourierAccountPolicy.actions(CourierAccountStatus.ACTIVE))
        assertEquals(listOf(CourierAccountAction.UNSUSPEND, CourierAccountAction.ARCHIVE), CourierAccountPolicy.actions(CourierAccountStatus.SUSPENDED))
        assertEquals(listOf(CourierAccountAction.RESTORE), CourierAccountPolicy.actions(CourierAccountStatus.ARCHIVED))
    }

    @Test fun credentialPolicyMatchesBackend() {
        assertTrue(CourierAccountPolicy.validCode("Abc123_-"))
        assertFalse(CourierAccountPolicy.validCode("invalid@code"))
        assertFalse(CourierAccountPolicy.validCode("a".repeat(51)))
        assertTrue(CourierAccountPolicy.validCode(CourierAccountPolicy.generate(9)))
        assertTrue(CourierAccountPolicy.validPassword(CourierAccountPolicy.generate(18)))
        assertFalse(CourierAccountPolicy.validPassword(" ".repeat(12)))
        assertFalse(CourierAccountPolicy.validPassword("a".repeat(129)))
    }

    @Test fun dtoPreservesLifecycleAndTimestamps() {
        val json = """{"id":"x","firstName":"A","lastName":"B","phoneNumber":"000","accessCode":"test-code","role":"COURIER","isActive":false,"mustChangePassword":true,"accountStatus":"ARCHIVED","createdAt":"2026-12-14T10:00:00Z","archivedAt":"2026-12-14T11:00:00Z"}"""
        val model = Gson().fromJson(json, CourierResponseDto::class.java).toDomain()
        assertEquals(CourierAccountStatus.ARCHIVED, model.accountStatus)
        assertEquals("2026-12-14T10:00:00Z", model.createdAt)
        assertNull(model.lastLoginAt)
        assertEquals("2026-12-14T11:00:00Z", model.archivedAt)
        assertTrue(runCatching { Gson().fromJson(json.replace("ARCHIVED", "ACTIVE"), CourierResponseDto::class.java).toDomain() }.isFailure)
    }

    @Test fun createRequestKeepsManualPasswordAndOmitsAutomaticFields() {
        val auto = Gson().toJson(CourierInput("A", "B", "000").toRequestDto())
        assertFalse(auto.contains("password"))
        assertFalse(auto.contains("accessCode"))
        val manual = CourierInput(" A ", " B ", " 000 ", " test-code ", "  test-password  ").toRequestDto()
        assertEquals("test-code", manual.accessCode)
        assertTrue(manual.password == "  test-password  ")
    }

    @Test fun mutationBlocksDuplicateRequestsAndRefreshesAccount() = runTest {
        val repo = Fake(active)
        val vm = CourierDetailsViewModel(repo)
        vm.loadCourier(active.id)
        advanceUntilIdle()
        vm.changeAccount(CourierAccountAction.SUSPEND, "Test")
        runCurrent()
        vm.changeAccount(CourierAccountAction.SUSPEND, "Test")
        assertTrue(vm.accountState.value.busy)
        assertEquals(1, repo.changes)
        repo.current = active.copy(isActive = false, accountStatus = CourierAccountStatus.SUSPENDED)
        repo.changeResult.complete(ApiResult.Success(true))
        advanceUntilIdle()
        assertFalse(vm.accountState.value.busy)
        assertEquals(CourierAccountStatus.SUSPENDED, vm.uiState.value.courier?.accountStatus)
    }

    @Test fun resetCredentialsAreKeptOnlyUntilDismissed() = runTest {
        val repo = Fake(active)
        val vm = CourierDetailsViewModel(repo)
        vm.loadCourier(active.id)
        advanceUntilIdle()
        vm.resetAccount(null, null)
        advanceUntilIdle()
        assertNotNull(vm.accountState.value.credentials)
        vm.dismissResetCredentials()
        assertNull(vm.accountState.value.credentials)
    }

    @Test fun conflictRefreshesWithoutAutomaticRetry() = runTest {
        val repo = Fake(active)
        val vm = CourierDetailsViewModel(repo)
        vm.loadCourier(active.id)
        advanceUntilIdle()
        repo.changeResult.complete(ApiResult.Failure("Conflict", 409))
        vm.changeAccount(CourierAccountAction.ARCHIVE, "Test")
        advanceUntilIdle()
        assertTrue(vm.accountState.value.isError)
        assertEquals(1, repo.changes)
        assertFalse(vm.accountState.value.busy)
        assertEquals(CourierAccountStatus.ACTIVE, vm.uiState.value.courier?.accountStatus)
    }

    @Test fun activityUsesPaginationAndResetsWhenTargetChanges() = runTest {
        val repo = Fake(active)
        val vm = CourierDetailsViewModel(repo)
        vm.loadCourier(active.id)
        advanceUntilIdle()
        vm.loadActivity()
        advanceUntilIdle()
        assertEquals(50, vm.accountState.value.activity.size)
        assertTrue(vm.accountState.value.hasMore)
        vm.loadActivity(true)
        advanceUntilIdle()
        assertEquals(listOf(0, 50), repo.offsets)
        assertEquals(51, vm.accountState.value.activity.size)
        assertFalse(vm.accountState.value.hasMore)
        repo.current = suspended
        vm.loadCourier(suspended.id)
        advanceUntilIdle()
        assertTrue(vm.accountState.value.activity.isEmpty())
    }

    private class Fake(var current: CourierInfo) : CourierRepository {
        var changes = 0
        val offsets = mutableListOf<Int>()
        val changeResult = CompletableDeferred<ApiResult<Boolean>>()
        override suspend fun getCouriers() = ApiResult.Success(listOf(current))
        override suspend fun getCourier(courierId: String) = ApiResult.Success(current)
        override suspend fun createCourier(input: CourierInput): ApiResult<CreatedCourier> = error("Unexpected create")
        override suspend fun edit(id: String, input: CourierEditInput): ApiResult<Boolean> = ApiResult.Success(true)
        override suspend fun reset(courier: CourierInfo, password: String?, reason: String?) = ApiResult.Success(CreatedCourier(courier.id, courier.firstName, courier.lastName, courier.accessCode, "test-password-123", UserRole.COURIER, true))
        override suspend fun change(id: String, action: CourierAccountAction, reason: String?): ApiResult<Boolean> { changes++; return changeResult.await() }
        override suspend fun activity(id: String, offset: Int): ApiResult<List<CourierActivity>> {
            offsets += offset
            val count = if (offset == 0) 50 else 1
            return ApiResult.Success(List(count) { CourierActivity((offset + it).toString(), "manager", "EDITED", "", null, "2026-12-14T10:00:00Z") })
        }
        override suspend fun photo(id: String): ApiResult<ByteArray> = error("Unexpected photo")
        override suspend fun uploadPhoto(id: String, bytes: ByteArray, mime: String): ApiResult<Boolean> = error("Unexpected photo upload")
        override suspend fun removePhoto(id: String): ApiResult<Boolean> = error("Unexpected photo removal")
    }
}
