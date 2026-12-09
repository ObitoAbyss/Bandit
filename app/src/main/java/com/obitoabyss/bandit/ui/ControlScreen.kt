package com.obitoabyss.bandit.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.obitoabyss.bandit.R
import com.obitoabyss.bandit.data.BanditPrefs
import com.obitoabyss.bandit.data.BanditSessionState
import com.obitoabyss.bandit.data.CustomCycleStep
import com.obitoabyss.bandit.data.SessionStatus
import com.obitoabyss.bandit.data.ToggleMode
import com.obitoabyss.bandit.telephony.NetworkTransitionEngine
import com.obitoabyss.bandit.telephony.ShizukuState
import com.obitoabyss.bandit.telephony.SimInfo
import com.obitoabyss.bandit.telephony.SimResolution
import com.obitoabyss.bandit.telephony.TelephonyBitmasks
import com.obitoabyss.bandit.tile.NetworkModeTileService

@Composable
fun ControlScreen(
    contentPadding: PaddingValues,
    shizukuState: ShizukuState,
    simResolution: SimResolution,
    currentMask: Long,
    sessionState: BanditSessionState,
    statusNotice: String?,
    sims: List<SimInfo>,
    hasPhonePerm: Boolean,
    selectedSubId: Int,
    selectedMode: ToggleMode,
    customCycleSteps: List<CustomCycleStep>,
    busy: Boolean,
    onToggle: () -> Unit,
    onShizukuAction: () -> Unit,
    onSelectSim: (Int) -> Unit,
    onRequestPhonePermission: () -> Unit,
    onSelectMode: (ToggleMode) -> Unit,
    onEditCustomCycle: () -> Unit,
    onResetNormal: () -> Unit
) {
    val context = LocalContext.current
    val hasValidSim = simResolution is SimResolution.Resolved
    val simLabel = (simResolution as? SimResolution.Resolved)?.label ?: "No Active SIM"
    val simUnavailableReason = (simResolution as? SimResolution.Unavailable)?.reason
    val sessionStatus = sessionState.status

    val is5gOnly = TelephonyBitmasks.isNrOnly(currentMask)
    val is4gOnly = TelephonyBitmasks.isLteOnly(currentMask)
    val isNrLte = TelephonyBitmasks.isNrLteOnly(currentMask)
    val is3gOnly = TelephonyBitmasks.isWcdmaOnly(currentMask)
    val is2gOnly = TelephonyBitmasks.isGsmOnly(currentMask)
    val shortMaskLabel = TelephonyBitmasks.shortLabelForMask(currentMask)
    val isNormalAuto = currentMask > 0L && shortMaskLabel == "Normal"

    val isLockedForCurrentMode = when (selectedMode) {
        ToggleMode.NR_LTE_TO_PREVIOUS -> isNrLte
        ToggleMode.FORCE_4G_TO_PREVIOUS -> is4gOnly
        ToggleMode.CYCLE_THREE_WAY -> is5gOnly || is4gOnly
        ToggleMode.CUSTOM_CYCLE -> currentMask > 0L && !isNormalAuto
        else -> is5gOnly
    }

    val friendlyTitle = when {
        shizukuState != ShizukuState.READY -> "Start Shizuku to Begin"
        !hasValidSim -> "No Active SIM"
        is5gOnly -> "5G Locked"
        isNrLte -> "5G + 4G Only"
        is4gOnly -> "4G Only"
        is3gOnly -> "3G Only"
        is2gOnly -> "2G Only"
        isNormalAuto -> "Normal Network"
        currentMask > 0L -> shortMaskLabel
        sessionStatus == SessionStatus.PENDING_UNCERTAIN -> "Unverified State"
        else -> "Ready"
    }

    val friendlySubtitle = when {
        shizukuState != ShizukuState.READY -> "Bandit uses Shizuku to switch 5G without root"
        simUnavailableReason != null -> simUnavailableReason
        is5gOnly -> "Forced 5G Only on $simLabel"
        isNrLte -> "2G & 3G blocked on $simLabel"
        is4gOnly -> "Forced 4G Only on $simLabel"
        is3gOnly -> "Forced 3G Only on $simLabel"
        is2gOnly -> "Forced 2G Only on $simLabel"
        currentMask > 0L && !isNormalAuto -> "${TelephonyBitmasks.describeMask(currentMask)} on $simLabel"
        sessionStatus == SessionStatus.PENDING_UNCERTAIN -> "Last change could not be verified on $simLabel"
        else -> "Using $simLabel"
    }

    val primaryButtonText = when {
        busy -> "Switching..."
        !hasValidSim -> "No Valid SIM Available"
        selectedMode == ToggleMode.FORCE_5G_TO_4G_ONLY -> if (is5gOnly) "Switch to 4G Only" else "Switch to Force 5G"
        selectedMode == ToggleMode.NR_LTE_TO_PREVIOUS -> if (isNrLte) "Restore Normal Network" else "Turn On 5G + 4G Only"
        selectedMode == ToggleMode.FORCE_4G_TO_PREVIOUS -> if (is4gOnly) "Restore Normal Network" else "Turn On 4G Only"
        selectedMode == ToggleMode.CYCLE_THREE_WAY -> when {
            is5gOnly -> "Next: Normal Network"
            is4gOnly -> "Next: Force 5G"
            else -> "Next: 4G Only"
        }
        selectedMode == ToggleMode.CUSTOM_CYCLE -> {
            val (nextIdx, nextStep) = NetworkTransitionEngine.nextCustomCycleStep(
                steps = customCycleSteps,
                liveMask = currentMask,
                session = sessionState
            )
            if (nextStep.isRestoreNormal) {
                "Next: Restore Normal (${nextIdx + 1}/${customCycleSteps.size})"
            } else {
                "Next: ${nextStep.label} (${nextIdx + 1}/${customCycleSteps.size})"
            }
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
                    containerColor = if (hasValidSim && (isLockedForCurrentMode || is5gOnly)) {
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

                    if (!statusNotice.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = statusNotice,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = onToggle,
                        enabled = shizukuState == ShizukuState.READY && hasValidSim && !busy,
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
            val subtitleText = if (mode == ToggleMode.CUSTOM_CYCLE) {
                customCycleSteps.joinToString(" → ") { it.label }
            } else {
                mode.description
            }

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
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelectMode(mode) }
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mode.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (mode == ToggleMode.CUSTOM_CYCLE && selected) {
                        Spacer(Modifier.height(8.dp))
                        FilledTonalButton(
                            onClick = onEditCustomCycle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Customize Cycle (${customCycleSteps.size} Steps)")
                        }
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
                    enabled = shizukuState == ShizukuState.READY && hasValidSim && !busy,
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
