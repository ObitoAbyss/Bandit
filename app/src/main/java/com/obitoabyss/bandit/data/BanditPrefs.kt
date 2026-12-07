package com.obitoabyss.bandit.data

import android.content.Context

enum class ToggleMode(
    val id: String,
    val title: String,
    val description: String
) {
    FORCE_5G_TO_PREVIOUS(
        id = "force_5g_previous",
        title = "Force 5G ↔ Previous Bands",
        description = "Tap ON for 5G NR Only; tap OFF to restore the exact bands active before."
    ),
    FORCE_5G_TO_4G_ONLY(
        id = "force_5g_4g_only",
        title = "Force 5G ↔ 4G Only (LTE)",
        description = "Switch strictly between 5G NR Only and 4G LTE Only."
    ),
    FORCE_5G_TO_AUTO(
        id = "force_5g_auto",
        title = "Force 5G ↔ Auto (All Bands)",
        description = "Toggle between 5G NR Only and full 5G/4G/3G/2G Auto."
    ),
    CYCLE_THREE_WAY(
        id = "cycle_three_way",
        title = "3-Way Cycle (Default → 4G → 5G)",
        description = "Cycle through Previous/Auto, 4G Only, and 5G Only on each tap."
    );

    companion object {
        fun fromId(id: String?): ToggleMode =
            entries.firstOrNull { it.id == id } ?: FORCE_5G_TO_PREVIOUS
    }
}

class BanditPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("bandit_prefs", Context.MODE_PRIVATE)

    var toggleMode: ToggleMode
        get() = ToggleMode.fromId(prefs.getString(KEY_TOGGLE_MODE, ToggleMode.FORCE_5G_TO_PREVIOUS.id))
        set(value) {
            prefs.edit().putString(KEY_TOGGLE_MODE, value.id).apply()
        }

    /** -1 means automatically follow Android's active Mobile Data SIM. */
    var targetSubId: Int
        get() = prefs.getInt(KEY_TARGET_SUB_ID, TARGET_DEFAULT_DATA_SIM)
        set(value) {
            prefs.edit().putInt(KEY_TARGET_SUB_ID, value).apply()
        }

    fun getSavedPreviousMask(subId: Int): Long {
        return prefs.getLong("$KEY_PREV_MASK_PREFIX$subId", -1L)
    }

    fun savePreviousMask(subId: Int, mask: Long) {
        if (mask > 0L) {
            prefs.edit().putLong("$KEY_PREV_MASK_PREFIX$subId", mask).apply()
        }
    }

    fun getSavedLegacyMode(subId: Int): Int {
        return prefs.getInt("$KEY_PREV_LEGACY_PREFIX$subId", -1)
    }

    fun saveLegacyMode(subId: Int, mode: Int) {
        if (mode >= 0) {
            prefs.edit().putInt("$KEY_PREV_LEGACY_PREFIX$subId", mode).apply()
        }
    }

    var lastStatusNote: String
        get() = prefs.getString(KEY_LAST_STATUS, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LAST_STATUS, value).apply()
        }

    companion object {
        const val TARGET_DEFAULT_DATA_SIM = -1
        private const val KEY_TOGGLE_MODE = "toggle_mode"
        private const val KEY_TARGET_SUB_ID = "target_sub_id"
        private const val KEY_PREV_MASK_PREFIX = "prev_mask_"
        private const val KEY_PREV_LEGACY_PREFIX = "prev_legacy_"
        private const val KEY_LAST_STATUS = "last_status"
    }
}
