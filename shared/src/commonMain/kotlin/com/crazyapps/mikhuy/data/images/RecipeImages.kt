package com.crazyapps.mikhuy.data.images

import androidx.compose.ui.graphics.ImageBitmap
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * Recipe photos by URL, kept in memory (the last [capacity] used). One download per URL at a time;
 * a download keeps going when the screen that asked for it closes, so a preloaded photo is there
 * when its page opens. A failure gives null and is not remembered: the next request tries again.
 */
class ImageCache<T : Any>(
    private val fetch: suspend (url: String) -> ByteArray,
    private val decode: (ByteArray) -> T,
    private val capacity: Int = 40,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val mutex = Mutex()
    private val images = LinkedHashMap<String, T>()
    private val downloads = mutableMapOf<String, Deferred<T?>>()

    /** Already in memory; never downloads. */
    fun cached(url: String?): T? = url?.takeIf(::isLoadable)?.let { images[it] }

    suspend fun load(url: String): T? {
        if (!isLoadable(url)) return null
        val download = mutex.withLock {
            images[url]?.let { hit ->
                images.remove(url)
                images[url] = hit // most recently used last
                return hit
            }
            downloads.getOrPut(url) { scope.async { download(url) } }
        }
        return download.await()
    }

    fun preload(url: String) {
        if (isLoadable(url)) scope.async { load(url) }
    }

    private suspend fun download(url: String): T? {
        val bitmap = try {
            decode(fetch(url))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            println("Mikhuy: image not loaded ($url): ${e::class.simpleName}")
            null
        }
        mutex.withLock {
            downloads.remove(url)
            if (bitmap != null) {
                images[url] = bitmap
                while (images.size > capacity) images.remove(images.keys.first())
            }
        }
        return bitmap
    }

    /** Only full URLs: the contract sends https URLs or null. */
    private fun isLoadable(url: String): Boolean = url.startsWith("https://") || url.startsWith("http://")
}

/**
 * The app's photos. Its own HTTP client: recipe photos are public and must never get the player's
 * token (docs/architecture.md, section 1.7).
 */
val RecipeImages: ImageCache<ImageBitmap> = ImageCache(
    fetch = { url -> imageClient.get(url).readRawBytes() },
    decode = { bytes -> bytes.decodeToImageBitmap() },
)

private val imageClient by lazy {
    HttpClient {
        expectSuccess = true
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 30_000
        }
    }
}
