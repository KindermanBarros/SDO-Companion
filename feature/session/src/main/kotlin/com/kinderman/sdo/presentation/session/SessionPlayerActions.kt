package com.kinderman.sdo.presentation.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterEquipmentLoadout
import com.kinderman.sdo.domain.model.ConditionKind
import com.kinderman.sdo.domain.model.ConsumableStateKind
import com.kinderman.sdo.domain.model.equipmentLoadout
import com.kinderman.sdo.domain.model.itemRuntimeStates
import com.kinderman.sdo.domain.model.ConditionPayload
import com.kinderman.sdo.domain.model.Duration
import com.kinderman.sdo.domain.model.DurationKind
import com.kinderman.sdo.domain.model.DurationTimeUnit
import com.kinderman.sdo.domain.model.EffectOperation
import com.kinderman.sdo.domain.model.InventoryState
import com.kinderman.sdo.domain.model.ItemInstanceId
import com.kinderman.sdo.domain.model.SessionCommand
import com.kinderman.sdo.domain.model.SessionOperationType
import com.kinderman.sdo.domain.model.TimedDuration
import com.kinderman.sdo.domain.model.inventoryState
import com.kinderman.sdo.domain.model.validInventoryStates
import com.kinderman.sdo.presentation.character.ChoiceField
import com.kinderman.sdo.presentation.character.IntegerField
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton

