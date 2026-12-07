package com.obitoabyss.bandit.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.telephony.SubscriptionManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.obitoabyss.bandit.data.BanditPrefs
import com.obitoabyss.bandit.data.ToggleMode
import com.obitoabyss.bandit.logging.BanditLogger
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper

enum class ShizukuState {
    NOT_INSTALLED,
    NOT_RUNNING,
    NO_PERMISSION,
    READY
}

@Immutable
data class SimInfo(
    val subId: Int,
    val slotIndex: Int,
    val displayName: String,
    val carrierName: String,
    val isDefaultData: Boolean
) {
    val shortLabel: String
        get() {
            val slot = "SIM ${slotIndex + 1}"
            val name = displayName.ifBlank { carrierName }.trim()
            return if (name.isNotBlank() && !name.equals(slot, ignoreCase = true)) {
                "$slot ($name)"
            } else {
                slot
            }
        }
}

@Immutable
data class ReadResult(
    val success: Boolean,
    val mask: Long = -1L,
    val engine: String = "",
    val error: String? = null
)

@Immutable
data class SwitchResult(
    val success: Boolean,
    val appliedMask: Long = -1L,
    val engine: String = "",
    val message: String
)

object ShizukuTelephonyController {
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val SHIZUKU_REQUEST_CODE = 5055

    fun getShizukuState(context: Context): ShizukuState {
        val installed = runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)

