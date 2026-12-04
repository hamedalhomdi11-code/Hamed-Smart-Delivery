package com.hamed.smartdelivery.domain

data class ClusterVisit(
    val clusterId: String,
    val arrivedAtMillis: Long
) {
    fun dwellCompleted(nowMillis: Long): Boolean =
        nowMillis - arrivedAtMillis >= ClusterRules.ARRIVAL_DWELL_MILLIS

    fun remainingDwellMillis(nowMillis: Long): Long =
        (ClusterRules.ARRIVAL_DWELL_MILLIS - (nowMillis - arrivedAtMillis).coerceAtLeast(0L))
            .coerceAtLeast(0L)
}

sealed interface ClusterDecision {
    data class KeepCurrent(val visit: ClusterVisit, val remainingMillis: Long) : ClusterDecision
    data class MoveAway(val exclude: ClusterExclusion) : ClusterDecision
}

object ClusterVisitReducer {
    fun evaluate(visit: ClusterVisit, nowMillis: Long): ClusterDecision =
        if (visit.dwellCompleted(nowMillis)) {
            ClusterDecision.MoveAway(
                ClusterRules.exclusionAfterArrivalTimeout(visit.clusterId, nowMillis)
            )
        } else {
            ClusterDecision.KeepCurrent(visit, visit.remainingDwellMillis(nowMillis))
        }
}
