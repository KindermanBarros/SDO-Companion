package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.DivineFate
import com.kinderman.sdo.domain.model.DivineLink
import com.kinderman.sdo.domain.model.DivineLinkKind
import com.kinderman.sdo.domain.model.changePermanentDivinePillar
import com.kinderman.sdo.domain.model.derivedDivineEffects
import com.kinderman.sdo.domain.model.divineLinkCapacity
import com.kinderman.sdo.domain.model.divineLinkLoad
import com.kinderman.sdo.domain.model.divineLinkOverloadCost
import com.kinderman.sdo.domain.model.restoreDivinePillar
import com.kinderman.sdo.domain.model.settleDivineLinks
import com.kinderman.sdo.domain.model.suppressDivinePillar
import com.kinderman.sdo.domain.model.withDivineFate
import com.kinderman.sdo.domain.model.withDivineLink
import com.kinderman.sdo.domain.model.withRemovedDivineLink
import com.kinderman.sdo.domain.model.currentDivinePillars
import com.kinderman.sdo.ui.SdoCard
import com.kinderman.sdo.ui.SdoField
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SdoSwitch

private enum class PowerDialog { LINK, SUPPRESSION, RECOVERY, MILESTONE, SEAL }

@Composable
private fun PowerField(label: Int, value: String, tag: String, onValue: (String) -> Unit) {
    SdoField(
        label = stringResource(label),
        value = value,
        onValueChange = onValue,
        modifier = Modifier.fillMaxWidth().testTag("divine_power_$tag"),
        multiline = true,
    )
}

@Composable
private fun PowerPillarPicker(selected: DivinePillarKind, onSelect: (DivinePillarKind) -> Unit) {
    DivinePillarKind.entries.forEach { pillar ->
        SdoFilterChip(
            label = pillar.label,
            selected = selected == pillar,
            onClick = { onSelect(pillar) },
            modifier = Modifier.fillMaxWidth().testTag("divine_power_select_${pillar.name}"),
        )
    }
}

@Composable
private fun PowerLinkEditor(
    onDismiss: () -> Unit,
    error: Boolean,
    onSave: (String, Boolean) -> Unit,
) {
    var target by rememberSaveable { mutableStateOf("") }
    var avatar by rememberSaveable { mutableStateOf(false) }
    DivineEditorDialog(
        title = R.string.divine_power_add_link,
        onDismiss = onDismiss,
        canApply = target.isNotBlank(),
        onApply = { onSave(target.trim(), avatar) },
    ) {
        if (error) PowerError()
        PowerField(R.string.divine_power_target, target, "link_target") { target = it }
        listOf(false, true).forEach { isAvatar ->
            SdoFilterChip(
                label = stringResource(
                    if (isAvatar) R.string.divine_power_avatar else R.string.divine_power_anchor,
                ),
                selected = avatar == isAvatar,
                onClick = { avatar = isAvatar },
                modifier = Modifier.fillMaxWidth().testTag("divine_power_link_avatar_$isAvatar"),
            )
        }
        Text(stringResource(R.string.divine_power_capacity_rule))
    }
}

@Composable
private fun PowerSuppressionEditor(
    onDismiss: () -> Unit,
    error: Boolean,
    onSave: (DivinePillarKind, Int, String, Boolean) -> Unit,
) {
    var pillar by rememberSaveable { mutableStateOf(DivinePillarKind.ASPECTO) }
    var amount by rememberSaveable { mutableIntStateOf(1) }
    var sceneOnly by rememberSaveable { mutableStateOf(false) }
    var cause by rememberSaveable { mutableStateOf("") }
    DivineEditorDialog(
        title = R.string.divine_power_suppression,
        onDismiss = onDismiss,
        canApply = cause.isNotBlank(),
        onApply = { onSave(pillar, amount, cause.trim(), sceneOnly) },
    ) {
        if (error) PowerError()
        Text(stringResource(R.string.divine_power_suppression_rule))
        PowerPillarPicker(pillar) { pillar = it }
        listOf(1, 2).forEach { severity ->
            SdoFilterChip(
                label = stringResource(R.string.divine_power_severity, severity),
                selected = amount == severity,
                onClick = { amount = severity },
                modifier = Modifier.fillMaxWidth().testTag("divine_power_severity_$severity"),
            )
        }
        PowerField(R.string.divine_power_cause, cause, "cause") { cause = it }
        Column(Modifier.testTag("divine_power_scene_only")) {
            Text(stringResource(R.string.divine_power_scene_only))
            SdoSwitch(sceneOnly, { sceneOnly = it })
        }
    }
}

