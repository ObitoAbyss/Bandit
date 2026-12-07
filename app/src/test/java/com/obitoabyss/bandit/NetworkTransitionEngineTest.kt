package com.obitoabyss.bandit

import com.obitoabyss.bandit.data.BanditSessionState
import com.obitoabyss.bandit.data.SessionStatus
import com.obitoabyss.bandit.data.SessionStore
import com.obitoabyss.bandit.data.ToggleMode
import com.obitoabyss.bandit.telephony.ModemApplyResult
import com.obitoabyss.bandit.telephony.ModemReadResult
import com.obitoabyss.bandit.telephony.NetworkTransitionEngine
import com.obitoabyss.bandit.telephony.SwitchOutcome
import com.obitoabyss.bandit.telephony.TelephonyBitmasks
import com.obitoabyss.bandit.telephony.TelephonyGateway
import com.obitoabyss.bandit.telephony.TransitionLogger
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkTransitionEngineTest {

    private class InMemorySessionStore : SessionStore {
        val map = mutableMapOf<Int, BanditSessionState>()
        override fun getSession(subId: Int): BanditSessionState = map[subId] ?: BanditSessionState()
        override fun commitSession(subId: Int, state: BanditSessionState): Boolean {
            if (state.status == SessionStatus.IDLE) map.remove(subId) else map[subId] = state
            return true
        }
        override fun clearSession(subId: Int): Boolean {
            map.remove(subId)
            return true
        }
    }

    private class FakeGateway(initialMasks: Map<Int, Long>) : TelephonyGateway {
        val masks = initialMasks.toMutableMap()
        var nextOutcome: SwitchOutcome = SwitchOutcome.VERIFIED_SUCCESS
        var mismatchMask: Long = TelephonyBitmasks.MASK_DEFAULT_AUTO
        var readShouldFail: Boolean = false

        override fun readCurrent(subId: Int): ModemReadResult {
            if (readShouldFail) return ModemReadResult(false, error = "Read blocked")
            val m = masks[subId] ?: TelephonyBitmasks.MASK_DEFAULT_AUTO
            return ModemReadResult(true, mask = m, engine = "Fake")
        }

        override fun applyTarget(subId: Int, targetMask: Long, targetLegacyMode: Int?): ModemApplyResult {
            return when (nextOutcome) {
                SwitchOutcome.VERIFIED_SUCCESS -> {
                    masks[subId] = targetMask
                    ModemApplyResult(SwitchOutcome.VERIFIED_SUCCESS, targetMask, targetMask, -1, "Fake", "OK")
                }
                SwitchOutcome.ACCEPTED_UNVERIFIED -> {
                    masks[subId] = targetMask // modem changed, but readback failed
                    ModemApplyResult(SwitchOutcome.ACCEPTED_UNVERIFIED, targetMask, -1L, -1, "Fake", "Unverified")
                }
                SwitchOutcome.MISMATCH -> {
                    masks[subId] = mismatchMask
                    ModemApplyResult(SwitchOutcome.MISMATCH, targetMask, mismatchMask, -1, "Fake", "Mismatch")
                }
                SwitchOutcome.FAILED, SwitchOutcome.NO_SIM -> {
                    ModemApplyResult(SwitchOutcome.FAILED, targetMask, -1L, -1, "Fake", "Rejected")
                }
            }
        }
    }

    private val silentLogger = object : TransitionLogger {
        override fun log(tag: String, message: String, isError: Boolean) = Unit
    }

    @Test
    fun autoTo5gToAuto_restoresExactOriginal() = runTest {
        val gw = FakeGateway(mapOf(1 to TelephonyBitmasks.MASK_DEFAULT_AUTO))
        val store = InMemorySessionStore()
        val engine = NetworkTransitionEngine(gw, store, silentLogger)

        val r1 = engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(SwitchOutcome.VERIFIED_SUCCESS, r1.outcome)
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, gw.masks[1])
        assertEquals(SessionStatus.ACTIVE, store.getSession(1).status)

        val r2 = engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(SwitchOutcome.VERIFIED_SUCCESS, r2.outcome)
        assertEquals(TelephonyBitmasks.MASK_DEFAULT_AUTO, gw.masks[1])
        assertEquals(SessionStatus.IDLE, store.getSession(1).status)
    }

    @Test
    fun lteOnlyStart_force5gThenRestore_restoresOriginalLteOnly() = runTest {
        val gw = FakeGateway(mapOf(1 to TelephonyBitmasks.MASK_LTE_ONLY))
        val store = InMemorySessionStore()
        val engine = NetworkTransitionEngine(gw, store, silentLogger)

        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, gw.masks[1])

        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_LTE_ONLY, gw.masks[1])
        assertEquals(SessionStatus.IDLE, store.getSession(1).status)
    }

    @Test
    fun nrLteStart_force5gThenRestore_restoresOriginalNrLte() = runTest {
        val gw = FakeGateway(mapOf(1 to TelephonyBitmasks.MASK_NR_LTE))
        val store = InMemorySessionStore()
        val engine = NetworkTransitionEngine(gw, store, silentLogger)

        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, gw.masks[1])

        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_NR_LTE, gw.masks[1])
    }

    @Test
    fun customMaskStart_force5gThenRestore_restoresExactCustomMask() = runTest {
        val customMask = TelephonyBitmasks.BIT_LTE or TelephonyBitmasks.MASK_WCDMA or TelephonyBitmasks.BIT_IWLAN
        val gw = FakeGateway(mapOf(1 to customMask))
        val store = InMemorySessionStore()
        val engine = NetworkTransitionEngine(gw, store, silentLogger)

        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, gw.masks[1])

        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(customMask, gw.masks[1])
    }

    @Test
    fun externalNrOnlyStart_restoresDefaultAutoWithoutStaleData() = runTest {
        val gw = FakeGateway(mapOf(1 to TelephonyBitmasks.MASK_NR_ONLY))
        val store = InMemorySessionStore()
        val engine = NetworkTransitionEngine(gw, store, silentLogger)

        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_DEFAULT_AUTO, gw.masks[1])
        assertEquals(SessionStatus.IDLE, store.getSession(1).status)
    }

    @Test
    fun externalChangeDuringActiveSession_doesNotOverwriteUserChange() = runTest {
        val gw = FakeGateway(mapOf(1 to TelephonyBitmasks.MASK_DEFAULT_AUTO))
        val store = InMemorySessionStore()
        val engine = NetworkTransitionEngine(gw, store, silentLogger)

        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, gw.masks[1])

        // User manually changes network to LTE Only in Android Settings
        gw.masks[1] = TelephonyBitmasks.MASK_LTE_ONLY

        // Next Bandit toggle captures LTE Only as the new baseline and locks 5G
        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, gw.masks[1])
        assertEquals(TelephonyBitmasks.MASK_LTE_ONLY, store.getSession(1).originalMask)
    }

    @Test
    fun acceptedUnverified_preservesPendingSessionAndReconcilesAfterRestart() = runTest {
        val gw = FakeGateway(mapOf(1 to TelephonyBitmasks.MASK_LTE_ONLY))
        val store = InMemorySessionStore()
        val engine1 = NetworkTransitionEngine(gw, store, silentLogger)

        gw.nextOutcome = SwitchOutcome.ACCEPTED_UNVERIFIED
        val res = engine1.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(SwitchOutcome.ACCEPTED_UNVERIFIED, res.outcome)
        assertEquals(SessionStatus.PENDING_UNCERTAIN, store.getSession(1).status)
        assertEquals(TelephonyBitmasks.MASK_LTE_ONLY, store.getSession(1).originalMask)

        // Simulate process restart with a fresh NetworkTransitionEngine reading the same store
        val engine2 = NetworkTransitionEngine(gw, store, silentLogger)
        gw.nextOutcome = SwitchOutcome.VERIFIED_SUCCESS
        val (_, reconciled) = engine2.readAndReconcile(1)
        assertEquals(SessionStatus.ACTIVE, reconciled.status)
        assertEquals(TelephonyBitmasks.MASK_LTE_ONLY, reconciled.originalMask)

        // Restore brings back exact LTE Only
        engine2.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_LTE_ONLY, gw.masks[1])
    }

    @Test
    fun definiteFailure_rollsBackSessionCleanly() = runTest {
        val gw = FakeGateway(mapOf(1 to TelephonyBitmasks.MASK_DEFAULT_AUTO))
        val store = InMemorySessionStore()
        val engine = NetworkTransitionEngine(gw, store, silentLogger)

        gw.nextOutcome = SwitchOutcome.FAILED
        val res = engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(SwitchOutcome.FAILED, res.outcome)
        assertEquals(SessionStatus.IDLE, store.getSession(1).status)
        assertEquals(TelephonyBitmasks.MASK_DEFAULT_AUTO, gw.masks[1])
    }

    @Test
    fun multiSim_maintainsIndependentRestorationState() = runTest {
        val gw = FakeGateway(mapOf(1 to TelephonyBitmasks.MASK_DEFAULT_AUTO, 2 to TelephonyBitmasks.MASK_LTE_ONLY))
        val store = InMemorySessionStore()
        val engine = NetworkTransitionEngine(gw, store, silentLogger)

        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        engine.toggle(2, "SIM 2", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, gw.masks[1])
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, gw.masks[2])

        engine.toggle(2, "SIM 2", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(TelephonyBitmasks.MASK_LTE_ONLY, gw.masks[2])
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, gw.masks[1])
    }

    @Test
    fun emergencyResetToAuto_clearsActiveSession() = runTest {
        val gw = FakeGateway(mapOf(1 to TelephonyBitmasks.MASK_LTE_ONLY))
        val store = InMemorySessionStore()
        val engine = NetworkTransitionEngine(gw, store, silentLogger)

        engine.toggle(1, "SIM 1", ToggleMode.FORCE_5G_TO_PREVIOUS, "Test")
        assertEquals(SessionStatus.ACTIVE, store.getSession(1).status)

        val reset = engine.resetToAuto(1, "SIM 1")
        assertEquals(SwitchOutcome.VERIFIED_SUCCESS, reset.outcome)
        assertEquals(TelephonyBitmasks.MASK_DEFAULT_AUTO, gw.masks[1])
        assertEquals(SessionStatus.IDLE, store.getSession(1).status)
    }

    @Test
    fun threeWayCycle_cyclesNormalTo4gTo5gToOriginal() = runTest {
        val gw = FakeGateway(mapOf(1 to TelephonyBitmasks.MASK_DEFAULT_AUTO))
        val store = InMemorySessionStore()
        val engine = NetworkTransitionEngine(gw, store, silentLogger)

        engine.toggle(1, "SIM 1", ToggleMode.CYCLE_THREE_WAY, "Test")
        assertTrue(TelephonyBitmasks.isLteOnly(gw.masks[1]!!))

        engine.toggle(1, "SIM 1", ToggleMode.CYCLE_THREE_WAY, "Test")
        assertTrue(TelephonyBitmasks.isNrOnly(gw.masks[1]!!))

        engine.toggle(1, "SIM 1", ToggleMode.CYCLE_THREE_WAY, "Test")
        assertEquals(TelephonyBitmasks.MASK_DEFAULT_AUTO, gw.masks[1])
        assertEquals(SessionStatus.IDLE, store.getSession(1).status)
    }
}
