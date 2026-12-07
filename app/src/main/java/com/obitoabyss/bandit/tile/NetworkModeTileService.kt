package com.obitoabyss.bandit.tile

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.obitoabyss.bandit.data.BanditPrefs
import com.obitoabyss.bandit.telephony.ShizukuState
import com.obitoabyss.bandit.telephony.ShizukuTelephonyController
import com.obitoabyss.bandit.telephony.TelephonyBitmasks
import com.obitoabyss.bandit.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NetworkModeTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var activeJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onStopListening() {
        // Cancel any pending work immediately when user closes Quick Settings (zero battery linger)
        activeJob?.cancel()
        activeJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val state = ShizukuTelephonyController.getShizukuState(this)
        if (state != ShizukuState.READY) {
            if (state == ShizukuState.NOT_RUNNING) {
                ShizukuTelephonyController.openShizukuApp(this)
            } else {
                launchMainActivity()
            }
            return
        }

        val prefs = BanditPrefs(this)
        activeJob?.cancel()
        activeJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                ShizukuTelephonyController.toggleNetworkMode(this@NetworkModeTileService, prefs, source = "QS Tile")
            }
            if (!result.success) {
                Toast.makeText(this@NetworkModeTileService, result.message, Toast.LENGTH_SHORT).show()
            }
            refreshTile()
        }
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val prefs = BanditPrefs(this)

        activeJob?.cancel()
        activeJob = scope.launch {
            val (state, subLabel, readMask) = withContext(Dispatchers.IO) {
                val st = ShizukuTelephonyController.getShizukuState(this@NetworkModeTileService)
                if (st != ShizukuState.READY) {
                    Triple(st, "", -1L)
                } else {
                    val (subId, label) = ShizukuTelephonyController.resolveTargetSubId(
                        this@NetworkModeTileService,
                        prefs
                    )
                    val read = ShizukuTelephonyController.readCurrentNetworkMask(subId)
                    Triple(st, label, if (read.success) read.mask else -1L)
                }
            }

            when (state) {
                ShizukuState.NOT_INSTALLED -> {
                    tile.state = Tile.STATE_UNAVAILABLE
                    tile.label = "Bandit 5G"
                    setTileSubtitle(tile, "Install Shizuku")
                }
                ShizukuState.NOT_RUNNING -> {
                    tile.state = Tile.STATE_INACTIVE
                    tile.label = "Bandit 5G"
                    setTileSubtitle(tile, "Start Shizuku")
                }
                ShizukuState.NO_PERMISSION -> {
                    tile.state = Tile.STATE_INACTIVE
                    tile.label = "Bandit 5G"
                    setTileSubtitle(tile, "Grant Access")
                }
                ShizukuState.READY -> {
                    if (readMask > 0L) {
                        val is5gOnly = TelephonyBitmasks.isNrOnly(readMask)
                        val is4gOnly = TelephonyBitmasks.isLteOnly(readMask)
                        val isNrLte = TelephonyBitmasks.isNrLteOnly(readMask)
                        val mode = prefs.toggleMode
                        val isActive = when (mode) {
                            com.obitoabyss.bandit.data.ToggleMode.NR_LTE_TO_PREVIOUS -> isNrLte
                            com.obitoabyss.bandit.data.ToggleMode.FORCE_4G_TO_PREVIOUS -> is4gOnly
                            else -> is5gOnly
                        }
                        tile.state = if (isActive) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                        tile.label = when {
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
                        setTileSubtitle(tile, "$shortMode • $subLabel")
                    } else {
                        tile.state = Tile.STATE_INACTIVE
                        tile.label = "Bandit 5G"
                        setTileSubtitle(tile, subLabel)
                    }
                }
            }
            tile.updateTile()
        }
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
        scope.cancel()
        super.onDestroy()
    }
}