@Composable
private fun PowerMilestoneEditor(
    onDismiss: () -> Unit,
    error: Boolean,
    onSave: (DivinePillarKind, Int, String, String) -> Unit,
) {
    var pillar by rememberSaveable { mutableStateOf(DivinePillarKind.ASPECTO) }
    var delta by rememberSaveable { mutableIntStateOf(1) }
    var arc by rememberSaveable { mutableStateOf("") }
    var reason by rememberSaveable { mutableStateOf("") }
    DivineEditorDialog(
        title = R.string.divine_power_milestone,
        onDismiss = onDismiss,
        canApply = arc.isNotBlank() && reason.isNotBlank(),
        onApply = { onSave(pillar, delta, arc.trim(), reason.trim()) },
    ) {
        if (error) PowerError()
        Text(stringResource(R.string.divine_power_growth_rule))
        PowerPillarPicker(pillar) { pillar = it }
        listOf(1, -1).forEach { change ->
            SdoFilterChip(
                label = stringResource(
                    if (change > 0) R.string.divine_power_growth else R.string.divine_power_loss,
                ),
                selected = delta == change,
                onClick = { delta = change },
                modifier = Modifier.fillMaxWidth().testTag("divine_power_milestone_$change"),
            )
        }
        PowerField(R.string.divine_power_arc, arc, "arc") { arc = it }
        PowerField(R.string.divine_power_milestone_reason, reason, "milestone_reason") { reason = it }
    }
}

@Composable
private fun PowerRecoveryEditor(
    onDismiss: () -> Unit,
    session: String,
    onSessionChange: (String) -> Unit,
    error: Boolean,
    onSave: (DivinePillarKind, String, String) -> Unit,
) {
    var pillar by rememberSaveable { mutableStateOf(DivinePillarKind.ASPECTO) }
    var scene by rememberSaveable { mutableStateOf("") }
    var causeResolved by rememberSaveable { mutableStateOf(false) }
    DivineEditorDialog(
        title = R.string.divine_power_recover,
        onDismiss = onDismiss,
        canApply = session.isNotBlank() && scene.isNotBlank() && causeResolved,
        onApply = { onSave(pillar, session.trim(), scene.trim()) },
    ) {
        if (error) PowerError()
        Text(stringResource(R.string.divine_power_recovery_rule))
        PowerPillarPicker(pillar) { pillar = it }
        PowerField(R.string.divine_power_session, session, "session", onSessionChange)
        PowerField(R.string.divine_power_restoration, scene, "restoration") { scene = it }
        Column(Modifier.testTag("divine_power_cause_resolved")) {
            Text(stringResource(R.string.divine_power_cause_resolved))
            SdoSwitch(causeResolved, { causeResolved = it })
        }
    }
}



