package com.obitoabyss.bandit

import com.obitoabyss.bandit.data.BanditSessionState
import com.obitoabyss.bandit.data.CustomCycleCodec
import com.obitoabyss.bandit.data.CustomCyclePresets
import com.obitoabyss.bandit.data.CustomCycleStep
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomCycleTest {

    private class FakeSessionStore : SessionStore {
        private val map = mutableMapOf<Int, BanditSessionState>()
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

    private class FakeGateway(var liveMask: Long) : TelephonyGateway {
        override fun readCurrent(subId: Int): ModemReadResult = ModemReadResult(
            success = true,
            mask = liveMask,
            engine = "Fake"
        )

        override fun applyTarget(subId: Int, targetMask: Long, targetLegacyMode: Int?): ModemApplyResult {
            liveMask = targetMask
            return ModemApplyResult(
                outcome = SwitchOutcome.VERIFIED_SUCCESS,
                requestedMask = targetMask,
                verifiedMask = targetMask,
                engine = "Fake",
                message = "OK"
            )
        }
    }

    private val silentLogger = object : TransitionLogger {
        override fun log(tag: String, message: String, isError: Boolean) = Unit
    }

    @Test
    fun codecRoundTripAndSanitization() {
        val raw = listOf(
            CustomCyclePresets.NORMAL,
            CustomCyclePresets.NR_ONLY,
            CustomCyclePresets.NR_ONLY, // consecutive duplicate
            CustomCyclePresets.LTE_ONLY,
            CustomCyclePresets.WCDMA_ONLY,
            CustomCyclePresets.GSM_ONLY,
            CustomCyclePresets.NR_LTE // exceeds 5 steps
        )
        val encoded = CustomCycleCodec.encode(raw)
        val decoded = CustomCycleCodec.decode(encoded)

        assertEquals(5, decoded.size)
        assertTrue(decoded[0].isRestoreNormal)
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, decoded[1].mask)
        assertEquals(TelephonyBitmasks.MASK_LTE_ONLY, decoded[2].mask)
        assertEquals(TelephonyBitmasks.MASK_WCDMA, decoded[3].mask)
        assertEquals(TelephonyBitmasks.MASK_GSM, decoded[4].mask)
    }

    @Test
    fun codecRemovesWrapAroundDuplicateAndFallsBackWhenTooShort() {
        val wrapDup = listOf(
            CustomCyclePresets.NORMAL,
            CustomCyclePresets.NR_ONLY,
            CustomCyclePresets.NORMAL
        )
        val sanitized = CustomCycleCodec.sanitize(wrapDup)
        assertEquals(2, sanitized.size)
        assertTrue(sanitized[0].isRestoreNormal)
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, sanitized[1].mask)

        val tooShort = CustomCycleCodec.decode("M|524288|5G Only")
        assertEquals(CustomCycleCodec.DEFAULT_STEPS.size, tooShort.size)
    }

    @Test
    fun customBitmaskBuilderAndShortLabels() {
        val nr3g = TelephonyBitmasks.buildCustomMask(nr = true, lte = false, wcdma = true, gsm = false)
        assertEquals("5G+3G", TelephonyBitmasks.shortLabelForMask(nr3g))
        assertEquals("4G + 3G", TelephonyBitmasks.shortLabelForMask(TelephonyBitmasks.MASK_LTE_WCDMA))
        assertEquals("3G Only", TelephonyBitmasks.shortLabelForMask(TelephonyBitmasks.MASK_WCDMA))
        assertEquals("2G Only", TelephonyBitmasks.shortLabelForMask(TelephonyBitmasks.MASK_GSM))
        assertEquals("Normal", TelephonyBitmasks.shortLabelForMask(TelephonyBitmasks.MASK_DEFAULT_AUTO))
    }

    @Test
    fun engineFullFourStepCustomCycleRestoresExactOriginalMask() = runTest {
        val originalCustomAuto = TelephonyBitmasks.MASK_DEFAULT_AUTO or TelephonyBitmasks.BIT_IWLAN
        val gateway = FakeGateway(originalCustomAuto)
        val store = FakeSessionStore()
        val engine = NetworkTransitionEngine(gateway, store, silentLogger)
        val steps = CustomCycleCodec.DEFAULT_STEPS // Normal -> 5G Only -> 5G+4G -> 4G Only

        // Tap 1: Normal -> 5G Only
        val r1 = engine.toggle(1, "SIM 1", ToggleMode.CUSTOM_CYCLE, "Test", steps)
        assertEquals(SwitchOutcome.VERIFIED_SUCCESS, r1.outcome)
        assertTrue(TelephonyBitmasks.isNrOnly(gateway.liveMask))
        assertEquals(originalCustomAuto, store.getSession(1).originalMask)

        // Tap 2: 5G Only -> 5G + 4G
        val r2 = engine.toggle(1, "SIM 1", ToggleMode.CUSTOM_CYCLE, "Test", steps)
        assertEquals(SwitchOutcome.VERIFIED_SUCCESS, r2.outcome)
        assertTrue(TelephonyBitmasks.isNrLteOnly(gateway.liveMask))
        assertEquals(originalCustomAuto, store.getSession(1).originalMask)

        // Tap 3: 5G + 4G -> 4G Only
        val r3 = engine.toggle(1, "SIM 1", ToggleMode.CUSTOM_CYCLE, "Test", steps)
        assertEquals(SwitchOutcome.VERIFIED_SUCCESS, r3.outcome)
        assertTrue(TelephonyBitmasks.isLteOnly(gateway.liveMask))
        assertEquals(originalCustomAuto, store.getSession(1).originalMask)

        // Tap 4: 4G Only -> Restore exact original mask & clear session
        val r4 = engine.toggle(1, "SIM 1", ToggleMode.CUSTOM_CYCLE, "Test", steps)
        assertEquals(SwitchOutcome.VERIFIED_SUCCESS, r4.outcome)
        assertEquals(originalCustomAuto, gateway.liveMask)
        assertEquals(SessionStatus.IDLE, store.getSession(1).status)
    }

    @Test
    fun engineCustomCycleWithoutNormalStepEntersStepZeroAndLoops() = runTest {
        val gateway = FakeGateway(TelephonyBitmasks.MASK_DEFAULT_AUTO)
        val store = FakeSessionStore()
        val engine = NetworkTransitionEngine(gateway, store, silentLogger)
        val steps = listOf(CustomCyclePresets.NR_ONLY, CustomCyclePresets.LTE_ONLY)

        // Tap 1 from Normal enters step 0 (5G Only)
        engine.toggle(1, "SIM 1", ToggleMode.CUSTOM_CYCLE, "Test", steps)
        assertTrue(TelephonyBitmasks.isNrOnly(gateway.liveMask))
        assertFalse(store.getSession(1).status == SessionStatus.IDLE)

        // Tap 2 goes to step 1 (4G Only)
        engine.toggle(1, "SIM 1", ToggleMode.CUSTOM_CYCLE, "Test", steps)
        assertTrue(TelephonyBitmasks.isLteOnly(gateway.liveMask))

        // Tap 3 wraps back to step 0 (5G Only)
        engine.toggle(1, "SIM 1", ToggleMode.CUSTOM_CYCLE, "Test", steps)
        assertTrue(TelephonyBitmasks.isNrOnly(gateway.liveMask))
    }
}
