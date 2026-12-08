package com.obitoabyss.bandit.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.obitoabyss.bandit.data.BanditPrefs
import com.obitoabyss.bandit.data.SessionStatus
import com.obitoabyss.bandit.data.ToggleMode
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
        var sessionStatus = SessionStatus.IDLE

        coordinator.launchRefresh(
            fetch = {
                withContext(Dispatchers.IO) {
                    shizukuState = ShizukuTelephonyController.awaitShizukuReady(appContext, timeoutMs = 800L)
                    if (shizukuState == ShizukuState.READY) {
                        val (sim, read, session) = ShizukuTelephonyController.readAndReconcileForActiveSim(appContext, prefs)
                        simRes = sim
                        readMask = if (read?.success == true) read.mask else -1L
                        sessionStatus = session.status
                    }
                }
            },
            applyIfLatest = { isLatest ->
                if (!isLatest()) return@launchRefresh
                val currentTile = qsTile ?: return@launchRefresh
                when (shizukuState) {
                    ShizukuState.NOT_INSTALLED -> {
                        currentTile.state = Tile.STATE_UNAVAILABLE
                        currentTile.label = "Bandit 5G"
                        setTileSubtitle(currentTile, "Install Shizuku")
                    }
                    ShizukuState.NOT_RUNNING -> {
                        currentTile.state = Tile.STATE_INACTIVE
                        currentTile.label = "Bandit 5G"
                        setTileSubtitle(currentTile, "Start Shizuku")
                    }
                    ShizukuState.NO_PERMISSION -> {
                        currentTile.state = Tile.STATE_INACTIVE
                        currentTile.label = "Bandit 5G"
                        setTileSubtitle(currentTile, "Grant Access")
                    }
                    ShizukuState.READY -> {
                        when (val sim = simRes) {
                            is SimResolution.Unavailable -> {
                                currentTile.state = Tile.STATE_UNAVAILABLE
                                currentTile.label = "Bandit 5G"
                                setTileSubtitle(currentTile, "No Active SIM")
                            }
                            is SimResolution.Resolved -> {
                                if (readMask > 0L) {
                                    val is5gOnly = TelephonyBitmasks.isNrOnly(readMask)
                                    val is4gOnly = TelephonyBitmasks.isLteOnly(readMask)
                                    val isNrLte = TelephonyBitmasks.isNrLteOnly(readMask)
                                    val isActive = when (prefs.toggleMode) {
                                        ToggleMode.NR_LTE_TO_PREVIOUS -> isNrLte
                                        ToggleMode.FORCE_4G_TO_PREVIOUS -> is4gOnly
                                        else -> is5gOnly
                                    }
                                    currentTile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                                    currentTile.label = when {
                                        is5gOnly -> "5G Locked"
                                        isNrLte -> "5G + 4G"
                                        is4gOnly -> "4G Locked"
                                        else -> "Bandit 5G"
                                    }
                                    val shortMode = when {
                                        is5gOnly -> "5G Only"
                                        isNrLte -> "5G + 4G"
                                        is4gOnly -> "4G Only"
                                        else -> "Normal"
                                    }
                                    setTileSubtitle(currentTile, "$shortMode • ${sim.label}")
                                } else {
                                    currentTile.state = Tile.STATE_INACTIVE
                                    currentTile.label = "Bandit 5G"
                                    val suffix = if (sessionStatus == SessionStatus.PENDING_UNCERTAIN) "Unverified" else sim.label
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
