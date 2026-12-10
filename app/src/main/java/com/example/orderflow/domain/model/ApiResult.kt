
package com.example.orderflow.domain.model

sealed interface ApiResult<out T> {

    data class Success<T>(
        val data: T
    ) : ApiResult<T>

    data class Failure(
        val message: String,
        val statusCode: Int? = null
    ) : ApiResult<Nothing>
}
