package com.example.orderflow.ui.manager.couriers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.ApiResult
import com.example.orderflow.domain.model.CourierAccountPolicy
import com.example.orderflow.domain.model.CourierInput
import com.example.orderflow.domain.model.CreatedCourier
import com.example.orderflow.domain.repository.CourierRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class CourierFormErrors(
    val firstName: String? = null,
    val lastName: String? = null,
    val phoneNumber: String? = null,
    val accessCode: String? = null,
    val password: String? = null,
    val confirmation: String? = null
)

internal data class CreateCourierUiState(
    val form: CourierInput = CourierInput("", "", ""),
    val confirmation: String = "",
    val errors: CourierFormErrors = CourierFormErrors(),
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val requiresListCheck: Boolean = false,
    // Kept only in memory until the credentials screen is closed.
    val createdCourier: CreatedCourier? = null
) {
    override fun toString(): String = "CreateCourierUiState(redacted)"

    val canSave: Boolean
        get() = !isSaving && !requiresListCheck && createdCourier == null
}

internal class CreateCourierViewModel(
    private val courierRepository: CourierRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateCourierUiState())
    val uiState = _uiState.asStateFlow()

    fun updateForm(transform: (CourierInput) -> CourierInput) {
        _uiState.update { state ->
            if (state.canSave) {
                val form = transform(state.form)
                state.copy(
                    form = form,
                    errors = CourierFormErrors(
                        firstName = state.errors.firstName.takeIf { form.firstName == state.form.firstName },
                        lastName = state.errors.lastName.takeIf { form.lastName == state.form.lastName },
                        phoneNumber = state.errors.phoneNumber.takeIf { form.phoneNumber == state.form.phoneNumber },
                        accessCode = state.errors.accessCode.takeIf { form.accessCode == state.form.accessCode },
                        password = state.errors.password.takeIf { form.password == state.form.password },
                        confirmation = state.errors.confirmation.takeIf { form.password == state.form.password }
                    ),
                    errorMessage = null
                )
            } else {
                state
            }
        }
    }

    fun updateConfirmation(value: String) {
        _uiState.update { if (it.canSave) it.copy(confirmation = value, errors = it.errors.copy(confirmation = null)) else it }
    }

    fun generatePassword() {
        if (!_uiState.value.canSave) return
        val value = CourierAccountPolicy.generate(18)
        updateForm { it.copy(password = value) }
        updateConfirmation(value)
    }

    fun createCourier() {
        val current = _uiState.value
        if (!current.canSave) return

        val input = CourierInput(
            firstName = current.form.firstName.trim(),
            lastName = current.form.lastName.trim(),
            phoneNumber = current.form.phoneNumber.trim(),
            accessCode = current.form.accessCode?.trim()?.takeIf { it.isNotEmpty() },
            password = current.form.password?.takeIf { it.isNotEmpty() }
        )
        val errors = CourierFormErrors(
            firstName = validateField(input.firstName, "First name", 100),
            lastName = validateField(input.lastName, "Last name", 100),
            phoneNumber = validateField(input.phoneNumber, "Phone number", 30),
            accessCode = if (input.accessCode != null && !CourierAccountPolicy.validCode(input.accessCode)) "Use 8–50 letters, digits, - or _." else null,
            password = if (input.password != null && !CourierAccountPolicy.validPassword(input.password)) "Use 12–128 characters." else null,
            confirmation = if ((input.password ?: "") != current.confirmation) "Passwords do not match." else null
        )
        if (errors != CourierFormErrors()) {
            _uiState.value = current.copy(errors = errors, errorMessage = null)
            return
        }

        _uiState.value = current.copy(isSaving = true, errors = errors, errorMessage = null)
        viewModelScope.launch {
            try {
                when (val result = courierRepository.createCourier(input)) {
                    is ApiResult.Success -> {
                        _uiState.value = CreateCourierUiState(createdCourier = result.data)
                    }

                    is ApiResult.Failure -> {
                        when (result.statusCode) {
                            400 -> showError("Invalid courier information. Check the fields.")
                            401, 403 -> showError(result.message)
                            409 -> showError(if (input.accessCode != null) "Access code is already in use." else "The courier could not be created. Please try again.")
                            429 -> showError(result.message)
                            else -> showUnconfirmedResult()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                showUnconfirmedResult()
            }
        }
    }

    fun dismissCredentials(): Boolean {
        val current = _uiState.value
        if (current.createdCourier == null) return false
        return _uiState.compareAndSet(current, CreateCourierUiState())
    }

    fun reset() {
        if (!_uiState.value.isSaving) {
            _uiState.value = CreateCourierUiState()
        }
    }

    private fun showError(message: String) {
        _uiState.update { it.copy(isSaving = false, errorMessage = message) }
    }

    private fun showUnconfirmedResult() {
        _uiState.update {
            it.copy(
                isSaving = false,
                requiresListCheck = true,
                errorMessage = "Courier creation could not be confirmed. Check the courier list before trying again."
            )
        }
    }

    private fun validateField(value: String, label: String, maxLength: Int): String? =
        when {
            value.isBlank() -> "$label is required."
            value.length > maxLength -> "$label must be at most $maxLength characters."
            else -> null
        }
}

internal class CreateCourierViewModelFactory(
    private val courierRepository: CourierRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass == CreateCourierViewModel::class.java)
        return CreateCourierViewModel(courierRepository) as T
    }
}
