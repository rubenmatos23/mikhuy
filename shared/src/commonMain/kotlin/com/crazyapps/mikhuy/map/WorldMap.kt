package com.crazyapps.mikhuy.map

import com.crazyapps.mikhuy.model.CountryCode

/** Axis-aligned bounds in world (grid) units. */
data class Bounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2
    val centerY: Float get() = (top + bottom) / 2

    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom
}

/**
 * One country shape from the bundled Natural Earth map.
 * [rings] hold x,y pairs (world units, y down); several rings are combined with the even-odd rule.
 */
class MapCountry(
    val code: CountryCode,
    val name: String,
    val continent: String,
    val rings: List<FloatArray>,
) {
    val bounds: Bounds = run {
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (ring in rings) {
            for (i in ring.indices step 2) {
                l = minOf(l, ring[i]); r = maxOf(r, ring[i])
                t = minOf(t, ring[i + 1]); b = maxOf(b, ring[i + 1])
            }
        }
        Bounds(l, t, r, b)
    }

    /** Bounds of the largest ring, used to place the selection badge on the main landmass. */
    val mainBounds: Bounds = rings.maxBy { ringArea(it) }.let { ring ->
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in ring.indices step 2) {
            l = minOf(l, ring[i]); r = maxOf(r, ring[i])
            t = minOf(t, ring[i + 1]); b = maxOf(b, ring[i + 1])
        }
        Bounds(l, t, r, b)
    }

    /** Even-odd point-in-polygon test over all rings. */
    fun contains(x: Float, y: Float): Boolean {
        if (!bounds.contains(x, y)) return false
        var inside = false
        for (ring in rings) {
            val n = ring.size / 2
            var j = n - 1
            for (i in 0 until n) {
                val xi = ring[2 * i]; val yi = ring[2 * i + 1]
                val xj = ring[2 * j]; val yj = ring[2 * j + 1]
                if ((yi > y) != (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
                j = i
            }
        }
        return inside
    }

    private companion object {
        fun ringArea(ring: FloatArray): Float {
            var area = 0f
            val n = ring.size / 2
            var j = n - 1
            for (i in 0 until n) {
                area += (ring[2 * j] + ring[2 * i]) * (ring[2 * j + 1] - ring[2 * i + 1])
                j = i
            }
            return kotlin.math.abs(area / 2)
        }
    }
}

class WorldMap(
    val width: Float,
    val height: Float,
    val countries: List<MapCountry>,
    /** Null for hand-written data without a "P" line (tests). */
    val projection: GridProjection? = null,
) {
    private val byCode = countries.associateBy { it.code }

    fun country(code: CountryCode): MapCountry? = byCode[code]

    /**
     * Country at a world point, or null for sea.
     * If [tolerance] > 0 and no shape contains the point, the closest country whose bounds are within
     * [tolerance] is returned, which makes small countries easier to tap.
     */
    fun countryAt(x: Float, y: Float, tolerance: Float = 0f): MapCountry? {
        countries.firstOrNull { it.contains(x, y) }?.let { return it }
        if (tolerance <= 0f) return null
        return countries
            .map { it to distanceToBounds(it.bounds, x, y) }
            .filter { it.second <= tolerance }
            .minByOrNull { it.second }
            ?.first
    }

    private fun distanceToBounds(b: Bounds, x: Float, y: Float): Float {
        val dx = maxOf(b.left - x, 0f, x - b.right)
        val dy = maxOf(b.top - y, 0f, y - b.bottom)
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }

    companion object {
        /** Parses the format written by tools/map/build-world-map.mjs. */
        fun parse(text: String): WorldMap {
            var width = 0f
            var height = 0f
            var projection: GridProjection? = null
            val countries = mutableListOf<MapCountry>()
            var header: List<String>? = null
            val rings = mutableListOf<FloatArray>()

            fun flush() {
                val h = header ?: return
                if (rings.isNotEmpty()) countries += MapCountry(h[0], h.getOrElse(1) { h[0] }, h.getOrElse(2) { "" }, rings.toList())
                rings.clear()
            }

            for (line in text.lineSequence()) {
                when {
                    line.startsWith("W ") -> line.substring(2).split(' ').let {
                        width = it[0].toFloat()
                        height = it[1].toFloat()
                    }
                    line.startsWith("P ") -> line.substring(2).split(' ').let {
                        projection = GridProjection(it[0].toDouble(), it[1].toDouble(), it[2].toDouble())
                    }
                    line.startsWith("C ") -> {
                        flush()
                        header = line.substring(2).split('|')
                    }
                    line.startsWith("R ") -> {
                        val points = line.substring(2).split(' ')
                        val ring = FloatArray(points.size * 2)
                        points.forEachIndexed { i, p ->
                            val comma = p.indexOf(',')
                            ring[2 * i] = p.substring(0, comma).toFloat()
                            ring[2 * i + 1] = p.substring(comma + 1).toFloat()
                        }
                        rings += ring
                    }
                }
            }
            flush()
            require(width > 0 && height > 0) { "Missing W line in world map data" }
            return WorldMap(width, height, countries, projection)
        }
    }
}
