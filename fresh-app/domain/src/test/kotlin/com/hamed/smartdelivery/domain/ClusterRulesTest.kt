package com.hamed.smartdelivery.domain

import org.junit.Assert.*
import org.junit.Test

class ClusterRulesTest {
    private val now = 1_000_000L

    @Test fun arrivalDwellIsFiveMinutes() {
        assertEquals(300_000L, ClusterRules.ARRIVAL_DWELL_MILLIS)
    }

    @Test fun arrivalTimeoutExcludesPreviousClusterForFifteenMinutes() {
        val exclusion = ClusterRules.exclusionAfterArrivalTimeout("A", now)
        assertEquals(now + 900_000L, exclusion.excludedUntilMillis)
        assertTrue(ClusterRules.isExcluded(exclusion, now + 899_999L))
        assertFalse(ClusterRules.isExcluded(exclusion, now + 900_000L))
    }

    @Test fun manualSwitchExcludesCurrentClusterForTenMinutes() {
        val exclusion = ClusterRules.exclusionAfterManualSwitch("B", now)
        assertEquals(now + 600_000L, exclusion.excludedUntilMillis)
        assertTrue(ClusterRules.isExcluded(exclusion, now + 599_999L))
        assertFalse(ClusterRules.isExcluded(exclusion, now + 600_000L))
    }

    @Test fun availableClustersOmitOnlyActiveExclusions() {
        val exclusions = listOf(
            ClusterExclusion("A", now + 10_000L),
            ClusterExclusion("B", now - 1L)
        )
        assertEquals(listOf("B", "C"), ClusterRules.available(listOf("A", "B", "C"), exclusions, now))
    }

    @Test fun resetIsRepresentedByEmptyExclusionList() {
        assertEquals(
            listOf("A", "B"),
            ClusterRules.available(listOf("A", "B"), emptyList(), now)
        )
    }
}
