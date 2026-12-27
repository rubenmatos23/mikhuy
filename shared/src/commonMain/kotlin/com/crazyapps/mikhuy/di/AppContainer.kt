package com.crazyapps.mikhuy.di

import com.crazyapps.mikhuy.config.AppPlatform
import com.crazyapps.mikhuy.config.DataMode
import com.crazyapps.mikhuy.data.GameRepository
import com.crazyapps.mikhuy.data.SampleGameRepository
import com.crazyapps.mikhuy.data.api.ApiLogger
import com.crazyapps.mikhuy.data.api.AuthTokens
import com.crazyapps.mikhuy.data.api.HttpClientFactory
import com.crazyapps.mikhuy.data.api.NoAuthTokens
import com.crazyapps.mikhuy.data.api.StaticAuthTokens
import com.crazyapps.mikhuy.data.api.maskedToken
import com.crazyapps.mikhuy.data.api.normalizeApiToken
import com.crazyapps.mikhuy.data.api.platformApiLogger
import com.crazyapps.mikhuy.data.auth.AuthApi
import com.crazyapps.mikhuy.data.auth.AuthRepository
import com.crazyapps.mikhuy.data.device.DeviceStore
import com.crazyapps.mikhuy.data.repo.AttemptsRepository
import com.crazyapps.mikhuy.data.repo.CountryDishesRepository
import com.crazyapps.mikhuy.data.repo.DishRepository
import com.crazyapps.mikhuy.data.repo.DishStepsRepository
import com.crazyapps.mikhuy.data.repo.HomeRepository
import com.crazyapps.mikhuy.data.repo.PassportCountryRepository
import com.crazyapps.mikhuy.data.repo.PassportRepository
import com.crazyapps.mikhuy.data.repo.ReviewRepository
import com.crazyapps.mikhuy.data.repo.SettingsRepository
import com.crazyapps.mikhuy.data.repo.SimulatedAttemptsRepository
import com.crazyapps.mikhuy.data.source.EndpointLoader
import com.crazyapps.mikhuy.data.source.FileJsonCache
import com.crazyapps.mikhuy.data.source.LocalAttemptSimulation
import com.crazyapps.mikhuy.data.source.LocalJsonSource
import com.crazyapps.mikhuy.data.source.LocalProgressSource
import com.crazyapps.mikhuy.data.source.LocalRecipeSource
import com.crazyapps.mikhuy.data.source.LocalScores
import com.crazyapps.mikhuy.data.source.RemoteAttemptsSource
import com.crazyapps.mikhuy.data.source.RemoteJsonSource
import com.crazyapps.mikhuy.data.source.RemoteReviewSource
import com.crazyapps.mikhuy.data.source.RemoteSimulatedAttemptsSource
import com.crazyapps.mikhuy.data.source.ScoredGameRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.io.IOException

/**
 * Composition root: builds every repository once (docs/architecture.md, section 1.8).
 * [engine], [localRead], [game] and [apiLogger] are for tests.
 */
