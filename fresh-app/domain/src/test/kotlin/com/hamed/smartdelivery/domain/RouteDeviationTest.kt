package com.hamed.smartdelivery.domain

import org.junit.Assert.*
import org.junit.Test

class RouteDeviationTest {
    private val route = listOf(
        GeoPoint(24.7136, 46.6753),
        GeoPoint(24.7236, 46.6753)
    )

    @Test fun requiresTwoOutsideSamplesBeforeAlert() {
        val far = GeoPoint(24.7186, 46.6800)
        val first = RouteDeviationDetector.update(RouteDeviationState(), far, route, 1_000L)
        assertFalse(first.shouldAlert)
        val second = RouteDeviationDetector.update(first.state, far, route, 2_000L)
        assertTrue(second.shouldAlert)
    }

    @Test fun cooldownPreventsRepeatedAlerts() {
        val far = GeoPoint(24.7186, 46.6800)
        val first = RouteDeviationDetector.update(RouteDeviationState(), far, route, 1_000L)
        val alerted = RouteDeviationDetector.update(first.state, far, route, 2_000L)
        val duringCooldown = RouteDeviationDetector.update(alerted.state, far, route, 3_000L)
        val stillCooling = RouteDeviationDetector.update(duringCooldown.state, far, route, 10_000L)
        assertFalse(stillCooling.shouldAlert)
        val afterCooldown1 = RouteDeviationDetector.update(stillCooling.state, far, route, 23_000L)
        val afterCooldown2 = RouteDeviationDetector.update(afterCooldown1.state, far, route, 24_000L)
        assertTrue(afterCooldown2.shouldAlert)
    }

    @Test fun returningToRouteResetsOutsideCounter() {
        val far = GeoPoint(24.7186, 46.6800)
        val near = GeoPoint(24.7186, 46.6753)
        val first = RouteDeviationDetector.update(RouteDeviationState(), far, route, 1_000L)
        val returned = RouteDeviationDetector.update(first.state, near, route, 2_000L)
        val leftAgain = RouteDeviationDetector.update(returned.state, far, route, 3_000L)
        assertFalse(leftAgain.shouldAlert)
        assertEquals(1, leftAgain.state.consecutiveOutsideSamples)
    }
}
