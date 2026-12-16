package com.finial.clock.data.plinth

sealed interface PlinthResult<out T> {
    data class Success<T>(val data: T) : PlinthResult<T>
    data class AuthRequired(val message: String) : PlinthResult<Nothing>
    data class ApiError(
        val httpCode: Int,
        val errorCode: String,
        val message: String
    ) : PlinthResult<Nothing>

    data class NetworkError(
        val message: String,
        val cause: Throwable? = null
    ) : PlinthResult<Nothing>
}
