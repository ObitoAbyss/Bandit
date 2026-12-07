package com.obitoabyss.bandit

import com.obitoabyss.bandit.telephony.TelephonyBitmasks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelephonyBitmasksTest {

    @Test
    fun nrOnlyDetection_ignoresIwlanBit() {
        assertTrue(TelephonyBitmasks.isNrOnly(TelephonyBitmasks.MASK_NR_ONLY))
        assertTrue(TelephonyBitmasks.isNrOnly(TelephonyBitmasks.MASK_NR_ONLY or TelephonyBitmasks.BIT_IWLAN))
        assertFalse(TelephonyBitmasks.isNrOnly(TelephonyBitmasks.MASK_NR_LTE))
        assertFalse(TelephonyBitmasks.isNrOnly(TelephonyBitmasks.MASK_DEFAULT_AUTO))
    }

    @Test
    fun lteOnlyDetection_acceptsLteWithOrWithoutCaAndIwlan() {
        assertTrue(TelephonyBitmasks.isLteOnly(TelephonyBitmasks.BIT_LTE))
        assertTrue(TelephonyBitmasks.isLteOnly(TelephonyBitmasks.MASK_LTE_ONLY))
        assertTrue(TelephonyBitmasks.isLteOnly(TelephonyBitmasks.MASK_LTE_ONLY or TelephonyBitmasks.BIT_IWLAN))
        assertFalse(TelephonyBitmasks.isLteOnly(TelephonyBitmasks.MASK_NR_LTE))
    }

    @Test
    fun nrLteDetection_identifiesExactCombo() {
        assertTrue(TelephonyBitmasks.isNrLteOnly(TelephonyBitmasks.MASK_NR_LTE))
        assertTrue(TelephonyBitmasks.isNrLteOnly(TelephonyBitmasks.BIT_NR or TelephonyBitmasks.BIT_LTE))
        assertFalse(TelephonyBitmasks.isNrLteOnly(TelephonyBitmasks.MASK_DEFAULT_AUTO))
    }

    @Test
    fun cellularMasksEqual_normalizesLteCaAndIgnoresIwlan() {
        val withCa = TelephonyBitmasks.BIT_NR or TelephonyBitmasks.BIT_LTE or TelephonyBitmasks.BIT_LTE_CA
        val withoutCaWithIwlan = TelephonyBitmasks.BIT_NR or TelephonyBitmasks.BIT_LTE or TelephonyBitmasks.BIT_IWLAN
        assertTrue(TelephonyBitmasks.cellularMasksEqual(withCa, withoutCaWithIwlan))
        assertFalse(TelephonyBitmasks.cellularMasksEqual(TelephonyBitmasks.MASK_NR_ONLY, TelephonyBitmasks.MASK_LTE_ONLY))
    }

    @Test
    fun defaultAutoVsGlobalAuto_haveDistinctCdmaBits() {
        assertEquals(0L, TelephonyBitmasks.MASK_DEFAULT_AUTO and TelephonyBitmasks.BIT_IWLAN)
        assertEquals(0L, TelephonyBitmasks.MASK_DEFAULT_AUTO and TelephonyBitmasks.MASK_CDMA_EVDO)
        assertTrue((TelephonyBitmasks.MASK_GLOBAL_AUTO and TelephonyBitmasks.MASK_CDMA_EVDO) != 0L)
        assertEquals("Auto (5G/4G/3G/2G)", TelephonyBitmasks.describeMask(TelephonyBitmasks.MASK_DEFAULT_AUTO))
        assertEquals("Global Auto (5G/4G/3G/2G/CDMA)", TelephonyBitmasks.describeMask(TelephonyBitmasks.MASK_GLOBAL_AUTO))
    }

    @Test
    fun legacyConversions_preserveKnownModesAndRejectUnknown() {
        assertEquals(TelephonyBitmasks.LEGACY_NR_ONLY, TelephonyBitmasks.maskToLegacyModeOrNull(TelephonyBitmasks.MASK_NR_ONLY))
        assertEquals(TelephonyBitmasks.LEGACY_LTE_ONLY, TelephonyBitmasks.maskToLegacyModeOrNull(TelephonyBitmasks.MASK_LTE_ONLY))
        assertEquals(TelephonyBitmasks.LEGACY_NR_LTE, TelephonyBitmasks.maskToLegacyModeOrNull(TelephonyBitmasks.MASK_NR_LTE))
        assertEquals(TelephonyBitmasks.MASK_NR_ONLY, TelephonyBitmasks.legacyModeToMaskOrNull(TelephonyBitmasks.LEGACY_NR_ONLY))
        assertEquals(TelephonyBitmasks.MASK_GLOBAL_AUTO, TelephonyBitmasks.legacyModeToMaskOrNull(TelephonyBitmasks.LEGACY_NR_LTE_TDSCDMA_CDMA_EVDO_GSM_WCDMA))

        // Unknown values must return null rather than silently coercing to Auto
        val customBitmask = TelephonyBitmasks.BIT_NR or TelephonyBitmasks.BIT_GSM
        assertNull(TelephonyBitmasks.maskToLegacyModeOrNull(customBitmask))
        assertNull(TelephonyBitmasks.legacyModeToMaskOrNull(999))
        assertNull(TelephonyBitmasks.legacyModeToMaskOrNull(-1))
    }
}
