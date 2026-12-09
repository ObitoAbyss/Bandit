package com.obitoabyss.bandit.telephony

/**
 * AOSP TelephonyManager network-type bitmasks (API 29–36+) and legacy RILConstants
 * preferred network mode mappings (API 29–30 / OEM fallback).
 *
 * Notes on IWLAN and automatic masks:
 * - BIT_IWLAN (1L << 17) represents Wi-Fi Calling / IMS over WLAN, not a cellular RAT.
 *   We exclude BIT_IWLAN from cellular equality comparisons so readbacks that include or
 *   omit IWLAN do not trigger false mismatches, while preserving non-cellular bits when
 *   capturing and restoring a user's original configuration.
 * - MASK_DEFAULT_AUTO covers GSM + WCDMA + TD-SCDMA + LTE + LTE_CA + NR (standard default
 *   for modern GSM/UMTS/LTE/5G devices).
 * - MASK_GLOBAL_AUTO additionally includes CDMA/EVDO/1xRTT/eHRPD for legacy global devices.
 */
object TelephonyBitmasks {
    // Bitmask shifts match android.telephony.TelephonyManager.NETWORK_TYPE_* - 1
    const val BIT_GPRS = 1L shl 0
    const val BIT_EDGE = 1L shl 1
    const val BIT_UMTS = 1L shl 2
    const val BIT_CDMA = 1L shl 3
    const val BIT_EVDO_0 = 1L shl 4
    const val BIT_EVDO_A = 1L shl 5
    const val BIT_1XRTT = 1L shl 6
    const val BIT_HSDPA = 1L shl 7
    const val BIT_HSUPA = 1L shl 8
    const val BIT_HSPA = 1L shl 9
    const val BIT_EVDO_B = 1L shl 11
    const val BIT_LTE = 1L shl 12
    const val BIT_EHRPD = 1L shl 13
    const val BIT_HSPAP = 1L shl 14
    const val BIT_GSM = 1L shl 15
    const val BIT_TD_SCDMA = 1L shl 16
    const val BIT_IWLAN = 1L shl 17
    const val BIT_LTE_CA = 1L shl 18
    const val BIT_NR = 1L shl 19

    const val MASK_GSM = BIT_GSM or BIT_GPRS or BIT_EDGE
    const val MASK_WCDMA = BIT_UMTS or BIT_HSDPA or BIT_HSUPA or BIT_HSPA or BIT_HSPAP
    const val MASK_CDMA = BIT_CDMA or BIT_1XRTT
    const val MASK_EVDO = BIT_EVDO_0 or BIT_EVDO_A or BIT_EVDO_B or BIT_EHRPD
    const val MASK_CDMA_EVDO = MASK_CDMA or MASK_EVDO
    const val MASK_LTE = BIT_LTE or BIT_LTE_CA

    const val MASK_NR_ONLY = BIT_NR
    const val MASK_LTE_ONLY = MASK_LTE
    const val MASK_NR_LTE = BIT_NR or MASK_LTE
    const val MASK_LTE_WCDMA = MASK_LTE or MASK_WCDMA

    /** Standard modern GSM/UMTS/TD-SCDMA/LTE/NR automatic cellular mask (excludes IWLAN). */
    const val MASK_DEFAULT_AUTO = BIT_NR or MASK_LTE or MASK_WCDMA or MASK_GSM or BIT_TD_SCDMA

    /** Global cellular automatic mask including legacy CDMA/EVDO/1xRTT/eHRPD (excludes IWLAN). */
    const val MASK_GLOBAL_AUTO = MASK_DEFAULT_AUTO or MASK_CDMA_EVDO

    /** Backward-compatible alias for emergency Reset to Auto. */
    const val MASK_AUTO_ALL = MASK_DEFAULT_AUTO

