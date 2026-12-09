
package com.example.orderflow.domain.repository

import com.example.orderflow.domain.model.AuthResult
import com.example.orderflow.domain.model.AuthSession

interface AuthRepository {

    suspend fun login(
        accessCode: String,
        password: String
    ): AuthResult<AuthSession>

    suspend fun restoreSession(): AuthResult<AuthSession?>

    suspend fun changePassword(
        currentPassword: String,
        newPassword: String
    ): AuthResult<Unit>

    suspend fun logout(): AuthResult<Unit>
}
