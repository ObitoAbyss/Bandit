package com.obitoabyss.bandit.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import com.obitoabyss.bandit.R
import com.obitoabyss.bandit.logging.BanditLogger

enum class BanditIcon(
    val id: String,
    val label: String,
    val aliasSuffix: String,
    @DrawableRes val bgDrawable: Int,
    @DrawableRes val fgDrawable: Int
) {
    VISOR(
        id = "visor",
        label = "Bandit Visor",
        aliasSuffix = ".LauncherVisor",
        bgDrawable = R.drawable.ic_bg_visor,
        fgDrawable = R.drawable.ic_fg_visor
    ),
    LOCK(
        id = "lock",
        label = "Signal Lock",
        aliasSuffix = ".LauncherLock",
        bgDrawable = R.drawable.ic_bg_lock,
        fgDrawable = R.drawable.ic_fg_lock
    ),
    BOLT(
        id = "bolt",
        label = "5G Bolt",
        aliasSuffix = ".LauncherBolt",
        bgDrawable = R.drawable.ic_bg_bolt,
        fgDrawable = R.drawable.ic_fg_bolt
    )
}

object AppIconManager {
    fun getActiveIcon(context: Context): BanditIcon {
        val pm = context.packageManager
        for (icon in BanditIcon.entries) {
            val cn = ComponentName(context, context.packageName + icon.aliasSuffix)
            val state = runCatching { pm.getComponentEnabledSetting(cn) }.getOrDefault(
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            )
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return icon
            }
        }
        return BanditIcon.VISOR
    }

    fun setActiveIcon(context: Context, selected: BanditIcon): Boolean {
        return runCatching {
            val pm = context.packageManager
            for (icon in BanditIcon.entries) {
                val cn = ComponentName(context, context.packageName + icon.aliasSuffix)
                val newState = if (icon == selected) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                pm.setComponentEnabledSetting(cn, newState, PackageManager.DONT_KILL_APP)
            }
            BanditLogger.log("ICON", "Switched launcher icon to ${selected.label}")
            true
        }.getOrElse { e ->
            BanditLogger.log("ICON", "Failed to switch icon: ${e.message}", isError = true)
            false
        }
    }
}
