package com.crazyapps.mikhuy.game

import com.crazyapps.mikhuy.model.Amount
import kotlin.test.Test
import kotlin.test.assertEquals

class ServingsTest {

    private fun scaled(amount: Amount, base: Int, to: Int) = Servings.format(Servings.scale(amount, base, to))

    @Test
    fun sameServingsKeepsTheMockupAmounts() {
        assertEquals("1 kg", scaled(Amount.Measured(1.0, "kg"), 4, 4))
        assertEquals("800 g", scaled(Amount.Measured(800.0, "g"), 4, 4))
        assertEquals("4", scaled(Amount.Measured(4.0), 4, 4))
        assertEquals("1 tsp", scaled(Amount.Measured(1.0, "tsp"), 4, 4))
    }

    @Test
    fun textAmountsDoNotScale() {
        assertEquals("To taste", scaled(Amount.Text("To taste"), 4, 8))
    }

    @Test
    fun amountsScaleLinearly() {
        assertEquals("2 kg", scaled(Amount.Measured(1.0, "kg"), 4, 8))
        assertEquals("1600 g", scaled(Amount.Measured(800.0, "g"), 4, 8))
        assertEquals("200 g", scaled(Amount.Measured(800.0, "g"), 4, 1))
        assertEquals("1.25 kg", scaled(Amount.Measured(1.0, "kg"), 4, 5))
        assertEquals("0.25 kg", scaled(Amount.Measured(1.0, "kg"), 4, 1))
        assertEquals("2", scaled(Amount.Measured(4.0), 4, 2))
    }

    @Test
    fun gramsRoundToTensFrom100() {
        assertEquals("130 g", scaled(Amount.Measured(100.0, "g"), 3, 4)) // 133.3
        assertEquals("67 g", scaled(Amount.Measured(50.0, "g"), 3, 4)) // 66.7
        assertEquals("1 g", scaled(Amount.Measured(3.0, "g"), 12, 1)) // 0.25 never shows as 0
    }

    @Test
    fun countsUseKitchenFractions() {
        assertEquals("¾", scaled(Amount.Measured(1.0), 4, 3))
        assertEquals("1½ tsp", scaled(Amount.Measured(1.0, "tsp"), 4, 6))
        assertEquals("¼", scaled(Amount.Measured(1.0), 3, 1)) // 0.33
        assertEquals("1¾", scaled(Amount.Measured(5.0), 3, 1)) // 1.67
        assertEquals("¼", scaled(Amount.Measured(1.0), 12, 1)) // never 0
        assertEquals("15", scaled(Amount.Measured(10.0), 4, 6))
        assertEquals("1", scaled(Amount.Measured(0.98)))
    }

    private fun scaled(amount: Amount) = Servings.format(amount)

    @Test
    fun servingsAreClamped() {
        assertEquals(1, Servings.clamp(0))
        assertEquals(12, Servings.clamp(13))
        assertEquals(4, Servings.clamp(4))
    }
}
