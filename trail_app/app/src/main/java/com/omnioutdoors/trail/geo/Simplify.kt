package com.omnioutdoors.trail.geo

/**
 * Ramer–Douglas–Peucker, iteratively.
 *
 * A day's recording at 5 s intervals is around 17 000 fixes. Handing all of
 * them to the map is what makes a track scroll like treacle, and handing all
 * of them to a share link is what makes it time out. The recursion is
 * flattened onto an explicit stack because a pathological track really can be
 * deep enough to blow the JVM stack, and a crash on Save loses the walk.
 */
object Simplify {

    /** Good default for display: below GPS noise, above visible corner-cutting. */
    const val DISPLAY_TOLERANCE_M = 8.0

    /** Tighter, for export — other people's apps will re-render this. */
    const val EXPORT_TOLERANCE_M = 2.0

    fun simplify(points: List<GeoPoint>, toleranceM: Double = DISPLAY_TOLERANCE_M): List<GeoPoint> {
        if (points.size < 3) return points.toList()

        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.size - 1] = true

        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.size - 1)

        while (stack.isNotEmpty()) {
            val (start, end) = stack.removeLast()
            if (end <= start + 1) continue

            var worst = -1.0
            var worstIndex = -1
            val a = points[start]
            val b = points[end]
            for (i in start + 1 until end) {
                val hit = Geo.pointToSegment(points[i].lat, points[i].lon, a.lat, a.lon, b.lat, b.lon)
                if (hit.distanceM > worst) {
                    worst = hit.distanceM
                    worstIndex = i
                }
            }
            if (worst > toleranceM && worstIndex > 0) {
                keep[worstIndex] = true
                stack.addLast(start to worstIndex)
                stack.addLast(worstIndex to end)
            }
        }
        return points.filterIndexed { index, _ -> keep[index] }
    }
}
