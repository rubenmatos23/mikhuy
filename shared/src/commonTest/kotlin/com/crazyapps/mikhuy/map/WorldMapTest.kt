package com.crazyapps.mikhuy.map

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorldMapTest {

    // A 100×50 world: AAA is a 40×40 square with a 10×10 hole; BBB is a small square to the right.
    private val sample = """
        W 100 50
        C AAA|Squareland|Testinent
        R 0,0 40,0 40,40 0,40
        R 15,15 25,15 25,25 15,25
        C BBB|Dotland|Testinent
        R 60,10 64,10 64,14 60,14
    """.trimIndent()

    private val map = WorldMap.parse(sample)

    @Test
    fun parsesSizeCountriesAndRings() {
        assertEquals(100f, map.width)
        assertEquals(50f, map.height)
        assertEquals(listOf("AAA", "BBB"), map.countries.map { it.code })
        val aaa = map.country("AAA")!!
        assertEquals("Squareland", aaa.name)
        assertEquals("Testinent", aaa.continent)
        assertEquals(2, aaa.rings.size)
        assertEquals(Bounds(0f, 0f, 40f, 40f), aaa.bounds)
    }

    @Test
    fun pointInsideShapeHitsTheCountry() {
        assertEquals("AAA", map.countryAt(5f, 5f)?.code)
        assertEquals("BBB", map.countryAt(62f, 12f)?.code)
    }

    @Test
    fun holesAndSeaAreNotHit() {
        assertNull(map.countryAt(20f, 20f), "hole")
        assertNull(map.countryAt(50f, 45f), "sea")
        assertFalse(map.country("AAA")!!.contains(20f, 20f))
    }

    @Test
    fun toleranceSnapsToNearbySmallCountry() {
        assertNull(map.countryAt(66f, 12f))
        assertEquals("BBB", map.countryAt(66f, 12f, tolerance = 3f)?.code)
        assertNull(map.countryAt(80f, 12f, tolerance = 3f))
    }

    @Test
    fun missingSizeLineFails() {
        assertFailsWith<IllegalArgumentException> { WorldMap.parse("C AAA|A|B\nR 0,0 1,0 1,1") }
    }

    @Test
    fun mainBoundsUseTheLargestRing() {
        val m = WorldMap.parse(
            """
            W 100 100
            C ISL|Islands|X
            R 90,90 91,90 91,91 90,91
            R 0,0 20,0 20,10 0,10
            """.trimIndent(),
        )
        assertEquals(Bounds(0f, 0f, 20f, 10f), m.country("ISL")!!.mainBounds)
        assertTrue(m.country("ISL")!!.bounds.contains(90.5f, 90.5f))
    }
}
