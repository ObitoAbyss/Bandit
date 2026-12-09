package com.obitoabyss.bandit.telephony

import com.obitoabyss.bandit.data.BanditSessionState
import com.obitoabyss.bandit.data.CustomCycleCodec
import com.obitoabyss.bandit.data.CustomCycleStep
import com.obitoabyss.bandit.data.SessionStatus
import com.obitoabyss.bandit.data.SessionStore
import com.obitoabyss.bandit.data.ToggleMode
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

enum class SwitchOutcome {
    /** Setter accepted and post-write readback matched the requested cellular bits. */
    VERIFIED_SUCCESS,
    /** Setter accepted, but readback failed/was restricted by the ROM. */
    ACCEPTED_UNVERIFIED,
    /** Setter accepted, but readback returned a different cellular bitmask. */
    MISMATCH,
    /** Setter rejected the request or threw an exception. */
    FAILED,
    /** No valid SIM subscription is available. */
    NO_SIM
}

data class ModemReadResult(
    val success: Boolean,
    val mask: Long = -1L,
    val legacyMode: Int = -1,
    val engine: String = "",
    val error: String? = null
)

data class ModemApplyResult(
    val outcome: SwitchOutcome,
    val requestedMask: Long = -1L,
    val verifiedMask: Long = -1L,
    val verifiedLegacyMode: Int = -1,
    val engine: String = "",
    val message: String
)

interface TelephonyGateway {
    fun readCurrent(subId: Int): ModemReadResult
    fun applyTarget(subId: Int, targetMask: Long, targetLegacyMode: Int? = null): ModemApplyResult
}

interface TransitionLogger {
    fun log(tag: String, message: String, isError: Boolean = false)
}

/**
 * Pure, unit-testable state machine governing Bandit's network transitions, crash-safe
 * restoration ownership, per-SIM mutual exclusion, and external-change detection.
 *
 * Shared by both MainActivity and NetworkModeTileService so concurrent UI/Tile actions
 * on the same SIM can never race or corrupt restoration state.
 */
