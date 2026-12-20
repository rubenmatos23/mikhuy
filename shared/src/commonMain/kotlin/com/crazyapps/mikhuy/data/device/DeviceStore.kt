package com.crazyapps.mikhuy.data.device

import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.dto.PendingReviewDto
import com.crazyapps.mikhuy.model.ContinentId
import com.crazyapps.mikhuy.model.SignInProvider
import com.russhwolf.settings.Settings

/**
 * State that lives only on this device and is never sent to the backend
 * (docs/architecture.md, section 1.9). Separate from the API cache.
 */
class DeviceStore(private val settings: Settings) {

    /** Continent the passport opens on: the last one looked at, South America the first time. */
    var lastContinent: ContinentId
        get() = settings.getStringOrNull(LAST_CONTINENT)?.let(ContinentId::fromId) ?: ContinentId.SouthAmerica
        set(value) = settings.putString(LAST_CONTINENT, value.id)

    /** For the "Last used" tag on the login screen; kept after signing out. Null before the first sign-in. */
    var lastSignInProvider: SignInProvider?
        get() = settings.getStringOrNull(LAST_PROVIDER)?.let { id -> SignInProvider.entries.firstOrNull { it.name.lowercase() == id } }
        set(value) {
            if (value == null) settings.remove(LAST_PROVIDER) else settings.putString(LAST_PROVIDER, value.name.lowercase())
        }

    /**
     * "Cooking reminders" as changed on this device; null when never changed. Kept locally until
     * `PATCH /settings/preferences` exists (docs/api/README.md).
     */
    var cookingRemindersOverride: Boolean?
        get() = if (settings.hasKey(COOKING_REMINDERS)) settings.getBoolean(COOKING_REMINDERS, true) else null
        set(value) {
            if (value == null) settings.remove(COOKING_REMINDERS) else settings.putBoolean(COOKING_REMINDERS, value)
        }

    /** Local mode only: the simulated pending manual review. */
    var localPendingReview: PendingReviewDto?
        get() = settings.getStringOrNull(LOCAL_PENDING_REVIEW)?.let {
            runCatching { ApiJson.decodeFromString<PendingReviewDto>(it) }.getOrNull()
        }
        set(value) {
            if (value == null) settings.remove(LOCAL_PENDING_REVIEW)
            else settings.putString(LOCAL_PENDING_REVIEW, ApiJson.encodeToString(value))
        }

    /** Local mode only: increasing number for simulated attempt and review ids. */
    fun nextLocalId(): Int {
        val next = settings.getInt(LOCAL_ID_COUNTER, 0) + 1
        settings.putInt(LOCAL_ID_COUNTER, next)
        return next
    }

    /**
     * Debug builds only: API token pasted in Settings → Developer; wins over the build's token.
     * Null when not set. Only read when `AppConfig.debugTools` is on.
     */
    var debugApiToken: String?
        get() = settings.getStringOrNull(DEBUG_API_TOKEN)
        set(value) {
            if (value.isNullOrBlank()) settings.remove(DEBUG_API_TOKEN) else settings.putString(DEBUG_API_TOKEN, value)
        }

    private companion object {
        const val LAST_CONTINENT = "passport.lastContinent"
        const val LAST_PROVIDER = "auth.lastProvider"
        const val COOKING_REMINDERS = "prefs.pending.cookingReminders"
        const val LOCAL_PENDING_REVIEW = "local.pendingReview"
        const val DEBUG_API_TOKEN = "debug.apiToken"
        const val LOCAL_ID_COUNTER = "local.idCounter"
    }
}