        if (!Shizuku.pingBinder()) {
            return if (installed) ShizukuState.NOT_RUNNING else ShizukuState.NOT_INSTALLED
        }

        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        return if (granted) ShizukuState.READY else ShizukuState.NO_PERMISSION
    }

    fun requestShizukuPermission() {
        if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
            runCatching {
                BanditLogger.log("SHIZUKU", "Requesting Shizuku permission")
                Shizuku.requestPermission(SHIZUKU_REQUEST_CODE)
            }
        }
    }

    fun openShizukuApp(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    fun getActiveSims(context: Context): List<SimInfo> {
        val defaultDataSubId = SubscriptionManager.getDefaultDataSubscriptionId()
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasPerm) {
            return if (defaultDataSubId != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                listOf(
                    SimInfo(
                        subId = defaultDataSubId,
                        slotIndex = 0,
                        displayName = "Active Data SIM",
                        carrierName = "",
                        isDefaultData = true
                    )
                )
            } else {
                emptyList()
            }
        }

        val subManager = context.getSystemService(SubscriptionManager::class.java)
            ?: return emptyList()
        val list = runCatching { subManager.activeSubscriptionInfoList }.getOrNull().orEmpty()
        return list.sortedBy { it.simSlotIndex }.map { info ->
            SimInfo(
                subId = info.subscriptionId,
                slotIndex = info.simSlotIndex,
                displayName = info.displayName?.toString().orEmpty(),
                carrierName = info.carrierName?.toString().orEmpty(),
                isDefaultData = info.subscriptionId == defaultDataSubId
            )
        }
    }

    fun resolveTargetSubId(context: Context, prefs: BanditPrefs): Pair<Int, String> {
        return resolveTargetSubIdFromList(getActiveSims(context), prefs)
    }

    fun resolveTargetSubIdFromList(sims: List<SimInfo>, prefs: BanditPrefs): Pair<Int, String> {
        val pinned = prefs.targetSubId
        if (pinned != BanditPrefs.TARGET_DEFAULT_DATA_SIM) {
            val match = sims.firstOrNull { it.subId == pinned }
            if (match != null) {
                return match.subId to match.shortLabel
            }
        }
        val defaultSub = SubscriptionManager.getDefaultDataSubscriptionId()
        if (defaultSub != SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
            val match = sims.firstOrNull { it.subId == defaultSub }
            return defaultSub to (match?.shortLabel ?: "Data SIM")
        }
        val firstSim = sims.firstOrNull()
        if (firstSim != null) {
            return firstSim.subId to firstSim.shortLabel
        }
        return 1 to "SIM 1"
    }

    @SuppressLint("PrivateApi")
    private fun getITelephony(): Any {
        val serviceManager = Class.forName("android.os.ServiceManager")
        val getService = serviceManager.getMethod("getService", String::class.java)
        val rawBinder = getService.invoke(null, "phone") as? IBinder
            ?: throw IllegalStateException("Telephony binder 'phone' unavailable")
        val wrappedBinder = ShizukuBinderWrapper(rawBinder)
        val stubClass = Class.forName("com.android.internal.telephony.ITelephony\$Stub")
        val asInterface = stubClass.getMethod("asInterface", IBinder::class.java)
        return asInterface.invoke(null, wrappedBinder)
            ?: throw IllegalStateException("ITelephony.Stub.asInterface returned null")
    }

    fun readCurrentNetworkMask(subId: Int): ReadResult {
        return runCatching {
            val telephony = getITelephony()
            val cls = telephony.javaClass

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val m = runCatching {
                    cls.getMethod(
                        "getAllowedNetworkTypesForReason",
                        Int::class.javaPrimitiveType,
                        Int::class.javaPrimitiveType
                    )
                }.getOrNull()
                if (m != null) {
                    val value = (m.invoke(telephony, subId, TelephonyBitmasks.REASON_USER) as? Number)?.toLong()
                    if (value != null && value > 0L) {
                        BanditLogger.log("TELEPHONY", "Read subId=$subId via API 31+ -> 0x${value.toString(16)}")
                        return ReadResult(true, value, "API 31+ (Reason)")
                    }
                }
            }

            val mAllowed = runCatching {
                cls.getMethod("getAllowedNetworkTypes", Int::class.javaPrimitiveType)
            }.getOrNull()
            if (mAllowed != null) {
                val value = (mAllowed.invoke(telephony, subId) as? Number)?.toLong()
                if (value != null && value > 0L) {
                    BanditLogger.log("TELEPHONY", "Read subId=$subId via Legacy Bitmask -> 0x${value.toString(16)}")
                    return ReadResult(true, value, "Legacy Bitmask")
                }
            }

            val mPref = runCatching {
                cls.getMethod("getPreferredNetworkType", Int::class.javaPrimitiveType)
            }.getOrNull()
            if (mPref != null) {
                val legacyInt = (mPref.invoke(telephony, subId) as? Number)?.toInt()
                if (legacyInt != null && legacyInt >= 0) {
                    val mask = TelephonyBitmasks.legacyModeToMask(legacyInt)
                    BanditLogger.log("TELEPHONY", "Read subId=$subId via Legacy Mode($legacyInt) -> 0x${mask.toString(16)}")
                    return ReadResult(true, mask, "Legacy Mode ($legacyInt)")
                }
            }

            BanditLogger.log("TELEPHONY", "No supported read method found on ROM", isError = true)
            ReadResult(false, error = "No supported ITelephony read method found on this ROM.")
        }.getOrElse { e ->
            val rootCause = e.cause ?: e
            val msg = rootCause.message ?: rootCause.javaClass.simpleName
            BanditLogger.log("TELEPHONY", "Read failed on subId=$subId: $msg", isError = true)
            ReadResult(false, error = msg)
        }
    }

    fun applyNetworkMask(subId: Int, targetMask: Long): SwitchResult {
        return runCatching {
            val telephony = getITelephony()
            val cls = telephony.javaClass
            var lastError: String? = null

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val m = runCatching {
                    cls.getMethod(
                        "setAllowedNetworkTypesForReason",
                        Int::class.javaPrimitiveType,
                        Int::class.javaPrimitiveType,
                        Long::class.javaPrimitiveType
                    )
                }.getOrNull()
                if (m != null) {
                    val res = runCatching {
                        m.invoke(telephony, subId, TelephonyBitmasks.REASON_USER, targetMask)
                    }
                    if (res.isSuccess) {
                        val accepted = (res.getOrNull() as? Boolean) ?: true
                        if (accepted) {
                            val verify = readCurrentNetworkMask(subId)
                            val applied = if (verify.success) verify.mask else targetMask
                            BanditLogger.log(
                                "TELEPHONY",
                                "Applied 0x${targetMask.toString(16)} on subId=$subId via API 31+ (verified=0x${applied.toString(16)})"
                            )
                            return SwitchResult(
                                success = true,
                                appliedMask = applied,
                                engine = "API 31+ (Reason)",
                                message = "Switched to ${TelephonyBitmasks.describeMask(applied)}"
                            )
                        } else {
                            lastError = "Modem rejected setAllowedNetworkTypesForReason"
                        }
                    } else {
                        val cause = res.exceptionOrNull()?.cause ?: res.exceptionOrNull()
                        lastError = cause?.message ?: cause?.javaClass?.simpleName
                    }
                }
            }

            val mAllowed = runCatching {
                cls.getMethod(
                    "setAllowedNetworkTypes",
                    Int::class.javaPrimitiveType,
                    Long::class.javaPrimitiveType
                )
            }.getOrNull()
            if (mAllowed != null) {
                val res = runCatching { mAllowed.invoke(telephony, subId, targetMask) }
                if (res.isSuccess && ((res.getOrNull() as? Boolean) ?: true)) {
                    BanditLogger.log("TELEPHONY", "Applied 0x${targetMask.toString(16)} via Legacy Bitmask")
                    return SwitchResult(
                        success = true,
                        appliedMask = targetMask,
                        engine = "Legacy Bitmask",
                        message = "Switched to ${TelephonyBitmasks.describeMask(targetMask)}"
                    )
                } else if (res.isFailure) {
                    val cause = res.exceptionOrNull()?.cause ?: res.exceptionOrNull()
                    lastError = cause?.message ?: cause?.javaClass?.simpleName
                }
            }

            val mPref = runCatching {
                cls.getMethod(
                    "setPreferredNetworkType",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType
                )
            }.getOrNull()
            if (mPref != null) {
                val legacyMode = TelephonyBitmasks.maskToLegacyMode(targetMask)
                val res = runCatching { mPref.invoke(telephony, subId, legacyMode) }
                if (res.isSuccess && ((res.getOrNull() as? Boolean) ?: true)) {
                    BanditLogger.log("TELEPHONY", "Applied Legacy Mode($legacyMode) on subId=$subId")
                    return SwitchResult(
                        success = true,
                        appliedMask = targetMask,
                        engine = "Legacy Mode ($legacyMode)",
                        message = "Switched to ${TelephonyBitmasks.describeMask(targetMask)}"
                    )
                } else if (res.isFailure) {
                    val cause = res.exceptionOrNull()?.cause ?: res.exceptionOrNull()
                    lastError = cause?.message ?: cause?.javaClass?.simpleName
                }
            }

            val err = lastError ?: "ROM blocked ITelephony switch. Use RadioInfo in Logs tab."
            BanditLogger.log("TELEPHONY", "Apply failed on subId=$subId: $err", isError = true)
            SwitchResult(success = false, message = err)
        }.getOrElse { e ->
            val cause = e.cause ?: e
            val err = cause.message ?: cause.javaClass.simpleName
            BanditLogger.log("TELEPHONY", "Apply exception on subId=$subId: $err", isError = true)
            SwitchResult(success = false, message = err)
        }
    }

    fun toggleNetworkMode(context: Context, prefs: BanditPrefs, source: String = "App"): SwitchResult {
        val state = getShizukuState(context)
        if (state != ShizukuState.READY) {
            BanditLogger.log("SHIZUKU", "$source toggle blocked: $state", isError = true)
            return SwitchResult(false, message = "Start Shizuku first")
        }

        val (subId, simLabel) = resolveTargetSubId(context, prefs)
        val currentRead = readCurrentNetworkMask(subId)
        val currentMask = if (currentRead.success) currentRead.mask else -1L
        val currentlyNrOnly = TelephonyBitmasks.isNrOnly(currentMask)
        val currentlyLteOnly = TelephonyBitmasks.isLteOnly(currentMask)
        val currentlyNrLteOnly = TelephonyBitmasks.isNrLteOnly(currentMask)
        val isLockedMode = currentlyNrOnly || currentlyLteOnly || currentlyNrLteOnly

        if (currentMask > 0L && !isLockedMode) {
            prefs.savePreviousMask(subId, currentMask)
        }

        val savedPrevious = prefs.getSavedPreviousMask(subId)
            .takeIf {
                it > 0L &&
                    !TelephonyBitmasks.isNrOnly(it) &&
                    !TelephonyBitmasks.isLteOnly(it) &&
                    !TelephonyBitmasks.isNrLteOnly(it)
            }
            ?: TelephonyBitmasks.MASK_AUTO_ALL

        val targetMask = when (prefs.toggleMode) {
            ToggleMode.FORCE_5G_TO_PREVIOUS -> {
                if (currentlyNrOnly) savedPrevious else TelephonyBitmasks.MASK_NR_ONLY
            }
            ToggleMode.FORCE_5G_TO_4G_ONLY -> {
                if (currentlyNrOnly) TelephonyBitmasks.MASK_LTE_ONLY else TelephonyBitmasks.MASK_NR_ONLY
            }
            ToggleMode.NR_LTE_TO_PREVIOUS -> {
                if (currentlyNrLteOnly) savedPrevious else TelephonyBitmasks.MASK_NR_LTE
            }
            ToggleMode.FORCE_4G_TO_PREVIOUS -> {
                if (currentlyLteOnly) savedPrevious else TelephonyBitmasks.MASK_LTE_ONLY
            }
            ToggleMode.CYCLE_THREE_WAY -> {
                when {
                    currentlyNrOnly -> savedPrevious
                    currentlyLteOnly -> TelephonyBitmasks.MASK_NR_ONLY
                    else -> TelephonyBitmasks.MASK_LTE_ONLY
                }
            }
        }

        BanditLogger.log("TELEPHONY", "$source toggle ($simLabel, mode=${prefs.toggleMode.id}) -> 0x${targetMask.toString(16)}")
        return applyNetworkMask(subId, targetMask)
    }

    fun resetToAuto(context: Context, prefs: BanditPrefs): SwitchResult {
        if (getShizukuState(context) != ShizukuState.READY) {
            return SwitchResult(false, message = "Start Shizuku first")
        }
        val (subId, simLabel) = resolveTargetSubId(context, prefs)
        BanditLogger.log("TELEPHONY", "Emergency Reset to Auto on $simLabel (subId=$subId)")
        return applyNetworkMask(subId, TelephonyBitmasks.MASK_AUTO_ALL)
    }

    fun openRadioInfoFallback(context: Context): Boolean {
        BanditLogger.log("TELEPHONY", "Opening RadioInfo (*#*#4636#*#*) fallback")
        val candidates = listOf(
            ComponentName("com.android.phone", "com.android.phone.settings.RadioInfo"),
            ComponentName("com.android.settings", "com.android.settings.RadioInfo")
        )
        for (cn in candidates) {
            val started = runCatching {
                val intent = Intent(Intent.ACTION_MAIN).apply {
                    component = cn
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (started) return true
        }

        if (getShizukuState(context) == ShizukuState.READY) {
            for (cn in candidates) {
                val ok = runCatching {
                    val m = Shizuku::class.java.getDeclaredMethod(
                        "newProcess",
                        Array<String>::class.java,
                        Array<String>::class.java,
                        String::class.java
                    )
                    m.isAccessible = true
                    val proc = m.invoke(
                        null,
                        arrayOf("am", "start", "-n", cn.flattenToShortString()),
                        null,
                        null
                    ) as Process
                    proc.waitFor() == 0
                }.getOrDefault(false)
                if (ok) return true
            }
        }

        return runCatching {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:*%23*%234636%23*%23*")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            true
        }.getOrDefault(false)
    }
}
