package dev.waypoint.core.common

/** Explicit success/failure for boundaries (network, parsing) where exceptions must not escape. */
sealed interface Outcome<out T> {
    data class Success<T>(val value: T) : Outcome<T>
    data class Failure(val error: AppError) : Outcome<Nothing>
}

sealed interface AppError {
    data object NoApiKey : AppError
    data object Offline : AppError
    data object BudgetExhausted : AppError
    data object NotFound : AppError
    data class Unauthorized(val message: String?) : AppError
    data class RateLimited(val retryAfterSeconds: Long?) : AppError
    data class Http(val code: Int, val message: String?) : AppError
    data class Parse(val message: String?) : AppError
    data class Unexpected(val message: String?) : AppError
}

inline fun <T, R> Outcome<T>.map(f: (T) -> R): Outcome<R> = when (this) {
    is Outcome.Success -> Outcome.Success(f(value))
    is Outcome.Failure -> this
}

fun <T> Outcome<T>.getOrNull(): T? = (this as? Outcome.Success)?.value
