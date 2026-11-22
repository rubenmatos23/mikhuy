package com.crazyapps.mikhuy.map

/**
 * What part of the world the map shows. [zoom] 1 = the whole world fits the viewport.
 * [centerX]/[centerY] are the world point shown at the viewport center.
 */
data class MapView(
    val zoom: Float,
    val centerX: Float,
    val centerY: Float,
)

/** A point in screen pixels relative to the map viewport's top-left corner. */
data class ScreenPoint(val x: Float, val y: Float)

/**
 * Pure camera math for a world of [worldWidth] × [worldHeight] units drawn in a viewport of
 * [viewportWidth] × [viewportHeight] pixels.
 */
class MapGeometry(
    val worldWidth: Float,
    val worldHeight: Float,
    val viewportWidth: Float,
    val viewportHeight: Float,
    val minZoom: Float = MIN_ZOOM,
    val maxZoom: Float = MAX_ZOOM,
) {
    /** Pixels per world unit at zoom 1: the whole world fits ("contain"). */
    val fitScale: Float =
        if (viewportWidth <= 0f || viewportHeight <= 0f) 1f
        else minOf(viewportWidth / worldWidth, viewportHeight / worldHeight)

    fun scale(view: MapView): Float = fitScale * view.zoom

    fun initialView(): MapView = MapView(1f, worldWidth / 2, worldHeight / 2)

    /** Keeps the zoom in range and the world on screen: centered on an axis where it fits, else edge to edge. */
    fun clamp(view: MapView): MapView {
        val zoom = view.zoom.coerceIn(minZoom, maxZoom)
        val s = fitScale * zoom
        return MapView(
            zoom = zoom,
            centerX = clampAxis(view.centerX, worldWidth, viewportWidth / s),
            centerY = clampAxis(view.centerY, worldHeight, viewportHeight / s),
        )
    }

    private fun clampAxis(center: Float, world: Float, visible: Float): Float =
        if (visible >= world) world / 2 else center.coerceIn(visible / 2, world - visible / 2)

    fun worldToScreen(view: MapView, x: Float, y: Float): ScreenPoint {
        val s = scale(view)
        return ScreenPoint((x - view.centerX) * s + viewportWidth / 2, (y - view.centerY) * s + viewportHeight / 2)
    }

    fun screenToWorld(view: MapView, x: Float, y: Float): ScreenPoint {
        val s = scale(view)
        return ScreenPoint((x - viewportWidth / 2) / s + view.centerX, (y - viewportHeight / 2) / s + view.centerY)
    }

    /** Moves the map by a screen-pixel drag. */
    fun pan(view: MapView, dx: Float, dy: Float): MapView {
        val s = scale(view)
        return clamp(view.copy(centerX = view.centerX - dx / s, centerY = view.centerY - dy / s))
    }

    /** Zooms by [factor] keeping the world point under the screen point ([focusX], [focusY]) in place. */
    fun zoomAround(view: MapView, factor: Float, focusX: Float, focusY: Float): MapView {
        val focus = screenToWorld(view, focusX, focusY)
        val zoom = (view.zoom * factor).coerceIn(minZoom, maxZoom)
        val s = fitScale * zoom
        val target = MapView(
            zoom = zoom,
            centerX = focus.x - (focusX - viewportWidth / 2) / s,
            centerY = focus.y - (focusY - viewportHeight / 2) / s,
        )
        return clamp(target)
    }

    /** Zooms around the viewport center (the +/− buttons). */
    fun zoomCentered(view: MapView, factor: Float): MapView =
        zoomAround(view, factor, viewportWidth / 2, viewportHeight / 2)

    /** True when [bounds] lie entirely inside the viewport, with [margin] pixels to spare. */
    fun isVisible(view: MapView, bounds: Bounds, margin: Float = 0f): Boolean {
        val tl = worldToScreen(view, bounds.left, bounds.top)
        val br = worldToScreen(view, bounds.right, bounds.bottom)
        return tl.x >= margin && tl.y >= margin && br.x <= viewportWidth - margin && br.y <= viewportHeight - margin
    }

    /** Same zoom, moved so [bounds] are centered (clamped to the world). */
    fun centerOn(view: MapView, bounds: Bounds): MapView =
        clamp(view.copy(centerX = bounds.centerX, centerY = bounds.centerY))

    companion object {
        const val MIN_ZOOM = 1f
        const val MAX_ZOOM = 12f
        const val STEP = 2f
    }
}
