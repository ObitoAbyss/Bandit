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
    ),
    CUSTOM_CYCLE(
        id = "custom_cycle",
        title = "Custom Cycle (Up to 5 Modes)",
        description = "Build your own 2–5 step sequence of network bands for the Quick Settings tile."
    );

    companion object {
        fun fromId(id: String?): ToggleMode =
            entries.firstOrNull { it.id == id } ?: FORCE_5G_TO_PREVIOUS
    }
}

enum class SessionStatus(val id: String) {
    /** Bandit does not currently own a locked network session on this SIM. */
    IDLE("idle"),
    /** Bandit owns an active lock and knows the exact original pre-Bandit state. */
    ACTIVE("active"),
    /** A transition was initiated (or accepted without verified readback) and awaits reconciliation. */
    PENDING_UNCERTAIN("pending_uncertain");

    companion object {
        fun fromId(id: String?): SessionStatus =
            entries.firstOrNull { it.id == id } ?: IDLE
    }
}

/**
 * Per-SIM crash-safe restoration state owned by Bandit.
 * Persisted synchronously (commit()) on a background thread BEFORE invoking telephony setters.
 */
data class BanditSessionState(
    val status: SessionStatus = SessionStatus.IDLE,
    val originalMask: Long = -1L,
    val originalLegacyMode: Int = -1,
    val appliedMask: Long = -1L,
    val appliedLegacyMode: Int = -1,
    val appliedModeId: String = "",
    val pendingIsRestore: Boolean = false
) {
    val hasOriginalSnapshot: Boolean
        get() = originalMask > 0L || originalLegacyMode >= 0
}

interface SessionStore {
    fun getSession(subId: Int): BanditSessionState
    fun commitSession(subId: Int, state: BanditSessionState): Boolean
    fun clearSession(subId: Int): Boolean
}

class BanditPrefs(context: Context) : SessionStore {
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

    var customCycleSteps: List<CustomCycleStep>
        get() = CustomCycleCodec.decode(prefs.getString(KEY_CUSTOM_CYCLE_STEPS, null))
        set(value) {
            prefs.edit().putString(KEY_CUSTOM_CYCLE_STEPS, CustomCycleCodec.encode(value)).apply()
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

    override fun getSession(subId: Int): BanditSessionState {
        val prefix = "$KEY_SESSION_PREFIX${subId}_"
        val status = SessionStatus.fromId(prefs.getString("${prefix}status", SessionStatus.IDLE.id))
        if (status == SessionStatus.IDLE) return BanditSessionState()
        return BanditSessionState(
            status = status,
            originalMask = prefs.getLong("${prefix}orig_mask", -1L),
            originalLegacyMode = prefs.getInt("${prefix}orig_legacy", -1),
            appliedMask = prefs.getLong("${prefix}applied_mask", -1L),
            appliedLegacyMode = prefs.getInt("${prefix}applied_legacy", -1),
            appliedModeId = prefs.getString("${prefix}mode_id", "") ?: "",
            pendingIsRestore = prefs.getBoolean("${prefix}pending_restore", false)
        )
    }

    /**
     * Synchronously commits session state to disk for crash-safety.
     * MUST be invoked off the main thread (Dispatchers.IO).
     */
    override fun commitSession(subId: Int, state: BanditSessionState): Boolean {
        if (state.status == SessionStatus.IDLE) return clearSession(subId)
        val prefix = "$KEY_SESSION_PREFIX${subId}_"
        return prefs.edit()
            .putString("${prefix}status", state.status.id)
            .putLong("${prefix}orig_mask", state.originalMask)
            .putInt("${prefix}orig_legacy", state.originalLegacyMode)
            .putLong("${prefix}applied_mask", state.appliedMask)
            .putInt("${prefix}applied_legacy", state.appliedLegacyMode)
            .putString("${prefix}mode_id", state.appliedModeId)
            .putBoolean("${prefix}pending_restore", state.pendingIsRestore)
            .commit()
    }

    override fun clearSession(subId: Int): Boolean {
        val prefix = "$KEY_SESSION_PREFIX${subId}_"
        return prefs.edit()
            .remove("${prefix}status")
            .remove("${prefix}orig_mask")
            .remove("${prefix}orig_legacy")
            .remove("${prefix}applied_mask")
            .remove("${prefix}applied_legacy")
            .remove("${prefix}mode_id")
            .remove("${prefix}pending_restore")
            .commit()
    }

    companion object {
        const val TARGET_DEFAULT_DATA_SIM = -1
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_TOGGLE_MODE = "toggle_mode"
        private const val KEY_CUSTOM_CYCLE_STEPS = "custom_cycle_steps_v1"
        private const val KEY_TARGET_SUB_ID = "target_sub_id"
        private const val KEY_CHECK_UPDATE_LAUNCH = "check_update_launch"
        private const val KEY_SESSION_PREFIX = "session_v2_"
    }
}