class AppContainer(
    platform: AppPlatform,
    engine: HttpClientEngine? = null,
    localRead: suspend (file: String) -> String = LocalJsonSource.bundledRead,
    /** The bundled recipe content and sample progress. Read in local mode only. */
    private val game: GameRepository = SampleGameRepository(),
    /** HTTP traffic and data errors, debug builds only; release builds log nothing. */
    val apiLogger: ApiLogger? = if (platform.config.debugTools) platformApiLogger() else null,
) {
    val config = platform.config
    val deviceStore = DeviceStore(platform.settings)

    /** Token pasted in Settings → Developer. Release builds never read it. */
    private val pastedToken: String =
        if (config.debugTools) normalizeApiToken(deviceStore.debugApiToken.orEmpty()) else ""
    private val apiToken: String = pastedToken.ifEmpty { normalizeApiToken(config.apiToken) }

    /** Which token is used, without showing it: for the log and Settings → Developer. */
    val tokenDescription: String = when {
        pastedToken.isNotEmpty() -> "${maskedToken(apiToken)}, pasted on this device"
        apiToken.isNotEmpty() -> "${maskedToken(apiToken)}, from the build"
        else -> "none"
    }

    /** A pasted token is in use, so it can be cleared. */
    val hasPastedToken: Boolean get() = pastedToken.isNotEmpty()

    val dataMode: DataMode = DataMode.resolve(config.dataMode, apiToken, config.canSignIn)

    private val cache = FileJsonCache(platform.cacheDir)

    // Never sample data in remote mode: without a URL (".invalid" never resolves) requests fail.
    private val baseUrl = config.apiBaseUrl.ifBlank { "https://no-api-base-url.invalid" }

    /**
     * The player's session. Null when there is nothing to sign in to: local data, or a debug API
     * token, which is used instead of a session.
     */
    val auth: AuthRepository? = if (dataMode == DataMode.Remote && apiToken.isEmpty()) {
        AuthRepository(
            api = AuthApi(HttpClientFactory.create(baseUrl, config.userAgent, tokens = null, engine = engine, logger = apiLogger)),
            store = platform.secureStore,
            deviceStore = deviceStore,
            clearCache = ::clearCache,
            logger = apiLogger,
        )
    } else {
        null
    }

    /** The token of every API request (docs/architecture.md, section 1.7). */
    val authTokens: AuthTokens = auth ?: if (apiToken.isNotEmpty()) StaticAuthTokens(apiToken) else NoAuthTokens

    private val _unauthorized = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits on every 401 that a token refresh did not solve, after the cached API answers were deleted. */
    val unauthorized: SharedFlow<Unit> = _unauthorized.asSharedFlow()

    private val lazyHttp = lazy {
        HttpClientFactory.create(
            baseUrl = baseUrl,
            userAgent = config.userAgent,
            tokens = authTokens,
            engine = engine,
            logger = apiLogger,
            onUnauthorized = {
                clearCache()
                _unauthorized.tryEmit(Unit)
            },
        )
    }
    private val http: HttpClient by lazyHttp

    /** Local mode: scores chosen in this session, shown on every screen like the backend would. */
    private val localScores = LocalScores()

    private val loader: EndpointLoader = when (dataMode) {
        // The recipe endpoints from the bundled content; the other endpoints from their sample files.
        DataMode.Local -> {
            val scored = ScoredGameRepository(game, localScores)
            EndpointLoader(
                LocalRecipeSource(scored, LocalProgressSource(LocalJsonSource(localRead), scored, localScores)),
                logger = apiLogger,
            )
        }
        DataMode.Remote -> EndpointLoader(RemoteJsonSource(http), cache, apiLogger)
    }

    /** Local stand-in for scoring and reviews; null in remote mode. */
    val localSimulation: LocalAttemptSimulation? = if (dataMode == DataMode.Local) {
        LocalAttemptSimulation(
            store = deviceStore,
            sampleResult = { localRead(ATTEMPT_SAMPLE_FILE) },
            dishName = { id -> game.countries().firstNotNullOfOrNull { c -> c.dishes.firstOrNull { it.id == id } }?.name },
            scores = localScores,
        )
    } else {
        null
    }

    /**
     * Bundled recipes, which decide in local mode which countries can be opened. Null in remote mode,
     * where every recipe comes from the backend.
     */
    val localContent: GameRepository? = game.takeIf { dataMode == DataMode.Local }

    val home = HomeRepository(loader)
    val countryDishes = CountryDishesRepository(loader)
    val dishes = DishRepository(loader)
    val dishSteps = DishStepsRepository(loader)
    val settings = SettingsRepository(loader)
    val passport = PassportRepository(loader)
    val passportCountry = PassportCountryRepository(loader)
    val attempts = AttemptsRepository(localSimulation ?: RemoteAttemptsSource(http), apiLogger)

    /** Attempts with a chosen score (the score picker). Null in release builds, which never send one. */
    val simulatedAttempts: SimulatedAttemptsRepository? = if (config.debugTools) {
        SimulatedAttemptsRepository(localSimulation ?: RemoteSimulatedAttemptsSource(http), apiLogger)
    } else {
        null
    }
    val review = ReviewRepository(localSimulation ?: RemoteReviewSource(http), apiLogger)

    init {
        apiLogger?.log("API token: $tokenDescription; data mode: $dataMode")
        if (dataMode == DataMode.Remote && config.apiBaseUrl.isBlank()) {
            println("Mikhuy: remote data mode without an API base URL; every request will fail.")
        }
    }

    private suspend fun clearCache() {
        try {
            cache.clear()
        } catch (e: IOException) {
            apiLogger?.log("Could not delete the cached API answers: ${e.message}")
        }
    }

    /**
     * Debug builds only: stores the token pasted in Settings ([text]; null or blank goes back to the
     * build's token). Build a new container afterwards: this one stops its requests, and the cached
     * answers are deleted because they may belong to another player.
     */
    suspend fun changeDebugToken(text: String?) {
        if (!config.debugTools) return
        deviceStore.debugApiToken = text?.let(::normalizeApiToken)
        if (lazyHttp.isInitialized()) http.cancel()
        clearCache()
    }

    companion object {
        /** Bundled sample answer of `POST /attempts`. */
        const val ATTEMPT_SAMPLE_FILE = "attempt-result.json"
    }
}
