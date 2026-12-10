
package com.example.orderflow.data.remote.network

import com.example.orderflow.data.local.SecureTokenStorage
import com.example.orderflow.domain.model.ApiResult
import kotlinx.coroutines.CancellationException
import retrofit2.Response
import java.io.IOException

class AuthorizedApiExecutor(
    private val tokenStorage: SecureTokenStorage
) {

    suspend fun <T, R> execute(
        request: suspend (String) -> Response<T>,
        transform: (T) -> R
    ): ApiResult<R> {

        return try {

            val session = tokenStorage.getSession()
                ?: return ApiResult.Failure(
                    message = SESSION_EXPIRED_MESSAGE,
                    statusCode = 401
                )

            val authorization =
                "Bearer ${session.accessToken}"

            val response = request(authorization)

            if (response.code() == 401) {

                response.errorBody()?.close()

                tokenStorage.clearSessionIfCurrent(
                    rejectedSession = session
                )

                return ApiResult.Failure(
                    message = SESSION_EXPIRED_MESSAGE,
                    statusCode = 401
                )
            }

            if (!response.isSuccessful) {

                response.errorBody()?.close()

                ApiResult.Failure(
                    message = getErrorMessage(
                        response.code()
                    ),
                    statusCode = response.code()
                )

            } else {

                val body = response.body()
                    ?: return ApiResult.Failure(
                        message = "Empty server response",
                        statusCode = response.code()
                    )

                ApiResult.Success(
                    data = transform(body)
                )
            }

        } catch (e: CancellationException) {

            throw e

        } catch (e: IOException) {

            ApiResult.Failure(
                message = "Unable to connect to the server"
            )

        } catch (e: Exception) {

            ApiResult.Failure(
                message = "Unable to process the server response"
            )
        }
    }

    private fun getErrorMessage(
        statusCode: Int
    ): String {

        return when (statusCode) {

            400 -> "Invalid request"

            401 -> SESSION_EXPIRED_MESSAGE

            403 -> "You do not have permission to perform this action"

            404 -> "Requested resource was not found"

            409 -> "The operation conflicts with existing data"

            429 -> "Too many requests. Please try again later"

            500 -> "Internal server error"

            503 -> "The server is temporarily unavailable"

            else -> {

                if (statusCode in 500..599) {
                    "Server error"
                } else {
                    "Request failed"
                }
            }
        }
    }

    private companion object {

        const val SESSION_EXPIRED_MESSAGE =
            "Your session has expired. Please sign in again."
    }
}