    // AOSP RILConstants NETWORK_MODE_* integers (for Android 10–11 legacy APIs)
    const val LEGACY_WCDMA_PREF = 0
    const val LEGACY_GSM_ONLY = 1
    const val LEGACY_WCDMA_ONLY = 2
    const val LEGACY_GSM_UMTS = 3
    const val LEGACY_CDMA = 4
    const val LEGACY_CDMA_NO_EVDO = 5
    const val LEGACY_EVDO_NO_CDMA = 6
    const val LEGACY_GLOBAL = 7
    const val LEGACY_LTE_CDMA_EVDO = 8
    const val LEGACY_LTE_GSM_WCDMA = 9
    const val LEGACY_LTE_CDMA_EVDO_GSM_WCDMA = 10
    const val LEGACY_LTE_ONLY = 11
    const val LEGACY_LTE_WCDMA = 12
    const val LEGACY_TDSCDMA_ONLY = 13
    const val LEGACY_TDSCDMA_WCDMA = 14
    const val LEGACY_LTE_TDSCDMA = 15
    const val LEGACY_TDSCDMA_GSM = 16
    const val LEGACY_LTE_TDSCDMA_GSM = 17
    const val LEGACY_TDSCDMA_GSM_WCDMA = 18
    const val LEGACY_LTE_TDSCDMA_WCDMA = 19
    const val LEGACY_LTE_TDSCDMA_GSM_WCDMA = 20
    const val LEGACY_TDSCDMA_CDMA_EVDO_GSM_WCDMA = 21
    const val LEGACY_LTE_TDSCDMA_CDMA_EVDO_GSM_WCDMA = 22
    const val LEGACY_NR_ONLY = 23
    const val LEGACY_NR_LTE = 24
    const val LEGACY_NR_LTE_CDMA_EVDO = 25
    const val LEGACY_NR_LTE_GSM_WCDMA = 26
    const val LEGACY_NR_LTE_CDMA_EVDO_GSM_WCDMA = 27
    const val LEGACY_NR_LTE_WCDMA = 28
    const val LEGACY_NR_LTE_TDSCDMA = 29
    const val LEGACY_NR_LTE_TDSCDMA_GSM = 30
    const val LEGACY_NR_LTE_TDSCDMA_WCDMA = 31
    const val LEGACY_NR_LTE_TDSCDMA_GSM_WCDMA = 32
    const val LEGACY_NR_LTE_TDSCDMA_CDMA_EVDO_GSM_WCDMA = 33

    // TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER
    const val REASON_USER = 0

    /** Removes non-cellular transport bits (currently IWLAN) for cellular comparison. */
    fun cellularBits(mask: Long): Long = if (mask <= 0L) 0L else (mask and BIT_IWLAN.inv())

    /**
     * Compares two masks on their cellular RAT bits.
     * Treats LTE and LTE|LTE_CA equivalently when modems normalize LTE_CA on readback.
     */
    fun cellularMasksEqual(expected: Long, actual: Long): Boolean {
        if (expected <= 0L || actual <= 0L) return false
        val e = normalizeLteCa(cellularBits(expected))
        val a = normalizeLteCa(cellularBits(actual))
        return e == a
    }

    private fun normalizeLteCa(mask: Long): Long {
        return if ((mask and BIT_LTE) != 0L) (mask or BIT_LTE_CA) else mask
    }

    fun isNrOnly(mask: Long): Boolean {
        if (mask <= 0L) return false
        val c = cellularBits(mask)
        return (c and BIT_NR) != 0L && (c and BIT_NR.inv()) == 0L
    }

    fun isLteOnly(mask: Long): Boolean {
        if (mask <= 0L) return false
        val c = cellularBits(mask)
        val hasLte = (c and MASK_LTE) != 0L
        val hasOther = (c and MASK_LTE.inv()) != 0L
        return hasLte && !hasOther
    }

    fun isNrLteOnly(mask: Long): Boolean {
        if (mask <= 0L) return false
        val c = cellularBits(mask)
        val hasNr = (c and BIT_NR) != 0L
        val hasLte = (c and MASK_LTE) != 0L
        val hasOther = (c and MASK_NR_LTE.inv()) != 0L
        return hasNr && hasLte && !hasOther
    }

    fun isWcdmaOnly(mask: Long): Boolean {
        if (mask <= 0L) return false
        val c = cellularBits(mask)
        val has3g = (c and (MASK_WCDMA or BIT_TD_SCDMA)) != 0L
        val hasOther = (c and (MASK_WCDMA or BIT_TD_SCDMA).inv()) != 0L
        return has3g && !hasOther
    }

