package com.hamed.smartdelivery.domain

import org.junit.Assert.*
import org.junit.Test

class ClusterEngineTest {
    private val near = ClusterCandidate("a", "A", 24.7136, 46.6753, 150.0, 40)
    private val next = ClusterCandidate("b", "B", 24.7200, 46.6800, 120.0, 25)

    @Test fun manualSwitchExcludesCurrentForTenMinutes() {
        val state = ClusterEngineState(current = near)
        val switched = ClusterEngine.switchManually(
            state, near.latitude, near.longitude, listOf(near, next), 1_000L
        )
        assertEquals("b", switched.current?.id)
        assertEquals(1, switched.exclusions.size)
        assertEquals(1_000L + ClusterRules.MANUAL_SWITCH_EXCLUSION_MILLIS,
            switched.exclusions.single().excludedUntilMillis)
    }

    @Test fun fiveMinuteArrivalExcludesCurrentForFifteenMinutes() {
        val initial = ClusterEngineState(current = near)
        val atArrival = ClusterEngine.updateLocation(
            initial, near.latitude, near.longitude, listOf(near, next), 10_000L
        )
        assertEquals("a", atArrival.visit?.clusterId)

        val afterDwell = ClusterEngine.updateLocation(
            atArrival, near.latitude, near.longitude, listOf(near, next),
            10_000L + ClusterRules.ARRIVAL_DWELL_MILLIS
        )
        assertEquals("b", afterDwell.current?.id)
        assertEquals(10_000L + ClusterRules.ARRIVAL_DWELL_MILLIS +
            ClusterRules.ARRIVAL_EXCLUSION_MILLIS,
            afterDwell.exclusions.single().excludedUntilMillis)
    }

    @Test fun resetClearsAllExclusions() {
        val state = ClusterEngineState(
            current = near,
            exclusions = listOf(ClusterRules.exclusionAfterManualSwitch("a", 0L))
        )
        val reset = ClusterEngine.reset(
            near.latitude, near.longitude, listOf(near, next), 1_000L
        )
        assertTrue(reset.exclusions.isEmpty())
        assertEquals("a", reset.current?.id)
    }
}
