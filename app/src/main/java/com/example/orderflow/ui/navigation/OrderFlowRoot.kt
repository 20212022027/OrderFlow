
package com.example.orderflow.ui.navigation

import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.orderflow.ui.auth.AuthScreen
import com.example.orderflow.ui.auth.AuthViewModel
import com.example.orderflow.ui.auth.LoginScreen
import com.example.orderflow.ui.auth.ChangePasswordScreen
import com.example.orderflow.ui.auth.SessionRestorationScreen
import com.example.orderflow.ui.auth.SessionRestoreErrorScreen

@Composable
fun OrderFlowRoot(
    viewModel: AuthViewModel
) {

    val state by
    viewModel.uiState.collectAsStateWithLifecycle()

    when (val screen = state.screen) {

        AuthScreen.CheckingSession -> {

            SessionRestorationScreen()
        }

        AuthScreen.RestoreFailed -> {

            SessionRestoreErrorScreen(
                onRetry = {
                    viewModel.restoreSession()
                },
                onLogout = viewModel::logout,
                errorMessage = state.errorMessage,
                isLoading = state.isLoading
            )
        }

        AuthScreen.Login -> {

            LoginScreen(
                onLogin = { accessCode, password ->

                    viewModel.login(
                        accessCode,
                        password
                    )
                },
                isLoading = state.isLoading,
                errorMessage = state.errorMessage,
                successMessage = state.successMessage
            )
        }

        is AuthScreen.ChangePassword -> {

            ChangePasswordScreen(
                onChangePassword = {
                        currentPassword,
                        newPassword,
                        confirmPassword ->

                    viewModel.changePassword(
                        currentPassword,
                        newPassword,
                        confirmPassword
                    )
                },
                onLogout = viewModel::logout,
                isLoading = state.isLoading,
                errorMessage = state.errorMessage
            )
        }

        is AuthScreen.Manager -> {

            key(
                screen.session.userId,
                screen.session.role
            ) {

                OrderFlowNavigation(
                    session = screen.session,
                    onLogout = viewModel::logout,
                    isLoading = state.isLoading,
                    errorMessage = state.errorMessage
                )
            }
        }

        is AuthScreen.Courier -> {

            key(
                screen.session.userId,
                screen.session.role
            ) {

                OrderFlowNavigation(
                    session = screen.session,
                    onLogout = viewModel::logout,
                    isLoading = state.isLoading,
                    errorMessage = state.errorMessage
                )
            }
        }
    }
}
