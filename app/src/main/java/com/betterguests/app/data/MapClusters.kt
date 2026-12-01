package com.betterguests.app.data

import kotlin.math.PI
import kotlin.math.asinh
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.tan

const val CLUSTER_RADIUS = 48.0
private const val CLUSTER_COUNT_CAP = 99
private const val WORLD_AT_ZOOM_ZERO = 512.0
private const val SPLIT_SEARCH_STEP = 0.1
private const val SPLIT_ZOOM_MARGIN = 0.3
private const val SIGNIFICANT_SPLIT_SHARE = 0.2

data class MapPoint(val id: String, val at: LatLon)

data class Cluster(val ids: List<String>, val at: LatLon)

private data class Placed(val x: Double, val y: Double)

private fun projected(at: LatLon, zoom: Double): Placed {
    val world = WORLD_AT_ZOOM_ZERO * 2.0.pow(zoom)
    val mercator = asinh(tan(at.latitude * PI / 180))
    return Placed((at.longitude + 180) / 360 * world, (1 - mercator / PI) / 2 * world)
}

private class Group(first: MapPoint, var center: Placed) {
    val ids = mutableListOf(first.id)
    var at = first.at

    fun add(point: MapPoint, placed: Placed) {
        val size = ids.size
        ids.add(point.id)
        center = Placed((center.x * size + placed.x) / (size + 1), (center.y * size + placed.y) / (size + 1))
        at = LatLon(
            (at.latitude * size + point.at.latitude) / (size + 1),
            (at.longitude * size + point.at.longitude) / (size + 1),
        )
    }
}

fun clusterPoints(points: List<MapPoint>, zoom: Double, radius: Double = CLUSTER_RADIUS): List<Cluster> {
    val groups = mutableListOf<Group>()
    for (point in points) {
        val placed = projected(point.at, zoom)
        val home = groups.firstOrNull { hypot(it.center.x - placed.x, it.center.y - placed.y) <= radius }
        if (home == null) groups.add(Group(point, placed)) else home.add(point, placed)
    }
    return groups.map { Cluster(it.ids.toList(), it.at) }
}

fun clusterLabel(count: Int): String = if (count > CLUSTER_COUNT_CAP) "$CLUSTER_COUNT_CAP+" else "$count"

fun splitZoom(members: List<MapPoint>, current: Double, maximum: Double): Double {
    var firstSplit: Double? = null
    var zoom = current + SPLIT_SEARCH_STEP
    while (zoom < maximum) {
        val sizes = clusterPoints(members, zoom).map { it.ids.size }.sortedDescending()
        if (sizes.size >= 2) {
            if (firstSplit == null) firstSplit = zoom
            if (sizes[1] >= ceil(members.size * SIGNIFICANT_SPLIT_SHARE)) {
                return minOf(zoom + SPLIT_ZOOM_MARGIN, maximum)
            }
        }
        zoom += SPLIT_SEARCH_STEP
    }
    return minOf((firstSplit ?: maximum) + SPLIT_ZOOM_MARGIN, maximum)
}