class NetworkTransitionEngine(
    private val gateway: TelephonyGateway,
    private val store: SessionStore,
    private val logger: TransitionLogger
) {
    private val simLocks = ConcurrentHashMap<Int, Mutex>()

    private fun mutexFor(subId: Int): Mutex = simLocks.computeIfAbsent(subId) { Mutex() }

    /**
     * Reconciles any PENDING_UNCERTAIN session against a live modem read without blindly
     * discarding the original snapshot when readback is unavailable.
     */
    fun reconcileSession(subId: Int, live: ModemReadResult): BanditSessionState {
        val current = store.getSession(subId)
        if (current.status != SessionStatus.PENDING_UNCERTAIN) return current
        if (!live.success) {
            logger.log("SESSION", "subId=$subId remains PENDING_UNCERTAIN (readback unavailable)")
            return current
        }

        val matchesApplied = matchesConfig(live, current.appliedMask, current.appliedLegacyMode)
        val matchesOriginal = matchesConfig(live, current.originalMask, current.originalLegacyMode)

        return when {
            matchesApplied && current.pendingIsRestore -> {
                store.clearSession(subId)
                logger.log("SESSION", "Reconciled PENDING_UNCERTAIN restore on subId=$subId -> IDLE")
                BanditSessionState()
            }
            matchesApplied -> {
                val active = current.copy(status = SessionStatus.ACTIVE, pendingIsRestore = false)
                store.commitSession(subId, active)
                logger.log("SESSION", "Reconciled PENDING_UNCERTAIN lock on subId=$subId -> ACTIVE")
                active
            }
            matchesOriginal && !current.pendingIsRestore -> {
                store.clearSession(subId)
                logger.log("SESSION", "Reconciled PENDING_UNCERTAIN on subId=$subId: modem still at original -> IDLE")
                BanditSessionState()
            }
            matchesOriginal && current.pendingIsRestore -> {
                // Pending restore actually succeeded (modem is back at original)
                store.clearSession(subId)
                logger.log("SESSION", "Reconciled PENDING_UNCERTAIN restore on subId=$subId: back at original -> IDLE")
                BanditSessionState()
            }
            else -> {
                // Modem matches neither applied nor original: external change occurred
                store.clearSession(subId)
                logger.log("SESSION", "External change detected while reconciling subId=$subId; cleared stale session")
                BanditSessionState()
            }
        }
    }

    suspend fun readAndReconcile(subId: Int): Pair<ModemReadResult, BanditSessionState> {
        return mutexFor(subId).withLock {
            val read = gateway.readCurrent(subId)
            val session = reconcileSession(subId, read)
            read to session
        }
    }

    suspend fun toggle(
        subId: Int,
        simLabel: String,
        mode: ToggleMode,
        source: String,
        customSteps: List<CustomCycleStep> = CustomCycleCodec.DEFAULT_STEPS
    ): ModemApplyResult = mutexFor(subId).withLock {
        val live = gateway.readCurrent(subId)
        var session = reconcileSession(subId, live)

        // If we had an ACTIVE session, verify the user didn't change the mode externally
        if (session.status == SessionStatus.ACTIVE && live.success) {
            if (!matchesConfig(live, session.appliedMask, session.appliedLegacyMode)) {
                logger.log(
                    "SESSION",
                    "External modification detected on $simLabel (expected 0x${session.appliedMask.toString(16)}, live 0x${live.mask.toString(16)}). Treating live config as new baseline."
                )
                store.clearSession(subId)
                session = BanditSessionState()
            }
        }

        // If still PENDING_UNCERTAIN (read failed), avoid overwriting original snapshot
        val liveMask = if (live.success) live.mask else -1L
        val liveLegacy = if (live.success) live.legacyMode else -1

        val isBanditOwned = session.status == SessionStatus.ACTIVE || session.status == SessionStatus.PENDING_UNCERTAIN

        // Determine target mask/legacy & whether this step is a restore to original
        val plan = computeNextTransition(
            mode = mode,
            liveMask = liveMask,
            liveLegacy = liveLegacy,
            session = session,
            isBanditOwned = isBanditOwned,
            customSteps = customSteps
        )

        if (plan.targetMask <= 0L && (plan.targetLegacyMode == null || plan.targetLegacyMode < 0)) {
            return@withLock ModemApplyResult(
                outcome = SwitchOutcome.FAILED,
                message = "Cannot determine target network mode because current modem state could not be read."
            )
        }

        val previousSessionBeforeCall = session

        // Crash-safe commit BEFORE invoking telephony setter
        val pendingSession = BanditSessionState(
            status = SessionStatus.PENDING_UNCERTAIN,
            originalMask = plan.originalMask,
            originalLegacyMode = plan.originalLegacyMode,
            appliedMask = plan.targetMask,
            appliedLegacyMode = plan.targetLegacyMode ?: TelephonyBitmasks.maskToLegacyModeOrNull(plan.targetMask) ?: -1,
            appliedModeId = mode.id,
            pendingIsRestore = plan.isRestoreToOriginal
        )
        store.commitSession(subId, pendingSession)

        logger.log(
            "TELEPHONY",
            "$source ($simLabel, mode=${mode.id}, restore=${plan.isRestoreToOriginal}) -> 0x${plan.targetMask.toString(16)}"
        )

        val result = gateway.applyTarget(subId, plan.targetMask, plan.targetLegacyMode)

        when (result.outcome) {
            SwitchOutcome.VERIFIED_SUCCESS -> {
                if (plan.isRestoreToOriginal) {
                    store.clearSession(subId)
                } else {
                    store.commitSession(
                        subId,
                        pendingSession.copy(
                            status = SessionStatus.ACTIVE,
                            appliedMask = if (result.verifiedMask > 0L) result.verifiedMask else plan.targetMask,
                            appliedLegacyMode = if (result.verifiedLegacyMode >= 0) result.verifiedLegacyMode else pendingSession.appliedLegacyMode,
                            pendingIsRestore = false
                        )
                    )
                }
            }
            SwitchOutcome.FAILED -> {
                // Definite rejection/failure: roll back cleanly to pre-call session state
                if (previousSessionBeforeCall.status == SessionStatus.IDLE) {
                    store.clearSession(subId)
                } else {
                    store.commitSession(subId, previousSessionBeforeCall)
                }
            }
            SwitchOutcome.ACCEPTED_UNVERIFIED,
            SwitchOutcome.MISMATCH -> {
                // Uncertain outcome: keep PENDING_UNCERTAIN so original snapshot is NEVER lost!
                logger.log(
                    "SESSION",
                    "Preserving PENDING_UNCERTAIN on subId=$subId (${result.outcome}) to protect original snapshot.",
                    isError = result.outcome == SwitchOutcome.MISMATCH
                )
            }
            SwitchOutcome.NO_SIM -> {
                store.commitSession(subId, previousSessionBeforeCall)
            }
        }

        result
    }

    /**
     * Emergency Reset to Auto: applies MASK_DEFAULT_AUTO and clears any active Bandit session
     * on verified success (or preserves PENDING_UNCERTAIN if unverified).
     */
    suspend fun resetToAuto(
        subId: Int,
        simLabel: String,
        source: String = "Emergency Reset"
    ): ModemApplyResult = mutexFor(subId).withLock {
        val previous = store.getSession(subId)
        val targetMask = TelephonyBitmasks.MASK_DEFAULT_AUTO
        val targetLegacy = TelephonyBitmasks.maskToLegacyModeOrNull(targetMask)

        val pending = BanditSessionState(
            status = SessionStatus.PENDING_UNCERTAIN,
            originalMask = if (previous.hasOriginalSnapshot) previous.originalMask else targetMask,
            originalLegacyMode = if (previous.hasOriginalSnapshot) previous.originalLegacyMode else (targetLegacy ?: -1),
            appliedMask = targetMask,
            appliedLegacyMode = targetLegacy ?: -1,
            appliedModeId = "reset_auto",
            pendingIsRestore = true
        )
        store.commitSession(subId, pending)
        logger.log("TELEPHONY", "$source on $simLabel -> MASK_DEFAULT_AUTO (0x${targetMask.toString(16)})")

        val result = gateway.applyTarget(subId, targetMask, targetLegacy)
        when (result.outcome) {
            SwitchOutcome.VERIFIED_SUCCESS -> store.clearSession(subId)
            SwitchOutcome.FAILED -> {
                if (previous.status == SessionStatus.IDLE) store.clearSession(subId)
                else store.commitSession(subId, previous)
            }
            SwitchOutcome.ACCEPTED_UNVERIFIED,
            SwitchOutcome.MISMATCH,
            SwitchOutcome.NO_SIM -> Unit
        }
        result
    }

    private data class TransitionPlan(
        val targetMask: Long,
        val targetLegacyMode: Int?,
        val originalMask: Long,
        val originalLegacyMode: Int,
        val isRestoreToOriginal: Boolean
    )

    private fun computeNextTransition(
        mode: ToggleMode,
        liveMask: Long,
        liveLegacy: Int,
        session: BanditSessionState,
        isBanditOwned: Boolean,
        customSteps: List<CustomCycleStep>
    ): TransitionPlan {
        // Capture original configuration if starting fresh; preserve original if Bandit already owns session!
        val origMask = if (isBanditOwned && session.hasOriginalSnapshot) session.originalMask else liveMask
        val origLegacy = if (isBanditOwned && session.hasOriginalSnapshot) session.originalLegacyMode else liveLegacy

        val currentlyNrOnly = TelephonyBitmasks.isNrOnly(liveMask)
        val currentlyLteOnly = TelephonyBitmasks.isLteOnly(liveMask)
        val currentlyNrLteOnly = TelephonyBitmasks.isNrLteOnly(liveMask)

        fun restorePlan(): TransitionPlan {
            return if (isBanditOwned && session.hasOriginalSnapshot) {
                TransitionPlan(
                    targetMask = session.originalMask,
                    targetLegacyMode = session.originalLegacyMode.takeIf { it >= 0 },
                    originalMask = session.originalMask,
                    originalLegacyMode = session.originalLegacyMode,
                    isRestoreToOriginal = true
                )
            } else {
                // No Bandit-owned prior snapshot (e.g. user started externally in NR Only):
                // Do not restore stale data; switch cleanly to well-defined Default Auto.
                TransitionPlan(
                    targetMask = TelephonyBitmasks.MASK_DEFAULT_AUTO,
                    targetLegacyMode = TelephonyBitmasks.maskToLegacyModeOrNull(TelephonyBitmasks.MASK_DEFAULT_AUTO),
                    originalMask = liveMask,
                    originalLegacyMode = liveLegacy,
                    isRestoreToOriginal = true
                )
            }
        }

        fun lockPlan(targetMask: Long): TransitionPlan {
            return TransitionPlan(
                targetMask = targetMask,
                targetLegacyMode = TelephonyBitmasks.maskToLegacyModeOrNull(targetMask),
                originalMask = origMask,
                originalLegacyMode = origLegacy,
                isRestoreToOriginal = false
            )
        }

        return when (mode) {
            ToggleMode.FORCE_5G_TO_PREVIOUS -> {
                if (currentlyNrOnly || (isBanditOwned && TelephonyBitmasks.isNrOnly(session.appliedMask) && liveMask <= 0L)) {
                    restorePlan()
                } else {
                    lockPlan(TelephonyBitmasks.MASK_NR_ONLY)
                }
            }
            ToggleMode.FORCE_5G_TO_4G_ONLY -> {
                if (currentlyNrOnly) {
                    if (isBanditOwned && session.hasOriginalSnapshot && TelephonyBitmasks.isLteOnly(session.originalMask)) {
                        restorePlan()
                    } else {
                        lockPlan(TelephonyBitmasks.MASK_LTE_ONLY)
                    }
                } else {
                    lockPlan(TelephonyBitmasks.MASK_NR_ONLY)
                }
            }
            ToggleMode.NR_LTE_TO_PREVIOUS -> {
                if (currentlyNrLteOnly || (isBanditOwned && TelephonyBitmasks.isNrLteOnly(session.appliedMask) && liveMask <= 0L)) {
                    restorePlan()
                } else {
                    lockPlan(TelephonyBitmasks.MASK_NR_LTE)
                }
            }
            ToggleMode.FORCE_4G_TO_PREVIOUS -> {
                if (currentlyLteOnly || (isBanditOwned && TelephonyBitmasks.isLteOnly(session.appliedMask) && liveMask <= 0L)) {
                    restorePlan()
                } else {
                    lockPlan(TelephonyBitmasks.MASK_LTE_ONLY)
                }
            }
            ToggleMode.CYCLE_THREE_WAY -> {
                when {
                    currentlyNrOnly -> restorePlan()
                    currentlyLteOnly -> lockPlan(TelephonyBitmasks.MASK_NR_ONLY)
                    else -> lockPlan(TelephonyBitmasks.MASK_LTE_ONLY)
                }
            }
            ToggleMode.CUSTOM_CYCLE -> {
                val safeSteps = CustomCycleCodec.sanitize(customSteps)
                val currentIdx = resolveCustomCycleIndex(
                    steps = safeSteps,
                    liveMask = liveMask,
                    session = session,
                    isBanditOwned = isBanditOwned
                )
                val nextIdx = (currentIdx + 1) % safeSteps.size
                val nextStep = safeSteps[nextIdx]
                if (nextStep.isRestoreNormal) {
                    restorePlan()
                } else {
                    lockPlan(nextStep.mask)
                }
            }
        }
    }

    private fun matchesConfig(live: ModemReadResult, expectedMask: Long, expectedLegacy: Int): Boolean {
        if (live.mask > 0L && expectedMask > 0L) {
            return TelephonyBitmasks.cellularMasksEqual(expectedMask, live.mask)
        }
        if (live.legacyMode >= 0 && expectedLegacy >= 0) {
            return live.legacyMode == expectedLegacy
        }
        return false
    }

    companion object {
        /**
         * Returns the index of the currently active step in [steps], or -1 if the modem
         * is outside the configured steps (in which case the next tap enters step 0).
         */
        fun resolveCustomCycleIndex(
            steps: List<CustomCycleStep>,
            liveMask: Long,
            session: BanditSessionState,
            isBanditOwned: Boolean
        ): Int {
            val effectiveMask = if (liveMask > 0L) {
                liveMask
            } else if (isBanditOwned && session.appliedMask > 0L) {
                session.appliedMask
            } else {
                -1L
            }

            if (effectiveMask > 0L) {
                for (i in steps.indices) {
                    val step = steps[i]
                    if (!step.isRestoreNormal && TelephonyBitmasks.cellularMasksEqual(step.mask, effectiveMask)) {
                        return i
                    }
                }
            }

            // If not matching any locked step, match the Normal/Restore slot if present
            for (i in steps.indices) {
                if (steps[i].isRestoreNormal) {
                    return i
                }
            }
            return -1
        }

        fun nextCustomCycleStep(
            steps: List<CustomCycleStep>,
            liveMask: Long,
            session: BanditSessionState
        ): Pair<Int, CustomCycleStep> {
            val safeSteps = CustomCycleCodec.sanitize(steps)
            val isBanditOwned = session.status == SessionStatus.ACTIVE || session.status == SessionStatus.PENDING_UNCERTAIN
            val currentIdx = resolveCustomCycleIndex(safeSteps, liveMask, session, isBanditOwned)
            val nextIdx = (currentIdx + 1) % safeSteps.size
            return nextIdx to safeSteps[nextIdx]
        }
    }
}
