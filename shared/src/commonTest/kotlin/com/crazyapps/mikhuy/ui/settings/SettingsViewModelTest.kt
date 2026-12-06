package com.crazyapps.mikhuy.ui.settings

import com.crazyapps.mikhuy.contract.ContractFixtures
import com.crazyapps.mikhuy.data.api.ApiJson
import com.crazyapps.mikhuy.data.api.dto.SettingsDto
import com.crazyapps.mikhuy.data.device.DeviceStore
import com.crazyapps.mikhuy.data.repo.SettingsRepository
import com.crazyapps.mikhuy.data.repo.toDomain
import com.crazyapps.mikhuy.data.source.EndpointLoader
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsViewModelTest {

    private val data = ApiJson.decodeFromString<SettingsDto>(ContractFixtures.files.getValue("settings.json")).toDomain()

    @Test
    fun aReminderChangeOnTheDeviceWinsOverThePayload() {
        val store = DeviceStore(MapSettings())
        val vm = SettingsViewModel(SettingsRepository(EndpointLoader({ error("unused") })), store)
        assertNull(store.cookingRemindersOverride)
        assertEquals(true, vm.withLocalChanges(data).preferences.cookingReminders)

        store.cookingRemindersOverride = false
        assertEquals(false, vm.withLocalChanges(data).preferences.cookingReminders)
        // A new device store on the same settings keeps it.
        assertEquals(false, DeviceStore(MapSettings("prefs.pending.cookingReminders" to false)).cookingRemindersOverride)
    }
}
