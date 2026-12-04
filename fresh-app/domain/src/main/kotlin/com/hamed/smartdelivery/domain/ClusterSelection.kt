package com.hamed.smartdelivery.domain

data class ClusterCandidate(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Double,
    val placeCount: Int
)

data class RankedCluster(
    val cluster: ClusterCandidate,
    val distanceMeters: Double
)

object ClusterSelection {
    fun distanceMeters(
        fromLatitude: Double,
        fromLongitude: Double,
        toLatitude: Double,
        toLongitude: Double
    ): Double {
        val earthRadius = 6_371_000.0
        val dLat = Math.toRadians(toLatitude - fromLatitude)
        val dLon = Math.toRadians(toLongitude - fromLongitude)
        val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
            kotlin.math.cos(Math.toRadians(fromLatitude)) *
            kotlin.math.cos(Math.toRadians(toLatitude)) *
            kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        return 2 * earthRadius * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
    }

    fun rankNearest(
        latitude: Double,
        longitude: Double,
        clusters: List<ClusterCandidate>,
        exclusions: List<ClusterExclusion>,
        nowMillis: Long
    ): List<RankedCluster> {
        val availableIds = ClusterRules.available(clusters.map { it.id }, exclusions, nowMillis).toSet()
        return clusters.asSequence()
            .filter { it.id in availableIds }
            .map { RankedCluster(it, distanceMeters(latitude, longitude, it.latitude, it.longitude)) }
            .sortedBy { it.distanceMeters }
            .toList()
    }
}