@Composable
internal fun SessionInventoryActions(
    character: Character,
    readOnly: Boolean,
    onCommand: (Character, SessionCommand) -> Unit,
    onInventoryStateChange: (Character, String, InventoryState) -> Unit,
) {
    var pendingItemId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var pendingKind by rememberSaveable(character.id) { mutableStateOf(ConsumableStateKind.Dose.name) }
    val loadout = remember(character.inventory, character.bodyState, character.bodyRegions) {
        character.equipmentLoadout()
    }
    if (character.inventory.isEmpty()) {
        Text(stringResource(R.string.session_inventory_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    character.inventory.forEach { item ->
        SessionInventoryItemCard(
            character = character,
            loadout = loadout,
            item = item,
            readOnly = readOnly,
            onInventoryStateChange = onInventoryStateChange,
            onRequestConsume = { kind ->
                pendingKind = kind.name
                pendingItemId = item.id
            },
        )
    }
    val item = pendingItemId?.let(loadout.itemsById::get)
    if (item != null) {
        SessionConsumeItemDialog(
            character = character,
            item = item,
            pendingKind = pendingKind,
            readOnly = readOnly,
            onDismiss = { pendingItemId = null },
            onCommand = onCommand,
        )
    }
}

@Composable
private fun SessionInventoryItemCard(
    character: Character,
    loadout: CharacterEquipmentLoadout,
    item: com.kinderman.sdo.domain.model.InventoryItem,
    readOnly: Boolean,
    onInventoryStateChange: (Character, String, InventoryState) -> Unit,
    onRequestConsume: (ConsumableStateKind) -> Unit,
) {
    val runtimeStates = character.itemRuntimeStates(item)
    SdoInsetCard(contentPadding = 8.dp, verticalSpacing = 4.dp) {
        SdoCardTitle(item.name, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall)
        SdoMetadataText(loadout.placementBadge(item), style = MaterialTheme.typography.labelSmall)
        if (item.effect.isNotBlank()) {
            Text(item.effect, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        ChoiceField(
            label = stringResource(R.string.session_equipment_state),
            value = item.inventoryState,
            options = character.validInventoryStates(item),
            enabled = !readOnly,
            modifier = Modifier.testTag("session_item_state_${item.id}"),
            display = InventoryState::label,
        ) { next -> if (!readOnly) onInventoryStateChange(character, item.id, next) }
        runtimeStates.forEach { runtime ->
            SdoTextButton(
                onClick = { onRequestConsume(runtime.kind) },
                enabled = !readOnly && runtime.remaining > 0,
                modifier = Modifier.fillMaxWidth().testTag("session_consume_${item.id}_${runtime.kind.name}"),
            ) {
                AdaptiveSingleLineText(
                    text = stringResource(R.string.session_consume_counter, stringResource(consumptionLabel(runtime.kind)), runtime.remaining),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SessionConsumeItemDialog(
    character: Character,
    item: com.kinderman.sdo.domain.model.InventoryItem,
    pendingKind: String,
    readOnly: Boolean,
    onDismiss: () -> Unit,
    onCommand: (Character, SessionCommand) -> Unit,
) {
    val kind = ConsumableStateKind.entries.firstOrNull { it.name == pendingKind } ?: ConsumableStateKind.Dose
    val remaining = character.itemRuntimeStates(item).firstOrNull { it.kind == kind }?.remaining ?: 0
    var amount by rememberSaveable(item.id, pendingKind) { mutableIntStateOf(1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.session_consume_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.session_consume_automatic, item.name))
                Text(stringResource(R.string.session_consume_remaining, stringResource(consumptionLabel(kind)), remaining))
                IntegerField(stringResource(R.string.session_consume_amount), amount, !readOnly) { amount = it.coerceAtLeast(1) }
            }
        },
        modifier = Modifier.imePadding(),
        confirmButton = {
            SdoTextButton(
                enabled = !readOnly && amount in 1..remaining,
                modifier = Modifier.testTag("session_confirm_consume"),
                onClick = {
                    onDismiss()
                    if (!readOnly && amount in 1..remaining) {
                        onCommand(
                            character,
                            SessionCommand(
                                type = SessionOperationType.EFFECT_OPERATION,
                                effectOperation = EffectOperation.ConsumeItemState(ItemInstanceId(item.id), amount, kind),
                            ),
                        )
                    }
                },
            ) { Text(stringResource(R.string.session_confirm)) }
        },
        dismissButton = {
            SdoTextButton(onClick = onDismiss) { Text(stringResource(R.string.session_cancel)) }
        },
    )
}

private fun consumptionLabel(kind: ConsumableStateKind): Int = when (kind) {
    ConsumableStateKind.Dose -> R.string.session_counter_doses
    ConsumableStateKind.Ammo -> R.string.session_counter_ammo
    ConsumableStateKind.Charge -> R.string.session_counter_charges
    ConsumableStateKind.Ash -> R.string.session_counter_ash
}

@Composable
internal fun SessionAddCondition(readOnly: Boolean, onAdd: (ConditionPayload) -> Unit) {
    var showDialog by rememberSaveable { mutableStateOf(false) }
    SdoTextButton(
        onClick = { showDialog = true },
        enabled = !readOnly,
        modifier = Modifier.fillMaxWidth().testTag("session_add_condition"),
    ) { Text(stringResource(R.string.session_add_condition)) }
    if (showDialog) {
        SessionAddConditionDialog(
            readOnly = readOnly,
            onDismiss = { showDialog = false },
            onAdd = { payload ->
                showDialog = false
                onAdd(payload)
            },
        )
    }
}

@Composable
private fun SessionAddConditionDialog(
    readOnly: Boolean,
    onDismiss: () -> Unit,
    onAdd: (ConditionPayload) -> Unit,
) {
    var kindName by rememberSaveable { mutableStateOf(ConditionKind.Abalado.name) }
    var durationName by rememberSaveable { mutableStateOf(DurationKind.Scene.name) }
    var intensity by rememberSaveable { mutableIntStateOf(0) }
    var amount by rememberSaveable { mutableIntStateOf(1) }
    val kind = ConditionKind.entries.first { it.name == kindName }
    val durationKind = DurationKind.entries.first { it.name == durationName }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.session_add_condition)) },
        modifier = Modifier.imePadding(),
        text = {
            Column(
                Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ChoiceField(stringResource(R.string.session_condition_kind), kind, ConditionKind.entries, !readOnly, display = { it.label }) { kindName = it.name }
                ChoiceField(stringResource(R.string.session_condition_duration), durationKind, DurationKind.entries, !readOnly, display = { it.label }) { durationName = it.name }
                IntegerField(stringResource(R.string.session_condition_intensity), intensity, !readOnly) { intensity = it.coerceAtLeast(0) }
                if (durationKind == DurationKind.Turns || durationKind == DurationKind.Timed) {
                    IntegerField(
                        stringResource(if (durationKind == DurationKind.Turns) R.string.session_condition_turns else R.string.session_condition_hours),
                        amount,
                        !readOnly,
                    ) { amount = it.coerceAtLeast(1) }
                }
            }
        },
        confirmButton = {
            SdoTextButton(
                enabled = !readOnly,
                modifier = Modifier.testTag("session_confirm_condition"),
                onClick = {
                    if (!readOnly) onAdd(buildConditionPayload(kind, intensity, durationKind, amount))
                },
            ) { Text(stringResource(R.string.session_confirm)) }
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text(stringResource(R.string.session_cancel)) } },
    )
}

private fun buildConditionPayload(
    kind: ConditionKind,
    intensity: Int,
    durationKind: DurationKind,
    amount: Int,
): ConditionPayload = ConditionPayload(
    kind = kind,
    intensity = intensity.takeIf { it > 0 },
    duration = when (durationKind) {
        DurationKind.Turns -> Duration(durationKind, turns = amount)
        DurationKind.Timed -> Duration(durationKind, timed = TimedDuration(amount, DurationTimeUnit.Hours))
        else -> Duration(durationKind)
    },
)
