package dev.waypoint.data.providers.aeroapi

import dev.waypoint.core.common.AppError
import dev.waypoint.core.common.Outcome
import dev.waypoint.core.common.time.AppClock
import dev.waypoint.core.model.ApiCallLog
import dev.waypoint.data.providers.ApiKeyProvider
import dev.waypoint.data.providers.ApiUsageRecorder
import dev.waypoint.data.providers.aeroapi.dto.AeroError
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.ktor.http.takeFrom
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Thin HTTP wrapper: adds the key, maps errors, and logs every call with its estimated cost.
 * Never throws (except cancellation).
 */
internal class AeroApiClient(
    private val http: HttpClient,
    private val json: Json,
    private val keys: ApiKeyProvider,
    private val recorder: ApiUsageRecorder,
    private val clock: AppClock,
    private val baseUrl: String = BASE_URL,
) {

    suspend fun <T> get(
        endpoint: AeroApiEndpoint,
        pathSegments: List<String>,
        params: Map<String, String>,
        deserializer: DeserializationStrategy<T>,
    ): Outcome<T> {
        val key = keys.key() ?: return Outcome.Failure(AppError.NoApiKey)
        val url = URLBuilder().takeFrom(baseUrl).apply {
            appendPathSegments(pathSegments)
            params.forEach { (k, v) -> parameters.append(k, v) }
            parameters.append("max_pages", "1")
        }.buildString()

        val response = try {
            http.get(url) {
                header("x-apikey", key)
                header("Accept", "application/json; charset=UTF-8")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            record(endpoint, status = null, success = false)
            return Outcome.Failure(AppError.Offline)
        } catch (e: Exception) {
            record(endpoint, status = null, success = false)
            return Outcome.Failure(AppError.Unexpected(e.message))
        }

        val code = response.status.value
        val body = runCatching { response.bodyAsText() }.getOrDefault("")
        val ok = code in 200..299
        record(endpoint, status = code, success = ok)
        if (!ok) return Outcome.Failure(mapError(code, body, response.headers["Retry-After"]))
        return try {
            Outcome.Success(json.decodeFromString(deserializer, body))
        } catch (e: SerializationException) {
            Outcome.Failure(AppError.Parse(e.message))
        } catch (e: IllegalArgumentException) {
            Outcome.Failure(AppError.Parse(e.message))
        }
    }

    private suspend fun record(endpoint: AeroApiEndpoint, status: Int?, success: Boolean) {
        // Charged per successful result set; failed requests are logged at zero cost.
        val cost = if (success) AeroApiCosts.forEndpoint(endpoint) else 0.0
        runCatching {
            recorder.record(
                ApiCallLog(
                    timestamp = clock.now(),
                    provider = AeroApiProvider.ID,
                    endpoint = endpoint.label,
                    resultSets = if (success) 1 else 0,
                    estimatedCostUsd = cost,
                    httpStatus = status,
                    success = success,
                ),
            )
        }
    }

    private fun mapError(code: Int, body: String, retryAfter: String?): AppError {
        val detail = runCatching { json.decodeFromString(AeroError.serializer(), body) }.getOrNull()
        val message = detail?.detail ?: detail?.reason ?: detail?.title
        return when (code) {
            401, 403 -> AppError.Unauthorized(message)
            404 -> AppError.NotFound
            429 -> AppError.RateLimited(retryAfter?.toLongOrNull())
            else -> AppError.Http(code, message)
        }
    }

    companion object {
        const val BASE_URL = "https://aeroapi.flightaware.com/aeroapi"
    }
}
