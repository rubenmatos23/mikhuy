package com.crazyapps.mikhuy.data.images

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class ImageCacheTest {

    private val fetched = mutableListOf<String>()
    /** Stands in for a decoded photo: host tests cannot create Android bitmaps. */
    private val bitmap = "decoded"

    private fun TestScope.cache(fail: Boolean = false, gate: CompletableDeferred<Unit>? = null) = ImageCache<String>(
        fetch = { url ->
            fetched += url
            gate?.await()
            if (fail) error("404") else byteArrayOf(1)
        },
        decode = { bitmap },
        capacity = 2,
        scope = this,
    )

    @Test
    fun aPreloadedImageIsThereWithoutASecondDownload() = runTest {
        val images = cache()
        images.preload("https://cdn.test/step2.jpg")
        advanceUntilIdle()
        assertSame(bitmap, images.cached("https://cdn.test/step2.jpg"))
        assertSame(bitmap, images.load("https://cdn.test/step2.jpg"))
        assertEquals(listOf("https://cdn.test/step2.jpg"), fetched)
    }

    @Test
    fun requestsForTheSameUrlShareOneDownload() = runTest {
        val gate = CompletableDeferred<Unit>()
        val images = cache(gate = gate)
        images.preload("https://cdn.test/a.jpg")
        images.preload("https://cdn.test/a.jpg")
        advanceUntilIdle()
        gate.complete(Unit)
        assertNotNull(images.load("https://cdn.test/a.jpg"))
        assertEquals(1, fetched.size)
    }

    @Test
    fun aFailureGivesNullAndIsTriedAgainLater() = runTest {
        val images = cache(fail = true)
        assertNull(images.load("https://cdn.test/broken.jpg"))
        assertNull(images.load("https://cdn.test/broken.jpg"))
        assertEquals(2, fetched.size)
    }

    @Test
    fun nullOrRelativeUrlsAreNeverDownloaded() = runTest {
        val images = cache()
        assertNull(images.load("ITA/carbonara.jpg"))
        assertNull(images.cached(null))
        assertEquals(emptyList(), fetched)
    }

    @Test
    fun onlyTheLastImagesStayInMemory() = runTest {
        val images = cache()
        for (name in listOf("a", "b", "c")) images.load("https://cdn.test/$name.jpg")
        assertNull(images.cached("https://cdn.test/a.jpg"))
        assertNotNull(images.cached("https://cdn.test/c.jpg"))
    }
}
