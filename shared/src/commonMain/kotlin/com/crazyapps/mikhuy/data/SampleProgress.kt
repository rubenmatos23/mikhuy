package com.crazyapps.mikhuy.data

import com.crazyapps.mikhuy.model.PlayerProgress

/**
 * Sample player progress for the first clickable version:
 * Peru conquered, Mexico 3/5, Italy 2/5, Czech Republic 4/5, Japan 1/5.
 */
object SampleProgress {
    val progress = PlayerProgress(
        bestScores = mapOf(
            // Peru: 5 of 5
            "per-ceviche" to 91,
            "per-lomo-saltado" to 84,
            "per-aji-de-gallina" to 72,
            "per-causa-limena" to 88,
            "per-papa-huancaina" to 79,
            // Mexico: 3 of 5
            "mex-tacos-al-pastor" to 78,
            "mex-guacamole" to 85,
            "mex-chilaquiles" to 64,
            // Italy: 2 of 5. The risotto attempt scored below 50, so it does not count.
            "ita-carbonara" to 82,
            "ita-tiramisu" to 76,
            "ita-risotto-milanese" to 42,
            // Czech Republic: 4 of 5
            "cze-gulas" to 81,
            "cze-veproknedlozelo" to 74,
            "cze-smazeny-syr" to 90,
            "cze-bramboraky" to 69,
            // Japan: 1 of 5
            "jpn-miso-soup" to 87,
        ),
        // Stub values, the same as the local home.json; XP rules are not defined yet.
        chefXp = 95,
        chefLevel = 2,
    )
}
