package com.crazyapps.mikhuy.data.source

import com.crazyapps.mikhuy.data.scored
import com.crazyapps.mikhuy.contract.ContractFixtures
import com.crazyapps.mikhuy.data.Loaded
import com.crazyapps.mikhuy.data.device.DeviceStore
import com.crazyapps.mikhuy.data.repo.AttemptsRepository
import com.crazyapps.mikhuy.data.repo.ReviewRepository
import com.crazyapps.mikhuy.model.ReviewOutcome
import com.russhwolf.settings.MapSettings
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class LocalAttemptSimulationTest {

    private val settings = MapSettings()
    private val store = DeviceStore(settings)
    private val clock = object : Clock {
        override fun now() = Instant.parse("2026-12-06T03:00:00Z")
    }

    private fun simulation() = LocalAttemptSimulation(
        store = store,
        sampleResult = { ContractFixtures.files.getValue("attempt-result.json") },
        dishName = { if (it == "mex-pozole-rojo") "Pozole rojo" else null },
        clock = clock,
        timeZone = { TimeZone.of("America/Lima") },
    )

    @Test
    fun onePendingReviewPerPlayer() = runTest {
        val sim = simulation()
        val attempts = AttemptsRepository(sim)
        val reviews = ReviewRepository(sim)

        val first = attempts.submit("mex-pozole-rojo", ByteArray(0)).scored()
        assertEquals("mex-pozole-rojo", first.dishId)
        assertTrue(first.score < 50)
        assertTrue(first.manualReview.canRequest)

        val requested = reviews.request(first.attemptId)
        assertIs<ReviewOutcome.Requested>(requested.valueOrNull)

        val second = attempts.submit("mex-pozole-rojo", ByteArray(0)).scored()
        assertFalse(second.manualReview.canRequest)
        val pending = second.manualReview.pending!!
        assertEquals("Pozole rojo", pending.dishName)
        assertEquals(first.attemptId, pending.attemptId)
        // 03:00 UTC is still the 5th in Lima.
        assertEquals(LocalDate(2026, 12, 5), pending.requestedAt)

        assertEquals(Loaded.Fresh(ReviewOutcome.AlreadyPending), reviews.request(second.attemptId))
    }

    @Test
    fun thePendingReviewSurvivesARestartUntilCleared() = runTest {
        val sim = simulation()
        val attempt = AttemptsRepository(sim).submit("mex-pozole-rojo", ByteArray(0)).scored()
        ReviewRepository(sim).request(attempt.attemptId)

        val restarted = simulation()
        assertFalse(AttemptsRepository(restarted).submit("mex-pozole-rojo", ByteArray(0)).scored().manualReview.canRequest)

        restarted.clearPendingReview()
        assertTrue(AttemptsRepository(restarted).submit("mex-pozole-rojo", ByteArray(0)).scored().manualReview.canRequest)
    }

    @Test
    fun attemptIdsAreUnique() = runTest {
        val sim = simulation()
        val ids = (1..3).map { AttemptsRepository(sim).submit("mex-pozole-rojo", ByteArray(0)).scored().attemptId }
        assertEquals(3, ids.toSet().size)
    }
}
