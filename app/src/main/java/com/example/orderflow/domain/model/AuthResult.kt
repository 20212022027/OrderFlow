
package com.example.orderflow.domain.model

sealed interface AuthResult<out T> {

    data class Success<T>(
        val data: T
    ) : AuthResult<T>

    data class Failure(
        val message: String,
        val statusCode: Int? = null
    ) : AuthResult<Nothing>
}
