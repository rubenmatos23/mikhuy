package com.crazyapps.mikhuy.ui.common

import com.crazyapps.mikhuy.game.ConquestStats
import com.crazyapps.mikhuy.model.Difficulty
import kotlinx.datetime.LocalDate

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

/** "[Player name]" → "PN", "Ana" → "A": first letter of the first two words. */
fun initials(name: String): String =
    name.split(" ").mapNotNull { word -> word.firstOrNull { it.isLetter() }?.uppercaseChar() }.take(2).joinToString("")

private val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** 2026-11-09 → "Nov 2026". */
fun formatMonthYear(date: LocalDate): String = "${MONTHS[date.month.ordinal]} ${date.year}"

/** 2026-11-14 → "14 Nov 2026". */
fun formatDate(date: LocalDate): String = "${date.day} ${MONTHS[date.month.ordinal]} ${date.year}"

/** 2026-11-14 → "14 Nov" (passport cards). */
fun formatDayMonth(date: LocalDate): String = "${date.day} ${MONTHS[date.month.ordinal]}"

/** Language code of the settings payload → its name; unknown codes are shown as they are. */
fun languageName(code: String): String = when (code.lowercase()) {
    "en" -> "English"
    "es" -> "Spanish"
    "cs" -> "Czech"
    else -> code
}

/** Dish row subtitle: "Medium · 90 min"; an unknown difficulty is left out. */
fun dishMeta(difficulty: Difficulty?, minutes: Int): String =
    listOfNotNull(difficulty?.label, formatDuration(minutes)).joinToString(" · ")
