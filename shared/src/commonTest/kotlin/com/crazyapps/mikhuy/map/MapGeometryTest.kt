package com.crazyapps.mikhuy.map

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MapGeometryTest {

    // World 1000×500 in a 400×100 viewport: height-bound, fitScale = 0.2, world is 200 px wide at zoom 1.
    private val geo = MapGeometry(worldWidth = 1000f, worldHeight = 500f, viewportWidth = 400f, viewportHeight = 100f)

    private fun near(expected: Float, actual: Float, message: String? = null) =
        assertTrue(abs(expected - actual) < 0.01f, "${message ?: ""} expected $expected but was $actual")

    @Test
    fun fitScaleContainsTheWholeWorld() {
        assertEquals(0.2f, geo.fitScale)
        val v = geo.initialView()
        val tl = geo.worldToScreen(v, 0f, 0f)
        val br = geo.worldToScreen(v, 1000f, 500f)
        near(100f, tl.x); near(0f, tl.y); near(300f, br.x); near(100f, br.y)
    }

    @Test
    fun screenAndWorldRoundTrip() {
        val v = MapView(3f, 420f, 180f)
        val s = geo.worldToScreen(v, 500f, 200f)
        val w = geo.screenToWorld(v, s.x, s.y)
        near(500f, w.x); near(200f, w.y)
    }

    @Test
    fun zoomIsClampedToRange() {
        assertEquals(MapGeometry.MIN_ZOOM, geo.clamp(MapView(0.2f, 500f, 250f)).zoom)
        assertEquals(MapGeometry.MAX_ZOOM, geo.clamp(MapView(50f, 500f, 250f)).zoom)
    }

    @Test
    fun worldStaysCenteredWhenItFitsAndOnScreenWhenZoomed() {
        // At zoom 1 nothing can be panned.
        assertEquals(geo.initialView(), geo.pan(geo.initialView(), 300f, 300f))
        // At zoom 4 (scale 0.8): visible 500×125 world units → center x in [250, 750], y in [62.5, 437.5].
        val panned = geo.pan(MapView(4f, 500f, 250f), dx = 10_000f, dy = -10_000f)
        near(250f, panned.centerX); near(437.5f, panned.centerY)
    }

    @Test
    fun zoomAroundKeepsTheFocusPointInPlace() {
        val v = MapView(4f, 500f, 250f)
        val focusWorld = geo.screenToWorld(v, 300f, 40f)
        val zoomed = geo.zoomAround(v, 2f, 300f, 40f)
        assertEquals(8f, zoomed.zoom)
        val after = geo.worldToScreen(zoomed, focusWorld.x, focusWorld.y)
        near(300f, after.x); near(40f, after.y)
    }

    @Test
    fun zoomOutReturnsToTheWholeWorld() {
        val v = geo.zoomCentered(MapView(2f, 300f, 100f), 1 / 4f)
        assertEquals(geo.initialView(), v)
    }

    @Test
    fun visibilityAndCentering() {
        val v = MapView(4f, 500f, 250f)
        val inView = Bounds(480f, 240f, 520f, 260f)
        val outOfView = Bounds(900f, 50f, 950f, 80f)
        assertTrue(geo.isVisible(v, inView))
        assertFalse(geo.isVisible(v, outOfView))
        val centered = geo.centerOn(v, outOfView)
        // Clamped at the world's right edge, but the country is now on screen.
        near(750f, centered.centerX)
        assertTrue(geo.isVisible(centered, outOfView))
    }
}
