package com.crazyapps.mikhuy.data

import com.crazyapps.mikhuy.model.Country
import com.crazyapps.mikhuy.model.PlayerProgress

/**
 * Source of recipe content and player progress.
 * The backend implementation replaces [SampleGameRepository] once the backend contract exists.
 */
interface GameRepository {
    suspend fun countries(): List<Country>
    suspend fun progress(): PlayerProgress
}

object SampleGameRepository : GameRepository {
    override suspend fun countries(): List<Country> = SampleContent.countries
    override suspend fun progress(): PlayerProgress = SampleProgress.progress
}