@Composable
fun CharacterDivinePowerSection(
    character: Character,
    editable: Boolean,
    canChangeAscension: Boolean,
    onChange: (Character) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!character.derivedDivineEffects().usesConceptualPillars) return
    val canEdit = editable && canChangeAscension
    val runtime = character.divineRuntime
    val current = character.currentDivinePillars()
    var dialog by rememberSaveable(character.id) { mutableStateOf<PowerDialog?>(null) }
    var scene by rememberSaveable(character.id) { mutableStateOf("") }
    var session by rememberSaveable(character.id) { mutableStateOf("") }
    var error by rememberSaveable(character.id) { mutableStateOf(false) }
    val dismiss = { dialog = null; error = false }
    val change: ((Character) -> Character) -> Unit = { transform ->
        if (canEdit) {
            val next = transform(character)
            error = next == character
            if (!error) {
                onChange(next)
                dialog = null
            }
        }
    }
    SdoInsetCard(
        modifier = modifier.fillMaxWidth().testTag("character_divine_power_section"),
        accent = DivineGoldAccent.copy(alpha = 0.7f),
        contentPadding = 12.dp,
        verticalSpacing = 10.dp,
    ) {
        SdoMetadataText(stringResource(R.string.divine_power_title).uppercase(), color = DivineGoldAccent)
        SdoResponsiveGrid(
            items = DivinePillarKind.entries,
            minItemWidth = 124.dp,
            maxColumns = 2,
            horizontalSpacing = 6.dp,
            verticalSpacing = 6.dp,
        ) { pillar, tileModifier ->
            SdoInsetCard(
                modifier = tileModifier,
                accent = MaterialTheme.colorScheme.outlineVariant,
                contentPadding = 8.dp,
                verticalSpacing = 2.dp,
            ) {
                Text(
                    stringResource(
                        R.string.divine_power_pillar,
                        pillar.label,
                        current.get(pillar),
                        character.divineAscension.pillars.get(pillar),
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Text(
            stringResource(R.string.divine_power_capacity, character.divineLinkLoad(), character.divineLinkCapacity()),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("divine_power_capacity"),
        )
        Text(
            stringResource(R.string.divine_power_capacity_rule),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "${stringResource(R.string.divine_power_overload, character.divineLinkOverloadCost())} · ${stringResource(powerFateLabel(runtime.divineFate))}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
        )
        if (runtime.links.isEmpty()) {
            Text(
                stringResource(R.string.divine_power_no_links),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        runtime.links.forEach { link ->
            DivinePowerLinkCard(
                link = link,
                canEdit = canEdit,
                sceneReady = scene.isNotBlank(),
                onToggle = { change { it.withDivineLink(link.copy(active = !link.active), scene.trim()) } },
                onRelease = { change { it.withRemovedDivineLink(link.id) } },
            )
        }
        if (canEdit) {
            DivinePowerGmActions(
                scene = scene,
                hasSuppressedPillar = DivinePillarKind.entries.any { runtime.pillarSuppression.get(it) > 0 },
                onSceneChange = { scene = it },
                onSettle = { change { it.settleDivineLinks(scene.trim()) } },
                onOpenDialog = { target ->
                    error = false
                    dialog = target
                },
            )
        }
        if (error && dialog == null) PowerError()
    }
    if (canEdit) {
        // Keep rejected edits and their drafts visible rather than silently discarding input.
        DivinePowerDialogHost(
            dialog = dialog,
            scene = scene,
            session = session,
            error = error,
            onSessionChange = { session = it },
            onDismiss = dismiss,
            onChange = change,
        )
    }
}

@Composable
private fun DivinePowerLinkCard(
    link: DivineLink,
    canEdit: Boolean,
    sceneReady: Boolean,
    onToggle: () -> Unit,
    onRelease: () -> Unit,
) {
    val kindLabel = if (link.kind == DivineLinkKind.AVATAR) R.string.divine_power_avatar else R.string.divine_power_anchor
    val statusLabel = if (link.active) R.string.divine_power_active else R.string.divine_power_suspended
    SdoCard(modifier = Modifier.fillMaxWidth().testTag("divine_power_link_${link.id}")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(
                    R.string.divine_power_link,
                    link.id,
                    stringResource(kindLabel),
                    link.kind.capacityCost,
                    stringResource(statusLabel),
                ),
            )
            if (canEdit) {
                DivineAction(
                    label = if (link.active) R.string.divine_power_suspend else R.string.divine_power_reactivate,
                    tag = "power_toggle_${link.id}",
                    enabled = sceneReady,
                    onClick = onToggle,
                )
                DivineAction(
                    label = R.string.divine_power_release,
                    tag = "power_release_${link.id}",
                    onClick = onRelease,
                )
            }
        }
    }
}

@Composable
private fun DivinePowerGmActions(
    scene: String,
    hasSuppressedPillar: Boolean,
    onSceneChange: (String) -> Unit,
    onSettle: () -> Unit,
    onOpenDialog: (PowerDialog) -> Unit,
) {
    val sceneReady = scene.isNotBlank()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PowerField(R.string.divine_power_scene, scene, "scene", onSceneChange)
        DivineAction(R.string.divine_power_start_scene, "power_settle", sceneReady, onSettle)
        DivineAction(R.string.divine_power_add_link, "power_add_link", sceneReady) { onOpenDialog(PowerDialog.LINK) }
        DivineAction(R.string.divine_power_suppression, "power_suppress", sceneReady) {
            onOpenDialog(PowerDialog.SUPPRESSION)
        }
        DivineAction(R.string.divine_power_recover, "power_restore", hasSuppressedPillar) {
            onOpenDialog(PowerDialog.RECOVERY)
        }
        DivineAction(R.string.divine_power_milestone, "power_milestone", sceneReady) {
            onOpenDialog(PowerDialog.MILESTONE)
        }
        DivineAction(R.string.divine_power_fate_title, "power_fate") { onOpenDialog(PowerDialog.SEAL) }
    }
}

@Composable
private fun DivinePowerDialogHost(
    dialog: PowerDialog?,
    scene: String,
    session: String,
    error: Boolean,
    onSessionChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onChange: ((Character) -> Character) -> Unit,
) {
    when (dialog) {
        PowerDialog.LINK -> PowerLinkEditor(onDismiss, error) { id, avatar ->
            onChange {
                it.withDivineLink(
                    DivineLink(id, if (avatar) DivineLinkKind.AVATAR else DivineLinkKind.ANCHOR),
                    scene.trim(),
                )
            }
        }
        PowerDialog.SUPPRESSION -> PowerSuppressionEditor(onDismiss, error) { pillar, amount, cause, sceneOnly ->
            onChange { it.suppressDivinePillar(pillar, amount, cause, scene.trim(), sceneOnly = sceneOnly) }
        }
        PowerDialog.RECOVERY -> PowerRecoveryEditor(onDismiss, session, onSessionChange, error) {
            pillar, sessionId, restoration ->
            onChange { it.restoreDivinePillar(pillar, restoration, sessionId, causeResolved = true) }
        }
        PowerDialog.MILESTONE -> PowerMilestoneEditor(onDismiss, error) { pillar, delta, arc, reason ->
            onChange { it.changePermanentDivinePillar(pillar, delta, arc, reason, scene.trim()) }
        }
        PowerDialog.SEAL -> PowerSealEditor(onDismiss, error) { fate, cause, vulnerability ->
            onChange { it.withDivineFate(fate, cause, vulnerability) }
        }
        null -> Unit
    }
}

@Composable
private fun PowerError() {
    Text(stringResource(R.string.divine_power_error), color = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag("divine_power_error"))
}

@Composable
private fun PowerSealEditor(
    onDismiss: () -> Unit,
    error: Boolean,
    onSave: (DivineFate, String, String) -> Unit,
) {
    var fate by rememberSaveable { mutableStateOf(DivineFate.SEALED) }
    var cause by rememberSaveable { mutableStateOf("") }
    var vulnerability by rememberSaveable { mutableStateOf("") }
    DivineEditorDialog(
        title = R.string.divine_power_fate_title,
        onDismiss = onDismiss,
        canApply = cause.isNotBlank() &&
            (fate != DivineFate.SEALED || vulnerability.isNotBlank()),
        onApply = { onSave(fate, cause.trim(), vulnerability.trim()) },
    ) {
        listOf(DivineFate.ACTIVE, DivineFate.DEFEATED, DivineFate.SEALED).forEach { choice ->
            SdoFilterChip(
                label = stringResource(powerFateLabel(choice)),
                selected = fate == choice,
                onClick = { fate = choice },
                modifier = Modifier.fillMaxWidth().testTag("divine_power_fate_${choice.name}"),
            )
        }
        PowerField(R.string.divine_power_cause, cause, "fate_cause") { cause = it }
        if (fate == DivineFate.SEALED) {
            PowerField(R.string.divine_power_seal_reason, vulnerability, "seal_reason") {
                vulnerability = it
            }
        }
        Text(stringResource(R.string.divine_power_erasure_rule))
        if (error) PowerError()
    }
}

private fun powerFateLabel(fate: DivineFate): Int = when (fate) {
    DivineFate.ACTIVE -> R.string.divine_power_unsealed
    DivineFate.DEFEATED -> R.string.divine_power_defeated
    DivineFate.SEALED -> R.string.divine_power_sealed
    DivineFate.ERASED -> R.string.divine_power_erased
}
