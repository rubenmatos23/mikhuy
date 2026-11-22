package com.crazyapps.mikhuy.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.crazyapps.mikhuy.game.CountryState
import com.crazyapps.mikhuy.game.ProgressRules
import com.crazyapps.mikhuy.map.MapCountry
import com.crazyapps.mikhuy.map.MapGeometry
import com.crazyapps.mikhuy.map.MapView
import com.crazyapps.mikhuy.map.WorldMap
import com.crazyapps.mikhuy.model.CountryCode
import com.crazyapps.mikhuy.ui.theme.MikhuyColors

/** Extra reach around small countries for taps, in dp. */
private const val TAP_TOLERANCE_DP = 8

/**
 * The world map drawn with Compose Canvas: country fills by state, the selected country's
 * magenta outline and its 5-dot badge. Pinch zoom, drag, double-tap zoom, tap to pick a country.
 */
@Composable
fun WorldMapCanvas(
    world: WorldMap,
    states: Map<CountryCode, CountryState>,
    selected: CountryCode?,
    selectedCooked: Int,
    camera: MapCameraState,
    onCountryTap: (MapCountry?) -> Unit,
    modifier: Modifier = Modifier,
    description: String = "World map",
) {
    val paths = remember(world) {
        world.countries.associate { country ->
            country.code to Path().apply {
                fillType = PathFillType.EvenOdd
                for (ring in country.rings) {
                    moveTo(ring[0], ring[1])
                    for (i in 2 until ring.size step 2) lineTo(ring[i], ring[i + 1])
                    close()
                }
            }
        }
    }
    // Draw order: locked, not started, then filled countries, so outlines are not hidden.
    val drawOrder = remember(world, states) {
        world.countries.sortedBy { (states[it.code] ?: CountryState.Locked).ordinal }
    }
    val scope = rememberCoroutineScope()
    val currentOnCountryTap by rememberUpdatedState(onCountryTap)

    Canvas(
        modifier
            .clipToBounds()
            .onSizeChanged {
                camera.viewportWidth = it.width.toFloat()
                camera.viewportHeight = it.height.toFloat()
            }
            .pointerInput(world) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val geo = camera.geometry(world, size.width.toFloat(), size.height.toFloat())
                    val current = camera.currentView(geo)
                    val panned = geo.pan(current, pan.x, pan.y)
                    camera.snapTo(geo.zoomAround(panned, zoom, centroid.x, centroid.y))
                }
            }
            .pointerInput(world) {
                detectTapGestures(
                    onDoubleTap = { p ->
                        val geo = camera.geometry(world, size.width.toFloat(), size.height.toFloat())
                        val current = camera.currentView(geo)
                        camera.animateTo(scope, current, geo.zoomAround(current, MapGeometry.STEP, p.x, p.y))
                    },
                    onTap = { p ->
                        val geo = camera.geometry(world, size.width.toFloat(), size.height.toFloat())
                        val current = camera.currentView(geo)
                        val w = geo.screenToWorld(current, p.x, p.y)
                        val tolerance = TAP_TOLERANCE_DP.dp.toPx() / geo.scale(current)
                        currentOnCountryTap(world.countryAt(w.x, w.y, tolerance))
                    },
                )
            }
            .semantics { contentDescription = description },
    ) {
        val geo = camera.geometry(world, size.width, size.height)
        val view = camera.currentView(geo)
        val s = geo.scale(view)

        withTransform({
            translate(size.width / 2 - view.centerX * s, size.height / 2 - view.centerY * s)
            scale(s, s, pivot = Offset.Zero)
        }) {
            val border = Stroke(width = 1.dp.toPx() / s, join = StrokeJoin.Round)
            val notStarted = Stroke(width = 1.4.dp.toPx() / s, join = StrokeJoin.Round)
            for (country in drawOrder) {
                val path = paths.getValue(country.code)
                when (states[country.code] ?: CountryState.Locked) {
                    CountryState.Locked -> fillWithBorder(path, MikhuyColors.countryLocked, border)
                    CountryState.NotStarted -> drawPath(path, MikhuyColors.countryNotStartedOutline, style = notStarted)
                    CountryState.InProgress -> fillWithBorder(path, MikhuyColors.countryInProgress, border)
                    CountryState.Conquered -> fillWithBorder(path, MikhuyColors.countryConquered, border)
                }
            }
            selected?.let { code ->
                paths[code]?.let { path ->
                    drawPath(
                        path,
                        MikhuyColors.countrySelectedOutline,
                        style = Stroke(width = 4.dp.toPx() / s, join = StrokeJoin.Round),
                    )
                }
            }
        }

        selected?.let { world.country(it) }?.let { country ->
            drawSelectionBadge(geo, view, country, selectedCooked)
        }
    }
}

private fun DrawScope.fillWithBorder(path: Path, fill: Color, border: Stroke) {
    drawPath(path, fill)
    drawPath(path, MikhuyColors.countryBorder, style = border)
}

/** Pill with 5 dots above the selected country (mockup: 94 × 26, radius 13, magenta 2 dp border). */
private fun DrawScope.drawSelectionBadge(geo: MapGeometry, view: MapView, country: MapCountry, cooked: Int) {
    val badge = Size(94.dp.toPx(), 26.dp.toPx())
    val gap = 8.dp.toPx()
    val margin = 4.dp.toPx()
    val b = country.mainBounds
    val top = geo.worldToScreen(view, b.centerX, b.top)
    val bottom = geo.worldToScreen(view, b.centerX, b.bottom)

    var y = top.y - gap - badge.height
    if (y < margin) y = bottom.y + gap // no room above: put it below the country
    y = y.coerceIn(margin, (size.height - badge.height - margin).coerceAtLeast(margin))
    val x = (top.x - badge.width / 2).coerceIn(margin, (size.width - badge.width - margin).coerceAtLeast(margin))
    val origin = Offset(x, y)

    val radius = CornerRadius(badge.height / 2)
    drawRoundRect(MikhuyColors.surface, origin, badge, radius)
    val stroke = 2.dp.toPx()
    drawRoundRect(
        MikhuyColors.magenta,
        origin + Offset(stroke / 2, stroke / 2),
        Size(badge.width - stroke, badge.height - stroke),
        CornerRadius(radius.x - stroke / 2),
        style = Stroke(stroke),
    )
    for (i in 0 until ProgressRules.DISHES_PER_COUNTRY) {
        val center = origin + Offset((15 + 16 * i).dp.toPx(), 13.dp.toPx())
        if (i < cooked) {
            drawCircle(MikhuyColors.saffron, 6.5.dp.toPx(), center)
        } else {
            drawCircle(MikhuyColors.outline, 5.6.dp.toPx(), center, style = Stroke(1.8.dp.toPx()))
        }
    }
}
