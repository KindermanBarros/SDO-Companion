package com.kinderman.sdo.presentation.sync

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.model.CharacterConflictField
import com.kinderman.sdo.domain.model.CharacterSyncConflict
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.ui.SdoField
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoTheme
import androidx.compose.ui.tooling.preview.PreviewLightDark

@Composable
fun CharacterConflictDialog(
    conflict: CharacterSyncConflict,
    onResolve: (Set<String>) -> Unit,
) {
    var remoteFieldIds by remember(conflict.local.id, conflict.remoteUpdatedAt) {
        mutableStateOf(emptySet<String>())
    }

    AlertDialog(
        onDismissRequest = {},
        containerColor = MaterialTheme.colorScheme.background,
        shape = CutCornerShape(topEnd = 24.dp, bottomStart = 16.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.conflict_dialog_title), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleLarge)
                Text(conflict.local.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.conflict_dialog_character_message),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SdoTextButton(
                        onClick = { remoteFieldIds = emptySet() },
                        modifier = Modifier.weight(1f),
                    ) { com.kinderman.sdo.ui.AdaptiveActionLabel(stringResource(R.string.conflict_dialog_all_local)) }
                    SdoTextButton(
                        onClick = { remoteFieldIds = conflict.fields.mapTo(mutableSetOf()) { it.id } },
                        modifier = Modifier.weight(1f),
                    ) { com.kinderman.sdo.ui.AdaptiveActionLabel(stringResource(R.string.conflict_dialog_all_online)) }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    conflict.fields.forEach { field ->
                        ConflictFieldChoice(
                            field = field,
                            useRemote = field.id in remoteFieldIds,
                            onUseRemote = { useRemote ->
                                remoteFieldIds = if (useRemote) {
                                    remoteFieldIds + field.id
                                } else {
                                    remoteFieldIds - field.id
                                }
                            },
                        )
                    }
                }
            }
        },
        confirmButton = {
            SdoButton(
                onClick = { onResolve(remoteFieldIds) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary),
                shape = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp),
            ) {
                Text(stringResource(R.string.conflict_dialog_apply_choices))
            }
        },
    )
}

@Composable
fun CharacterConflictDialog(
    conflict: SheetConflictItem,
    onResolve: (useRemote: Boolean, customValueJson: String?) -> Unit,
    onDiscard: () -> Unit,
    characterName: String = "",
) {
    var useRemote by rememberSaveable(conflict.id, conflict.remoteRevision) { mutableStateOf(false) }
    var manual by rememberSaveable(conflict.id, conflict.remoteRevision) { mutableStateOf(false) }
    val editor = remember(conflict.id, conflict.remoteRevision) { ManualConflictValue.from(conflict) }
    var values by rememberSaveable(conflict.id, conflict.remoteRevision) {
        mutableStateOf(editor?.initialValues.orEmpty())
    }
    val customValueJson = editor?.encode(values)

    AlertDialog(
        modifier = Modifier.imePadding().testTag("conflict_dialog"),
        onDismissRequest = {},
        containerColor = MaterialTheme.colorScheme.background,
        shape = CutCornerShape(topEnd = 24.dp, bottomStart = 16.dp),
        title = {
            SheetConflictDialogTitle(conflict = conflict, characterName = characterName)
        },
        text = {
            SheetConflictDialogBody(
                conflict = conflict,
                useRemote = useRemote,
                manual = manual,
                editor = editor,
                values = values,
                customValueJson = customValueJson,
                onSelectLocal = { useRemote = false; manual = false },
                onSelectRemote = { useRemote = true; manual = false },
                onSelectManual = { manual = true },
                onValuesChange = { values = it },
            )
        },
        confirmButton = {
            SdoButton(
                onClick = { onResolve(if (manual) false else useRemote, if (manual) customValueJson else null) },
                enabled = !manual || customValueJson != null,
                modifier = Modifier.testTag("conflict_apply"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp),
            ) {
                Text(stringResource(R.string.conflict_dialog_apply_choice))
            }
        },
        dismissButton = {
            SdoOutlinedButton(
                onClick = onDiscard,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                shape = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp),
            ) {
                Text(stringResource(R.string.conflict_dialog_discard))
            }
        },
    )
}