    fun isGsmOnly(mask: Long): Boolean {
        if (mask <= 0L) return false
        val c = cellularBits(mask)
        val has2g = (c and MASK_GSM) != 0L
        val hasOther = (c and MASK_GSM.inv()) != 0L
        return has2g && !hasOther
    }

    fun isLteWcdmaOnly(mask: Long): Boolean {
        if (mask <= 0L) return false
        val c = cellularBits(mask)
        val hasLte = (c and MASK_LTE) != 0L
        val has3g = (c and (MASK_WCDMA or BIT_TD_SCDMA)) != 0L
        val hasOther = (c and (MASK_LTE or MASK_WCDMA or BIT_TD_SCDMA).inv()) != 0L
        return hasLte && has3g && !hasOther
    }

    fun buildCustomMask(
        nr: Boolean,
        lte: Boolean,
        wcdma: Boolean,
        gsm: Boolean
    ): Long {
        var result = 0L
        if (nr) result = result or BIT_NR
        if (lte) result = result or MASK_LTE
        if (wcdma) result = result or MASK_WCDMA
        if (gsm) result = result or MASK_GSM
        return result
    }

    fun shortLabelForMask(mask: Long): String {
        if (mask <= 0L) return "Normal"
        if (isNrOnly(mask)) return "5G Only"
        if (isLteOnly(mask)) return "4G Only"
        if (isNrLteOnly(mask)) return "5G + 4G"
        if (isLteWcdmaOnly(mask)) return "4G + 3G"
        if (isWcdmaOnly(mask)) return "3G Only"
        if (isGsmOnly(mask)) return "2G Only"

        val c = cellularBits(mask)
        val hasNr = (c and BIT_NR) != 0L
        val hasLte = (c and MASK_LTE) != 0L
        val has3g = (c and (MASK_WCDMA or BIT_TD_SCDMA)) != 0L
        val has2g = (c and MASK_GSM) != 0L
        if (hasNr && hasLte && has3g && has2g) return "Normal"

        val parts = mutableListOf<String>()
        if (hasNr) parts.add("5G")
        if (hasLte) parts.add("4G")
        if (has3g) parts.add("3G")
        if (has2g) parts.add("2G")
        return if (parts.isNotEmpty()) parts.joinToString("+") else "Custom"
    }

    fun describeMask(mask: Long): String {
        if (mask <= 0L) return "Unknown"
        if (isNrOnly(mask)) return "5G Only (NR)"
        if (isLteOnly(mask)) return "4G Only (LTE)"
        if (isNrLteOnly(mask)) return "5G + 4G Only"
        if (isLteWcdmaOnly(mask)) return "4G + 3G Only"
        if (isWcdmaOnly(mask)) return "3G Only"
        if (isGsmOnly(mask)) return "2G Only"
        val c = cellularBits(mask)
        val hasNr = (c and BIT_NR) != 0L
        val hasLte = (c and MASK_LTE) != 0L
        val has3g = (c and (MASK_WCDMA or BIT_TD_SCDMA)) != 0L
        val has2g = (c and MASK_GSM) != 0L
        val hasCdma = (c and MASK_CDMA_EVDO) != 0L
        return when {
            hasNr && hasLte && has3g && has2g && hasCdma -> "Global Auto (5G/4G/3G/2G/CDMA)"
            hasNr && hasLte && has3g && has2g -> "Auto (5G/4G/3G/2G)"
            hasNr && hasLte && (has3g || has2g) -> shortLabelForMask(mask)
            hasLte && has3g && has2g -> "4G / 3G / 2G Auto"
            has3g && has2g -> "3G / 2G"
            hasCdma -> "CDMA / EVDO"
            else -> shortLabelForMask(mask)
        }
    }

