package com.crazyapps.mikhuy.data.device

import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.dto.PendingReviewDto
import com.crazyapps.mikhuy.model.ContinentId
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

    private companion object {
        const val LAST_CONTINENT = "passport.lastContinent"
        const val LOCAL_PENDING_REVIEW = "local.pendingReview"
        const val LOCAL_ID_COUNTER = "local.idCounter"
    }
}
