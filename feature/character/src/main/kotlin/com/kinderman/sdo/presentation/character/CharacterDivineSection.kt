package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterDivineAscension
import com.kinderman.sdo.domain.model.CharacterDivineRuntime
import com.kinderman.sdo.domain.model.DeityDetailView
import com.kinderman.sdo.domain.model.DeityOption
import com.kinderman.sdo.domain.model.DerivedDivineEffects
import com.kinderman.sdo.domain.model.DivineFate
import com.kinderman.sdo.domain.model.DivineMark
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.DivinePillars
import com.kinderman.sdo.domain.model.DivineRules
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.convertVitalityOrAnchorToDestiny
import com.kinderman.sdo.domain.model.currentDivinePillars
import com.kinderman.sdo.domain.model.derivedDivineEffects
import com.kinderman.sdo.domain.model.displayDeityLabel
import com.kinderman.sdo.domain.model.displayPatronLabel
import com.kinderman.sdo.domain.model.resetDivineScene
import com.kinderman.sdo.domain.model.resolveAvailableDeityOptions
import com.kinderman.sdo.domain.model.toDeityPublicProfile
import com.kinderman.sdo.domain.model.withAddedDivineMark
import com.kinderman.sdo.domain.model.withDivineAscension
import com.kinderman.sdo.domain.model.withRemovedDivineMark
import com.kinderman.sdo.domain.model.withUpdatedDivineMark
import com.kinderman.sdo.presentation.library.DeityDetailDialog
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoInfoButton
import com.kinderman.sdo.ui.SdoInfoItem
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.sdoClickable


private enum class DivineDialog { ASCENSION, ROLLBACK, RESET, CORRUPTION, RECOVER }

/**
 * Profile-embedded divine card (pink accent) matching the Race & Level pattern.
 * Hidden from non-GM players while [Character.divineAscension] is [DivineTier.MORTAL];
 * GMs/Admins always see the card so they can promote a mortal sheet into Avatar/Semideus/Deus.
 */
@Composable
internal fun CharacterDivineSection(
    character: Character,
    catalog: List<CatalogEntry>,
    editable: Boolean,
    canChangeAscension: Boolean,
    onChange: (Character) -> Unit,
    patronPresenca: Int? = null,
    characters: List<Character> = emptyList(),
) {
    val ascension = character.divineAscension
    val effects = character.derivedDivineEffects(patronPresenca)
    val isDivine = effects.tier != DivineTier.MORTAL
    if (!isDivine && !canChangeAscension) return

    val deities = catalog.filter { it.kind == CatalogKind.DEITY }.distinctBy(CatalogEntry::id)
    val deitiesById = deities.associateBy(CatalogEntry::id)
    val charactersById = characters.associateBy(Character::id)
    val deityOptions = resolveAvailableDeityOptions(character, catalog, characters)

    var dialog by rememberSaveable(character.id) { mutableStateOf<DivineDialog?>(null) }
    var deityId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var showGmPowerControls by rememberSaveable(character.id) { mutableStateOf(false) }
    var error by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    val close = { dialog = null }
    val change: ((Character) -> Character) -> Unit = { transform ->
        applyDivineEdit(
            character = character,
            editable = editable,
            transform = transform,
            onChange = onChange,
            onError = { error = it },
            onClose = close,
        )
    }

    DivineSectionPanel(
        character = character,
        context = DivineSectionContext(
            deitiesById = deitiesById,
            charactersById = charactersById,
            patronPresenca = patronPresenca,
            editable = editable,
            canChangeAscension = canChangeAscension,
        ),
        showGmPowerControls = showGmPowerControls,
        error = error,
        actions = DivineSectionActions(
            onToggleGmPowerControls = { showGmPowerControls = !showGmPowerControls },
            onOpenDeity = { deityId = it },
            onOpenDialog = { dialog = it },
            onUnlockTier = { targetTier -> change { DivineAscensionCreation.unlockPromotion(it, targetTier) } },
            onChange = onChange,
        ),
    )

    deitiesById[deityId]?.let { deity ->
        DeityDetailDialog(
            deityId = deity.id,
            campaignId = null,
            session = null,
            canShowGm = false,
            load = { _, _ -> DeityDetailView(deity.toDeityPublicProfile()) },
            onDismiss = { deityId = null },
        )
    }

    if (editable) {
        DivineDialogHost(
            dialog = dialog,
            character = character,
            ascension = ascension,
            effects = effects,
            deityOptions = deityOptions,
            canChangeAscension = canChangeAscension,
            onDismiss = close,
            onChange = change,
        )
    }
}

