package com.crazyapps.mikhuy.map

import kotlin.math.PI

/**
 * Natural Earth projection (Šavrič et al.), the same formula tools/map/build-world-map.mjs uses,
 * plus the placement on the map grid that the script writes on the "P" line.
 */
data class GridProjection(val minX: Double, val maxY: Double, val scale: Double) {

    /** Longitude/latitude in degrees → world (grid) coordinates, y down. */
    fun project(lonDeg: Double, latDeg: Double): ScreenPoint {
        val (x, y) = naturalEarth(lonDeg * PI / 180, latDeg * PI / 180)
        return ScreenPoint(((x - minX) * scale).toFloat(), ((maxY - y) * scale).toFloat())
    }

    companion object {
        fun naturalEarth(lambda: Double, phi: Double): Pair<Double, Double> {
            val phi2 = phi * phi
            val phi4 = phi2 * phi2
            return Pair(
                lambda * (0.8707 - 0.131979 * phi2 + phi4 * (-0.013791 + phi4 * (0.003971 * phi2 - 0.001529 * phi4))),
                phi * (1.007226 + phi2 * (0.015085 + phi4 * (-0.044475 + 0.028874 * phi2 - 0.005916 * phi4))),
            )
        }
    }
}