    /**
     * Exact mapping from a cellular bitmask to an AOSP RILConstants legacy network mode.
     * Returns null when the bitmask does not match a known legacy mode instead of silently
     * coercing it to Auto.
     */
    fun maskToLegacyModeOrNull(mask: Long): Int? {
        if (mask <= 0L) return null
        val c = normalizeLteCa(cellularBits(mask))
        return when {
            isNrOnly(c) -> LEGACY_NR_ONLY
            isLteOnly(c) -> LEGACY_LTE_ONLY
            isNrLteOnly(c) -> LEGACY_NR_LTE
            c == normalizeLteCa(MASK_GLOBAL_AUTO) -> LEGACY_NR_LTE_TDSCDMA_CDMA_EVDO_GSM_WCDMA
            c == normalizeLteCa(MASK_DEFAULT_AUTO) -> LEGACY_NR_LTE_TDSCDMA_GSM_WCDMA
            c == normalizeLteCa(BIT_NR or MASK_LTE or MASK_WCDMA or MASK_GSM) -> LEGACY_NR_LTE_GSM_WCDMA
            c == normalizeLteCa(BIT_NR or MASK_LTE or MASK_WCDMA) -> LEGACY_NR_LTE_WCDMA
            c == normalizeLteCa(BIT_NR or MASK_LTE or MASK_CDMA_EVDO) -> LEGACY_NR_LTE_CDMA_EVDO
            c == normalizeLteCa(BIT_NR or MASK_LTE or MASK_CDMA_EVDO or MASK_WCDMA or MASK_GSM) -> LEGACY_NR_LTE_CDMA_EVDO_GSM_WCDMA
            c == normalizeLteCa(BIT_NR or MASK_LTE or BIT_TD_SCDMA) -> LEGACY_NR_LTE_TDSCDMA
            c == normalizeLteCa(BIT_NR or MASK_LTE or BIT_TD_SCDMA or MASK_GSM) -> LEGACY_NR_LTE_TDSCDMA_GSM
            c == normalizeLteCa(BIT_NR or MASK_LTE or BIT_TD_SCDMA or MASK_WCDMA) -> LEGACY_NR_LTE_TDSCDMA_WCDMA
            c == normalizeLteCa(MASK_LTE or MASK_WCDMA or MASK_GSM or BIT_TD_SCDMA or MASK_CDMA_EVDO) -> LEGACY_LTE_TDSCDMA_CDMA_EVDO_GSM_WCDMA
            c == normalizeLteCa(MASK_LTE or MASK_WCDMA or MASK_GSM or BIT_TD_SCDMA) -> LEGACY_LTE_TDSCDMA_GSM_WCDMA
            c == normalizeLteCa(MASK_LTE or MASK_WCDMA or MASK_GSM) -> LEGACY_LTE_GSM_WCDMA
            c == normalizeLteCa(MASK_LTE or MASK_WCDMA) -> LEGACY_LTE_WCDMA
            c == normalizeLteCa(MASK_LTE or MASK_CDMA_EVDO) -> LEGACY_LTE_CDMA_EVDO
            c == normalizeLteCa(MASK_LTE or MASK_CDMA_EVDO or MASK_WCDMA or MASK_GSM) -> LEGACY_LTE_CDMA_EVDO_GSM_WCDMA
            c == (MASK_WCDMA or MASK_GSM) -> LEGACY_WCDMA_PREF
            c == MASK_GSM -> LEGACY_GSM_ONLY
            c == MASK_WCDMA -> LEGACY_WCDMA_ONLY
            c == MASK_CDMA_EVDO -> LEGACY_CDMA
            c == MASK_CDMA -> LEGACY_CDMA_NO_EVDO
            c == MASK_EVDO -> LEGACY_EVDO_NO_CDMA
            c == (MASK_WCDMA or MASK_GSM or MASK_CDMA_EVDO) -> LEGACY_GLOBAL
            c == BIT_TD_SCDMA -> LEGACY_TDSCDMA_ONLY
            else -> null
        }
    }

