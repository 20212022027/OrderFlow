
package com.example.orderflow.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.orderflow.domain.model.AuthResult
import com.example.orderflow.domain.model.AuthSession
import com.example.orderflow.domain.model.UserRole
import com.example.orderflow.domain.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine

class AuthViewModel(
    private val authRepository: AuthRepository,
    private val sessionInvalidated: StateFlow<Boolean> =
        MutableStateFlow(false)
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        AuthUiState()
    )

    val uiState: StateFlow<AuthUiState> =
        _uiState.asStateFlow()


    init {

        observeSessionInvalidation()

        restoreSession()
    }

    private fun observeSessionInvalidation() {

        viewModelScope.launch {

            combine(
                sessionInvalidated,
                _uiState
            ) { _, _ -> Unit }

                .collect {

                    val current = _uiState.value

                    val isAuthenticated =
                        current.screen is AuthScreen.Manager ||
                                current.screen is AuthScreen.Courier

                    if (
                        sessionInvalidated.value &&
                        isAuthenticated &&
                        !current.isLoading
                    ) {

                        _uiState.value = AuthUiState(
                            screen = AuthScreen.Login,

                            errorMessage =
                                "Your session has expired. " +
                                        "Please sign in again."
                        )
                    }
                }
        }
    }


    fun restoreSession() {

        val screen = _uiState.value.screen

        if (screen != AuthScreen.CheckingSession &&
            screen != AuthScreen.RestoreFailed
        ) {
            return
        }

        runOperation {

            when (val result =
                authRepository.restoreSession()
            ) {

                is AuthResult.Success -> {

                    val session = result.data

                    if (session == null) {

                        AuthUiState(
                            screen = AuthScreen.Login
                        )

                    } else {

                        authenticatedState(session)
                    }
                }

                is AuthResult.Failure -> {

                    AuthUiState(
                        screen = AuthScreen.RestoreFailed,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    fun login(
        accessCode: String,
        password: String
    ) {

        if (_uiState.value.screen != AuthScreen.Login ||
            _uiState.value.isLoading
        ) {
            return
        }

        if (accessCode.isBlank() || password.isBlank()) {

            showError(
                "Access code and password are required"
            )

            return
        }

        runOperation { previous ->

            when (val result = authRepository.login(
                accessCode = accessCode,
                password = password
            )) {

                is AuthResult.Success -> {

                    authenticatedState(result.data)
                }

                is AuthResult.Failure -> {

                    previous.copy(
                        isLoading = false,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    fun changePassword(
        currentPassword: String,
        newPassword: String,
        confirmPassword: String
    ) {

        if (_uiState.value.screen !is
                    AuthScreen.ChangePassword ||
            _uiState.value.isLoading
        ) {
            return
        }

        when {

            currentPassword.isBlank() ||
                    newPassword.isBlank() ||
                    confirmPassword.isBlank() -> {

                showError("All fields are required")
                return
            }

            newPassword != confirmPassword -> {

                showError("Passwords do not match")
                return
            }

            currentPassword == newPassword -> {

                showError(
                    "New password must be different"
                )

                return
            }
        }

        runOperation { previous ->

            when (val result =
                authRepository.changePassword(
                    currentPassword = currentPassword,
                    newPassword = newPassword
                )
            ) {

                is AuthResult.Success -> {

                    AuthUiState(
                        screen = AuthScreen.Login,
                        successMessage =
                            "Password changed successfully. Please log in again."
                    )
                }

                is AuthResult.Failure -> {

                    if (result.statusCode == 401) {

                        AuthUiState(
                            screen = AuthScreen.Login,
                            errorMessage =
                                "Authentication failed. Please log in again."
                        )

                    } else {

                        previous.copy(
                            isLoading = false,
                            errorMessage = result.message
                        )
                    }
                }
            }
        }
    }

    fun logout() {

        val screen = _uiState.value.screen

        if (screen == AuthScreen.Login ||
            screen == AuthScreen.CheckingSession
        ) {
            return
        }

        runOperation { previous ->

            when (val result = authRepository.logout()) {

                is AuthResult.Success -> {

                    AuthUiState(
                        screen = AuthScreen.Login
                    )
                }

                is AuthResult.Failure -> {

                    previous.copy(
                        isLoading = false,
                        errorMessage = result.message
                    )
                }
            }
        }
    }

    fun clearMessages() {

        if (_uiState.value.isLoading) {
            return
        }

        _uiState.value = _uiState.value.copy(
            errorMessage = null,
            successMessage = null
        )
    }

    private fun authenticatedState(
        session: AuthSession
    ): AuthUiState {

        val screen = when {

            session.mustChangePassword -> {

                AuthScreen.ChangePassword(session)
            }

            session.role == UserRole.MANAGER -> {

                AuthScreen.Manager(session)
            }

            else -> {

                AuthScreen.Courier(session)
            }
        }

        return AuthUiState(
            screen = screen
        )
    }

    private fun showError(message: String) {

        _uiState.value = _uiState.value.copy(
            errorMessage = message,
            successMessage = null
        )
    }

    private fun runOperation(
        operation: suspend (AuthUiState) -> AuthUiState
    ) {

        val previous = _uiState.value

        if (previous.isLoading) {
            return
        }

        _uiState.value = previous.copy(
            isLoading = true,
            errorMessage = null,
            successMessage = null
        )

        viewModelScope.launch {

            _uiState.value = try {

                operation(previous).copy(
                    isLoading = false
                )

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                previous.copy(
                    screen = if (
                        previous.screen ==
                        AuthScreen.CheckingSession
                    ) {
                        AuthScreen.RestoreFailed
                    } else {
                        previous.screen
                    },
                    isLoading = false,
                    errorMessage =
                        "Unable to complete the operation",
                    successMessage = null
                )
            }
        }
    }
}
