
package com.example.orderflow.data.repository

import com.example.orderflow.data.local.SecureTokenStorage
import com.example.orderflow.data.local.StoredSession
import com.example.orderflow.data.remote.api.AuthApi
import com.example.orderflow.data.remote.dto.LoginRequestDto
import com.example.orderflow.data.remote.dto.ChangePasswordRequestDto
import com.example.orderflow.domain.model.AuthResult
import com.example.orderflow.domain.model.AuthSession
import com.example.orderflow.domain.model.UserRole
import com.example.orderflow.domain.repository.AuthRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

class AuthRepositoryImpl(
    private val authApi: AuthApi,
    private val tokenStorage: SecureTokenStorage,
    private val unregisterPush: suspend (String) -> Unit = {}
) : AuthRepository {

    private val mutex = Mutex()

    override suspend fun login(
        accessCode: String,
        password: String
    ): AuthResult<AuthSession> = execute {

        if (accessCode.isBlank() || password.isBlank()) {
            return@execute AuthResult.Failure(
                "Access code and password are required"
            )
        }

        tokenStorage.clearSession()

        val requestTime = System.currentTimeMillis()

        val response = authApi.login(
            LoginRequestDto(
                accessCode = accessCode.trim(),
                password = password
            )
        )

        if (!response.isSuccessful) {
            return@execute httpFailure(response.code())
        }

        val body = response.body()
            ?: return@execute AuthResult.Failure(
                "Invalid server response"
            )

        val token = body.accessToken
        val expiresIn = body.expiresIn

        if (token.isNullOrBlank() ||
            expiresIn == null ||
            expiresIn !in 1L..86400L
        ) {
            return@execute AuthResult.Failure(
                "Invalid authentication response"
            )
        }

        val session = createAuthSession(
            userId = body.userId,
            role = body.role,
            mustChangePassword = body.mustChangePassword
        ) ?: return@execute AuthResult.Failure(
            "Invalid user information"
        )

        val storedSession = StoredSession(
            accessToken = token,
            expiresAt = requestTime + expiresIn * 1000L
        )

        if (storedSession.isExpired()) {
            return@execute AuthResult.Failure(
                "Session has expired"
            )
        }

        tokenStorage.saveSession(storedSession)

        AuthResult.Success(session)
    }

    override suspend fun restoreSession():
            AuthResult<AuthSession?> = execute {

        val storedSession = tokenStorage.getSession()
            ?: return@execute AuthResult.Success(null)

        val response = authApi.getCurrentUser(
            authorization = "Bearer ${storedSession.accessToken}"
        )

        if (response.code() == 401) {

            tokenStorage.clearSession()

            return@execute AuthResult.Success(null)
        }

        if (!response.isSuccessful) {
            return@execute httpFailure(response.code())
        }

        val body = response.body()
            ?: return@execute AuthResult.Failure(
                "Invalid server response"
            )

        val session = createAuthSession(
            userId = body.userId,
            role = body.role,
            mustChangePassword = body.mustChangePassword
        ) ?: return@execute AuthResult.Failure(
            "Invalid user information"
        )

        if (storedSession.isExpired()) {

            tokenStorage.clearSession()

            return@execute AuthResult.Success(null)
        }

        AuthResult.Success(session)
    }

    override suspend fun changePassword(
        currentPassword: String,
        newPassword: String
    ): AuthResult<Unit> = execute {

        if (currentPassword.isBlank() ||
            newPassword.isBlank()
        ) {
            return@execute AuthResult.Failure(
                "Both passwords are required"
            )
        }

        if (currentPassword == newPassword) {
            return@execute AuthResult.Failure(
                "New password must be different"
            )
        }

        val storedSession = tokenStorage.getSession()
            ?: return@execute AuthResult.Failure(
                message = "Session has expired",
                statusCode = 401
            )

        val response = authApi.changePassword(
            authorization = "Bearer ${storedSession.accessToken}",
            request = ChangePasswordRequestDto(
                currentPassword = currentPassword,
                newPassword = newPassword
            )
        )

        if (response.code() == 401) {

            tokenStorage.clearSession()

            return@execute AuthResult.Failure(
                message = "Session has expired",
                statusCode = 401
            )
        }

        if (!response.isSuccessful) {
            return@execute httpFailure(response.code())
        }

        try {

            tokenStorage.clearSession()

        } catch (e: CancellationException) {

            throw e

        } catch (e: Exception) {

            return@execute AuthResult.Failure(
                "Password changed, but local session cleanup failed"
            )
        }

        AuthResult.Success(Unit)
    }

    override suspend fun logout():
            AuthResult<Unit> = execute {

        val previous = tokenStorage.getSession()
        tokenStorage.clearSession()
        previous?.let { unregisterPush(it.accessToken) }

        AuthResult.Success(Unit)
    }

    private fun createAuthSession(
        userId: String?,
        role: String?,
        mustChangePassword: Boolean?
    ): AuthSession? {

        if (userId.isNullOrBlank() ||
            role == null ||
            mustChangePassword == null
        ) {
            return null
        }

        val userRole = when (role) {

            "MANAGER" -> UserRole.MANAGER

            "COURIER" -> UserRole.COURIER

            else -> return null
        }

        return AuthSession(
            userId = userId,
            role = userRole,
            mustChangePassword = mustChangePassword
        )
    }

    private fun httpFailure(
        statusCode: Int
    ): AuthResult.Failure {

        val message = when (statusCode) {

            400 -> "Invalid request"

            401 -> "Invalid credentials or expired session"

            403 -> "Access denied"

            404 -> "Requested resource was not found"

            409 -> "Request conflicts with existing data"

            429 -> "Too many requests. Try again later"

            500 -> "Internal server error"

            503 -> "Server is temporarily unavailable"

            else -> "Request failed (HTTP $statusCode)"
        }

        return AuthResult.Failure(
            message = message,
            statusCode = statusCode
        )
    }

    private suspend fun <T> execute(
        block: suspend () -> AuthResult<T>
    ): AuthResult<T> = mutex.withLock {

        try {

            block()

        } catch (e: CancellationException) {

            throw e

        } catch (e: IOException) {

            AuthResult.Failure(
                "Unable to connect to the server. Check your connection"
            )

        } catch (e: Exception) {

            AuthResult.Failure(
                "Unable to complete authentication operation"
            )
        }
    }
}
