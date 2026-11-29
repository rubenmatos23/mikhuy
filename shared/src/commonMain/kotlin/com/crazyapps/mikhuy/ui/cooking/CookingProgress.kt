package com.crazyapps.mikhuy.ui.cooking

import com.crazyapps.mikhuy.ui.common.formatDuration

enum class Segment { Done, Current, Upcoming }

/** The cooking header: segmented bar, status line and sub-line. Pages as in Screen.Cooking. */
object CookingProgress {

    /** One segment for prep plus one per step. On the finish page every segment is done. */
    fun segments(page: Int, stepCount: Int): List<Segment> = (0..stepCount).map { i ->
        when {
            i < page -> Segment.Done
            i == page -> Segment.Current
            else -> Segment.Upcoming
        }
    }

    fun isPrep(page: Int) = page == 0

    fun isFinish(page: Int, stepCount: Int) = page > stepCount

    /** "Prep · get ready", "Step 3 of 8", "All steps done". */
    fun status(page: Int, stepCount: Int): String = when {
        isPrep(page) -> "Prep · get ready"
        isFinish(page, stepCount) -> "All steps done"
        else -> "Step $page of $stepCount"
    }

    /**
     * Sub-line under the bar. [prepTicked] is true when "Prep ✓" leads the line; the UI draws
     * the tick as an icon (the fonts have no ✓) and then " · " + [rest] if [rest] is not empty.
     */
    data class Detail(val prepTicked: Boolean, val rest: String)

    fun detail(page: Int, stepCount: Int, timeMinutes: Int): Detail = when {
        isPrep(page) -> Detail(false, "Prep · then ${steps(stepCount)} · about ${formatDuration(timeMinutes)}")
        isFinish(page, stepCount) -> Detail(true, "$stepCount of $stepCount steps")
        page == 1 -> Detail(true, "")
        else -> Detail(true, "${steps(page - 1)} done")
    }

    private fun steps(n: Int) = if (n == 1) "1 step" else "$n steps"
}
