package com.obitoabyss.bandit

import com.obitoabyss.bandit.tile.TileOperationCoordinator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TileOperationCoordinatorTest {

    @Test
    fun closingQuickSettings_cancelsRefreshOnly_neverActiveSwitch() = runTest {
        val coordinator = TileOperationCoordinator(this, this)
        val gate = CompletableDeferred<Unit>()
        var switchFinished = false

        val accepted = coordinator.launchSwitch(block = {
            gate.await()
            switchFinished = true
        })
        assertTrue(accepted)
        assertTrue(coordinator.isSwitching)

        // Simulate onStopListening() when user closes Quick Settings shade
        coordinator.cancelRefreshOnly()

        // Switch must still complete
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(switchFinished)
        assertFalse(coordinator.isSwitching)
    }

    @Test
    fun rapidRepeatedTaps_ignoreOverlappingSwitch() = runTest {
        val coordinator = TileOperationCoordinator(this, this)
        val gate = CompletableDeferred<Unit>()
        var runs = 0

        assertTrue(coordinator.launchSwitch(block = {
            runs++
            gate.await()
        }))
        // Second rapid tap while first is in flight is ignored
        assertFalse(coordinator.launchSwitch(block = { runs++ }))

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, runs)
    }

    @Test
    fun refreshDuringSwitch_doesNotCancelSwitch_andDropsStaleRefresh() = runTest {
        val coordinator = TileOperationCoordinator(this, this)
        val switchGate = CompletableDeferred<Unit>()
        val firstRefreshGate = CompletableDeferred<Unit>()
        var switchCompleted = false
        val applied = mutableListOf<String>()

        coordinator.launchSwitch(block = {
            switchGate.await()
            switchCompleted = true
        })

        coordinator.launchRefresh(
            fetch = { firstRefreshGate.await() },
            applyIfLatest = { isLatest -> if (isLatest()) applied.add("stale") }
        )

        // Newer refresh supersedes the first refresh without cancelling the switch
        coordinator.launchRefresh(
            fetch = { },
            applyIfLatest = { isLatest -> if (isLatest()) applied.add("fresh") }
        )

        firstRefreshGate.complete(Unit)
        switchGate.complete(Unit)
        advanceUntilIdle()

        assertTrue(switchCompleted)
        assertEquals(listOf("fresh"), applied)
    }
}
