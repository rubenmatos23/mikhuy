package com.crazyapps.mikhuy.ui.common

import com.crazyapps.mikhuy.game.ConquestStats
import com.crazyapps.mikhuy.model.Dish

/** 1240 → "1,240". */
fun formatThousands(value: Int): String {
    val digits = kotlin.math.abs(value).toString()
    val grouped = digits.reversed().chunked(3).joinToString(",").reversed()
    return if (value < 0) "-$grouped" else grouped
}

/** "1 / 5 · 20%". */
fun formatConquest(stats: ConquestStats): String = "${stats.conquered} / ${stats.total} · ${stats.percent}%"

/** 15 → "15 min", 90 → "90 min", 180 → "3 h", 150 → "2 h 30 min" (mockups: "90 min", "3 h"). */
fun formatDuration(minutes: Int): String = when {
    minutes < 120 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

/** Dish row subtitle: "Medium · 90 min". */
fun dishMeta(dish: Dish): String = "${dish.difficulty.label} · ${formatDuration(dish.timeMinutes)}"
