package com.obitoabyss.bandit.data

import android.content.Context

enum class AppThemeMode(val id: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    AMOLED("amoled", "AMOLED");

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id == id } ?: SYSTEM
    }
}

enum class ToggleMode(
    val id: String,
    val title: String,
    val description: String
) {
    FORCE_5G_TO_PREVIOUS(
        id = "force_5g_previous",
        title = "Force 5G ↔ Normal",
        description = "Lock 5G Only on tap; restore your exact previous network on tap off."
    ),
    FORCE_5G_TO_4G_ONLY(
        id = "force_5g_4g_only",
        title = "Force 5G ↔ 4G Only",
        description = "Switch directly between 5G Only and 4G Only."
    ),
    NR_LTE_TO_PREVIOUS(
        id = "nr_lte_previous",
        title = "5G + 4G Only ↔ Normal",
        description = "Block 2G/3G drops while keeping 5G & 4G active (great for 5G NSA)."
    ),
    FORCE_4G_TO_PREVIOUS(
        id = "force_4g_previous",
        title = "4G Only ↔ Normal",
        description = "Lock 4G LTE Only to save battery in weak 5G areas; tap off to restore."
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

    var themeMode: AppThemeMode
        get() = AppThemeMode.fromId(prefs.getString(KEY_THEME_MODE, AppThemeMode.SYSTEM.id))
        set(value) {
            prefs.edit().putString(KEY_THEME_MODE, value.id).apply()
        }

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
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_TOGGLE_MODE = "toggle_mode"
        private const val KEY_TARGET_SUB_ID = "target_sub_id"
        private const val KEY_PREV_MASK_PREFIX = "prev_mask_"
        private const val KEY_CHECK_UPDATE_LAUNCH = "check_update_launch"
    }
}
