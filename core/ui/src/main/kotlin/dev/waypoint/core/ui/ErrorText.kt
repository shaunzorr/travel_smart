package dev.waypoint.core.ui

import dev.waypoint.core.common.AppError

/** User-facing copy for errors. Blunt and actionable. */
fun AppError.userMessage(): String = when (this) {
    AppError.NoApiKey -> "Add your FlightAware AeroAPI key in Settings first."
    AppError.Offline -> "You're offline. Try again when you have a connection."
    AppError.BudgetExhausted -> "Monthly API budget used up. Raise it in Settings or wait for next month."
    AppError.NotFound -> "No matching flight found."
    is AppError.Unauthorized -> "FlightAware rejected the API key" + (message?.let { ": $it" } ?: ".")
    is AppError.RateLimited -> "FlightAware rate limit hit. Wait a minute and retry."
    is AppError.Http -> "FlightAware error $code" + (message?.let { ": $it" } ?: "")
    is AppError.Parse -> "Couldn't read FlightAware's response."
    is AppError.Unexpected -> "Something went wrong" + (message?.let { ": $it" } ?: "")
}
