package com.hamed.smartdelivery.domain

import org.junit.Assert.*
import org.junit.Test

class ClusterVisitTest {
    @Test fun remainsAtClusterUntilFiveMinutes() {
        val visit = ClusterVisit("cluster-1", 10_000L)
        val decision = ClusterVisitReducer.evaluate(visit, 309_999L)
        assertTrue(decision is ClusterDecision.KeepCurrent)
        assertEquals(1L, (decision as ClusterDecision.KeepCurrent).remainingMillis)
    }

    @Test fun movesAwayAtFiveMinuteBoundaryAndExcludesForFifteenMinutes() {
        val visit = ClusterVisit("cluster-1", 10_000L)
        val decision = ClusterVisitReducer.evaluate(visit, 310_000L)
        assertTrue(decision is ClusterDecision.MoveAway)
        val exclusion = (decision as ClusterDecision.MoveAway).exclude
        assertEquals("cluster-1", exclusion.clusterId)
        assertEquals(1_210_000L, exclusion.excludedUntilMillis)
    }

    @Test fun clockBeforeArrivalDoesNotCreateNegativeRemainingTime() {
        val visit = ClusterVisit("cluster-1", 100_000L)
        assertEquals(300_000L, visit.remainingDwellMillis(0L))
    }
}