    /**
     * Exact mapping from a legacy RILConstants network mode integer to a cellular bitmask.
     * Returns null when the legacy integer is unknown so callers do not silently overwrite
     * unknown configurations with Auto.
     */
    fun legacyModeToMaskOrNull(mode: Int): Long? {
        return when (mode) {
            LEGACY_WCDMA_PREF, LEGACY_GSM_UMTS -> MASK_WCDMA or MASK_GSM
            LEGACY_GSM_ONLY -> MASK_GSM
            LEGACY_WCDMA_ONLY -> MASK_WCDMA
            LEGACY_CDMA -> MASK_CDMA_EVDO
            LEGACY_CDMA_NO_EVDO -> MASK_CDMA
            LEGACY_EVDO_NO_CDMA -> MASK_EVDO
            LEGACY_GLOBAL -> MASK_WCDMA or MASK_GSM or MASK_CDMA_EVDO
            LEGACY_LTE_CDMA_EVDO -> MASK_LTE or MASK_CDMA_EVDO
            LEGACY_LTE_GSM_WCDMA -> MASK_LTE or MASK_WCDMA or MASK_GSM
            LEGACY_LTE_CDMA_EVDO_GSM_WCDMA -> MASK_LTE or MASK_CDMA_EVDO or MASK_WCDMA or MASK_GSM
            LEGACY_LTE_ONLY -> MASK_LTE_ONLY
            LEGACY_LTE_WCDMA -> MASK_LTE or MASK_WCDMA
            LEGACY_TDSCDMA_ONLY -> BIT_TD_SCDMA
            LEGACY_TDSCDMA_WCDMA -> BIT_TD_SCDMA or MASK_WCDMA
            LEGACY_LTE_TDSCDMA -> MASK_LTE or BIT_TD_SCDMA
            LEGACY_TDSCDMA_GSM -> BIT_TD_SCDMA or MASK_GSM
            LEGACY_LTE_TDSCDMA_GSM -> MASK_LTE or BIT_TD_SCDMA or MASK_GSM
            LEGACY_TDSCDMA_GSM_WCDMA -> BIT_TD_SCDMA or MASK_GSM or MASK_WCDMA
            LEGACY_LTE_TDSCDMA_WCDMA -> MASK_LTE or BIT_TD_SCDMA or MASK_WCDMA
            LEGACY_LTE_TDSCDMA_GSM_WCDMA -> MASK_LTE or BIT_TD_SCDMA or MASK_GSM or MASK_WCDMA
            LEGACY_TDSCDMA_CDMA_EVDO_GSM_WCDMA -> BIT_TD_SCDMA or MASK_CDMA_EVDO or MASK_GSM or MASK_WCDMA
            LEGACY_LTE_TDSCDMA_CDMA_EVDO_GSM_WCDMA -> MASK_LTE or BIT_TD_SCDMA or MASK_CDMA_EVDO or MASK_GSM or MASK_WCDMA
            LEGACY_NR_ONLY -> MASK_NR_ONLY
            LEGACY_NR_LTE -> MASK_NR_LTE
            LEGACY_NR_LTE_CDMA_EVDO -> BIT_NR or MASK_LTE or MASK_CDMA_EVDO
            LEGACY_NR_LTE_GSM_WCDMA -> BIT_NR or MASK_LTE or MASK_WCDMA or MASK_GSM
            LEGACY_NR_LTE_CDMA_EVDO_GSM_WCDMA -> BIT_NR or MASK_LTE or MASK_CDMA_EVDO or MASK_WCDMA or MASK_GSM
            LEGACY_NR_LTE_WCDMA -> BIT_NR or MASK_LTE or MASK_WCDMA
            LEGACY_NR_LTE_TDSCDMA -> BIT_NR or MASK_LTE or BIT_TD_SCDMA
            LEGACY_NR_LTE_TDSCDMA_GSM -> BIT_NR or MASK_LTE or BIT_TD_SCDMA or MASK_GSM
            LEGACY_NR_LTE_TDSCDMA_WCDMA -> BIT_NR or MASK_LTE or BIT_TD_SCDMA or MASK_WCDMA
            LEGACY_NR_LTE_TDSCDMA_GSM_WCDMA -> MASK_DEFAULT_AUTO
            LEGACY_NR_LTE_TDSCDMA_CDMA_EVDO_GSM_WCDMA -> MASK_GLOBAL_AUTO
            else -> null
        }
    }
}
