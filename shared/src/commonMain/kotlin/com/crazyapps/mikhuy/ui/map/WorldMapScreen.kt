package com.crazyapps.mikhuy.ui.map

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.map.MapCountry
import com.crazyapps.mikhuy.map.MapGeometry
import com.crazyapps.mikhuy.map.WorldMap
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.model.DishId
import com.crazyapps.mikhuy.ui.passport.LoadState
import com.crazyapps.mikhuy.ui.AppUiState
import com.crazyapps.mikhuy.ui.theme.MikhuyColors
import com.crazyapps.mikhuy.ui.theme.MikhuyTheme
import kotlinx.coroutines.delay

private const val HINT_MILLIS = 2000L

/**
 * Main.dc.html (no selection) and CountrySelected / CountryConquered .dc.html (with selection):
 * the map shrinks to the left and the country panel slides in from the right.
 */
@Composable
fun WorldMapScreen(
    state: AppUiState,
    world: WorldMap,
    camera: MapCameraState,
    /** Returns false when the country is locked or has no recipes in the app ("Coming soon"). */
    onSelectCountry: (CountryCode) -> Boolean,
    onCloseCountry: () -> Unit,
    onDishClick: (DishId) -> Unit,
    onRetryDishes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val states = remember(state.home) { state.countryStates() }
    val selected = state.selectedCountry
    val selectedCooked = selected?.let(state::cookedCount) ?: 0

    // "Coming soon" hint for locked countries; the id restarts the timer on every tap.
    var hint by remember { mutableStateOf<String?>(null) }
    var hintId by remember { mutableIntStateOf(0) }
    LaunchedEffect(hintId) {
        if (hint != null) {
            delay(HINT_MILLIS)
            hint = null
        }
    }

    fun onTap(country: MapCountry?) {
        if (country == null) return // sea: nothing happens
        if (!onSelectCountry(country.code)) {
            hint = country.name
            hintId++
        }
    }

    fun zoomBy(factor: Float) {
        val geo = camera.geometry(world)
        val current = camera.currentView(geo)
        camera.animateTo(scope, current, geo.zoomCentered(current, factor))
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val fullWidth = constraints.maxWidth.toFloat()
        val height = constraints.maxHeight.toFloat()

        // Keep the selected country (and its badge) on screen once the map has shrunk.
        LaunchedEffect(selected) {
            val mapCountry = selected?.let { world.country(it) } ?: return@LaunchedEffect
            val panel = with(density) { CountryPanelWidth.toPx() }
            val margin = with(density) { 40.dp.toPx() }
            val geo = camera.geometry(world, fullWidth - panel, height)
            val current = camera.currentView(geo)
            if (!geo.isVisible(current, mapCountry.mainBounds, margin)) {
                camera.animateTo(scope, current, geo.centerOn(current, mapCountry.mainBounds), durationMillis = 400)
            }
        }

        Row(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                WorldMapCanvas(
                    world = world,
                    states = states,
                    selected = selected,
                    selectedCooked = selectedCooked,
                    camera = camera,
                    onCountryTap = ::onTap,
                    modifier = Modifier.fillMaxSize(),
                    description = selected?.let { "World map, ${state.countryName(it)} selected: $selectedCooked of ${state.dishesTotal(it)} dishes cooked" }
                        ?: "World map",
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = selected == null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 12.dp, bottom = 10.dp),
                ) {
                    MapLegend()
                }
                ZoomButtons(
                    onZoomIn = { zoomBy(MapGeometry.STEP) },
                    onZoomOut = { zoomBy(1 / MapGeometry.STEP) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = if (selected == null) 12.dp else 10.dp, bottom = 10.dp),
                )
                androidx.compose.animation.AnimatedVisibility(
                    visible = hint != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                ) {
                    // Keep showing the last name while fading out.
                    val lastHint = remember { mutableStateOf("") }
                    hint?.let { lastHint.value = it }
                    ComingSoonHint(lastHint.value)
                }
            }

            // Remember the last country so the panel keeps its content while sliding out.
            val lastSelected = remember { mutableStateOf<CountryCode?>(null) }
            selected?.let { lastSelected.value = it }
            AnimatedVisibility(
                visible = selected != null,
                enter = expandHorizontally(expandFrom = Alignment.Start) + slideInHorizontally { it },
                exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + slideOutHorizontally { it },
            ) {
                lastSelected.value?.let { code ->
                    CountryPanel(
                        code = code,
                        name = state.countryName(code),
                        cooked = state.cookedCount(code),
                        total = state.dishesTotal(code),
                        dishes = state.countryDishes ?: LoadState.Loading,
                        onDishClick = onDishClick,
                        onRetry = onRetryDishes,
                        onClose = onCloseCountry,
                    )
                }
            }
        }
    }
}

/** Not designed yet: a small pill in the legend style, shown for ~2 s when a locked country is tapped. */
@Composable
private fun ComingSoonHint(countryName: String) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .clip(shape)
            .background(MikhuyColors.legendBackground)
            .border(1.dp, MikhuyColors.border, shape)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(countryName, style = MikhuyTheme.text.dishName, color = MikhuyColors.textPrimary)
        Text("· Coming soon", style = MikhuyTheme.text.statusEmphasis, color = MikhuyColors.saffron)
    }
}
