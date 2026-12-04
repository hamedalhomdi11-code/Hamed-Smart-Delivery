package com.hamed.smartdelivery.domain

/**
 * Pure domain state for the new app. No Android dependencies.
 * GPS/search/route effects are enabled only while SEARCHING.
 */
enum class WorkMode { STOPPED, SEARCHING }

data class WorkState(
    val mode: WorkMode = WorkMode.STOPPED,
    val hasReceivedOrder: Boolean = false,
    val workSessionActive: Boolean = false
) {
    val shouldRunSearch: Boolean get() = mode == WorkMode.SEARCHING
    val shouldRunLocation: Boolean get() = mode == WorkMode.SEARCHING
    val shouldShowRoute: Boolean get() = mode == WorkMode.SEARCHING
    val primaryAction: PrimaryAction
        get() = if (mode == WorkMode.SEARCHING) PrimaryAction.ORDER_RECEIVED
        else if (hasReceivedOrder) PrimaryAction.TASK_COMPLETE
        else PrimaryAction.START_SEARCH
    val shouldShowEndWork: Boolean get() = workSessionActive
}

enum class PrimaryAction { START_SEARCH, ORDER_RECEIVED, TASK_COMPLETE }

sealed interface WorkCommand {
    data object StartSearch : WorkCommand
    data object OrderReceived : WorkCommand
    data object TaskCompleted : WorkCommand
    data object EndWork : WorkCommand
}

object WorkReducer {
    fun reduce(state: WorkState, command: WorkCommand): WorkState = when (command) {
        WorkCommand.StartSearch -> state.copy(
            mode = WorkMode.SEARCHING,
            hasReceivedOrder = false,
            workSessionActive = true
        )
        WorkCommand.OrderReceived -> {
            if (state.mode != WorkMode.SEARCHING) state
            else state.copy(mode = WorkMode.STOPPED, hasReceivedOrder = true)
        }
        WorkCommand.TaskCompleted -> {
            if (!state.hasReceivedOrder || state.mode != WorkMode.STOPPED) state
            else state.copy(
                mode = WorkMode.SEARCHING,
                hasReceivedOrder = false,
                workSessionActive = true
            )
        }
        WorkCommand.EndWork -> WorkState()
    }
}
