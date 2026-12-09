package com.obitoabyss.bandit.data

import androidx.compose.runtime.Immutable
import com.obitoabyss.bandit.telephony.TelephonyBitmasks

/**
 * A single step inside a user-configured Custom Cycle (2 to 5 steps).
 *
 * When [isRestoreNormal] is true, tapping into this step restores the user's exact
 * saved pre-Bandit original network configuration (or MASK_DEFAULT_AUTO if none).
 */
@Immutable
data class CustomCycleStep(
    val isRestoreNormal: Boolean,
    val mask: Long,
    val label: String
) {
    fun sameTargetAs(other: CustomCycleStep): Boolean {
        if (isRestoreNormal && other.isRestoreNormal) return true
        if (isRestoreNormal != other.isRestoreNormal) return false
        return TelephonyBitmasks.cellularMasksEqual(mask, other.mask)
    }
}

object CustomCyclePresets {
    val NORMAL = CustomCycleStep(
        isRestoreNormal = true,
        mask = 0L,
        label = "Normal"
    )
    val NR_ONLY = CustomCycleStep(
        isRestoreNormal = false,
        mask = TelephonyBitmasks.MASK_NR_ONLY,
        label = "5G Only"
    )
    val NR_LTE = CustomCycleStep(
        isRestoreNormal = false,
        mask = TelephonyBitmasks.MASK_NR_LTE,
        label = "5G + 4G"
    )
    val LTE_ONLY = CustomCycleStep(
        isRestoreNormal = false,
        mask = TelephonyBitmasks.MASK_LTE_ONLY,
        label = "4G Only"
    )
    val LTE_WCDMA = CustomCycleStep(
        isRestoreNormal = false,
        mask = TelephonyBitmasks.MASK_LTE_WCDMA,
        label = "4G + 3G"
    )
    val WCDMA_ONLY = CustomCycleStep(
        isRestoreNormal = false,
        mask = TelephonyBitmasks.MASK_WCDMA,
        label = "3G Only"
    )
    val GSM_ONLY = CustomCycleStep(
        isRestoreNormal = false,
        mask = TelephonyBitmasks.MASK_GSM,
        label = "2G Only"
    )

    val ALL_CURATED: List<CustomCycleStep> = listOf(
        NORMAL,
        NR_ONLY,
        NR_LTE,
        LTE_ONLY,
        LTE_WCDMA,
        WCDMA_ONLY,
        GSM_ONLY
    )

    fun fromCustomMask(mask: Long): CustomCycleStep {
        return CustomCycleStep(
            isRestoreNormal = false,
            mask = mask,
            label = TelephonyBitmasks.shortLabelForMask(mask)
        )
    }
}

object CustomCycleCodec {
    const val MIN_STEPS = 2
    const val MAX_STEPS = 5

    val DEFAULT_STEPS: List<CustomCycleStep> = listOf(
        CustomCyclePresets.NORMAL,
        CustomCyclePresets.NR_ONLY,
        CustomCyclePresets.NR_LTE,
        CustomCyclePresets.LTE_ONLY
    )

    /**
     * Removes consecutive duplicates (including wrap-around duplicate when size > 1),
     * enforces [MIN_STEPS]..[MAX_STEPS], and falls back to [DEFAULT_STEPS] if invalid.
     */
    fun sanitize(steps: List<CustomCycleStep>): List<CustomCycleStep> {
        val cleaned = mutableListOf<CustomCycleStep>()
        for (step in steps) {
            if (!step.isRestoreNormal && step.mask <= 0L) continue
            val safeLabel = sanitizeLabel(step.label, step.isRestoreNormal, step.mask)
            val normalized = step.copy(
                mask = if (step.isRestoreNormal) 0L else step.mask,
                label = safeLabel
            )
            if (cleaned.isNotEmpty() && cleaned.last().sameTargetAs(normalized)) {
                continue
            }
            cleaned.add(normalized)
            if (cleaned.size >= MAX_STEPS) break
        }
        // Avoid wrap-around duplicate where last step == first step
        if (cleaned.size > 1 && cleaned.first().sameTargetAs(cleaned.last())) {
            cleaned.removeAt(cleaned.lastIndex)
        }
        return if (cleaned.size >= MIN_STEPS) cleaned else DEFAULT_STEPS
    }

    fun encode(steps: List<CustomCycleStep>): String {
        val valid = sanitize(steps)
        return valid.joinToString(separator = ";") { step ->
            val kind = if (step.isRestoreNormal) "N" else "M"
            val maskStr = if (step.isRestoreNormal) "0" else step.mask.toString()
            val label = sanitizeLabel(step.label, step.isRestoreNormal, step.mask)
            "$kind|$maskStr|$label"
        }
    }

    fun decode(raw: String?): List<CustomCycleStep> {
        if (raw.isNullOrBlank()) return DEFAULT_STEPS
        val parsed = mutableListOf<CustomCycleStep>()
        val tokens = raw.split(";")
        for (token in tokens) {
            if (token.isBlank()) continue
            val parts = token.split("|")
            if (parts.size < 2) continue
            val kind = parts[0]
            val mask = parts[1].toLongOrNull() ?: 0L
            val label = parts.getOrNull(2).orEmpty()
            when (kind) {
                "N" -> parsed.add(
                    CustomCycleStep(
                        isRestoreNormal = true,
                        mask = 0L,
                        label = sanitizeLabel(label, isRestoreNormal = true, mask = 0L)
                    )
                )
                "M" -> if (mask > 0L) {
                    parsed.add(
                        CustomCycleStep(
                            isRestoreNormal = false,
                            mask = mask,
                            label = sanitizeLabel(label, isRestoreNormal = false, mask = mask)
                        )
                    )
                }
            }
        }
        return sanitize(parsed)
    }

    private fun sanitizeLabel(label: String, isRestoreNormal: Boolean, mask: Long): String {
        val stripped = label.replace("|", "").replace(";", "").trim()
        if (stripped.isNotEmpty()) return stripped
        return if (isRestoreNormal) "Normal" else TelephonyBitmasks.shortLabelForMask(mask)
    }
}
