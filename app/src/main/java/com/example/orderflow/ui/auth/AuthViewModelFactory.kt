
package com.example.orderflow.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.orderflow.domain.repository.AuthRepository
import kotlinx.coroutines.flow.StateFlow

class AuthViewModelFactory(
    private val authRepository: AuthRepository,
    private val sessionInvalidated: StateFlow<Boolean>
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(
        modelClass: Class<T>
    ): T {

        if (
            modelClass == AuthViewModel::class.java
        ) {

            return AuthViewModel(
                authRepository = authRepository,
                sessionInvalidated = sessionInvalidated
            ) as T
        }

        throw IllegalArgumentException(
            "Unknown ViewModel class"
        )
    }
}
