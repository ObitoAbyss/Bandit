package com.obitoabyss.bandit.tile

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Separates user-initiated network switches (which must survive Quick Settings shade close)
 * from UI refresh jobs (which are safely cancelled in onStopListening()).
 *
 * Also guards against rapid double-taps and prevents stale refreshes from overwriting
 * newer tile state.
 */
class TileOperationCoordinator(
    private val switchScope: CoroutineScope,
    private val refreshScope: CoroutineScope
) {
    private val switchInFlight = AtomicBoolean(false)
    private val refreshGeneration = AtomicLong(0L)

    @Volatile
    private var refreshJob: Job? = null

    @Volatile
    private var switchJob: Job? = null

    val isSwitching: Boolean
        get() = switchInFlight.get()

    /**
     * Launches a network switch on [switchScope].
     * Returns false if a switch is already in flight (ignoring rapid double-taps).
     */
    fun launchSwitch(
        block: suspend () -> Unit,
        onComplete: () -> Unit = {}
    ): Boolean {
        if (!switchInFlight.compareAndSet(false, true)) {
            return false
        }
        switchJob = switchScope.launch {
            try {
                block()
            } finally {
                switchInFlight.set(false)
                onComplete()
            }
        }
        return true
    }

    /**
     * Launches a tile refresh on [refreshScope].
     * Cancels only any previous refresh — NEVER touches [switchJob].
     * Stale completions are ignored via [refreshGeneration].
     */
    fun launchRefresh(
        fetch: suspend () -> Unit,
        applyIfLatest: suspend (isLatest: () -> Boolean) -> Unit
    ) {
        val gen = refreshGeneration.incrementAndGet()
        refreshJob?.cancel()
        refreshJob = refreshScope.launch {
            fetch()
            applyIfLatest { refreshGeneration.get() == gen }
        }
    }

    /** Called when Quick Settings shade closes: cancels only UI refresh, never an active switch. */
    fun cancelRefreshOnly() {
        refreshGeneration.incrementAndGet()
        refreshJob?.cancel()
        refreshJob = null
    }
}
