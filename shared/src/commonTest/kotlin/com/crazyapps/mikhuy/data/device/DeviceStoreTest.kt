package com.crazyapps.mikhuy.data.device

import com.crazyapps.mikhuy.model.ContinentId
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals

class DeviceStoreTest {

    @Test
    fun passportOpensOnSouthAmericaTheFirstTimeThenTheLastContinent() {
        val settings = MapSettings()
        assertEquals(ContinentId.SouthAmerica, DeviceStore(settings).lastContinent)
        DeviceStore(settings).lastContinent = ContinentId.Europe
        assertEquals(ContinentId.Europe, DeviceStore(settings).lastContinent)
    }

    @Test
    fun anUnknownStoredContinentFallsBackToSouthAmerica() {
        val settings = MapSettings("passport.lastContinent" to "atlantis")
        assertEquals(ContinentId.SouthAmerica, DeviceStore(settings).lastContinent)
    }
}
