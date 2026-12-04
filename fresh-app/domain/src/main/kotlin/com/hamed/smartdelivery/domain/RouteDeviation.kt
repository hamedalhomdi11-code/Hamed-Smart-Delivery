package com.hamed.smartdelivery.domain

data class GeoPoint(val latitude: Double, val longitude: Double)

data class RouteDeviationState(
    val consecutiveOutsideSamples: Int = 0,
    val lastAlertAtMillis: Long? = null
)

data class RouteDeviationResult(
    val state: RouteDeviationState,
    val distanceFromRouteMeters: Double,
    val shouldAlert: Boolean
)

/**
 * Shared deviation detector for tracking and navigation.
 * The caller supplies a real routed polyline; this class never invents a route.
 */
object RouteDeviationDetector {
    const val DEVIATION_THRESHOLD_METERS = 45.0
    const val REQUIRED_OUTSIDE_SAMPLES = 2
    const val ALERT_COOLDOWN_MILLIS = 20_000L

    fun update(
        state: RouteDeviationState,
        location: GeoPoint,
        route: List<GeoPoint>,
        nowMillis: Long
    ): RouteDeviationResult {
        require(location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0)
        require(route.size >= 2) { "A route requires at least two points" }
        val distance = distanceToRouteMeters(location, route)
        if (distance <= DEVIATION_THRESHOLD_METERS) {
            return RouteDeviationResult(state.copy(consecutiveOutsideSamples = 0), distance, false)
        }

        val count = state.consecutiveOutsideSamples + 1
        val cooldownPassed = state.lastAlertAtMillis == null ||
            nowMillis - state.lastAlertAtMillis >= ALERT_COOLDOWN_MILLIS
        val alert = count >= REQUIRED_OUTSIDE_SAMPLES && cooldownPassed
        return RouteDeviationResult(
            state = state.copy(
                consecutiveOutsideSamples = if (alert) 0 else count,
                lastAlertAtMillis = if (alert) nowMillis else state.lastAlertAtMillis
            ),
            distanceFromRouteMeters = distance,
            shouldAlert = alert
        )
    }

    fun distanceToRouteMeters(location: GeoPoint, route: List<GeoPoint>): Double {
        require(route.size >= 2)
        val latitudeOrigin = Math.toRadians(location.latitude)
        val cosLatitude = kotlin.math.cos(latitudeOrigin).coerceAtLeast(1e-8)
        fun project(point: GeoPoint): Pair<Double, Double> {
            val x = 6_371_000.0 * Math.toRadians(point.longitude - location.longitude) * cosLatitude
            val y = 6_371_000.0 * Math.toRadians(point.latitude - location.latitude)
            return x to y
        }
        val segments = route.zipWithNext()
        return segments.minOf { (start, end) ->
            val a = project(start)
            val b = project(end)
            val dx = b.first - a.first
            val dy = b.second - a.second
            val lengthSquared = dx * dx + dy * dy
            val t = if (lengthSquared == 0.0) 0.0
                else ((-(a.first * dx + a.second * dy)) / lengthSquared).coerceIn(0.0, 1.0)
            kotlin.math.hypot(a.first + t * dx, a.second + t * dy)
        }
    }
}
