package com.crazyapps.mikhuy.di

import com.crazyapps.mikhuy.config.AppPlatform
import com.crazyapps.mikhuy.config.DataMode
import com.crazyapps.mikhuy.data.GameRepository
import com.crazyapps.mikhuy.data.SampleGameRepository
import com.crazyapps.mikhuy.data.api.HttpClientFactory
import com.crazyapps.mikhuy.data.api.NoAuthTokens
import com.crazyapps.mikhuy.data.device.DeviceStore
import com.crazyapps.mikhuy.data.repo.AttemptsRepository
import com.crazyapps.mikhuy.data.repo.HomeRepository
import com.crazyapps.mikhuy.data.repo.PassportCountryRepository
import com.crazyapps.mikhuy.data.repo.PassportRepository
import com.crazyapps.mikhuy.data.repo.ReviewRepository
import com.crazyapps.mikhuy.data.repo.SettingsRepository
import com.crazyapps.mikhuy.data.source.EndpointLoader
import com.crazyapps.mikhuy.data.source.FileJsonCache
import com.crazyapps.mikhuy.data.source.LocalAttemptSimulation
import com.crazyapps.mikhuy.data.source.LocalJsonSource
import com.crazyapps.mikhuy.data.source.RemoteAttemptsSource
import com.crazyapps.mikhuy.data.source.RemoteJsonSource
import com.crazyapps.mikhuy.data.source.RemoteReviewSource
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine

/**
 * Composition root: builds every repository once (docs/architecture.md, section 1.8).
 * [engine], [localRead] and [game] are for tests.
 */
class AppContainer(
    platform: AppPlatform,
    engine: HttpClientEngine? = null,
    localRead: suspend (file: String) -> String = LocalJsonSource.bundledRead,
    /** Recipe content (bundled for now; later `GET /countries`). */
    val game: GameRepository = SampleGameRepository(),
) {
    val config = platform.config
    val dataMode: DataMode = config.effectiveDataMode

    val deviceStore = DeviceStore(platform.settings)

    private val http: HttpClient by lazy {
        HttpClientFactory.create(config.apiBaseUrl, config.userAgent, NoAuthTokens, engine)
    }

    private val loader: EndpointLoader = when (dataMode) {
        DataMode.Local -> EndpointLoader(LocalJsonSource(localRead))
        DataMode.Remote -> EndpointLoader(RemoteJsonSource(http), FileJsonCache(platform.cacheDir))
    }

    /** Local stand-in for scoring and reviews; null in remote mode. */
    val localSimulation: LocalAttemptSimulation? = if (dataMode == DataMode.Local) {
        LocalAttemptSimulation(
            store = deviceStore,
            sampleResult = { localRead(ATTEMPT_SAMPLE_FILE) },
            dishName = { id -> game.countries().firstNotNullOfOrNull { c -> c.dishes.firstOrNull { it.id == id } }?.name },
        )
    } else {
        null
    }

    val home = HomeRepository(loader)
    val settings = SettingsRepository(loader)
    val passport = PassportRepository(loader)
    val passportCountry = PassportCountryRepository(loader)
    val attempts = AttemptsRepository(localSimulation ?: RemoteAttemptsSource(http))
    val review = ReviewRepository(localSimulation ?: RemoteReviewSource(http))

    init {
        if (config.dataMode == DataMode.Remote && dataMode == DataMode.Local) {
            println("Mikhuy: remote data mode without an API base URL; using local sample data.")
        }
    }

    companion object {
        /** Bundled sample answer of `POST /attempts`. */
        const val ATTEMPT_SAMPLE_FILE = "attempt-result.json"
    }
}
