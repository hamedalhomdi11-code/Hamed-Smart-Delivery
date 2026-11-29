package com.hamed.smartdelivery.domain

import org.junit.Assert.*
import org.junit.Test

class WorkReducerTest {
    @Test fun startsStoppedWithNoBackgroundWork() {
        val state = WorkState()
        assertEquals(WorkMode.STOPPED, state.mode)
        assertFalse(state.shouldRunSearch)
        assertFalse(state.shouldRunLocation)
        assertFalse(state.shouldShowRoute)
        assertEquals(PrimaryAction.START_SEARCH, state.primaryAction)
        assertFalse(state.shouldShowEndWork)
    }

    @Test fun searchStartsLocationAndSearch() {
        val state = WorkReducer.reduce(WorkState(), WorkCommand.StartSearch)
        assertEquals(WorkMode.SEARCHING, state.mode)
        assertTrue(state.shouldRunSearch)
        assertTrue(state.shouldRunLocation)
        assertTrue(state.shouldShowRoute)
        assertEquals(PrimaryAction.ORDER_RECEIVED, state.primaryAction)
        assertTrue(state.shouldShowEndWork)
    }

    @Test fun receivingOrderStopsSearchLocationAndRoute() {
        val searching = WorkReducer.reduce(WorkState(), WorkCommand.StartSearch)
        val stopped = WorkReducer.reduce(searching, WorkCommand.OrderReceived)
        assertEquals(WorkMode.STOPPED, stopped.mode)
        assertFalse(stopped.shouldRunSearch)
        assertFalse(stopped.shouldRunLocation)
        assertFalse(stopped.shouldShowRoute)
        assertEquals(PrimaryAction.TASK_COMPLETE, stopped.primaryAction)
        assertTrue(stopped.shouldShowEndWork)
    }

    @Test fun taskCompletionRestartsSearch() {
        val searching = WorkReducer.reduce(WorkState(), WorkCommand.StartSearch)
        val order = WorkReducer.reduce(searching, WorkCommand.OrderReceived)
        val next = WorkReducer.reduce(order, WorkCommand.TaskCompleted)
        assertEquals(WorkMode.SEARCHING, next.mode)
        assertTrue(next.shouldRunSearch)
        assertTrue(next.shouldRunLocation)
        assertEquals(PrimaryAction.ORDER_RECEIVED, next.primaryAction)
    }

    @Test fun endWorkResetsToInitialState() {
        val searching = WorkReducer.reduce(WorkState(), WorkCommand.StartSearch)
        val ended = WorkReducer.reduce(searching, WorkCommand.EndWork)
        assertEquals(WorkState(), ended)
        assertFalse(ended.shouldRunSearch)
        assertFalse(ended.shouldRunLocation)
        assertFalse(ended.shouldShowEndWork)
    }

    @Test fun orderReceivedIsIgnoredOutsideSearchMode() {
        val state = WorkState()
        assertEquals(state, WorkReducer.reduce(state, WorkCommand.OrderReceived))
    }

    @Test fun taskCompletedIsIgnoredWithoutReceivedOrder() {
        val state = WorkReducer.reduce(WorkState(), WorkCommand.StartSearch)
        assertEquals(state, WorkReducer.reduce(state, WorkCommand.TaskCompleted))
    }
}
