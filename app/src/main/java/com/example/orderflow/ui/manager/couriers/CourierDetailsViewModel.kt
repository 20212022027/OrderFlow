package com.example.orderflow.ui.manager.couriers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.*
import com.example.orderflow.domain.repository.CourierRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CourierDetailsViewModel(
    private val courierRepository: CourierRepository
) : ViewModel() {

    private val _uiState =
        MutableStateFlow(CourierDetailsUiState())

    val uiState = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var accountJob: Job? = null
    private val _accountState = MutableStateFlow(CourierAccountUiState())
    internal val accountState = _accountState.asStateFlow()

    internal fun dismissResetCredentials() {
        _accountState.update { it.copy(credentials = null) }
    }

    internal fun clearAccountState() {
        if (_accountState.value.busy) return
        accountJob?.cancel()
        _accountState.value = CourierAccountUiState()
    }

    private fun currentAccount(): CourierInfo? = _uiState.value.let { state ->
        state.courier?.takeIf { !state.isLoading && state.errorMessage == null && it.id == state.requestedId }
    }

    internal fun editAccount(input: CourierEditInput) = mutate { courier -> courierRepository.edit(courier.id, input) }
    internal fun resetAccount(password: String?, reason: String?) = mutate { courier -> courierRepository.reset(courier, password, reason) }
    internal fun changeAccount(action: CourierAccountAction, reason: String?) = mutate { courier -> courierRepository.change(courier.id, action, reason) }
    internal fun uploadPhoto(id: String, bytes: ByteArray, mime: String) {
        if (currentAccount()?.id != id) return
        mutate { courier -> courierRepository.uploadPhoto(courier.id, bytes, mime) }
    }
    internal fun removePhoto() = mutate { courier -> courierRepository.removePhoto(courier.id) }

    private fun mutate(block: suspend (CourierInfo) -> ApiResult<Any>) {
        val courier = currentAccount() ?: return
        if (_accountState.value.busy || _accountState.value.credentials != null) return
        _accountState.update { it.copy(busy = true, message = null, isError = false) }
        accountJob = viewModelScope.launch {
            try {
                val result = block(courier)
                ensureActive()
                if (_uiState.value.requestedId != courier.id) return@launch
                when (result) {
                    is ApiResult.Success -> _accountState.update { it.copy(busy = false,
                        message = if (result.data == false) "No changes detected." else "Account updated.",
                        credentials = result.data as? CreatedCourier, activity = emptyList(),
                        activityLoaded = false, hasMore = false, nextOffset = 0, revision = it.revision + 1) }
                    is ApiResult.Failure -> _accountState.update { it.copy(busy = false, isError = true,
                        message = when (result.statusCode) {
                            409 -> "Operation conflicts with account state, access code, orders or wallet. Check the details before retrying."
                            400 -> "Invalid request. Check the entered information. A reset password must differ from the current password."
                            413, 415 -> "Select a supported JPEG or PNG image within 2 MB."
                            null, in 500..599 -> "Result could not be confirmed. Refresh and verify the account before retrying. For password reset, use a new password only if necessary."
                            else -> result.message
                        }) }
                }
                refresh()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                _accountState.update { it.copy(busy = false, isError = true, message = "Result could not be confirmed. Refresh before retrying.") }
                refresh()
            }
        }
    }

    internal fun loadActivity(more: Boolean = false) {
        val courier = currentAccount() ?: return
        val old = _accountState.value
        if (old.busy || (more && !old.hasMore)) return
        _accountState.update { it.copy(busy = true, message = null, isError = false) }
        accountJob = viewModelScope.launch {
            try {
                val result = courierRepository.activity(courier.id, if (more) old.nextOffset else 0)
                ensureActive()
                if (_uiState.value.requestedId != courier.id) return@launch
                when (result) {
                    is ApiResult.Success -> _accountState.update { it.copy(busy = false, activityLoaded = true,
                        activity = if (more) (old.activity + result.data).distinctBy { row -> row.id } else result.data,
                        hasMore = result.data.size == 50, nextOffset = (if (more) old.nextOffset else 0) + result.data.size) }
                    is ApiResult.Failure -> _accountState.update { it.copy(busy = false, isError = true, message = result.message,
                        activity = if (result.statusCode in listOf(401, 403, 404)) emptyList() else it.activity,
                        activityLoaded = if (result.statusCode in listOf(401, 403, 404)) false else it.activityLoaded) }
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { _accountState.update { it.copy(busy = false, isError = true, message = "Unable to load activity.") } }
        }
    }

    internal suspend fun getPhoto(id: String): ApiResult<ByteArray> = courierRepository.photo(id)

    internal fun showPhotoError(message: String) {
        _accountState.update { it.copy(message = message, isError = true) }
    }

    fun loadCourier(courierId: String) {

        if (
            loadJob?.isActive == true &&
            _uiState.value.requestedId == courierId
        ) {
            return
        }

        if (_uiState.value.requestedId != courierId) {
            accountJob?.cancel()
            _accountState.value = CourierAccountUiState()
        }
        loadJob?.cancel()

        val previousCourier =
            _uiState.value.courier?.takeIf {
                it.id == courierId
            }

        _uiState.value = CourierDetailsUiState(
            requestedId = courierId,
            courier = previousCourier,
            isLoading = true
        )

        loadJob = viewModelScope.launch {

            try {

                val result =
                    courierRepository.getCourier(courierId)

                ensureActive()

                when (result) {

                    is ApiResult.Success -> {

                        if (result.data.id != courierId) {

                            showError(
                                "Invalid courier response"
                            )

                            return@launch
                        }

                        _uiState.update {

                            it.copy(
                                courier = result.data,
                                isLoading = false,
                                errorMessage = null,
                                isNotFound = false
                            )
                        }
                    }

                    is ApiResult.Failure -> {

                        when (result.statusCode) {

                            404 -> {

                                _accountState.value = CourierAccountUiState()
                                _uiState.update {

                                    it.copy(
                                        courier = null,
                                        isLoading = false,
                                        errorMessage = null,
                                        isNotFound = true
                                    )
                                }
                            }

                            403 -> {

                                _accountState.value = CourierAccountUiState()
                                _uiState.update {

                                    it.copy(
                                        courier = null,
                                        isLoading = false,
                                        errorMessage = "Access denied"
                                    )
                                }
                            }

                            401 -> {

                                _accountState.value = CourierAccountUiState()
                                _uiState.update {

                                    it.copy(
                                        courier = null,
                                        isLoading = false,
                                        errorMessage = "Session expired"
                                    )
                                }
                            }

                            else -> {

                                showError(result.message)
                            }
                        }
                    }
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                ensureActive()

                showError(
                    "Unable to load courier details"
                )
            }
        }
    }

    fun refresh() {

        if (_accountState.value.busy) return
        val courierId =
            _uiState.value.requestedId ?: return

        loadCourier(courierId)
    }

    private fun showError(message: String) {

        _uiState.update {

            it.copy(
                isLoading = false,
                errorMessage = message,
                isNotFound = false
            )
        }
    }
}

class CourierDetailsViewModelFactory(
    private val courierRepository: CourierRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (
            modelClass ==
            CourierDetailsViewModel::class.java
        ) {

            return CourierDetailsViewModel(
                courierRepository = courierRepository
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}