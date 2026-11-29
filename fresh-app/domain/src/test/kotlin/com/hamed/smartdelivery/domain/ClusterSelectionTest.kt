package com.hamed.smartdelivery.domain

import org.junit.Assert.*
import org.junit.Test

class ClusterSelectionTest {
    @Test fun ranksNearestClusterFirst() {
        val clusters = listOf(
            ClusterCandidate("far", "Far", 24.80, 46.70, 500.0, 12),
            ClusterCandidate("near", "Near", 24.71, 46.67, 300.0, 8)
        )
        val ranked = ClusterSelection.rankNearest(24.7136, 46.6753, clusters, emptyList(), 0L)
        assertEquals("near", ranked.first().cluster.id)
    }

    @Test fun excludesTemporarilyBlockedCluster() {
        val clusters = listOf(
            ClusterCandidate("blocked", "Blocked", 24.7136, 46.6753, 300.0, 20),
            ClusterCandidate("other", "Other", 24.72, 46.68, 300.0, 10)
        )
        val exclusion = ClusterRules.exclusionAfterManualSwitch("blocked", 100L)
        val ranked = ClusterSelection.rankNearest(24.7136, 46.6753, clusters, listOf(exclusion), 101L)
        assertEquals(listOf("other"), ranked.map { it.cluster.id })
    }

    @Test fun calculatesZeroDistanceForSameCoordinates() {
        assertEquals(0.0, ClusterSelection.distanceMeters(24.7, 46.6, 24.7, 46.6), 0.001)
    }
}
