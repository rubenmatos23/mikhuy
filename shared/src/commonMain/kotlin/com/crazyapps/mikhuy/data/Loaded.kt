package com.crazyapps.mikhuy.data

import com.crazyapps.mikhuy.data.api.ApiLogger
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

/** What a repository returns (docs/architecture.md, section 1.5). */
sealed interface Loaded<out T> {
    /** From the local JSON or a successful remote call. */
    data class Fresh<T>(val value: T) : Loaded<T>

    /** The remote call failed; this is the last cached copy, saved at [savedAt]. */
    data class Stale<T>(val value: T, val savedAt: Instant, val error: DataError) : Loaded<T>

    data class Failed(val error: DataError) : Loaded<Nothing>

    /** The value, fresh or stale; null when loading failed. */
    val valueOrNull: T?
        get() = when (this) {
            is Fresh -> value
            is Stale -> value
            is Failed -> null
        }
}

sealed interface DataError {
    /** No connection, or the host could not be reached. */
    data object Offline : DataError
    data object Timeout : DataError

    /** HTTP 401 after a failed token refresh. */
    data object Unauthorized : DataError
    data class Http(val status: Int) : DataError

    /** The body is not the JSON the contract describes. */
    data class Parse(val message: String) : DataError
    data class Unexpected(val message: String) : DataError

    /** Errors where the last cached copy is better than nothing: not for 4xx answers. */
    val allowsCacheFallback: Boolean
        get() = when (this) {
            Offline, Timeout -> true
            is Parse, is Unexpected -> true
            is Http -> status >= 500
            Unauthorized -> false
        }
}

/** Maps a failure of a source, a parser or a mapper to a [DataError]. */
fun Throwable.toDataError(): DataError = when (this) {
    is ResponseException ->
        if (response.status == HttpStatusCode.Unauthorized) DataError.Unauthorized else DataError.Http(response.status.value)
    is HttpRequestTimeoutException, is ConnectTimeoutException, is SocketTimeoutException -> DataError.Timeout
    is SerializationException -> DataError.Parse(message.orEmpty())
    is IOException -> DataError.Offline
    is IllegalArgumentException, is IllegalStateException -> DataError.Parse(message.orEmpty())
    else -> DataError.Unexpected(this::class.simpleName + ": " + message.orEmpty())
}

/**
 * [toDataError], logged to [logger] (debug builds) with what was being loaded and the original
 * exception. A Parse error keeps the kotlinx.serialization message, which names the failing field.
 */
fun Throwable.toLoggedDataError(what: String, logger: ApiLogger?): DataError {
    val error = toDataError()
    logger?.log("$what failed: $error (${this::class.simpleName}: ${message.orEmpty()})")
    return error
}

/** Runs [block]; any failure except cancellation becomes [Loaded.Failed], logged as [what]. */
suspend fun <T> loading(what: String = "request", logger: ApiLogger? = null, block: suspend () -> T): Loaded<T> = try {
    Loaded.Fresh(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Throwable) {
    Loaded.Failed(e.toLoggedDataError(what, logger))
}
