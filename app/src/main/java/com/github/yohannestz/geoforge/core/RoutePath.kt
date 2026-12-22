package com.github.yohannestz.geoforge.core

/**
 * A polyline with precomputed cumulative distances so a position at any travelled
 * distance can be found in O(log n).
 */
class RoutePath(points: List<LatLng>) {
    val points: List<LatLng> = points.fold(mutableListOf()) { acc, p ->
        if (acc.lastOrNull() != p) acc.add(p)
        acc
    }

    private val cumulative = DoubleArray(this.points.size)

    init {
        require(this.points.isNotEmpty()) { "RoutePath needs at least one point" }
        for (i in 1 until this.points.size) {
            cumulative[i] = cumulative[i - 1] + Geo.distanceMeters(this.points[i - 1], this.points[i])
        }
    }

    val lengthMeters: Double get() = cumulative.last()

    data class Sample(val position: LatLng, val bearing: Float)

    fun sampleAt(distanceMeters: Double): Sample {
        if (points.size == 1) return Sample(points[0], 0f)
        val d = distanceMeters.coerceIn(0.0, lengthMeters)
        // Index of the segment start: the last i with cumulative[i] <= d.
        val lo = segmentIndex(d)
        val a = points[lo]
        val b = points[lo + 1]
        val segment = cumulative[lo + 1] - cumulative[lo]
        val t = if (segment <= 0.0) 0.0 else (d - cumulative[lo]) / segment
        return Sample(Geo.lerp(a, b, t), Geo.bearingDegrees(a, b))
    }

    /** Splits the path at [distanceMeters] into the travelled part and the remaining part. */
    fun splitAt(distanceMeters: Double): Pair<List<LatLng>, List<LatLng>> {
        if (points.size == 1) return points to points
        val d = distanceMeters.coerceIn(0.0, lengthMeters)
        val idx = segmentIndex(d)
        val cut = sampleAt(d).position
        val before = points.subList(0, idx + 1) + cut
        val after = listOf(cut) + points.subList(idx + 1, points.size)
        return before to after
    }

    private fun segmentIndex(d: Double): Int {
        var lo = 0
        var hi = points.size - 2
        while (lo < hi) {
            val mid = (lo + hi + 1) ushr 1
            if (cumulative[mid] <= d) lo = mid else hi = mid - 1
        }
        return lo
    }
}
