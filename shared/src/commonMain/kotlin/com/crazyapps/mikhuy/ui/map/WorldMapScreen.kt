package com.crazyapps.mikhuy.ui.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.map.MapCountry
import com.crazyapps.mikhuy.map.MapGeometry
import com.crazyapps.mikhuy.map.WorldMap
import com.crazyapps.mikhuy.ui.AppUiState

/** Main.dc.html: the world map with legend and zoom buttons. */
@Composable
fun WorldMapScreen(
    state: AppUiState,
    world: WorldMap,
    camera: MapCameraState,
    onCountryTap: (MapCountry?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val states = remember(state.countries, state.progress) { state.countryStates() }
    val selected = state.country(state.selectedCountry)
    val selectedCooked = selected?.let { ProgressRules.cookedCount(it, state.progress) } ?: 0

    fun zoomBy(factor: Float) {
        val geo = camera.geometry(world)
        val current = camera.currentView(geo)
        camera.animateTo(scope, current, geo.zoomCentered(current, factor))
    }

    Box(modifier.fillMaxSize()) {
        WorldMapCanvas(
            world = world,
            states = states,
            selected = selected?.code,
            selectedCooked = selectedCooked,
            camera = camera,
            onCountryTap = onCountryTap,
            modifier = Modifier.fillMaxSize(),
            description = selected?.let { "World map, ${it.name} selected: $selectedCooked of 5 dishes cooked" }
                ?: "World map",
        )
        if (selected == null) {
            MapLegend(Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp))
        }
        ZoomButtons(
            onZoomIn = { zoomBy(MapGeometry.STEP) },
            onZoomOut = { zoomBy(1 / MapGeometry.STEP) },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = if (selected == null) 12.dp else 10.dp, bottom = 10.dp),
        )
    }
}
