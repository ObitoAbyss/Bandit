package com.obitoabyss.bandit.telephony

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import android.telephony.SubscriptionManager
import androidx.compose.runtime.Immutable
import androidx.core.content.ContextCompat
import com.obitoabyss.bandit.data.BanditPrefs
import com.obitoabyss.bandit.data.BanditSessionState
import com.obitoabyss.bandit.logging.BanditLogger
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import kotlin.coroutines.resume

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

sealed class SimResolution {
    data class Resolved(val subId: Int, val label: String) : SimResolution()
    data class Unavailable(val reason: String) : SimResolution()
}

object ShizukuTelephonyController : TelephonyGateway {
    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val SHIZUKU_REQUEST_CODE = 5055

    @Volatile
    private var sharedEngine: NetworkTransitionEngine? = null

    fun engine(context: Context): NetworkTransitionEngine {
        return sharedEngine ?: synchronized(this) {
            sharedEngine ?: NetworkTransitionEngine(
                gateway = this,
                store = BanditPrefs(context.applicationContext),
                logger = object : TransitionLogger {
                    override fun log(tag: String, message: String, isError: Boolean) {
                        BanditLogger.log(tag, message, isError)
                    }
                }
            ).also { sharedEngine = it }
        }
    }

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

    /**
     * Event-driven, non-blocking bounded wait for Shizuku's binder on cold process start.
     * Uses Shizuku.OnBinderReceivedListener instead of any hardcoded sleep.
     */
    suspend fun awaitShizukuReady(context: Context, timeoutMs: Long = 1500L): ShizukuState {
        val immediate = getShizukuState(context)
        if (immediate == ShizukuState.READY || immediate == ShizukuState.NOT_INSTALLED) {
            return immediate
        }
        withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val listener = object : Shizuku.OnBinderReceivedListener {
                    override fun onBinderReceived() {
                        Shizuku.removeBinderReceivedListener(this)
                        if (cont.isActive) cont.resume(Unit)
                    }
                }
                Shizuku.addBinderReceivedListenerSticky(listener)
                cont.invokeOnCancellation {
                    Shizuku.removeBinderReceivedListener(listener)
                }
                if (Shizuku.pingBinder()) {
                    Shizuku.removeBinderReceivedListener(listener)
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
        return getShizukuState(context)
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
            return if (SubscriptionManager.isValidSubscriptionId(defaultDataSubId)) {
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

    fun resolveTargetSim(context: Context, prefs: BanditPrefs): SimResolution {
        return resolveTargetSimFromList(getActiveSims(context), prefs)
    }

    /**
     * Resolves a valid target SIM without ever fabricating a hardcoded subId.
     */
    fun resolveTargetSimFromList(sims: List<SimInfo>, prefs: BanditPrefs): SimResolution {
        val pinned = prefs.targetSubId
        if (pinned != BanditPrefs.TARGET_DEFAULT_DATA_SIM) {
            val match = sims.firstOrNull { it.subId == pinned }
            return if (match != null) {
                SimResolution.Resolved(match.subId, match.shortLabel)
            } else {
                SimResolution.Unavailable("Pinned SIM is currently removed or disabled. Pick Auto or an active SIM.")
            }
        }

        val defaultSub = SubscriptionManager.getDefaultDataSubscriptionId()
        if (SubscriptionManager.isValidSubscriptionId(defaultSub)) {
            val match = sims.firstOrNull { it.subId == defaultSub }
            return SimResolution.Resolved(defaultSub, match?.shortLabel ?: "Active Data SIM")
        }

        val firstSim = sims.firstOrNull { SubscriptionManager.isValidSubscriptionId(it.subId) }
        if (firstSim != null) {
            return SimResolution.Resolved(firstSim.subId, firstSim.shortLabel)
        }

        return SimResolution.Unavailable("No active SIM card detected.")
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

    override fun readCurrent(subId: Int): ModemReadResult {
        return runCatching {
            val telephony = getITelephony()
            val cls = telephony.javaClass

            // Probe actual method availability (covers API 31–36+ without brittle SDK assumptions)
            val mReason = runCatching {
                cls.getMethod(
                    "getAllowedNetworkTypesForReason",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType
                )
            }.getOrNull()
            if (mReason != null) {
                val res = runCatching { mReason.invoke(telephony, subId, TelephonyBitmasks.REASON_USER) }
                val value = (res.getOrNull() as? Number)?.toLong()
                if (value != null && value > 0L) {
                    BanditLogger.log("TELEPHONY", "Read USER reason mask subId=$subId -> 0x${value.toString(16)}")
                    return ModemReadResult(
                        success = true,
                        mask = value,
                        engine = "AllowedTypesForReason"
                    )
                }
            }

            val mAllowed = runCatching {
                cls.getMethod("getAllowedNetworkTypes", Int::class.javaPrimitiveType)
            }.getOrNull()
            if (mAllowed != null) {
                val res = runCatching { mAllowed.invoke(telephony, subId) }
                val value = (res.getOrNull() as? Number)?.toLong()
                if (value != null && value > 0L) {
                    BanditLogger.log("TELEPHONY", "Read AllowedNetworkTypes subId=$subId -> 0x${value.toString(16)}")
                    return ModemReadResult(
                        success = true,
                        mask = value,
                        engine = "AllowedTypes"
                    )
                }
            }

            val mPref = runCatching {
                cls.getMethod("getPreferredNetworkType", Int::class.javaPrimitiveType)
            }.getOrNull()
            if (mPref != null) {
                val res = runCatching { mPref.invoke(telephony, subId) }
                val legacyInt = (res.getOrNull() as? Number)?.toInt()
                if (legacyInt != null && legacyInt >= 0) {
                    val mappedMask = TelephonyBitmasks.legacyModeToMaskOrNull(legacyInt) ?: -1L
                    BanditLogger.log("TELEPHONY", "Read LegacyMode($legacyInt) subId=$subId -> mask=0x${if (mappedMask > 0) mappedMask.toString(16) else "unknown"}")
                    return ModemReadResult(
                        success = true,
                        mask = mappedMask,
                        legacyMode = legacyInt,
                        engine = "LegacyMode"
                    )
                }
            }

            val err = "No supported ITelephony read method succeeded on this ROM."
            BanditLogger.log("TELEPHONY", err, isError = true)
            ModemReadResult(false, error = err)
        }.getOrElse { e ->
            val root = e.cause ?: e
            val msg = root.message ?: root.javaClass.simpleName
            BanditLogger.log("TELEPHONY", "Read failed subId=$subId: $msg", isError = true)
            ModemReadResult(false, error = msg)
        }
    }

    override fun applyTarget(subId: Int, targetMask: Long, targetLegacyMode: Int?): ModemApplyResult {
        return runCatching {
            val telephony = getITelephony()
            val cls = telephony.javaClass
            var lastError: String? = null

            // Tier 1: setAllowedNetworkTypesForReason(int subId, int reason, long mask)
            val mReason = runCatching {
                cls.getMethod(
                    "setAllowedNetworkTypesForReason",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    Long::class.javaPrimitiveType
                )
            }.getOrNull()
            if (mReason != null && targetMask > 0L) {
                val call = runCatching {
                    mReason.invoke(telephony, subId, TelephonyBitmasks.REASON_USER, targetMask)
                }
                if (call.isSuccess) {
                    val ret = call.getOrNull()
                    val accepted = (ret as? Boolean) ?: true
                    if (accepted) {
                        // Stop here — never cascade into another setter after acceptance!
                        return verifyAfterApply(
                            subId = subId,
                            targetMask = targetMask,
                            targetLegacy = null,
                            engine = "AllowedTypesForReason"
                        )
                    } else {
                        lastError = "Modem rejected setAllowedNetworkTypesForReason"
                    }
                } else {
                    val cause = call.exceptionOrNull()?.cause ?: call.exceptionOrNull()
                    lastError = cause?.message ?: cause?.javaClass?.simpleName
                }
            }

            // Tier 2: setAllowedNetworkTypes(int subId, long mask)
            val mAllowed = runCatching {
                cls.getMethod(
                    "setAllowedNetworkTypes",
                    Int::class.javaPrimitiveType,
                    Long::class.javaPrimitiveType
                )
            }.getOrNull()
            if (mAllowed != null && targetMask > 0L) {
                val call = runCatching { mAllowed.invoke(telephony, subId, targetMask) }
                if (call.isSuccess) {
                    val accepted = (call.getOrNull() as? Boolean) ?: true
                    if (accepted) {
                        return verifyAfterApply(
                            subId = subId,
                            targetMask = targetMask,
                            targetLegacy = null,
                            engine = "AllowedTypes"
                        )
                    } else {
                        lastError = "Modem rejected setAllowedNetworkTypes"
                    }
                } else {
                    val cause = call.exceptionOrNull()?.cause ?: call.exceptionOrNull()
                    lastError = cause?.message ?: cause?.javaClass?.simpleName
                }
            }

            // Tier 3: Legacy setPreferredNetworkType(int subId, int mode)
            val mPref = runCatching {
                cls.getMethod(
                    "setPreferredNetworkType",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType
                )
            }.getOrNull()
            val legacyInt = targetLegacyMode ?: TelephonyBitmasks.maskToLegacyModeOrNull(targetMask)
            if (mPref != null && legacyInt != null && legacyInt >= 0) {
                val call = runCatching { mPref.invoke(telephony, subId, legacyInt) }
                if (call.isSuccess) {
                    val accepted = (call.getOrNull() as? Boolean) ?: true
                    if (accepted) {
                        return verifyAfterApply(
                            subId = subId,
                            targetMask = targetMask,
                            targetLegacy = legacyInt,
                            engine = "LegacyMode($legacyInt)"
                        )
                    } else {
                        lastError = "Modem rejected setPreferredNetworkType($legacyInt)"
                    }
                } else {
                    val cause = call.exceptionOrNull()?.cause ?: call.exceptionOrNull()
                    lastError = cause?.message ?: cause?.javaClass?.simpleName
                }
            }

            val err = lastError ?: "ROM blocked ITelephony switch or unsupported legacy mode. Use RadioInfo in Logs."
            BanditLogger.log("TELEPHONY", "Apply FAILED subId=$subId: $err", isError = true)
            ModemApplyResult(
                outcome = SwitchOutcome.FAILED,
                requestedMask = targetMask,
                message = err
            )
        }.getOrElse { e ->
            val cause = e.cause ?: e
            val err = cause.message ?: cause.javaClass.simpleName
            BanditLogger.log("TELEPHONY", "Apply exception subId=$subId: $err", isError = true)
            ModemApplyResult(
                outcome = SwitchOutcome.FAILED,
                requestedMask = targetMask,
                message = err
            )
        }
    }

    private fun verifyAfterApply(
        subId: Int,
        targetMask: Long,
        targetLegacy: Int?,
        engine: String
    ): ModemApplyResult {
        val read = readCurrent(subId)
        if (!read.success) {
            val msg = "Request accepted ($engine), but unable to verify on this ROM."
            BanditLogger.log("TELEPHONY", "$msg Error: ${read.error}", isError = false)
            return ModemApplyResult(
                outcome = SwitchOutcome.ACCEPTED_UNVERIFIED,
                requestedMask = targetMask,
                engine = engine,
                message = msg
            )
        }

        val matched = when {
            targetMask > 0L && read.mask > 0L -> TelephonyBitmasks.cellularMasksEqual(targetMask, read.mask)
            targetLegacy != null && read.legacyMode >= 0 -> targetLegacy == read.legacyMode
            else -> false
        }

        return if (matched) {
            val desc = if (read.mask > 0L) TelephonyBitmasks.describeMask(read.mask) else "Mode ${read.legacyMode}"
            val detail = if (engine == "AllowedTypesForReason") {
                "Verified user preference: $desc (subject to carrier/modem policy)"
            } else {
                "Verified: $desc"
            }
            BanditLogger.log("TELEPHONY", "$detail [$engine]")
            ModemApplyResult(
                outcome = SwitchOutcome.VERIFIED_SUCCESS,
                requestedMask = targetMask,
                verifiedMask = read.mask,
                verifiedLegacyMode = read.legacyMode,
                engine = engine,
                message = detail
            )
        } else {
            val expectedDesc = TelephonyBitmasks.describeMask(targetMask)
            val actualDesc = if (read.mask > 0L) TelephonyBitmasks.describeMask(read.mask) else "Legacy ${read.legacyMode}"
            val msg = "Requested $expectedDesc, but modem reported $actualDesc."
            BanditLogger.log("TELEPHONY", "MISMATCH [$engine]: $msg", isError = true)
            ModemApplyResult(
                outcome = SwitchOutcome.MISMATCH,
                requestedMask = targetMask,
                verifiedMask = read.mask,
                verifiedLegacyMode = read.legacyMode,
                engine = engine,
                message = msg
            )
        }
    }

    suspend fun toggleForActiveSim(
        context: Context,
        prefs: BanditPrefs,
        source: String
    ): ModemApplyResult {
        val state = awaitShizukuReady(context)
        if (state != ShizukuState.READY) {
            return ModemApplyResult(
                outcome = SwitchOutcome.FAILED,
                message = "Shizuku is not ready ($state)"
            )
        }
        return when (val sim = resolveTargetSim(context, prefs)) {
            is SimResolution.Unavailable -> {
                BanditLogger.log("TELEPHONY", "$source aborted: ${sim.reason}", isError = true)
                ModemApplyResult(outcome = SwitchOutcome.NO_SIM, message = sim.reason)
            }
            is SimResolution.Resolved -> {
                engine(context).toggle(sim.subId, sim.label, prefs.toggleMode, source, prefs.customCycleSteps)
            }
        }
    }

    suspend fun resetAutoForActiveSim(context: Context, prefs: BanditPrefs): ModemApplyResult {
        val state = awaitShizukuReady(context)
        if (state != ShizukuState.READY) {
            return ModemApplyResult(outcome = SwitchOutcome.FAILED, message = "Shizuku is not ready")
        }
        return when (val sim = resolveTargetSim(context, prefs)) {
            is SimResolution.Unavailable -> ModemApplyResult(outcome = SwitchOutcome.NO_SIM, message = sim.reason)
            is SimResolution.Resolved -> engine(context).resetToAuto(sim.subId, sim.label)
        }
    }

    suspend fun readAndReconcileForActiveSim(
        context: Context,
        prefs: BanditPrefs
    ): Triple<SimResolution, ModemReadResult?, BanditSessionState> {
        val sim = resolveTargetSim(context, prefs)
        if (sim !is SimResolution.Resolved) {
            return Triple(sim, null, BanditSessionState())
        }
        val (read, session) = engine(context).readAndReconcile(sim.subId)
        return Triple(sim, read, session)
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
