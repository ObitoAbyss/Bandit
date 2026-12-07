package com.obitoabyss.bandit.ui

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.obitoabyss.bandit.BuildConfig
import com.obitoabyss.bandit.R
import com.obitoabyss.bandit.data.BanditPrefs
import com.obitoabyss.bandit.data.ToggleMode
import com.obitoabyss.bandit.telephony.ReadResult
import com.obitoabyss.bandit.telephony.ShizukuState
import com.obitoabyss.bandit.telephony.ShizukuTelephonyController
import com.obitoabyss.bandit.telephony.SimInfo
import com.obitoabyss.bandit.telephony.TelephonyBitmasks
import com.obitoabyss.bandit.tile.NetworkModeTileService
import com.obitoabyss.bandit.ui.theme.BanditTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

private data class RefreshSnapshot(
    val state: ShizukuState,
    val sims: List<SimInfo>,
    val simLabel: String,
    val read: ReadResult?
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BanditTheme {
                BanditScreen()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BanditScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs = remember { BanditPrefs(context) }

    var shizukuState by remember { mutableStateOf(ShizukuState.NOT_RUNNING) }
    var sims by remember { mutableStateOf<List<SimInfo>>(emptyList()) }
    var selectedSubId by remember { mutableIntStateOf(prefs.targetSubId) }
    var selectedMode by remember { mutableStateOf(prefs.toggleMode) }
    var currentMask by remember { mutableLongStateOf(-1L) }
    var activeSimLabel by remember { mutableStateOf("Active Data SIM") }
    var statusMessage by remember { mutableStateOf(prefs.lastStatusNote) }
    var busy by remember { mutableStateOf(false) }
    var showDeviceTips by remember { mutableStateOf(false) }

    fun refreshAll() {
        scope.launch {
            val snapshot = withContext(Dispatchers.IO) {
                val state = ShizukuTelephonyController.getShizukuState(context)
                val activeSims = ShizukuTelephonyController.getActiveSims(context)
                val (subId, label) = ShizukuTelephonyController.resolveTargetSubIdFromList(activeSims, prefs)
                val read = if (state == ShizukuState.READY) {
                    ShizukuTelephonyController.readCurrentNetworkMask(subId)
                } else {
                    null
                }
                runCatching {
                    TileService.requestListeningState(
                        context,
                        ComponentName(context, NetworkModeTileService::class.java)
                    )
                }
                RefreshSnapshot(state, activeSims, label, read)
            }

            shizukuState = snapshot.state
            sims = snapshot.sims
            activeSimLabel = snapshot.simLabel
            if (snapshot.read != null) {
                currentMask = if (snapshot.read.success) snapshot.read.mask else -1L
                if (!snapshot.read.success && !snapshot.read.error.isNullOrBlank()) {
                    statusMessage = "Read note: ${snapshot.read.error}"
                }
            } else {
                currentMask = -1L
            }
        }
    }

    val phonePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshAll() }

    DisposableEffect(lifecycleOwner) {
        val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> refreshAll() }
        val binderReceived = Shizuku.OnBinderReceivedListener { refreshAll() }
        val binderDead = Shizuku.OnBinderDeadListener { refreshAll() }
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshAll()
            }
        }
        Shizuku.addRequestPermissionResultListener(permListener)
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        onDispose {
            Shizuku.removeRequestPermissionResultListener(permListener)
            Shizuku.removeBinderReceivedListener(binderReceived)
            Shizuku.removeBinderDeadListener(binderDead)
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
        }
    }

    LaunchedEffect(Unit) {
        refreshAll()
    }

    val is5gOnly = TelephonyBitmasks.isNrOnly(currentMask)
    val hasPhonePermission = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.READ_PHONE_STATE
    ) == PackageManager.PERMISSION_GRANTED

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Bandit", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { refreshAll() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh status")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Hero Status & Primary Toggle Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (is5gOnly) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.ic_cell_tower),
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (currentMask > 0L) {
                                    TelephonyBitmasks.describeMask(currentMask)
                                } else {
                                    "Waiting for Shizuku"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Target: $activeSimLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (statusMessage.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = {
                            if (busy) return@Button
                            busy = true
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    ShizukuTelephonyController.toggleNetworkMode(context, prefs)
                                }
                                statusMessage = res.message
                                busy = false
                                refreshAll()
                            }
                        },
                        enabled = shizukuState == ShizukuState.READY && !busy,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = when {
                                busy -> "Switching..."
                                is5gOnly -> "Disable Force 5G (Restore)"
                                else -> "Enable Force 5G (NR Only)"
                            }
                        )
                    }
                }
            }

            // 2. Shizuku Status Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (shizukuState == ShizukuState.READY) {
                                Icons.Rounded.CheckCircle
                            } else {
                                Icons.Rounded.Warning
                            },
                            contentDescription = null,
                            tint = if (shizukuState == ShizukuState.READY) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Shizuku Service",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when (shizukuState) {
                                    ShizukuState.READY -> "Running & authorized"
                                    ShizukuState.NO_PERMISSION -> "Running — tap Grant to authorize Bandit"
                                    ShizukuState.NOT_RUNNING -> "Installed but stopped (start via Wireless Debugging)"
                                    ShizukuState.NOT_INSTALLED -> "Not installed — required for rootless switching"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (shizukuState != ShizukuState.READY) {
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                when (shizukuState) {
                                    ShizukuState.NO_PERMISSION -> ShizukuTelephonyController.requestShizukuPermission()
                                    ShizukuState.NOT_RUNNING,
                                    ShizukuState.NOT_INSTALLED -> ShizukuTelephonyController.openShizukuApp(context)
                                    ShizukuState.READY -> Unit
                                }
                            }
                        ) {
                            Text(
                                text = when (shizukuState) {
                                    ShizukuState.NO_PERMISSION -> "Grant"
                                    ShizukuState.NOT_RUNNING -> "Open"
                                    ShizukuState.NOT_INSTALLED -> "Get"
                                    ShizukuState.READY -> "OK"
                                }
                            )
                        }
                    }
                }
            }

            // 3. Toggle Mode Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Quick Settings Tile Behavior",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    ToggleMode.entries.forEach { mode ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedMode = mode
                                    prefs.toggleMode = mode
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selectedMode == mode,
                                onClick = {
                                    selectedMode = mode
                                    prefs.toggleMode = mode
                                }
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(mode.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(
                                    mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 4. Dual-SIM Target Selector Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sim_card),
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Target SIM",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (!hasPhonePermission) {
                            FilledTonalButton(
                                onClick = { phonePermLauncher.launch(Manifest.permission.READ_PHONE_STATE) }
                            ) {
                                Text("Show SIM Names")
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedSubId == BanditPrefs.TARGET_DEFAULT_DATA_SIM,
                            onClick = {
                                selectedSubId = BanditPrefs.TARGET_DEFAULT_DATA_SIM
                                prefs.targetSubId = BanditPrefs.TARGET_DEFAULT_DATA_SIM
                                refreshAll()
                            },
                            label = { Text("Auto (Data SIM)") }
                        )
                        sims.forEach { sim ->
                            FilterChip(
                                selected = selectedSubId == sim.subId,
                                onClick = {
                                    selectedSubId = sim.subId
                                    prefs.targetSubId = sim.subId
                                    refreshAll()
                                },
                                label = { Text(sim.shortLabel) }
                            )
                        }
                    }
                }
            }

            // 5. Quick Tools & Fallback Card
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Quick Tools",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        FilledTonalButton(
                            onClick = {
                                val sbm = context.getSystemService(StatusBarManager::class.java)
                                sbm?.requestAddTileService(
                                    ComponentName(context, NetworkModeTileService::class.java),
                                    context.getString(R.string.tile_label),
                                    Icon.createWithResource(context, R.drawable.ic_tile_5g),
                                    context.mainExecutor
                                ) { resultCode ->
                                    val msg = when (resultCode) {
                                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Bandit tile added!"
                                        StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Bandit tile is already in Quick Settings."
                                        else -> "Tile not added."
                                    }
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add_tile),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Add Quick Settings Tile")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        ShizukuTelephonyController.resetToAuto(context, prefs)
                                    }
                                    statusMessage = res.message
                                    refreshAll()
                                }
                            },
                            enabled = shizukuState == ShizukuState.READY,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_reset),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Reset Auto")
                        }

                        OutlinedButton(
                            onClick = {
                                val ok = ShizukuTelephonyController.openRadioInfoFallback(context)
                                if (!ok) {
                                    Toast.makeText(context, "Could not open RadioInfo", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_radio),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("RadioInfo")
                        }
                    }
                }
            }

            // 6. Universal / HyperOS Setup Tips Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDeviceTips = !showDeviceTips }
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Info, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (showDeviceTips) "Device Setup Tips (Tap to hide)" else "Device Setup Tips (Poco / HyperOS / Universal)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (showDeviceTips) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "• Poco / Xiaomi (HyperOS): In Developer Options, enable Wireless Debugging AND 'USB debugging (Security settings)'. Set Battery Saver to 'No restrictions' and turn on Autostart for Shizuku and Bandit.\n" +
                                "• After a reboot: Restart Shizuku once via Wireless Debugging (no re-pairing needed).\n" +
                                "• 5G SA vs NSA: On 5G SA networks (e.g., Jio), NR Only keeps data + VoNR calls active. On 5G NSA networks (e.g., Airtel), NR Only can drop signal/calls—toggle Bandit OFF to restore your default bands immediately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}
