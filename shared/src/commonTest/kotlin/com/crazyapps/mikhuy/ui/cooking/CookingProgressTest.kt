package com.crazyapps.mikhuy.ui.cooking

import com.crazyapps.mikhuy.ui.cooking.CookingProgress.Detail
import com.crazyapps.mikhuy.ui.cooking.Segment.Current
import com.crazyapps.mikhuy.ui.cooking.Segment.Done
import com.crazyapps.mikhuy.ui.cooking.Segment.Upcoming
import kotlin.test.Test
import kotlin.test.assertEquals

class CookingProgressTest {

    @Test
    fun segmentsMatchTheMockups() {
        // CookPrep: prep current, 8 steps upcoming.
        assertEquals(listOf(Current) + List(8) { Upcoming }, CookingProgress.segments(0, 8))
        // CookStep: prep and steps 1–2 done, step 3 current.
        assertEquals(List(3) { Done } + Current + List(5) { Upcoming }, CookingProgress.segments(3, 8))
        // CookFinish: everything done.
        assertEquals(List(9) { Done }, CookingProgress.segments(9, 8))
    }

    @Test
    fun statusLine() {
        assertEquals("Prep · get ready", CookingProgress.status(0, 8))
        assertEquals("Step 3 of 8", CookingProgress.status(3, 8))
        assertEquals("All steps done", CookingProgress.status(9, 8))
    }

    @Test
    fun detailLine() {
        assertEquals(Detail(false, "Prep · then 8 steps · about 90 min"), CookingProgress.detail(0, 8, 90))
        assertEquals(Detail(true, ""), CookingProgress.detail(1, 8, 90))
        assertEquals(Detail(true, "1 step done"), CookingProgress.detail(2, 8, 90))
        assertEquals(Detail(true, "2 steps done"), CookingProgress.detail(3, 8, 90))
        assertEquals(Detail(true, "8 of 8 steps"), CookingProgress.detail(9, 8, 90))
        assertEquals(Detail(false, "Prep · then 1 step · about 3 h"), CookingProgress.detail(0, 1, 180))
    }
}
