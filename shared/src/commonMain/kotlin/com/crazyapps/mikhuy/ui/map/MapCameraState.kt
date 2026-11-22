package com.crazyapps.mikhuy.ui.map

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.crazyapps.mikhuy.map.MapGeometry
import com.crazyapps.mikhuy.map.MapView
import com.crazyapps.mikhuy.map.WorldMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.exp
import kotlin.math.ln

/**
 * Zoom and pan of the world map. Hoisted above the screens so the map keeps its position
 * while the dish detail is open.
 */
@Stable
class MapCameraState {
    /** Null until the first layout: then the whole world is shown. */
    var view: MapView? by mutableStateOf(null)
        private set

    /** Last measured viewport, in pixels; used by the +/− buttons and selection. */
    var viewportWidth by mutableStateOf(0f)
        internal set
    var viewportHeight by mutableStateOf(0f)
        internal set

    private var animation: Job? = null

    fun geometry(world: WorldMap, width: Float = viewportWidth, height: Float = viewportHeight) =
        MapGeometry(world.width, world.height, width, height)

    /** The view to draw, clamped to the current viewport. */
    fun currentView(geometry: MapGeometry): MapView = geometry.clamp(view ?: geometry.initialView())

    /** Immediate change (gestures). Stops any running animation. */
    fun snapTo(target: MapView) {
        animation?.cancel()
        animation = null
        view = target
    }

    /** Animated change (buttons, double-tap, keeping the selection visible). */
    fun animateTo(scope: CoroutineScope, from: MapView, target: MapView, durationMillis: Int = 300) {
        animation?.cancel()
        animation = scope.launch {
            // Interpolate zoom on a log scale so zooming feels even at every level.
            val fromLog = ln(from.zoom)
            val toLog = ln(target.zoom)
            animate(0f, 1f, animationSpec = tween(durationMillis, easing = FastOutSlowInEasing)) { t, _ ->
                view = MapView(
                    zoom = exp(fromLog + (toLog - fromLog) * t),
                    centerX = from.centerX + (target.centerX - from.centerX) * t,
                    centerY = from.centerY + (target.centerY - from.centerY) * t,
                )
            }
        }
    }
}

@Composable
fun rememberMapCameraState(): MapCameraState = remember { MapCameraState() }
