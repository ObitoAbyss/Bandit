package com.obitoabyss.bandit.ui

import android.Manifest
import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.obitoabyss.bandit.BuildConfig
import com.obitoabyss.bandit.R
import com.obitoabyss.bandit.data.AppThemeMode
import com.obitoabyss.bandit.data.BanditPrefs
import com.obitoabyss.bandit.data.ToggleMode
import com.obitoabyss.bandit.logging.BanditLogger
import com.obitoabyss.bandit.logging.LogEntry
import com.obitoabyss.bandit.telephony.ReadResult
import com.obitoabyss.bandit.telephony.ShizukuState
import com.obitoabyss.bandit.telephony.ShizukuTelephonyController
import com.obitoabyss.bandit.telephony.SimInfo
import com.obitoabyss.bandit.telephony.TelephonyBitmasks
import com.obitoabyss.bandit.tile.NetworkModeTileService
import com.obitoabyss.bandit.ui.theme.BanditTheme
import com.obitoabyss.bandit.updater.GitHubUpdater
import com.obitoabyss.bandit.updater.ReleaseInfo
import com.obitoabyss.bandit.updater.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

private enum class BanditTab(val label: String) {
    CONTROL("Control"),
    LOGS("Logs"),
    ABOUT("About")
}

@Immutable
private data class RefreshSnapshot(
    val state: ShizukuState,
    val sims: List<SimInfo>,
    val simLabel: String,
    val hasPhonePerm: Boolean,
    val read: ReadResult?
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs = remember { BanditPrefs(this) }
            var themeMode by remember { mutableStateOf(prefs.themeMode) }

            BanditTheme(themeMode = themeMode) {
                BanditRootScreen(
                    prefs = prefs,
                    themeMode = themeMode,
                    onChangeTheme = { chosen ->
                        themeMode = chosen
                        prefs.themeMode = chosen
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BanditRootScreen(
    prefs: BanditPrefs,
    themeMode: AppThemeMode,
    onChangeTheme: (AppThemeMode) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var currentTab by remember { mutableStateOf(BanditTab.CONTROL) }
    var shizukuState by remember { mutableStateOf(ShizukuState.NOT_RUNNING) }
    var sims by remember { mutableStateOf<List<SimInfo>>(emptyList()) }
    var hasPhonePerm by remember { mutableStateOf(false) }
    var selectedSubId by remember { mutableIntStateOf(prefs.targetSubId) }
    var selectedMode by remember { mutableStateOf(prefs.toggleMode) }
    var currentMask by remember { mutableLongStateOf(-1L) }
    var activeSimLabel by remember { mutableStateOf("Active Data SIM") }
    var busy by remember { mutableStateOf(false) }

    var activeIcon by remember { mutableStateOf(AppIconManager.getActiveIcon(context)) }
    var devAvatar by remember { mutableStateOf<ImageBitmap?>(null) }
    var checkOnLaunch by remember { mutableStateOf(prefs.checkUpdateOnLaunch) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    val logEntries by BanditLogger.entries.collectAsState()

    val refreshAll = remember(context, prefs) {
        {
            scope.launch {
                val snapshot = withContext(Dispatchers.IO) {
                    val state = ShizukuTelephonyController.getShizukuState(context)
                    val phonePerm = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.READ_PHONE_STATE
                    ) == PackageManager.PERMISSION_GRANTED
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
                    RefreshSnapshot(state, activeSims, label, phonePerm, read)
                }
                shizukuState = snapshot.state
                sims = snapshot.sims
                hasPhonePerm = snapshot.hasPhonePerm
                activeSimLabel = snapshot.simLabel
                currentMask = if (snapshot.read?.success == true) snapshot.read.mask else -1L
            }
            Unit
        }
    }

    val runUpdateCheck = remember(context) {
        { manual: Boolean ->
            if (!checkingUpdate) {
                checkingUpdate = true
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        GitHubUpdater.checkForUpdates()
                    }
                    checkingUpdate = false
                    when (result) {
                        is UpdateCheckResult.UpdateAvailable -> availableRelease = result.release
                        is UpdateCheckResult.UpToDate -> if (manual) {
                            Toast.makeText(context, "Bandit is up to date", Toast.LENGTH_SHORT).show()
                        }
                        is UpdateCheckResult.Error -> if (manual) {
                            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    val phonePermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshAll() }

    DisposableEffect(lifecycleOwner) {
        val permListener = Shizuku.OnRequestPermissionResultListener { _, _ -> refreshAll() }
        val binderReceived = Shizuku.OnBinderReceivedListener {
            BanditLogger.log("SHIZUKU", "Binder connected")
            refreshAll()
        }
        val binderDead = Shizuku.OnBinderDeadListener {
            BanditLogger.log("SHIZUKU", "Binder disconnected", isError = true)
            refreshAll()
        }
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
        launch(Dispatchers.IO) {
            val bmp = GitHubUpdater.loadDeveloperAvatar(context)?.asImageBitmap()
            if (bmp != null) {
                withContext(Dispatchers.Main) { devAvatar = bmp }
            }
        }
        if (checkOnLaunch) {
            runUpdateCheck(false)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BanditIconPreview(icon = activeIcon, sizeDp = 28)
                        Spacer(Modifier.width(10.dp))
                        Text("Bandit", fontWeight = FontWeight.Bold)
                    }
                },
                actions = {
                    if (currentTab == BanditTab.CONTROL) {
                        IconButton(onClick = refreshAll) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == BanditTab.CONTROL,
                    onClick = { currentTab = BanditTab.CONTROL },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_cell_tower),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = { Text(BanditTab.CONTROL.label) }
                )
                NavigationBarItem(
                    selected = currentTab == BanditTab.LOGS,
                    onClick = { currentTab = BanditTab.LOGS },
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_logs),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = { Text(BanditTab.LOGS.label) }
                )
                NavigationBarItem(
                    selected = currentTab == BanditTab.ABOUT,
                    onClick = { currentTab = BanditTab.ABOUT },
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    },
                    label = { Text(BanditTab.ABOUT.label) }
                )
            }
        }
    ) { innerPadding ->
        when (currentTab) {
            BanditTab.CONTROL -> ControlTab(
                contentPadding = innerPadding,
                shizukuState = shizukuState,
                currentMask = currentMask,
                activeSimLabel = activeSimLabel,
                sims = sims,
                hasPhonePerm = hasPhonePerm,
                selectedSubId = selectedSubId,
                selectedMode = selectedMode,
                busy = busy,
                onToggle = {
                    if (busy) return@ControlTab
                    busy = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            ShizukuTelephonyController.toggleNetworkMode(context, prefs, source = "App")
                        }
                        busy = false
                        if (!res.success) {
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                        }
                        refreshAll()
                    }
                },
                onShizukuAction = {
                    when (shizukuState) {
                        ShizukuState.NO_PERMISSION -> ShizukuTelephonyController.requestShizukuPermission()
                        ShizukuState.NOT_RUNNING,
                        ShizukuState.NOT_INSTALLED -> ShizukuTelephonyController.openShizukuApp(context)
                        ShizukuState.READY -> Unit
                    }
                },
                onSelectSim = { subId ->
                    selectedSubId = subId
                    prefs.targetSubId = subId
                    refreshAll()
                },
                onRequestPhonePermission = {
                    phonePermLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                },
                onSelectMode = { mode ->
                    selectedMode = mode
                    prefs.toggleMode = mode
                },
                onResetNormal = {
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            ShizukuTelephonyController.resetToAuto(context, prefs)
                        }
                        Toast.makeText(
                            context,
                            if (res.success) "Restored normal network" else res.message,
                            Toast.LENGTH_SHORT
                        ).show()
                        refreshAll()
                    }
                }
            )

            BanditTab.LOGS -> LogsTab(
                contentPadding = innerPadding,
                entries = logEntries,
                onCopyLogs = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(ClipData.newPlainText("Bandit Logs", BanditLogger.exportAsText()))
                    Toast.makeText(context, "Copied logs", Toast.LENGTH_SHORT).show()
                },
                onClearLogs = {
                    BanditLogger.clear()
                    Toast.makeText(context, "Logs cleared", Toast.LENGTH_SHORT).show()
                },
                onOpenRadioInfo = {
                    val ok = ShizukuTelephonyController.openRadioInfoFallback(context)
                    if (!ok) {
                        Toast.makeText(context, "Could not open RadioInfo", Toast.LENGTH_SHORT).show()
                    }
                }
            )

            BanditTab.ABOUT -> AboutTab(
                contentPadding = innerPadding,
                activeIcon = activeIcon,
                themeMode = themeMode,
                devAvatar = devAvatar,
                checkOnLaunch = checkOnLaunch,
                checkingUpdate = checkingUpdate,
                onSelectIcon = { chosen ->
                    if (chosen != activeIcon) {
                        AppIconManager.setActiveIcon(context, chosen)
                        activeIcon = chosen
                        Toast.makeText(
                            context,
                            "Icon changed to ${chosen.label}. Launcher updates in a moment.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onChangeTheme = onChangeTheme,
                onToggleCheckOnLaunch = { enabled ->
                    checkOnLaunch = enabled
                    prefs.checkUpdateOnLaunch = enabled
                },
                onManualCheckUpdate = { runUpdateCheck(true) },
                onOpenUrl = { url ->
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    }
                }
            )
        }
    }

    val release = availableRelease
    if (release != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { if (!downloadingUpdate) availableRelease = null },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Update Available",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = release.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = GitHubUpdater.formatBytes(release.apkSizeBytes),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = release.changelog,
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (downloadingUpdate) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Downloading APK... ${(downloadProgress * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium
                        )
                        LinearProgressIndicator(
                            progress = { downloadProgress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { availableRelease = null },
                        enabled = !downloadingUpdate,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Later")
                    }
                    Button(
                        onClick = {
                            val apkUrl = release.apkUrl
                            if (apkUrl == null) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                                }
                                availableRelease = null
                            } else {
                                downloadingUpdate = true
                                downloadProgress = 0f
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        GitHubUpdater.downloadAndInstallApk(context, apkUrl) { p ->
                                            downloadProgress = p
                                        }
                                    }
                                    downloadingUpdate = false
                                    if (res.isFailure) {
                                        Toast.makeText(
                                            context,
                                            "Download failed — opening GitHub Release",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                                        }
                                    }
                                    availableRelease = null
                                }
                            }
                        },
                        enabled = !downloadingUpdate,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_download),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (release.apkUrl != null) "Install" else "View")
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun BanditIconPreview(icon: BanditIcon, sizeDp: Int) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape((sizeDp * 0.28f).dp))
    ) {
        Image(
            painter = painterResource(icon.bgDrawable),
            contentDescription = null,
            modifier = Modifier.fillMaxSize()
        )
        Image(
            painter = painterResource(icon.fgDrawable),
            contentDescription = icon.label,
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun ControlTab(
    contentPadding: PaddingValues,
    shizukuState: ShizukuState,
    currentMask: Long,
    activeSimLabel: String,
    sims: List<SimInfo>,
    hasPhonePerm: Boolean,
    selectedSubId: Int,
    selectedMode: ToggleMode,
    busy: Boolean,
    onToggle: () -> Unit,
    onShizukuAction: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onRequestPhonePermission: () -> Unit,
    onSelectMode: (ToggleMode) -> Unit,
    onResetNormal: () -> Unit
) {
    val context = LocalContext.current
    val is5gOnly = TelephonyBitmasks.isNrOnly(currentMask)
    val is4gOnly = TelephonyBitmasks.isLteOnly(currentMask)
    val isNrLte = TelephonyBitmasks.isNrLteOnly(currentMask)

    val isLockedForCurrentMode = when (selectedMode) {
        ToggleMode.NR_LTE_TO_PREVIOUS -> isNrLte
        ToggleMode.FORCE_4G_TO_PREVIOUS -> is4gOnly
        else -> is5gOnly
    }

    val friendlyTitle = when {
        shizukuState != ShizukuState.READY -> "Start Shizuku to Begin"
        is5gOnly -> "5G Locked"
        isNrLte -> "5G + 4G Only"
        is4gOnly -> "4G Only"
        currentMask > 0L -> "Normal Network"
        else -> "Ready"
    }

    val friendlySubtitle = when {
        shizukuState != ShizukuState.READY -> "Bandit uses Shizuku to switch 5G without root"
        is5gOnly -> "Forced 5G Only on $activeSimLabel"
        isNrLte -> "2G & 3G blocked on $activeSimLabel"
        is4gOnly -> "Forced 4G Only on $activeSimLabel"
        else -> "Using $activeSimLabel"
    }

    val primaryButtonText = when {
        busy -> "Switching..."
        selectedMode == ToggleMode.FORCE_5G_TO_4G_ONLY -> if (is5gOnly) "Switch to 4G Only" else "Switch to Force 5G"
        selectedMode == ToggleMode.NR_LTE_TO_PREVIOUS -> if (isNrLte) "Restore Normal Network" else "Turn On 5G + 4G Only"
        selectedMode == ToggleMode.FORCE_4G_TO_PREVIOUS -> if (is4gOnly) "Restore Normal Network" else "Turn On 4G Only"
        selectedMode == ToggleMode.CYCLE_THREE_WAY -> when {
            is5gOnly -> "Next: Normal Network"
            is4gOnly -> "Next: Force 5G"
            else -> "Next: 4G Only"
        }
        else -> if (is5gOnly) "Restore Normal Network" else "Turn On Force 5G"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 10.dp,
            bottom = contentPadding.calculateBottomPadding() + 18.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "hero") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isLockedForCurrentMode || is5gOnly) {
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
                            modifier = Modifier.size(30.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = friendlyTitle,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = friendlySubtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = onToggle,
                        enabled = shizukuState == ShizukuState.READY && !busy,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = primaryButtonText,
                            modifier = Modifier.padding(vertical = 4.dp),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        item(key = "shizuku") {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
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
                                text = if (shizukuState == ShizukuState.READY) "Shizuku Ready" else "Shizuku Needed",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = when (shizukuState) {
                                    ShizukuState.READY -> "Connected and authorized"
                                    ShizukuState.NO_PERMISSION -> "Tap Grant to allow Bandit"
                                    ShizukuState.NOT_RUNNING -> "Open Shizuku and tap Start"
                                    ShizukuState.NOT_INSTALLED -> "Install Shizuku to use rootless 5G lock"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (shizukuState != ShizukuState.READY) {
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(onClick = onShizukuAction) {
                            Text(
                                text = when (shizukuState) {
                                    ShizukuState.NO_PERMISSION -> "Grant"
                                    ShizukuState.NOT_RUNNING -> "Start"
                                    ShizukuState.NOT_INSTALLED -> "Get"
                                    ShizukuState.READY -> "OK"
                                }
                            )
                        }
                    }
                }
            }
        }

        item(key = "sim") {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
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
                                text = "SIM Card",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (!hasPhonePerm) {
                            FilledTonalButton(onClick = onRequestPhonePermission) {
                                Text("Show Names")
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item(key = "sim_auto") {
                            FilterChip(
                                selected = selectedSubId == BanditPrefs.TARGET_DEFAULT_DATA_SIM,
                                onClick = { onSelectSim(BanditPrefs.TARGET_DEFAULT_DATA_SIM) },
                                label = { Text("Auto (Data SIM)") }
                            )
                        }
                        items(items = sims, key = { it.subId }) { sim ->
                            FilterChip(
                                selected = selectedSubId == sim.subId,
                                onClick = { onSelectSim(sim.subId) },
                                label = { Text(sim.shortLabel) }
                            )
                        }
                    }
                }
            }
        }

        item(key = "mode_header") {
            Text(
                text = "Quick Settings Tile Mode",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }

        items(items = ToggleMode.entries, key = { it.id }) { mode ->
            val selected = selectedMode == mode
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onSelectMode(mode) },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = selected,
                        onClick = { onSelectMode(mode) }
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = mode.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = mode.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    FilledTonalButton(
                        onClick = {
                            val sbm = context.getSystemService(StatusBarManager::class.java)
                            sbm?.requestAddTileService(
                                ComponentName(context, NetworkModeTileService::class.java),
                                context.getString(R.string.tile_label),
                                Icon.createWithResource(context, R.drawable.ic_tile_5g),
                                context.mainExecutor
                            ) { code ->
                                val msg = when (code) {
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Added to Quick Settings!"
                                    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "Already in Quick Settings"
                                    else -> "Not added"
                                }
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add_tile),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Add QS Tile")
                    }
                }

                OutlinedButton(
                    onClick = onResetNormal,
                    enabled = shizukuState == ShizukuState.READY,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_reset),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Reset Normal")
                }
            }
        }
    }
}

