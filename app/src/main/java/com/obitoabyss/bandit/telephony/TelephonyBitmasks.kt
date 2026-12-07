package com.obitoabyss.bandit.telephony

/**
 * Standard AOSP TelephonyManager network-type bitmasks (API 29–36+)
 * and legacy RILConstants preferred network mode integers (API 29–30 fallback).
 */
object TelephonyBitmasks {
    // Bitmask shifts match android.telephony.TelephonyManager NETWORK_TYPE_* - 1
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
    const val MASK_LTE = BIT_LTE or BIT_LTE_CA
    const val MASK_NR_ONLY = BIT_NR
    const val MASK_LTE_ONLY = MASK_LTE
    const val MASK_NR_LTE = BIT_NR or MASK_LTE
    const val MASK_AUTO_ALL = BIT_NR or MASK_LTE or MASK_WCDMA or MASK_GSM or BIT_TD_SCDMA

    // Legacy RILConstants network mode values (for Android 10–11 fallback)
    const val LEGACY_LTE_ONLY = 11
    const val LEGACY_NR_ONLY = 23
    const val LEGACY_NR_LTE = 24
    const val LEGACY_NR_LTE_GSM_WCDMA = 26

    // TelephonyManager.ALLOWED_NETWORK_TYPES_REASON_USER
    const val REASON_USER = 0

    fun isNrOnly(mask: Long): Boolean {
        if (mask <= 0L) return false
        val cellularMask = mask and BIT_IWLAN.inv()
        return (cellularMask and BIT_NR) != 0L && (cellularMask and BIT_NR.inv()) == 0L
    }

    fun isLteOnly(mask: Long): Boolean {
        if (mask <= 0L) return false
        val cellularMask = mask and BIT_IWLAN.inv()
        val hasLte = (cellularMask and MASK_LTE) != 0L
        val hasOther = (cellularMask and MASK_LTE.inv()) != 0L
        return hasLte && !hasOther
    }

    fun isNrLteOnly(mask: Long): Boolean {
        if (mask <= 0L) return false
        val cellularMask = mask and BIT_IWLAN.inv()
        val hasNr = (cellularMask and BIT_NR) != 0L
        val hasLte = (cellularMask and MASK_LTE) != 0L
        val hasOther = (cellularMask and MASK_NR_LTE.inv()) != 0L
        return hasNr && hasLte && !hasOther
    }

    fun describeMask(mask: Long): String {
        if (mask <= 0L) return "Unknown"
        if (isNrOnly(mask)) return "5G Only (NR)"
        if (isLteOnly(mask)) return "4G Only (LTE)"
        val hasNr = (mask and BIT_NR) != 0L
        val hasLte = (mask and MASK_LTE) != 0L
        val has3g = (mask and MASK_WCDMA) != 0L
        val has2g = (mask and MASK_GSM) != 0L
        return when {
            hasNr && hasLte && (has3g || has2g) -> "Auto (5G/4G/3G/2G)"
            hasNr && hasLte -> "5G / 4G Auto"
            hasLte && (has3g || has2g) -> "4G / 3G / 2G Auto"
            has3g && has2g -> "3G / 2G"
            has3g -> "3G Only"
            has2g -> "2G Only"
            else -> "Custom (0x${mask.toString(16)})"
        }
    }

    fun maskToLegacyMode(mask: Long): Int {
        return when {
            isNrOnly(mask) -> LEGACY_NR_ONLY
            isLteOnly(mask) -> LEGACY_LTE_ONLY
            (mask and BIT_NR) != 0L && (mask and MASK_LTE) != 0L && (mask and (MASK_WCDMA or MASK_GSM)) == 0L -> LEGACY_NR_LTE
            else -> LEGACY_NR_LTE_GSM_WCDMA
        }
    }

    fun legacyModeToMask(mode: Int): Long {
        return when (mode) {
            LEGACY_NR_ONLY -> MASK_NR_ONLY
            LEGACY_LTE_ONLY -> MASK_LTE_ONLY
            LEGACY_NR_LTE -> MASK_NR_LTE
            else -> MASK_AUTO_ALL
        }
    }
}
