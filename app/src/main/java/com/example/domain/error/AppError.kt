package com.example.domain.error

sealed interface AppError {
    data object PasswordRequired : AppError
    data class WrongPassword(val attemptsLeft: Int) : AppError
    data object Corrupted : AppError
    data object NotFound : AppError
    data object PermissionRevoked : AppError
    data object OutOfMemory : AppError
    data object DiskFull : AppError
    data object Unsupported : AppError
    data class Unknown(val cause: Throwable? = null) : AppError
}