@Composable
private fun SheetConflictDialogTitle(conflict: SheetConflictItem, characterName: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.conflict_dialog_title),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = listOf(characterName.ifBlank { conflict.sheetId }, conflict.label)
                .filter(String::isNotBlank)
                .joinToString(stringResource(R.string.conflict_dialog_title_separator)),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun SheetConflictDialogBody(
    conflict: SheetConflictItem,
    useRemote: Boolean,
    manual: Boolean,
    editor: ManualConflictValue?,
    values: List<String>,
    customValueJson: String?,
    onSelectLocal: () -> Unit,
    onSelectRemote: () -> Unit,
    onSelectManual: () -> Unit,
    onValuesChange: (List<String>) -> Unit,
) {
    val emptyValue = stringResource(R.string.conflict_dialog_empty_value)
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            stringResource(R.string.conflict_dialog_field_message),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        SdoInsetCard(
            modifier = Modifier.fillMaxWidth(),
            accent = MaterialTheme.colorScheme.outlineVariant,
            contentPadding = 10.dp,
            verticalSpacing = 4.dp,
        ) {
            Text(stringResource(R.string.conflict_dialog_base_label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(conflict.baseSummary.ifBlank { emptyValue }, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
        }
        VersionChoice(
            label = stringResource(R.string.conflict_dialog_local_device_label),
            summary = conflict.localSummary.ifBlank { emptyValue },
            selected = !useRemote && !manual,
            onClick = onSelectLocal,
            modifier = Modifier.testTag("conflict_choose_local"),
        )
        VersionChoice(
            label = stringResource(R.string.conflict_dialog_online_cloud_label),
            summary = conflict.remoteSummary.ifBlank { emptyValue },
            selected = useRemote && !manual,
            onClick = onSelectRemote,
            modifier = Modifier.testTag("conflict_choose_remote"),
        )
        VersionChoice(
            label = stringResource(R.string.conflict_dialog_manual_label),
            summary = stringResource(if (editor != null) R.string.conflict_dialog_manual_hint else R.string.conflict_dialog_manual_unsupported),
            selected = manual,
            onClick = onSelectManual,
            enabled = editor != null,
            modifier = Modifier.testTag("conflict_choose_manual"),
        )
        if (manual && editor != null) {
            ManualConflictEditorInputs(
                editor = editor,
                values = values,
                isValid = customValueJson != null,
                onValuesChange = onValuesChange,
            )
        }
    }
}

@Composable
private fun ManualConflictEditorInputs(
    editor: ManualConflictValue,
    values: List<String>,
    isValid: Boolean,
    onValuesChange: (List<String>) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (editor.kind == ManualConflictValue.Kind.BOOLEAN) {
            ManualBooleanConflictToggle(values = values, onSelect = { onValuesChange(listOf(it.toString())) })
        } else {
            ManualFieldConflictInputs(editor = editor, values = values, onValuesChange = onValuesChange)
        }
        if (!isValid) {
            Text(
                stringResource(R.string.conflict_dialog_manual_invalid),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun ManualBooleanConflictToggle(values: List<String>, onSelect: (Boolean) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(true, false).forEach { choice ->
            ManualBooleanChoiceButton(
                choice = choice,
                isSelected = values.firstOrNull() == choice.toString(),
                onClick = { onSelect(choice) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ManualBooleanChoiceButton(
    choice: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val borderColor = if (isSelected) colors.primary else colors.outlineVariant
    val containerColor = if (isSelected) colors.primary.copy(alpha = 0.12f) else colors.surface
    val contentColor = if (isSelected) colors.primary else colors.onSurface
    val labelRes = if (choice) R.string.conflict_dialog_manual_yes else R.string.conflict_dialog_manual_no
    SdoOutlinedButton(
        onClick = onClick,
        modifier = modifier.testTag("conflict_manual_$choice"),
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = containerColor, contentColor = contentColor),
    ) {
        Text(stringResource(labelRes))
    }
}

@Composable
private fun ManualFieldConflictInputs(
    editor: ManualConflictValue,
    values: List<String>,
    onValuesChange: (List<String>) -> Unit,
) {
    val labels = if (editor.kind == ManualConflictValue.Kind.RESOURCE) {
        listOf(
            R.string.conflict_dialog_manual_current,
            R.string.conflict_dialog_manual_maximum,
            R.string.conflict_dialog_manual_adjustment,
        )
    } else {
        listOf(R.string.conflict_dialog_manual_value)
    }
    labels.forEachIndexed { index, label ->
        SdoField(
            label = stringResource(label),
            value = values[index],
            onValueChange = { next -> onValuesChange(values.toMutableList().apply { set(index, next) }) },
            modifier = Modifier.fillMaxWidth().testTag("conflict_manual_value_$index"),
            multiline = editor.kind == ManualConflictValue.Kind.TEXT,
            keyboardOptions = KeyboardOptions(keyboardType = manualConflictKeyboardType(editor.kind, index)),
        )
    }
}

private fun manualConflictKeyboardType(kind: ManualConflictValue.Kind, index: Int): KeyboardType = when {
    kind == ManualConflictValue.Kind.RESOURCE && index == 2 -> KeyboardType.Text
    kind == ManualConflictValue.Kind.INTEGER || kind == ManualConflictValue.Kind.RESOURCE -> KeyboardType.Number
    kind == ManualConflictValue.Kind.DECIMAL -> KeyboardType.Decimal
    else -> KeyboardType.Text
}

@Composable
fun AccessDeniedDraftDialog(
    intent: SheetIntent,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
    characterName: String = "",
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        shape = CutCornerShape(topEnd = 24.dp, bottomStart = 16.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.access_denied_dialog_title),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = characterName.ifBlank { intent.sheetId },
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(R.string.access_denied_dialog_message),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (intent.baseValueJson.isNotBlank() || intent.desiredPayloadJson.isNotBlank()) {
                    SdoInsetCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = 10.dp,
                        verticalSpacing = 6.dp,
                    ) {
                        if (intent.baseValueJson.isNotBlank()) {
                            Text(
                                stringResource(R.string.access_denied_dialog_previous_base),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                intent.baseValueJson,
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        if (intent.desiredPayloadJson.isNotBlank()) {
                            Text(
                                stringResource(R.string.access_denied_dialog_local_preserved),
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                intent.desiredPayloadJson,
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            SdoButton(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp),
            ) {
                Text(stringResource(R.string.access_denied_dialog_retry))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SdoTextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.access_denied_dialog_close))
                }
                SdoOutlinedButton(
                    onClick = onDiscard,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    shape = CutCornerShape(topEnd = 12.dp, bottomStart = 12.dp),
                ) {
                    Text(stringResource(R.string.conflict_dialog_discard))
                }
            }
        },
    )
}

@Composable
private fun ConflictFieldChoice(
    field: CharacterConflictField,
    useRemote: Boolean,
    onUseRemote: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CutCornerShape(topEnd = 12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(field.label.uppercase(), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge)
        VersionChoice(
            label = stringResource(R.string.conflict_dialog_local_label),
            summary = field.localSummary,
            selected = !useRemote,
            onClick = { onUseRemote(false) },
        )
        VersionChoice(
            label = stringResource(R.string.conflict_dialog_online_label),
            summary = field.remoteSummary,
            selected = useRemote,
            onClick = { onUseRemote(true) },
        )
    }
}

@Composable
private fun VersionChoice(
    label: String,
    summary: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    SdoOutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        shape = CutCornerShape(topEnd = 9.dp, bottomStart = 9.dp),
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(
                summary,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun CharacterConflictDialogPreview() {
    SdoTheme {
        CharacterConflictDialog(
            conflict = CharacterSyncConflict(
                local = com.kinderman.sdo.domain.model.Character(id = "char-1", name = "Kaelen Vance"),
                remote = com.kinderman.sdo.domain.model.Character(id = "char-1", name = "Kaelen Vance", level = 2),
                remoteUpdatedAt = 1L,
            ),
            onResolve = {},
        )
    }
}
