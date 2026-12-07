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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NetworkModeTileService : TileService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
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
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                ShizukuTelephonyController.toggleNetworkMode(this@NetworkModeTileService, prefs)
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

        scope.launch {
            val state = ShizukuTelephonyController.getShizukuState(this@NetworkModeTileService)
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
                    setTileSubtitle(tile, "Grant Shizuku")
                }
                ShizukuState.READY -> {
                    val (subId, simLabel) = ShizukuTelephonyController.resolveTargetSubId(
                        this@NetworkModeTileService,
                        prefs
                    )
                    val read = withContext(Dispatchers.IO) {
                        ShizukuTelephonyController.readCurrentNetworkMask(subId)
                    }
                    if (read.success) {
                        val is5gOnly = TelephonyBitmasks.isNrOnly(read.mask)
                        tile.state = if (is5gOnly) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
                        tile.label = if (is5gOnly) "5G Only" else "Bandit 5G"
                        val shortMode = when {
                            is5gOnly -> "NR Locked"
                            TelephonyBitmasks.isLteOnly(read.mask) -> "4G Only"
                            else -> "Default"
                        }
                        setTileSubtitle(tile, "$shortMode • $simLabel")
                    } else {
                        tile.state = Tile.STATE_INACTIVE
                        tile.label = "Bandit 5G"
                        setTileSubtitle(tile, simLabel)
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
