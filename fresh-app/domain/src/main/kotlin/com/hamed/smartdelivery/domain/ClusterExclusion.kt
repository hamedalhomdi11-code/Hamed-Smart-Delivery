package com.hamed.smartdelivery.domain

/** All timestamps are epoch milliseconds from an injected clock. */
data class ClusterExclusion(
    val clusterId: String,
    val excludedUntilMillis: Long
)

enum class ExclusionReason { ARRIVAL_TIMEOUT, MANUAL_SWITCH }

object ClusterRules {
    const val ARRIVAL_DWELL_MILLIS = 5 * 60 * 1000L
    const val ARRIVAL_EXCLUSION_MILLIS = 15 * 60 * 1000L
    const val MANUAL_SWITCH_EXCLUSION_MILLIS = 10 * 60 * 1000L

    fun exclusionAfterArrivalTimeout(clusterId: String, nowMillis: Long) =
        ClusterExclusion(clusterId, nowMillis + ARRIVAL_EXCLUSION_MILLIS)

    fun exclusionAfterManualSwitch(clusterId: String, nowMillis: Long) =
        ClusterExclusion(clusterId, nowMillis + MANUAL_SWITCH_EXCLUSION_MILLIS)

    fun isExcluded(exclusion: ClusterExclusion, nowMillis: Long): Boolean =
        nowMillis < exclusion.excludedUntilMillis

    fun available(
        clusterIds: List<String>,
        exclusions: List<ClusterExclusion>,
        nowMillis: Long
    ): List<String> {
        val excludedIds = exclusions
            .filter { isExcluded(it, nowMillis) }
            .map { it.clusterId }
            .toSet()
        return clusterIds.filterNot { it in excludedIds }
    }
}
