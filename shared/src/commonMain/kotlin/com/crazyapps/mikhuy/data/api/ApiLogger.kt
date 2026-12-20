package com.crazyapps.mikhuy.data.api

/**
 * Debug-build log of API traffic and data errors, under the tag [TAG] (Logcat on Android, the
 * Xcode console on iOS). Release builds have none, so they log nothing.
 */
fun interface ApiLogger {
    fun log(message: String)

    companion object {
        const val TAG = "MikhuyHttp"

        /** Longer messages (usually response bodies) are cut to this many characters. */
        const val MAX_MESSAGE_CHARS = 4 * 1024
    }
}

/** Logcat on Android, stdout on iOS; both under [ApiLogger.TAG]. */
expect fun platformApiLogger(): ApiLogger

internal fun String.truncatedForLog(max: Int = ApiLogger.MAX_MESSAGE_CHARS): String =
    if (length <= max) this else take(max) + "… [truncated, $length chars]"
