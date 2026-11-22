package com.crazyapps.mikhuy.game

import com.crazyapps.mikhuy.model.Amount
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Scaling of ingredient amounts with the servings stepper. Metric only for now. */
object Servings {
    const val MIN = 1
    const val MAX = 12

    fun clamp(servings: Int): Int = servings.coerceIn(MIN, MAX)

    fun scale(amount: Amount, baseServings: Int, servings: Int): Amount = when (amount) {
        is Amount.Text -> amount
        is Amount.Measured -> amount.copy(value = amount.value * servings / baseServings)
    }

    /** Display text for the amount column, e.g. "800 g", "1.25 kg", "1½ tsp", "To taste". */
    fun format(amount: Amount): String = when (amount) {
        is Amount.Text -> amount.label
        is Amount.Measured -> {
            val number = when (amount.unit) {
                "g", "ml" -> formatGrams(amount.value)
                "kg", "l" -> formatDecimal(amount.value)
                else -> formatFraction(amount.value)
            }
            if (amount.unit.isEmpty()) number else "$number ${amount.unit}"
        }
    }

    /** Whole grams; rounded to 10 from 100 up so scaled values stay kitchen-friendly. */
    private fun formatGrams(value: Double): String {
        val rounded = if (value >= 100) (value / 10).roundToInt() * 10 else value.roundToInt()
        return rounded.coerceAtLeast(1).toString()
    }

    /** Two decimals at most, trailing zeros dropped: 1.0 → "1", 1.25 → "1.25", 0.8 → "0.8". */
    private fun formatDecimal(value: Double): String {
        val hundredths = (value * 100).roundToLong().coerceAtLeast(5)
        val whole = hundredths / 100
        val frac = hundredths % 100
        if (frac == 0L) return whole.toString()
        val fracText = frac.toString().padStart(2, '0').trimEnd('0')
        return "$whole.$fracText"
    }

    private val fractions = listOf(
        0.0 to "",
        0.25 to "¼",
        1.0 / 3 to "⅓",
        0.5 to "½",
        2.0 / 3 to "⅔",
        0.75 to "¾",
        1.0 to "",
    )

    /** Counts and spoons: nearest quarter or third below 10, whole numbers from 10 up, never 0. */
    private fun formatFraction(value: Double): String {
        if (value >= 10) return value.roundToInt().toString()
        var whole = floor(value).toInt()
        val rest = value - whole
        val (fracValue, symbol) = fractions.minBy { abs(it.first - rest) }
        if (fracValue == 1.0) whole += 1
        if (whole == 0 && symbol.isEmpty()) return "¼"
        return when {
            whole == 0 -> symbol
            else -> "$whole$symbol"
        }
    }
}