private data class DivineSectionContext(
    val deitiesById: Map<String, CatalogEntry>,
    val charactersById: Map<String, Character>,
    val patronPresenca: Int?,
    val editable: Boolean,
    val canChangeAscension: Boolean,
)

private data class DivineSectionActions(
    val onToggleGmPowerControls: () -> Unit,
    val onOpenDeity: (String) -> Unit,
    val onOpenDialog: (DivineDialog) -> Unit,
    val onUnlockTier: (DivineTier) -> Unit,
    val onChange: (Character) -> Unit,
)

private fun applyDivineEdit(
    character: Character,
    editable: Boolean,
    transform: (Character) -> Character,
    onChange: (Character) -> Unit,
    onError: (String?) -> Unit,
    onClose: () -> Unit,
) {
    if (!editable) return
    try {
        val next = transform(character)
        if (next != character) onChange(next)
        onError(null)
    } catch (failure: IllegalArgumentException) {
        onError(failure.message)
    }
    onClose()
}

@Composable
private fun DivineSectionPanel(
    character: Character,
    context: DivineSectionContext,
    showGmPowerControls: Boolean,
    error: String?,
    actions: DivineSectionActions,
) {
    val ascension = character.divineAscension
    val runtime = character.divineRuntime
    val effects = character.derivedDivineEffects(context.patronPresenca)
    val currentPillars = character.currentDivinePillars()
    val isDivine = effects.tier != DivineTier.MORTAL

    TechPanel(
        modifier = Modifier.fillMaxWidth().testTag("character_divine_section"),
        accent = DivinePinkAccent,
    ) {
        SectionHeader("DV", stringResource(R.string.character_divine_title))
        DivineSummaryCard(
            character = character,
            ascension = ascension,
            effects = effects,
            deitiesById = context.deitiesById,
            charactersById = context.charactersById,
            onOpenDeity = actions.onOpenDeity,
        )
        if (context.canChangeAscension) {
            DivineAscensionControls(
                tier = effects.tier,
                isDivine = isDivine,
                onUnlock = actions.onUnlockTier,
                onOpenEditor = { actions.onOpenDialog(DivineDialog.ASCENSION) },
                onOpenRollback = { actions.onOpenDialog(DivineDialog.ROLLBACK) },
            )
        }
        if (effects.usesConceptualPillars) {
            DivinePillarsSummary(
                ascension = ascension,
                currentPillars = currentPillars,
                effects = effects,
                divineFate = runtime.divineFate,
            )
        }
        DivineTraitsCard(ascension = ascension, effects = effects)
        DivineIdentityDetailsCard(ascension = ascension)
        if (isDivine) {
            DivineRuntimeStatusCard(
                character = character,
                runtime = runtime,
                effects = effects,
                patronPresenca = context.patronPresenca,
                editable = context.editable,
                onOpenDialog = actions.onOpenDialog,
            )
        }
        if (effects.usesConceptualPillars && context.canChangeAscension) {
            DivineGmPowerControlsCard(
                character = character,
                editable = context.editable,
                canChangeAscension = context.canChangeAscension,
                expanded = showGmPowerControls,
                onToggle = actions.onToggleGmPowerControls,
                onChange = actions.onChange,
            )
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun DivineSummaryCard(
    character: Character,
    ascension: CharacterDivineAscension,
    effects: DerivedDivineEffects,
    deitiesById: Map<String, CatalogEntry>,
    charactersById: Map<String, Character>,
    onOpenDeity: (String) -> Unit,
) {
    SdoInsetCard(accent = DivinePinkAccent, contentPadding = 12.dp, verticalSpacing = 6.dp) {
        SdoMetadataText(
            "CATEGORIA DIVINA // ${effects.mechanicalScale.label.uppercase()}",
            color = DivinePinkAccent,
        )
        SdoCardTitle(
            text = effects.tier.label.uppercase(),
            color = DivinePinkAccent,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            "${stringResource(R.string.character_divine_destiny, character.destiny.current, character.destinyMaximum)} // ${stringResource(R.string.character_divine_session_pd, effects.pdPerSession)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
        val patron = ascension.displayPatronLabel(deitiesById, charactersById)
        if (patron.isNotBlank()) {
            DivineReference(
                label = stringResource(R.string.character_divine_patron, patron),
                deity = deitiesById[ascension.patronDeityId],
                onOpen = onOpenDeity,
            )
        }
    }
}

@Composable
private fun DivineAscensionControls(
    tier: DivineTier,
    isDivine: Boolean,
    onUnlock: (DivineTier) -> Unit,
    onOpenEditor: () -> Unit,
    onOpenRollback: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (tier in setOf(DivineTier.MORTAL, DivineTier.AVATAR, DivineTier.DEMIGOD)) {
            DivineAction(label = R.string.character_divine_unlock_lesser, tag = "unlock_lesser_god") {
                onUnlock(DivineTier.LESSER_GOD)
            }
        } else if (tier == DivineTier.LESSER_GOD) {
            DivineAction(label = R.string.character_divine_unlock_greater, tag = "unlock_greater_god") {
                onUnlock(DivineTier.GREATER_GOD)
            }
        }
        DivineAction(
            label = if (isDivine) R.string.character_divine_edit_ascension else R.string.character_divine_awaken_ascension,
            tag = "ascension",
            onClick = onOpenEditor,
        )
        if (isDivine) {
            SdoOutlinedButton(
                onClick = onOpenRollback,
                modifier = Modifier.fillMaxWidth().testTag("character_divine_rollback"),
            ) {
                Text("Reverter Ascensão (Mestre)", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun DivinePillarsSummary(
    ascension: CharacterDivineAscension,
    currentPillars: DivinePillars,
    effects: DerivedDivineEffects,
    divineFate: DivineFate,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoMetadataText(
                stringResource(R.string.character_divine_pillars).uppercase(),
                color = DivinePinkAccent,
                modifier = Modifier.weight(1f),
            )
            SdoInfoButton(
                title = "Presença & Pilares",
                summary = effects.presencaQualitativeSummary,
                items = divinePillarInfoItems(),
                accent = DivinePinkAccent,
            )
        }
        SdoResponsiveGrid(DivinePillarKind.entries, minItemWidth = 132.dp, maxColumns = 2) { pillar, modifier ->
            SdoInsetCard(
                modifier = modifier.testTag("character_divine_pillar_${pillar.name}"),
                accent = DivinePinkAccent.copy(alpha = 0.65f),
                contentPadding = 10.dp,
                verticalSpacing = 2.dp,
            ) {
                SdoMetadataText(pillar.label.uppercase(), color = DivinePinkAccent)
                Text(
                    "${currentPillars.get(pillar)} / ${ascension.pillars.get(pillar)}",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
        if (divineFate == DivineFate.DEFEATED) {
            Text(stringResource(R.string.character_divine_defeated), color = DivinePinkAccent)
        }
        if (divineFate == DivineFate.SEALED || divineFate == DivineFate.ERASED) {
            Text(stringResource(R.string.character_divine_fate_blocked), color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun DivineTraitsCard(
    ascension: CharacterDivineAscension,
    effects: DerivedDivineEffects,
) {
    val traits = buildList {
        if (effects.immuneToMortalMentalEffects) add(stringResource(R.string.character_divine_mental_immunity))
        if (effects.canReadDarnoScript) add(stringResource(R.string.character_divine_darno_reading))
        if (effects.hasInstantDarnoRunes) add(stringResource(R.string.character_divine_darno_runes, DivineRules.DARNO_INSTANT_RUNE_PD_COST))
        if (effects.darnoEmotionalEchoActive) add(stringResource(R.string.character_divine_darno_echo))
        if (effects.hasMaterialRestriction && ascension.materialRestrictionNote.isNotBlank()) add(ascension.materialRestrictionNote)
    }
    if (traits.isEmpty()) return
    SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.45f), contentPadding = 10.dp, verticalSpacing = 4.dp) {
        traits.forEach { line ->
            Text("• $line", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun DivineIdentityDetailsCard(ascension: CharacterDivineAscension) {
    val identityDetails = listOf(
        R.string.character_divine_domain to ascension.dominio,
        R.string.character_divine_sanctuary to ascension.santuario,
        R.string.character_divine_posture to ascension.postura,
        R.string.character_divine_thought to ascension.linhaDePensamento,
        R.string.character_divine_tabu to ascension.tabu,
    ).filter { it.second.isNotBlank() }
    val hasGift = ascension.heraldGift.name.isNotBlank()
    if (identityDetails.isEmpty() && !hasGift) return
    SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.45f), contentPadding = 10.dp, verticalSpacing = 6.dp) {
        identityDetails.forEach { (label, value) ->
            SdoMetadataText(stringResource(label).uppercase(), color = DivinePinkAccent)
            Text(value, style = MaterialTheme.typography.bodyMedium)
        }
        if (hasGift) {
            DivineHeraldGiftSummary(ascension)
        }
    }
}

@Composable
private fun DivineHeraldGiftSummary(ascension: CharacterDivineAscension) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SdoMetadataText(
            stringResource(
                R.string.character_divine_herald_gift_profile,
                ascension.heraldGift.name,
                ascension.heraldGift.executionKind.label,
            ),
            color = DivinePinkAccent,
        )
        if (ascension.heraldGift.effect.isNotBlank()) {
            Text(ascension.heraldGift.effect, style = MaterialTheme.typography.bodySmall)
        }
        if (ascension.heraldGift.downside.isNotBlank()) {
            Text(
                "Contrapartida: ${ascension.heraldGift.downside}",
                style = MaterialTheme.typography.bodySmall,
                color = DivinePinkAccent,
            )
        }
    }
}

private fun shouldWarnUnknownAvatarAutonomy(
    tier: DivineTier,
    patronPresenca: Int?,
    runtime: CharacterDivineRuntime,
): Boolean {
    val hasAutonomyTrigger = runtime.pdSpentInCurrentScene >= 2 || runtime.tabuViolatedInScene
    return tier == DivineTier.AVATAR && patronPresenca == null && hasAutonomyTrigger
}

@Composable
private fun DivineRuntimeStatusCard(
    character: Character,
    runtime: CharacterDivineRuntime,
    effects: DerivedDivineEffects,
    patronPresenca: Int?,
    editable: Boolean,
    onOpenDialog: (DivineDialog) -> Unit,
) {
    SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.45f), contentPadding = 10.dp, verticalSpacing = 6.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoMetadataText(
                "${stringResource(R.string.character_divine_scene_pd, runtime.pdSpentInCurrentScene)} // ${stringResource(R.string.character_divine_corruption_value, character.corruption.current, effects.corruptionStage.label)}",
                color = DivinePinkAccent,
                modifier = Modifier.weight(1f),
            )
            SdoInfoButton(
                title = "Poderes & Cena Divina",
                items = listOf(
                    SdoInfoItem("Poderes Divinos", stringResource(R.string.character_divine_powers_hint)),
                    SdoInfoItem("Corrupção · ${effects.corruptionStage.label}", effects.corruptionStage.summary),
                ),
                accent = DivinePinkAccent,
            )
        }
        if (shouldWarnUnknownAvatarAutonomy(effects.tier, patronPresenca, runtime)) {
            Text(stringResource(R.string.character_divine_autonomy_unknown), color = DivinePinkAccent)
        }
        effects.avatarAutonomyCheckDc?.let {
            Text(stringResource(R.string.character_divine_autonomy, it), color = DivinePinkAccent)
        }
        if (effects.domainActsBlockedByTabu) {
            Text(stringResource(R.string.character_divine_blocked), color = MaterialTheme.colorScheme.error)
        }
        if (editable) {
            DivineRuntimeActions(
                character = character,
                runtime = runtime,
                effects = effects,
                onOpenDialog = onOpenDialog,
            )
        }
    }
}

@Composable
private fun DivineRuntimeActions(
    character: Character,
    runtime: CharacterDivineRuntime,
    effects: DerivedDivineEffects,
    onOpenDialog: (DivineDialog) -> Unit,
) {
    val hasSceneActivity = runtime.tabuViolatedInScene ||
        runtime.pdSpentInCurrentScene > 0 ||
        runtime.channeledInCurrentScene
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (hasSceneActivity) {
            DivineAction(R.string.character_divine_reset, "reset") { onOpenDialog(DivineDialog.RESET) }
        }
        DivineAction(
            R.string.character_divine_recover,
            "recover",
            effects.canConvertSanityOrAnchorToPd && character.destiny.current < character.destinyMaximum,
        ) { onOpenDialog(DivineDialog.RECOVER) }
        DivineAction(R.string.character_divine_resolve_corruption, "corruption") {
            onOpenDialog(DivineDialog.CORRUPTION)
        }
    }
}

@Composable
private fun DivineGmPowerControlsCard(
    character: Character,
    editable: Boolean,
    canChangeAscension: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onChange: (Character) -> Unit,
) {
    SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.55f), contentPadding = 10.dp, verticalSpacing = 8.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().sdoClickable(onClick = onToggle),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoMetadataText(
                stringResource(R.string.divine_power_title).uppercase(),
                color = DivinePinkAccent,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = DivinePinkAccent,
            )
        }
        if (expanded) {
            CharacterDivinePowerSection(
                character = character,
                editable = editable,
                canChangeAscension = canChangeAscension,
                onChange = onChange,
            )
        }
    }
}

@Composable
private fun DivineDialogHost(
    dialog: DivineDialog?,
    character: Character,
    ascension: CharacterDivineAscension,
    effects: DerivedDivineEffects,
    deityOptions: List<DeityOption>,
    canChangeAscension: Boolean,
    onDismiss: () -> Unit,
    onChange: ((Character) -> Character) -> Unit,
) {
    when (dialog) {
        DivineDialog.ASCENSION -> if (canChangeAscension) {
            CharacterAscensionEditor(ascension, deityOptions, onDismiss) { next ->
                onChange { it.withDivineAscension(next) }
            }
        }
        DivineDialog.ROLLBACK -> if (canChangeAscension) {
            DivineRollbackDialogHost(character, ascension, onDismiss, onChange)
        }
        DivineDialog.RESET -> DivineConfirmation(
            R.string.character_divine_reset,
            stringResource(R.string.character_divine_reset_confirm),
            onDismiss,
        ) { onChange(Character::resetDivineScene) }
        DivineDialog.CORRUPTION -> CharacterCorruptionEditor(character, deityOptions, onDismiss, onChange)
        DivineDialog.RECOVER -> DivineConfirmation(
            R.string.character_divine_recover,
            stringResource(
                if (effects.usesConceptualPillars) R.string.character_divine_recover_anchor
                else R.string.character_divine_recover_sanity,
            ),
            onDismiss,
        ) { onChange(Character::convertVitalityOrAnchorToDestiny) }
        null -> Unit
    }
}

@Composable
private fun DivineRollbackDialogHost(
    character: Character,
    ascension: CharacterDivineAscension,
    onDismiss: () -> Unit,
    onChange: ((Character) -> Character) -> Unit,
) {
    val targets = DivineAscensionCreation.availableRollbackTargets(character)
    if (targets.isEmpty()) return
    DivineRollbackDialog(
        currentTier = ascension.tier,
        targets = targets,
        onDismiss = onDismiss,
        onConfirm = { targetTier ->
            onChange { DivineAscensionCreation.rollbackAscension(it, targetTier) }
        },
    )
}

/**
 * Divine Marks (Arauto / Marcado) shared inside the Conditions tab (`13 CONDIÇÕES`),
 * since carrying a divine mark is mechanically a divine condition on the character.
 */
@Composable
internal fun CharacterDivineMarksConditionPanel(
    character: Character,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    embedded: Boolean = false,
) {
    val deities = catalog.filter { it.kind == CatalogKind.DEITY }.distinctBy(CatalogEntry::id)
    val deitiesById = deities.associateBy(CatalogEntry::id)
    val charactersById = characters.associateBy(Character::id)
    val deityOptions = resolveAvailableDeityOptions(character, catalog, characters)
    val marks = character.divineRuntime.marks
    var editingMarkId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var addingMark by rememberSaveable(character.id) { mutableStateOf(false) }
    var openDeityId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }

    val panelContent: @Composable () -> Unit = {
        if (embedded) {
            SdoMetadataText(
                "${stringResource(R.string.character_divine_marks).uppercase()} // ARAUTOS E VÍNCULOS",
                color = DivinePinkAccent,
            )
        } else {
            SectionHeader("13B", stringResource(R.string.character_divine_marks))
        }
        if (marks.isEmpty()) {
            Text(
                stringResource(R.string.character_divine_no_marks),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        marks.forEachIndexed { index, mark ->
            DivineMarkCard(
                index = index,
                mark = mark,
                deitiesById = deitiesById,
                charactersById = charactersById,
                enabled = enabled,
                onEdit = { editingMarkId = mark.id },
                onOpenDeity = { openDeityId = it },
            )
        }
        if (enabled) {
            DivineAction(R.string.character_divine_add_mark, "add_mark") {
                addingMark = true
            }
        }
    }

    if (embedded) {
        SdoInsetCard(
            modifier = Modifier.fillMaxWidth().testTag("character_divine_marks_section"),
            accent = DivinePinkAccent.copy(alpha = 0.65f),
            contentPadding = 12.dp,
            verticalSpacing = 8.dp,
        ) { panelContent() }
    } else {
        TechPanel(
            modifier = Modifier.fillMaxWidth().testTag("character_divine_marks_section"),
            accent = DivinePinkAccent,
        ) { panelContent() }
    }

    deitiesById[openDeityId]?.let { deity ->
        DeityDetailDialog(
            deityId = deity.id,
            campaignId = null,
            session = null,
            canShowGm = false,
            load = { _, _ -> DeityDetailView(deity.toDeityPublicProfile()) },
            onDismiss = { openDeityId = null },
        )
    }

    if (enabled) {
        DivineMarkEditorHost(
            character = character,
            marks = marks,
            deityOptions = deityOptions,
            addingMark = addingMark,
            editingMarkId = editingMarkId,
            onDismiss = {
                addingMark = false
                editingMarkId = null
            },
            onChange = onChange,
        )
    }
}

@Composable
private fun DivineMarkCard(
    index: Int,
    mark: DivineMark,
    deitiesById: Map<String, CatalogEntry>,
    charactersById: Map<String, Character>,
    enabled: Boolean,
    onEdit: () -> Unit,
    onOpenDeity: (String) -> Unit,
) {
    val deityLabel = mark.displayDeityLabel(deitiesById, charactersById)
    SdoInsetCard(
        accent = DivinePinkAccent.copy(alpha = if (mark.active) 0.85f else 0.35f),
        contentPadding = 12.dp,
        verticalSpacing = 6.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoMetadataText(
                "MARCA ${(index + 1).toString().padStart(2, '0')} // ${if (mark.active) "ÂNCORA ATIVA" else "DORMENTE"}",
                color = DivinePinkAccent,
                modifier = Modifier.weight(1f),
            )
            if (enabled) {
                SdoTextButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("character_divine_edit_mark_${mark.id}"),
                ) {
                    Text("EDITAR", color = DivinePinkAccent)
                }
            }
        }
        SdoCardTitle(
            text = stringResource(R.string.character_divine_mark_reference, mark.kind.label, deityLabel),
            color = DivinePinkAccent,
            style = MaterialTheme.typography.titleMedium,
        )
        deitiesById[mark.deityId]?.let { catalogDeity ->
            DivineReference(
                label = stringResource(R.string.deity_open_detail),
                deity = catalogDeity,
                onOpen = onOpenDeity,
            )
        }
        if (mark.giftName.isNotBlank()) {
            SdoMetadataText(
                stringResource(R.string.character_divine_gift_summary, mark.giftName, mark.executionKind.label),
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        if (mark.effect.isNotBlank()) {
            Text(mark.effect, style = MaterialTheme.typography.bodyMedium)
        }
        if (mark.downside.isNotBlank()) {
            Text(
                "Contrapartida: ${mark.downside}",
                style = MaterialTheme.typography.bodySmall,
                color = DivinePinkAccent,
            )
        }
    }
}

@Composable
private fun DivineMarkEditorHost(
    character: Character,
    marks: List<DivineMark>,
    deityOptions: List<DeityOption>,
    addingMark: Boolean,
    editingMarkId: String?,
    onDismiss: () -> Unit,
    onChange: (Character) -> Unit,
) {
    if (addingMark) {
        CharacterDivineMarkEditor(
            existing = null,
            deities = deityOptions,
            onDismiss = onDismiss,
            onRemove = { onDismiss() },
            onSave = { mark ->
                onChange(character.withAddedDivineMark(mark))
                onDismiss()
            },
        )
        return
    }
    val existing = editingMarkId?.let { id -> marks.firstOrNull { it.id == id } } ?: return
    CharacterDivineMarkEditor(
        existing = existing,
        deities = deityOptions,
        onDismiss = onDismiss,
        onRemove = { id ->
            onChange(character.withRemovedDivineMark(id))
            onDismiss()
        },
        onSave = { mark ->
            onChange(character.withUpdatedDivineMark(mark))
            onDismiss()
        },
    )
}

@Composable
private fun DivineReference(label: String, deity: CatalogEntry?, onOpen: (String) -> Unit) {
    if (deity == null) {
        Text(label, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
    } else {
        SdoOutlinedButton(
            onClick = { onOpen(deity.id) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("character_divine_reference_${deity.id}"),
        ) { Text(label) }
    }
}

@Composable
internal fun DivineAction(label: Int, tag: String, enabled: Boolean = true, onClick: () -> Unit) {
    SdoOutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("character_divine_$tag"),
        enabled = enabled,
    ) { Text(stringResource(label)) }
}

@Composable
internal fun DivineConfirmation(title: Int, message: String, dismiss: () -> Unit, apply: () -> Unit) {
    DivineEditorDialog(title = title, onDismiss = dismiss, onApply = apply) { Text(message) }
}

@Composable
internal fun DivineEditorDialog(
    title: Int,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
    modifier: Modifier = Modifier,
    canApply: Boolean = true,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        modifier = modifier.imePadding(),
        onDismissRequest = onDismiss,
        shape = divineDialogShape(),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(stringResource(title), color = DivinePinkAccent) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { content() }
        },
        confirmButton = {
            SdoButton(
                onClick = onApply,
                enabled = canApply,
                modifier = Modifier.heightIn(min = 48.dp).testTag("character_divine_apply"),
            ) { Text(stringResource(R.string.character_divine_apply)) }
        },
        dismissButton = {
            SdoTextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.character_divine_cancel))
            }
        },
    )
}
