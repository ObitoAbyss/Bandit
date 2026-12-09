package com.obitoabyss.bandit.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.obitoabyss.bandit.R
import com.obitoabyss.bandit.data.AppThemeMode
import com.obitoabyss.bandit.data.BanditPrefs
import com.obitoabyss.bandit.data.BanditSessionState
import com.obitoabyss.bandit.logging.BanditLogger
import com.obitoabyss.bandit.telephony.ShizukuState
import com.obitoabyss.bandit.telephony.ShizukuTelephonyController
import com.obitoabyss.bandit.telephony.SimInfo
import com.obitoabyss.bandit.telephony.SimResolution
import com.obitoabyss.bandit.telephony.SwitchOutcome
import com.obitoabyss.bandit.tile.NetworkModeTileService
import com.obitoabyss.bandit.ui.theme.BanditTheme
import com.obitoabyss.bandit.updater.GitHubUpdater
import com.obitoabyss.bandit.updater.ReleaseInfo
import com.obitoabyss.bandit.updater.UpdateCheckResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
    val simResolution: SimResolution,
    val hasPhonePerm: Boolean,
    val readMask: Long,
    val sessionState: BanditSessionState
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
    var simResolution by remember { mutableStateOf<SimResolution>(SimResolution.Unavailable("Checking SIM...")) }
    var hasPhonePerm by remember { mutableStateOf(false) }
    var selectedSubId by remember { mutableIntStateOf(prefs.targetSubId) }
    var selectedMode by remember { mutableStateOf(prefs.toggleMode) }
    var customCycleSteps by remember { mutableStateOf(prefs.customCycleSteps) }
    var showCustomCycleEditor by remember { mutableStateOf(false) }
    var currentMask by remember { mutableLongStateOf(-1L) }
    var sessionState by remember { mutableStateOf(BanditSessionState()) }
    var statusNotice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    var activeIcon by remember { mutableStateOf(AppIconManager.getActiveIcon(context)) }
    var devAvatar by remember { mutableStateOf<ImageBitmap?>(null) }
    var checkOnLaunch by remember { mutableStateOf(prefs.checkUpdateOnLaunch) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    val logEntries by BanditLogger.entries.collectAsState()

    val requestTileRefresh = remember(context) {
        {
            runCatching {
                TileService.requestListeningState(
                    context,
                    ComponentName(context, NetworkModeTileService::class.java)
                )
            }
            Unit
        }
    }

    // Coalesced refresh: prevents redundant concurrent IPC calls from ON_RESUME + binder callbacks
    var refreshJob by remember { mutableStateOf<Job?>(null) }
    val refreshAll = remember(context, prefs) {
        {
            if (refreshJob?.isActive != true) {
                refreshJob = scope.launch {
                    val snapshot = withContext(Dispatchers.IO) {
                        val state = ShizukuTelephonyController.awaitShizukuReady(context, timeoutMs = 600L)
                        val phonePerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.READ_PHONE_STATE
                        ) == PackageManager.PERMISSION_GRANTED
                        val activeSims = ShizukuTelephonyController.getActiveSims(context)
                        val simRes = ShizukuTelephonyController.resolveTargetSimFromList(activeSims, prefs)

                        var mask = -1L
                        var sess = BanditSessionState()
                        if (state == ShizukuState.READY && simRes is SimResolution.Resolved) {
                            val (read, session) = ShizukuTelephonyController.engine(context).readAndReconcile(simRes.subId)
                            mask = if (read.success) read.mask else -1L
                            sess = session
                        }
                        requestTileRefresh()
                        RefreshSnapshot(state, activeSims, simRes, phonePerm, mask, sess)
                    }
                    shizukuState = snapshot.state
                    sims = snapshot.sims
                    simResolution = snapshot.simResolution
                    hasPhonePerm = snapshot.hasPhonePerm
                    currentMask = snapshot.readMask
                    sessionState = snapshot.sessionState
                }
            }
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

    // One-time startup tasks (avatar + optional launch update check); ON_RESUME handles initial refresh
    LaunchedEffect(Unit) {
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
            BanditTab.CONTROL -> ControlScreen(
                contentPadding = innerPadding,
                shizukuState = shizukuState,
                simResolution = simResolution,
                currentMask = currentMask,
                sessionState = sessionState,
                statusNotice = statusNotice,
                sims = sims,
                hasPhonePerm = hasPhonePerm,
                selectedSubId = selectedSubId,
                selectedMode = selectedMode,
                customCycleSteps = customCycleSteps,
                busy = busy,
                onToggle = {
                    if (busy) return@ControlScreen
                    busy = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            ShizukuTelephonyController.toggleForActiveSim(context, prefs, source = "App")
                        }
                        busy = false
                        statusNotice = when (res.outcome) {
                            SwitchOutcome.VERIFIED_SUCCESS -> null
                            SwitchOutcome.ACCEPTED_UNVERIFIED,
                            SwitchOutcome.MISMATCH,
                            SwitchOutcome.FAILED,
                            SwitchOutcome.NO_SIM -> res.message
                        }
                        if (res.outcome != SwitchOutcome.VERIFIED_SUCCESS) {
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
                    statusNotice = null
                    refreshAll()
                },
                onRequestPhonePermission = {
                    phonePermLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                },
                onSelectMode = { mode ->
                    selectedMode = mode
                    prefs.toggleMode = mode
                    requestTileRefresh()
                },
                onEditCustomCycle = {
                    showCustomCycleEditor = true
                },
                onResetNormal = {
                    if (busy) return@ControlScreen
                    busy = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            ShizukuTelephonyController.resetAutoForActiveSim(context, prefs)
                        }
                        busy = false
                        statusNotice = if (res.outcome == SwitchOutcome.VERIFIED_SUCCESS) null else res.message
                        Toast.makeText(
                            context,
                            if (res.outcome == SwitchOutcome.VERIFIED_SUCCESS) "Restored normal network" else res.message,
                            Toast.LENGTH_SHORT
                        ).show()
                        refreshAll()
                    }
                }
            )

            BanditTab.LOGS -> LogsScreen(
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

            BanditTab.ABOUT -> AboutScreen(
                contentPadding = innerPadding,
                activeIcon = activeIcon,
                themeMode = themeMode,
                devAvatar = devAvatar,
                checkOnLaunch = checkOnLaunch,
                checkingUpdate = checkingUpdate,
                onSelectIcon = { chosen ->
                    if (chosen != activeIcon && AppIconManager.setActiveIcon(context, chosen)) {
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

    if (showCustomCycleEditor) {
        CustomCycleEditorSheet(
            initialSteps = customCycleSteps,
            onDismiss = { showCustomCycleEditor = false },
            onSave = { updated ->
                customCycleSteps = updated
                prefs.customCycleSteps = updated
                showCustomCycleEditor = false
                requestTileRefresh()
                Toast.makeText(context, "Saved ${updated.size}-step custom cycle", Toast.LENGTH_SHORT).show()
            }
        )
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        MarkdownChangelog(
                            markdown = release.changelog,
                            onOpenUrl = { url ->
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                }
                            }
                        )
                    }
                }

                if (downloadingUpdate) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Downloading & verifying APK... ${(downloadProgress * 100).toInt()}%",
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
                            if (release.apkUrl == null) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
                                }
                                availableRelease = null
                            } else {
                                downloadingUpdate = true
                                downloadProgress = 0f
                                scope.launch {
                                    val res = withContext(Dispatchers.IO) {
                                        GitHubUpdater.downloadAndInstallApk(context, release) { p ->
                                            downloadProgress = p
                                        }
                                    }
                                    downloadingUpdate = false
                                    if (res.isFailure) {
                                        val err = res.exceptionOrNull()?.message ?: "Download verification failed"
                                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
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
