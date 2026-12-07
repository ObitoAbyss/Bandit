package com.obitoabyss.bandit.data

import android.content.Context

enum class ToggleMode(
    val id: String,
    val title: String,
    val description: String
) {
    FORCE_5G_TO_PREVIOUS(
        id = "force_5g_previous",
        title = "Force 5G ↔ Normal",
        description = "Lock 5G on first tap; restore your exact previous network on second tap."
    ),
    FORCE_5G_TO_4G_ONLY(
        id = "force_5g_4g_only",
        title = "Force 5G ↔ 4G Only",
        description = "Switch directly between 5G Only and 4G Only."
    ),
    FORCE_5G_TO_AUTO(
        id = "force_5g_auto",
        title = "Force 5G ↔ Auto (All)",
        description = "Switch between 5G Only and full 5G/4G/3G/2G Auto."
    ),
    CYCLE_THREE_WAY(
        id = "cycle_three_way",
        title = "3-Way Cycle (Normal → 4G → 5G)",
        description = "Cycle through Normal, 4G Only, and 5G Only on each tap."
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

    var targetSubId: Int
        get() = prefs.getInt(KEY_TARGET_SUB_ID, TARGET_DEFAULT_DATA_SIM)
        set(value) {
            prefs.edit().putInt(KEY_TARGET_SUB_ID, value).apply()
        }

    var checkUpdateOnLaunch: Boolean
        get() = prefs.getBoolean(KEY_CHECK_UPDATE_LAUNCH, true)
        set(value) {
            prefs.edit().putBoolean(KEY_CHECK_UPDATE_LAUNCH, value).apply()
        }

    fun getSavedPreviousMask(subId: Int): Long {
        return prefs.getLong("$KEY_PREV_MASK_PREFIX$subId", -1L)
    }

    fun savePreviousMask(subId: Int, mask: Long) {
        if (mask > 0L) {
            prefs.edit().putLong("$KEY_PREV_MASK_PREFIX$subId", mask).apply()
        }
    }

    companion object {
        const val TARGET_DEFAULT_DATA_SIM = -1
        private const val KEY_TOGGLE_MODE = "toggle_mode"
        private const val KEY_TARGET_SUB_ID = "target_sub_id"
        private const val KEY_PREV_MASK_PREFIX = "prev_mask_"
        private const val KEY_CHECK_UPDATE_LAUNCH = "check_update_launch"
    }
}
