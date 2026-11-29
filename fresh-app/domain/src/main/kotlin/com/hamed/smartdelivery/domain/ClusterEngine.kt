package com.hamed.smartdelivery.domain

data class ClusterEngineState(
    val current: ClusterCandidate? = null,
    val visit: ClusterVisit? = null,
    val exclusions: List<ClusterExclusion> = emptyList()
)

object ClusterEngine {
    fun updateLocation(
        state: ClusterEngineState,
        latitude: Double,
        longitude: Double,
        candidates: List<ClusterCandidate>,
        nowMillis: Long
    ): ClusterEngineState {
        val activeExclusions = state.exclusions.filter { ClusterRules.isExcluded(it, nowMillis) }
        val current = state.current
        if (current == null) {
            val next = choose(latitude, longitude, candidates, activeExclusions, nowMillis)
            return state.copy(current = next, visit = null, exclusions = activeExclusions)
        }

        val distance = ClusterSelection.distanceMeters(
            latitude, longitude, current.latitude, current.longitude
        )
        val arrived = distance <= current.radiusMeters.coerceAtLeast(40.0)
        if (!arrived) return state.copy(exclusions = activeExclusions, visit = null)

        val visit = state.visit ?: ClusterVisit(current.id, nowMillis)
        if (!visit.dwellCompleted(nowMillis)) {
            return state.copy(visit = visit, exclusions = activeExclusions)
        }

        val excluded = activeExclusions + ClusterRules.exclusionAfterArrivalTimeout(current.id, nowMillis)
        val next = choose(latitude, longitude, candidates, excluded, nowMillis)
        return ClusterEngineState(current = next, visit = null, exclusions = excluded)
    }

    fun switchManually(
        state: ClusterEngineState,
        latitude: Double,
        longitude: Double,
        candidates: List<ClusterCandidate>,
        nowMillis: Long
    ): ClusterEngineState {
        val active = state.exclusions.filter { ClusterRules.isExcluded(it, nowMillis) }
        val excluded = state.current?.let {
            active + ClusterRules.exclusionAfterManualSwitch(it.id, nowMillis)
        } ?: active
        return ClusterEngineState(
            current = choose(latitude, longitude, candidates, excluded, nowMillis),
            visit = null,
            exclusions = excluded
        )
    }

    fun reset(
        latitude: Double,
        longitude: Double,
        candidates: List<ClusterCandidate>,
        nowMillis: Long
    ) = ClusterEngineState(
        current = choose(latitude, longitude, candidates, emptyList(), nowMillis),
        visit = null,
        exclusions = emptyList()
    )

    private fun choose(
        latitude: Double,
        longitude: Double,
        candidates: List<ClusterCandidate>,
        exclusions: List<ClusterExclusion>,
        nowMillis: Long
    ): ClusterCandidate? = ClusterSelection.rankNearest(
        latitude, longitude, candidates, exclusions, nowMillis
    ).firstOrNull()?.cluster
}