@Composable
private fun LogsTab(
    contentPadding: PaddingValues,
    entries: List<LogEntry>,
    onCopyLogs: () -> Unit,
    onClearLogs: () -> Unit,
    onOpenRadioInfo: () -> Unit
) {
    var filter by remember { mutableStateOf("ALL") }
    val filtered = remember(entries, filter) {
        when (filter) {
            "ERRORS" -> entries.filter { it.isError }
            "ALL" -> entries
            else -> entries.filter { it.tag == filter }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 10.dp,
            bottom = contentPadding.calculateBottomPadding() + 18.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "log_controls") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(
                        items = listOf("ALL" to "All", "TELEPHONY" to "Telephony", "SHIZUKU" to "Shizuku", "ERRORS" to "Errors"),
                        key = { it.first }
                    ) { (id, label) ->
                        FilterChip(
                            selected = filter == id,
                            onClick = { filter = id },
                            label = { Text(label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(onClick = onCopyLogs, modifier = Modifier.weight(1f)) {
                        Text("Copy")
                    }
                    OutlinedButton(onClick = onClearLogs, modifier = Modifier.weight(1f)) {
                        Text("Clear")
                    }
                    OutlinedButton(onClick = onOpenRadioInfo, modifier = Modifier.weight(1f)) {
                        Text("RadioInfo")
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "empty_logs") {
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Text(
                        text = "No log entries yet. Toggle 5G or pull down the Quick Settings tile to record diagnostics.",
                        modifier = Modifier.padding(20.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(items = filtered, key = { it.id }) { entry ->
                Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = entry.time,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "[${entry.tag}]",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = if (entry.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = entry.message,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutTab(
    contentPadding: PaddingValues,
    activeIcon: BanditIcon,
    themeMode: AppThemeMode,
    devAvatar: ImageBitmap?,
    checkOnLaunch: Boolean,
    checkingUpdate: Boolean,
    onSelectIcon: (BanditIcon) -> Unit,
    onChangeTheme: (AppThemeMode) -> Unit,
    onToggleCheckOnLaunch: (Boolean) -> Unit,
    onManualCheckUpdate: () -> Unit,
    onOpenUrl: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 10.dp,
            bottom = contentPadding.calculateBottomPadding() + 18.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "app_header") {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    BanditIconPreview(icon = activeIcon, sizeDp = 64)
                    Spacer(Modifier.height(10.dp))
                    Text("Bandit", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        text = "1-Tap 5G Quick Settings Toggle",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "v${BuildConfig.VERSION_NAME}",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "GPL-3.0",
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        item(key = "appearance") {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Theme",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(items = AppThemeMode.entries, key = { it.id }) { mode ->
                            FilterChip(
                                selected = themeMode == mode,
                                onClick = { onChangeTheme(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }
        }

        item(key = "icon_switcher") {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "App Icon",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        BanditIcon.entries.forEach { icon ->
                            val selected = icon == activeIcon
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(16.dp))
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(16.dp)
                                    )
                                    .clickable { onSelectIcon(icon) }
                                    .padding(vertical = 12.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                BanditIconPreview(icon = icon, sizeDp = 44)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = icon.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "updater") {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Updates",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Checks GitHub Releases directly",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = onManualCheckUpdate,
                            enabled = !checkingUpdate
                        ) {
                            Text(if (checkingUpdate) "Checking..." else "Check Now")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Check when opening app",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = checkOnLaunch,
                            onCheckedChange = onToggleCheckOnLaunch
                        )
                    }
                }
            }
        }

        item(key = "developer") {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Developer",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (devAvatar != null) {
                            Image(
                                bitmap = devAvatar,
                                contentDescription = "obito.abyss",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "OA",
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "obito.abyss",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Creator & Maintainer • Open Source",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onOpenUrl(GitHubUpdater.REPO_URL) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("GitHub Repo")
                        }
                        OutlinedButton(
                            onClick = { onOpenUrl(GitHubUpdater.ISSUES_URL) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Report Issue")
                        }
                    }
                }
            }
        }

        item(key = "credits") {
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Open-Source Credits",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "• Shizuku API by RikkaApps (MIT)\n• AndroidHiddenApiBypass by LSPosed (Apache 2.0)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
