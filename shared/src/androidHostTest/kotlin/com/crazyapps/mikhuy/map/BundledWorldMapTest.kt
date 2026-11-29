package com.crazyapps.mikhuy.map

import com.crazyapps.mikhuy.data.BundledContent
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Checks the generated map resource (tools/map/build-world-map.mjs) against the app's data. */
class BundledWorldMapTest {

    private val map = WorldMap.parse(File("src/commonMain/composeResources/files/world_110m.txt").readText())

    @Test
    fun everyCountryWithRecipesIsOnTheMap() {
        for (country in BundledContent.countries) {
            assertNotNull(map.country(country.code), "${country.name} (${country.code}) missing from the map")
        }
    }

    @Test
    fun mapHasRealCountriesWithoutAntarctica() {
        assertTrue(map.countries.size > 150, "only ${map.countries.size} countries")
        assertNull(map.country("ATA"))
        assertEquals(map.countries.size, map.countries.map { it.code }.toSet().size, "duplicate codes")
    }

    @Test
    fun capitalsHitTheirCountry() {
        val projection = assertNotNull(map.projection)
        fun at(lon: Double, lat: Double) = projection.project(lon, lat).let { map.countryAt(it.x, it.y)?.code }
        assertEquals("PER", at(-77.04, -12.05)) // Lima
        assertEquals("MEX", at(-99.13, 19.43)) // Mexico City
        assertEquals("ITA", at(12.50, 41.90)) // Rome
        assertEquals("CZE", at(14.42, 50.09)) // Prague
        assertEquals("JPN", at(139.69, 35.69)) // Tokyo
        assertNull(at(-30.0, 30.0)) // Atlantic Ocean
    }
}
