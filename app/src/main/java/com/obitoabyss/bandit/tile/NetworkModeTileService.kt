package com.obitoabyss.bandit.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.obitoabyss.bandit.R
import com.obitoabyss.bandit.data.BanditPrefs
import com.obitoabyss.bandit.data.BanditSessionState
import com.obitoabyss.bandit.data.CustomCycleCodec
import com.obitoabyss.bandit.data.SessionStatus
import com.obitoabyss.bandit.data.ToggleMode
import com.obitoabyss.bandit.telephony.NetworkTransitionEngine
import com.obitoabyss.bandit.telephony.ShizukuState
import com.obitoabyss.bandit.telephony.ShizukuTelephonyController
import com.obitoabyss.bandit.telephony.SimResolution
import com.obitoabyss.bandit.telephony.SwitchOutcome
import com.obitoabyss.bandit.telephony.TelephonyBitmasks
import com.obitoabyss.bandit.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NetworkModeTileService : TileService() {

    companion object {
        // Process-level scope strictly for user-initiated switches so closing QS never aborts a switch.
        // Does zero background polling; idle whenever no tap is in flight.
        private val processSwitchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val coordinator = TileOperationCoordinator(
        switchScope = processSwitchScope,
        refreshScope = uiScope
    )

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onStopListening() {
        // Cancel ONLY UI refresh — never cancel a user-initiated network switch!
        coordinator.cancelRefreshOnly()
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val appContext = applicationContext
        val prefs = BanditPrefs(appContext)

        val accepted = coordinator.launchSwitch(
            block = {
                val state = ShizukuTelephonyController.awaitShizukuReady(appContext)
                if (state != ShizukuState.READY) {
                    withContext(Dispatchers.Main) {
                        if (state == ShizukuState.NOT_RUNNING) {
                            ShizukuTelephonyController.openShizukuApp(this@NetworkModeTileService)
                        } else {
                            launchMainActivity()
                        }
                    }
                    return@launchSwitch
                }

                val result = ShizukuTelephonyController.toggleForActiveSim(
                    context = appContext,
                    prefs = prefs,
                    source = "QS Tile"
                )
                if (result.outcome != SwitchOutcome.VERIFIED_SUCCESS) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(appContext, result.message, Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onComplete = {
                uiScope.launch {
                    refreshTile()
                }
            }
        )

        if (accepted) {
            qsTile?.let { tile ->
                setTileSubtitle(tile, "Switching...")
                tile.updateTile()
            }
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val appContext = applicationContext
        val prefs = BanditPrefs(appContext)

        var shizukuState = ShizukuState.NOT_RUNNING
        var simRes: SimResolution = SimResolution.Unavailable("Checking...")
        var readMask = -1L
        var sessionState = BanditSessionState()

        coordinator.launchRefresh(
            fetch = {
                withContext(Dispatchers.IO) {
                    shizukuState = ShizukuTelephonyController.awaitShizukuReady(appContext, timeoutMs = 800L)
                    if (shizukuState == ShizukuState.READY) {
                        val (sim, read, session) = ShizukuTelephonyController.readAndReconcileForActiveSim(appContext, prefs)
                        simRes = sim
                        readMask = if (read?.success == true) read.mask else -1L
                        sessionState = session
                    }
                }
            },
            applyIfLatest = { isLatest ->
                if (!isLatest()) return@launchRefresh
                val currentTile = qsTile ?: return@launchRefresh
                when (shizukuState) {
                    ShizukuState.NOT_INSTALLED -> {
                        currentTile.state = Tile.STATE_UNAVAILABLE
                        currentTile.icon = Icon.createWithResource(this@NetworkModeTileService, R.drawable.ic_tile_5g)
                        currentTile.label = "Bandit 5G"
                        setTileSubtitle(currentTile, "Install Shizuku")
                    }
                    ShizukuState.NOT_RUNNING -> {
                        currentTile.state = Tile.STATE_INACTIVE
                        currentTile.icon = Icon.createWithResource(this@NetworkModeTileService, R.drawable.ic_tile_5g)
                        currentTile.label = "Bandit 5G"
                        setTileSubtitle(currentTile, "Start Shizuku")
                    }
                    ShizukuState.NO_PERMISSION -> {
                        currentTile.state = Tile.STATE_INACTIVE
                        currentTile.icon = Icon.createWithResource(this@NetworkModeTileService, R.drawable.ic_tile_5g)
                        currentTile.label = "Bandit 5G"
                        setTileSubtitle(currentTile, "Grant Access")
                    }
                    ShizukuState.READY -> {
                        when (val sim = simRes) {
                            is SimResolution.Unavailable -> {
                                currentTile.state = Tile.STATE_UNAVAILABLE
                                currentTile.icon = Icon.createWithResource(this@NetworkModeTileService, R.drawable.ic_tile_auto)
                                currentTile.label = "Bandit 5G"
                                setTileSubtitle(currentTile, "No Active SIM")
                            }
                            is SimResolution.Resolved -> {
                                if (readMask > 0L) {
                                    val is5gOnly = TelephonyBitmasks.isNrOnly(readMask)
                                    val is4gOnly = TelephonyBitmasks.isLteOnly(readMask)
                                    val isNrLte = TelephonyBitmasks.isNrLteOnly(readMask)
                                    val is3gOnly = TelephonyBitmasks.isWcdmaOnly(readMask)
                                    val is2gOnly = TelephonyBitmasks.isGsmOnly(readMask)
                                    val shortMode = TelephonyBitmasks.shortLabelForMask(readMask)
                                    val isNormalAuto = shortMode == "Normal"

                                    val customSteps = CustomCycleCodec.sanitize(prefs.customCycleSteps)
                                    val isBanditOwned = sessionState.status == SessionStatus.ACTIVE ||
                                        sessionState.status == SessionStatus.PENDING_UNCERTAIN
                                    val customIdx = if (prefs.toggleMode == ToggleMode.CUSTOM_CYCLE) {
                                        NetworkTransitionEngine.resolveCustomCycleIndex(
                                            steps = customSteps,
                                            liveMask = readMask,
                                            session = sessionState,
                                            isBanditOwned = isBanditOwned
                                        )
                                    } else {
                                        -1
                                    }

                                    val isActive = when (prefs.toggleMode) {
                                        ToggleMode.NR_LTE_TO_PREVIOUS -> isNrLte
                                        ToggleMode.FORCE_4G_TO_PREVIOUS -> is4gOnly
                                        ToggleMode.CYCLE_THREE_WAY -> is5gOnly || is4gOnly
                                        ToggleMode.CUSTOM_CYCLE -> {
                                            if (customIdx >= 0) !customSteps[customIdx].isRestoreNormal else !isNormalAuto
                                        }
                                        else -> is5gOnly
                                    }

                                    val iconRes = when {
                                        is5gOnly -> R.drawable.ic_tile_5g
                                        isNrLte -> R.drawable.ic_tile_5g4g
                                        is4gOnly -> R.drawable.ic_tile_4g
                                        is3gOnly -> R.drawable.ic_tile_3g
                                        is2gOnly -> R.drawable.ic_tile_2g
                                        isNormalAuto -> R.drawable.ic_tile_auto
                                        else -> R.drawable.ic_tile_custom
                                    }

                                    currentTile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                                    currentTile.icon = Icon.createWithResource(this@NetworkModeTileService, iconRes)
                                    currentTile.label = when {
                                        is5gOnly -> "5G Locked"
                                        isNrLte -> "5G + 4G"
                                        is4gOnly -> "4G Locked"
                                        is3gOnly -> "3G Locked"
                                        is2gOnly -> "2G Locked"
                                        isNormalAuto -> "Bandit Auto"
                                        else -> shortMode
                                    }

                                    val subtitle = if (prefs.toggleMode == ToggleMode.CUSTOM_CYCLE && customIdx >= 0) {
                                        "$shortMode (${customIdx + 1}/${customSteps.size}) • ${sim.label}"
                                    } else {
                                        "$shortMode • ${sim.label}"
                                    }
                                    setTileSubtitle(currentTile, subtitle)
                                } else {
                                    currentTile.state = Tile.STATE_INACTIVE
                                    currentTile.icon = Icon.createWithResource(this@NetworkModeTileService, R.drawable.ic_tile_auto)
                                    currentTile.label = "Bandit 5G"
                                    val suffix = if (sessionState.status == SessionStatus.PENDING_UNCERTAIN) "Unverified" else sim.label
                                    setTileSubtitle(currentTile, suffix)
                                }
                            }
                        }
                    }
                }
                currentTile.updateTile()
            }
        )
    }

    private fun setTileSubtitle(tile: Tile, subtitle: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = subtitle
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun launchMainActivity() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    override fun onDestroy() {
        coordinator.cancelRefreshOnly()
        uiScope.cancel()
        super.onDestroy()
    }
}
