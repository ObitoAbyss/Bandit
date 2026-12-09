package com.obitoabyss.bandit.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.obitoabyss.bandit.data.CustomCycleCodec
import com.obitoabyss.bandit.data.CustomCyclePresets
import com.obitoabyss.bandit.data.CustomCycleStep
import com.obitoabyss.bandit.telephony.TelephonyBitmasks

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomCycleEditorSheet(
    initialSteps: List<CustomCycleStep>,
    onDismiss: () -> Unit,
    onSave: (List<CustomCycleStep>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(initialSteps) { mutableStateOf(CustomCycleCodec.sanitize(initialSteps)) }
    var feedback by remember { mutableStateOf<String?>(null) }

    var pick5g by remember { mutableStateOf(true) }
    var pick4g by remember { mutableStateOf(true) }
    var pick3g by remember { mutableStateOf(false) }
    var pick2g by remember { mutableStateOf(false) }

    fun tryAddStep(step: CustomCycleStep) {
        if (draft.size >= CustomCycleCodec.MAX_STEPS) {
            feedback = "Maximum ${CustomCycleCodec.MAX_STEPS} steps reached."
            return
        }
        if (draft.isNotEmpty() && draft.last().sameTargetAs(step)) {
            feedback = "Cannot add two identical steps in a row."
            return
        }
        draft = draft + step
        feedback = null
    }

    fun moveStep(index: Int, delta: Int) {
        val target = index + delta
        if (target !in draft.indices) return
        val mutable = draft.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        draft = mutable
        feedback = null
    }

    fun removeStep(index: Int) {
        if (draft.size <= CustomCycleCodec.MIN_STEPS) {
            feedback = "A cycle needs at least ${CustomCycleCodec.MIN_STEPS} steps."
            return
        }
        val mutable = draft.toMutableList()
        mutable.removeAt(index)
        draft = mutable
        feedback = null
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "Custom QS Cycle (${draft.size}/${CustomCycleCodec.MAX_STEPS})",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tap the Quick Settings tile to cycle through these modes in order.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                draft.forEachIndexed { index, step ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "${index + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = step.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (step.isRestoreNormal) {
                                            "Restores saved original bands"
                                        } else {
                                            TelephonyBitmasks.describeMask(step.mask)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { moveStep(index, -1) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowUp,
                                        contentDescription = "Move up",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { moveStep(index, 1) },
                                    enabled = index < draft.lastIndex,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Move down",
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { removeStep(index) },
                                    enabled = draft.size > CustomCycleCodec.MIN_STEPS,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove step",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (draft.none { it.isRestoreNormal }) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tip: Include \"Normal\" in your cycle so tapping through always returns to your default bands.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            if (!feedback.isNullOrBlank()) {
                Text(
                    text = feedback ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (draft.size < CustomCycleCodec.MAX_STEPS) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Add Preset Step",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(
                            items = CustomCyclePresets.ALL_CURATED,
                            key = { "${it.isRestoreNormal}_${it.mask}" }
                        ) { preset ->
                            FilledTonalButton(
                                onClick = { tryAddStep(preset) }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(preset.label)
                            }
                        }
                    }

                    Text(
                        text = "Or Mix Custom Bands",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = pick5g,
                            onClick = { pick5g = !pick5g },
                            label = { Text("5G") }
                        )
                        FilterChip(
                            selected = pick4g,
                            onClick = { pick4g = !pick4g },
                            label = { Text("4G") }
                        )
                        FilterChip(
                            selected = pick3g,
                            onClick = { pick3g = !pick3g },
                            label = { Text("3G") }
                        )
                        FilterChip(
                            selected = pick2g,
                            onClick = { pick2g = !pick2g },
                            label = { Text("2G") }
                        )
                    }

                    val customMask = TelephonyBitmasks.buildCustomMask(
                        nr = pick5g,
                        lte = pick4g,
                        wcdma = pick3g,
                        gsm = pick2g
                    )

                    if (!pick5g && !pick4g && (pick3g || pick2g)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Warning,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "VoLTE-only carriers (like Jio) have no 2G/3G and will lose all signal without 4G or 5G.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            if (customMask <= 0L) {
                                feedback = "Select at least one band."
                            } else {
                                tryAddStep(CustomCyclePresets.fromCustomMask(customMask))
                            }
                        },
                        enabled = customMask > 0L,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (customMask > 0L) {
                                "Add \"${TelephonyBitmasks.shortLabelForMask(customMask)}\""
                            } else {
                                "Select at least one band"
                            }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        draft = CustomCycleCodec.DEFAULT_STEPS
                        feedback = null
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Reset Default")
                }
                Button(
                    onClick = {
                        val cleaned = CustomCycleCodec.sanitize(draft)
                        onSave(cleaned)
                    },
                    enabled = draft.size >= CustomCycleCodec.MIN_STEPS,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Cycle")
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
