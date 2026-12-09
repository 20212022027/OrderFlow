
package com.example.orderflow.ui.auth

import com.example.orderflow.domain.model.AuthSession

sealed interface AuthScreen {

    data object CheckingSession : AuthScreen

    data object Login : AuthScreen

    data object RestoreFailed : AuthScreen

    data class ChangePassword(
        val session: AuthSession
    ) : AuthScreen

    data class Manager(
        val session: AuthSession
    ) : AuthScreen

    data class Courier(
        val session: AuthSession
    ) : AuthScreen
}

data class AuthUiState(

    val screen: AuthScreen =
        AuthScreen.CheckingSession,

    val isLoading: Boolean = false,

    val errorMessage: String? = null,

    val successMessage: String? = null
)
