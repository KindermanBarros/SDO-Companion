package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.toMysticAbility
import com.kinderman.sdo.domain.catalog.toStructuredPower
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.DivineLink
import com.kinderman.sdo.domain.model.DivineLinkKind
import com.kinderman.sdo.domain.model.DivineLinkTargetType
import com.kinderman.sdo.domain.model.PowerSourceType
import com.kinderman.sdo.domain.model.eligibleCompanionTargets
import com.kinderman.sdo.domain.model.toCanonicalAbility
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInfoButton
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SdoShapeTokens
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoVisualMode
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.sdoClickable
import java.util.UUID

@Composable
internal fun sharedDivineDialogShape() =
    if (LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE) {
        CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp)
    } else {
        SdoShapeTokens.panel
    }

private data class DivineLinkDraft(
    val targetType: DivineLinkTargetType,
    val targetCharacterId: String?,
    val targetName: String,
    val notes: String,
    val kind: DivineLinkKind,
    val grantedAbilities: List<Ability>,
)

private fun initialDivineLinkDraft(existing: DivineLink?, companions: List<Character>): DivineLinkDraft {
    val defaultType = existing?.targetType ?: if (companions.isNotEmpty()) {
        DivineLinkTargetType.CAMPAIGN_COMPANION
    } else {
        DivineLinkTargetType.MANUAL_NPC
    }
    return DivineLinkDraft(
        targetType = defaultType,
        targetCharacterId = existing?.targetCharacterId?.takeIf(String::isNotBlank) ?: companions.firstOrNull()?.id,
        targetName = existing?.targetName ?: companions.firstOrNull()?.name.orEmpty(),
        notes = existing?.notes.orEmpty(),
        kind = existing?.kind ?: DivineLinkKind.ANCHOR,
        grantedAbilities = existing?.grantedAbilities.orEmpty(),
    )
}

private fun buildSavedDivineLink(
    existing: DivineLink?,
    draft: DivineLinkDraft,
    companions: List<Character>,
): DivineLink {
    val isVessel = existing?.targetType == DivineLinkTargetType.VESSEL
    val resolvedName = resolveLinkTargetName(draft.targetType, draft.targetCharacterId, draft.targetName, companions)
    return DivineLink(
        id = existing?.id ?: UUID.randomUUID().toString(),
        kind = if (isVessel) DivineLinkKind.AVATAR else draft.kind,
        active = existing?.active ?: true,
        targetType = if (isVessel) DivineLinkTargetType.VESSEL else draft.targetType,
        targetCharacterId = draft.targetCharacterId
            .takeIf { draft.targetType == DivineLinkTargetType.CAMPAIGN_COMPANION }
            .orEmpty(),
        targetName = resolvedName,
        notes = draft.notes.trim(),
        grantedAbilities = draft.grantedAbilities,
    )
}

private fun canSaveDivineLink(draft: DivineLinkDraft, companions: List<Character>): Boolean {
    val resolved = resolveLinkTargetName(draft.targetType, draft.targetCharacterId, draft.targetName, companions)
    val companionValid = draft.targetType != DivineLinkTargetType.CAMPAIGN_COMPANION || !draft.targetCharacterId.isNullOrBlank()
    return resolved.isNotBlank() && companionValid
}

@Composable
fun DivineLinkEditorDialog(
    deity: Character,
    characters: List<Character>,
    catalog: List<CatalogEntry>,
    existing: DivineLink?,
    onDismiss: () -> Unit,
    onSave: (DivineLink) -> Unit,
) {
    val companions = remember(deity.id, deity.campaignId, characters) { deity.eligibleCompanionTargets(characters) }
    val grantableCatalog = remember(catalog) {
        catalog.filter { it.kind == CatalogKind.POWER || it.kind == CatalogKind.MAGIC }
    }
    var draft by remember(existing?.id) { mutableStateOf(initialDivineLinkDraft(existing, companions)) }
    var expandedAbilityId by rememberSaveable(existing?.id) { mutableStateOf<String?>(null) }
    var showCatalogPicker by rememberSaveable(existing?.id) { mutableStateOf(false) }
    val dialogTitle = if (existing == null) "Novo Vínculo Divino" else "Editar Vínculo Divino"
    val confirmLabel = if (existing == null) "Salvar Vínculo" else "Atualizar"

    fun appendGranted(ability: Ability) {
        draft = draft.copy(grantedAbilities = draft.grantedAbilities + ability)
        expandedAbilityId = ability.id
    }

    fun removeGranted(id: String) {
        draft = draft.copy(grantedAbilities = draft.grantedAbilities.filterNot { it.id == id })
        if (expandedAbilityId == id) expandedAbilityId = null
    }

    AlertDialog(
        modifier = Modifier.imePadding().testTag("divine_link_editor_dialog"),
        onDismissRequest = onDismiss,
        shape = sharedDivineDialogShape(),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(dialogTitle, color = DivinePinkAccent) },
        text = {
            DivineLinkEditorBody(
                deityName = deity.name,
                isVessel = existing?.targetType == DivineLinkTargetType.VESSEL,
                draft = draft,
                companions = companions,
                expandedAbilityId = expandedAbilityId,
                hasCatalogEntries = grantableCatalog.isNotEmpty(),
                onDraftChange = { draft = it },
                onToggleExpand = { id -> expandedAbilityId = id.takeUnless { it == expandedAbilityId } },
                onAddManual = { kind -> appendGranted(DivineLink.defaultGrantedAbility(kind, deity.name)) },
                onOpenCatalog = { showCatalogPicker = true },
                onRemoveAbility = ::removeGranted,
            )
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("Cancelar") } },
        confirmButton = {
            SdoButton(
                onClick = { onSave(buildSavedDivineLink(existing, draft, companions)) },
                enabled = canSaveDivineLink(draft, companions),
                modifier = Modifier.testTag("divine_link_save_btn"),
            ) {
                Text(confirmLabel)
            }
        },
    )

    if (showCatalogPicker) {
        DivineGrantedCatalogPickerDialog(
            entries = grantableCatalog,
            onDismiss = { showCatalogPicker = false },
            onSelect = { entry ->
                convertCatalogEntryToGrantedAbility(deity, entry)?.let(::appendGranted)
                showCatalogPicker = false
            },
        )
    }
}

@Composable
private fun DivineLinkEditorBody(
    deityName: String,
    isVessel: Boolean,
    draft: DivineLinkDraft,
    companions: List<Character>,
    expandedAbilityId: String?,
    hasCatalogEntries: Boolean,
    onDraftChange: (DivineLinkDraft) -> Unit,
    onToggleExpand: (String) -> Unit,
    onAddManual: (AbilityKind) -> Unit,
    onOpenCatalog: () -> Unit,
    onRemoveAbility: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 500.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!isVessel) {
            DivineLinkTargetSelector(
                targetType = draft.targetType,
                targetCharacterId = draft.targetCharacterId,
                targetName = draft.targetName,
                companions = companions,
                onTargetTypeChange = { next -> onDraftChange(withSelectedTargetType(draft, next, companions)) },
                onSelectCompanion = { c -> onDraftChange(draft.copy(targetCharacterId = c.id, targetName = c.name)) },
                onTargetNameChange = { name -> onDraftChange(draft.copy(targetName = name)) },
            )
            DivineLinkKindSelector(selected = draft.kind, onSelect = { onDraftChange(draft.copy(kind = it)) })
        } else {
            TelemetryTag("RECEPTÁCULO FÍSICO // AVATAR (2 PRESENÇA)", DivineGoldAccent)
        }
        SheetTextField(
            label = "Papel / pacto do vínculo (opcional)",
            value = draft.notes,
            multiline = true,
            modifier = Modifier.testTag("divine_link_notes_field"),
            onValue = { onDraftChange(draft.copy(notes = it)) },
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DivineGrantedAbilitiesEditor(
            deityName = deityName,
            grantedAbilities = draft.grantedAbilities,
            expandedAbilityId = expandedAbilityId,
            hasCatalogEntries = hasCatalogEntries,
            onToggleExpand = onToggleExpand,
            onAddManual = onAddManual,
            onOpenCatalog = onOpenCatalog,
            onUpdateAbility = { updated ->
                onDraftChange(
                    draft.copy(grantedAbilities = draft.grantedAbilities.map { if (it.id == updated.id) updated else it }),
                )
            },
            onRemoveAbility = onRemoveAbility,
        )
    }
}

private fun withSelectedTargetType(
    draft: DivineLinkDraft,
    next: DivineLinkTargetType,
    companions: List<Character>,
): DivineLinkDraft = when (next) {
    DivineLinkTargetType.CAMPAIGN_COMPANION -> {
        val chosen = companions.firstOrNull { it.id == draft.targetCharacterId } ?: companions.firstOrNull()
        draft.copy(
            targetType = next,
            targetCharacterId = chosen?.id,
            targetName = chosen?.name ?: draft.targetName,
        )
    }
    DivineLinkTargetType.MANUAL_NPC -> {
        val wasCompanionName = companions.any { it.id == draft.targetCharacterId && it.name == draft.targetName }
        draft.copy(
            targetType = next,
            targetCharacterId = null,
            targetName = if (wasCompanionName) "" else draft.targetName,
        )
    }
    DivineLinkTargetType.VESSEL -> draft.copy(targetType = next, targetCharacterId = null)
}

private fun resolveLinkTargetName(
    targetType: DivineLinkTargetType,
    targetCharacterId: String?,
    targetName: String,
    companions: List<Character>,
): String = when (targetType) {
    DivineLinkTargetType.VESSEL -> targetName.ifBlank { "Receptáculo Físico" }
    DivineLinkTargetType.CAMPAIGN_COMPANION -> companions
        .firstOrNull { it.id == targetCharacterId }
        ?.name
        ?.trim()
        ?.ifBlank { targetName.trim() }
        ?: targetName.trim()
    DivineLinkTargetType.MANUAL_NPC -> targetName.trim()
}

private fun convertCatalogEntryToGrantedAbility(deity: Character, entry: CatalogEntry): Ability? =
    runCatching {
        val base = when (entry.kind) {
            CatalogKind.POWER -> entry.toStructuredPower(PowerSourceType.NARRATIVE, entry.id).toCanonicalAbility()
            CatalogKind.MAGIC -> entry.toMysticAbility(deity).toCanonicalAbility()
            else -> return null
        }
        if (base.kind !in DivineLink.allowedGrantedKinds) return null
        base.copy(id = "divine-grant:${UUID.randomUUID()}")
    }.getOrNull()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineLinkTargetSelector(
    targetType: DivineLinkTargetType,
    targetCharacterId: String?,
    targetName: String,
    companions: List<Character>,
    onTargetTypeChange: (DivineLinkTargetType) -> Unit,
    onSelectCompanion: (Character) -> Unit,
    onTargetNameChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SdoMetadataText("ALVO DO VÍNCULO", color = DivineGoldAccent)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SdoFilterChip(
                label = "Companheiro de mesa",
                selected = targetType == DivineLinkTargetType.CAMPAIGN_COMPANION,
                onClick = { onTargetTypeChange(DivineLinkTargetType.CAMPAIGN_COMPANION) },
                modifier = Modifier.testTag("divine_link_target_type_companion"),
            )
            SdoFilterChip(
                label = "NPC / Criatura",
                selected = targetType == DivineLinkTargetType.MANUAL_NPC,
                onClick = { onTargetTypeChange(DivineLinkTargetType.MANUAL_NPC) },
                modifier = Modifier.testTag("divine_link_target_type_npc"),
            )
        }
        if (targetType == DivineLinkTargetType.CAMPAIGN_COMPANION) {
            DivineCompanionPicker(companions = companions, selectedId = targetCharacterId, onSelect = onSelectCompanion)
        } else {
            SheetTextField(
                label = "Nome do NPC ou criatura",
                value = targetName,
                modifier = Modifier.testTag("divine_link_target_name"),
                onValue = onTargetNameChange,
            )
        }
    }
}

@Composable
private fun DivineCompanionPicker(
    companions: List<Character>,
    selectedId: String?,
    onSelect: (Character) -> Unit,
) {
    if (companions.isEmpty()) {
        Text(
            "Sem companheiros nesta campanha. Use \"NPC / Criatura\".",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        companions.forEach { companion ->
            val selected = companion.id == selectedId
            SdoInsetCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("divine_link_companion_${companion.id}")
                    .sdoClickable { onSelect(companion) },
                accent = if (selected) DivineGoldAccent else MaterialTheme.colorScheme.outlineVariant,
                contentPadding = 10.dp,
                verticalSpacing = 2.dp,
            ) {
                SdoCardTitle(
                    companion.name.ifBlank { "Personagem sem nome" },
                    color = if (selected) DivineGoldAccent else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall,
                )
                SdoMetadataText(
                    listOf(companion.race, "NV.${companion.level}")
                        .filter(String::isNotBlank)
                        .joinToString(" // ")
                        .ifBlank { "Companheiro de campanha" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineLinkKindSelector(
    selected: DivineLinkKind,
    onSelect: (DivineLinkKind) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SdoMetadataText("GRAU DO VÍNCULO (PRESENÇA)", color = DivinePinkAccent)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DivineLinkKind.entries.forEach { option ->
                SdoFilterChip(
                    label = "${option.label} (${option.capacityCost})",
                    selected = selected == option,
                    onClick = { onSelect(option) },
                    modifier = Modifier.testTag("divine_link_kind_${option.name}"),
                )
            }
        }
    }
}

@Composable
private fun DivineGrantedAbilitiesEditor(
    deityName: String,
    grantedAbilities: List<Ability>,
    expandedAbilityId: String?,
    hasCatalogEntries: Boolean,
    onToggleExpand: (String) -> Unit,
    onAddManual: (AbilityKind) -> Unit,
    onOpenCatalog: () -> Unit,
    onUpdateAbility: (Ability) -> Unit,
    onRemoveAbility: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoMetadataText(
                "DÁDIVAS (PODERES E MAGIAS)",
                color = DivineGoldAccent,
                modifier = Modifier.weight(1f),
            )
            SdoInfoButton(
                title = "Dádivas do Vínculo",
                message = "Poderes e Magias concedidos por ${deityName.ifBlank { "esta deidade" }} ao alvo vinculado, criados ou importados no molde oficial de habilidades.",
                accent = DivineGoldAccent,
            )
        }
        DivineGrantedAbilityAddRow(
            hasCatalogEntries = hasCatalogEntries,
            onAddPower = { onAddManual(AbilityKind.POWER) },
            onAddSpell = { onAddManual(AbilityKind.SPELL) },
            onOpenCatalog = onOpenCatalog,
        )
        if (grantedAbilities.isEmpty()) {
            Text(
                "Nenhuma dádiva adicionada.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            grantedAbilities.forEach { ability ->
                DivineGrantedAbilityCard(
                    ability = ability,
                    expanded = expandedAbilityId == ability.id,
                    onToggleExpand = { onToggleExpand(ability.id) },
                    onUpdate = onUpdateAbility,
                    onRemove = { onRemoveAbility(ability.id) },
                )
            }
        }
    }
}

@Composable
private fun DivineGrantedAbilityAddRow(
    hasCatalogEntries: Boolean,
    onAddPower: () -> Unit,
    onAddSpell: () -> Unit,
    onOpenCatalog: () -> Unit,
) {
    val actions = buildList {
        add(Triple("+ Poder", "divine_link_add_power", onAddPower))
        add(Triple("+ Magia", "divine_link_add_spell", onAddSpell))
        if (hasCatalogEntries) add(Triple("Do catálogo", "divine_link_add_catalog", onOpenCatalog))
    }
    SdoResponsiveGrid(
        items = actions,
        minItemWidth = 108.dp,
        maxColumns = 2,
        horizontalSpacing = 8.dp,
        verticalSpacing = 8.dp,
    ) { (label, tag, action), itemModifier ->
        SdoOutlinedButton(onClick = action, modifier = itemModifier.testTag(tag)) { Text(label) }
    }
}

@Composable
private fun DivineGrantedAbilityCard(
    ability: Ability,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onUpdate: (Ability) -> Unit,
    onRemove: () -> Unit,
) {
    val accent = if (ability.kind == AbilityKind.SPELL) DivinePinkAccent else DivineGoldAccent
    SdoInsetCard(accent = accent, contentPadding = 10.dp, verticalSpacing = 8.dp) {
        DivineGrantedAbilityHeader(
            ability = ability,
            accent = accent,
            expanded = expanded,
            onToggleExpand = onToggleExpand,
            onRemove = onRemove,
        )
        if (expanded) {
            CanonicalAbilityFormFields(
                ability = ability,
                allowedKinds = DivineLink.allowedGrantedKinds,
                editable = true,
                onUpdate = onUpdate,
            )
        } else if (ability.effect.isNotBlank()) {
            Text(
                ability.effect,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineGrantedAbilityHeader(
    ability: Ability,
    accent: androidx.compose.ui.graphics.Color,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().sdoClickable(onClick = onToggleExpand),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TelemetryTag(ability.kind.label, accent)
            }
            SdoCardTitle(ability.name.ifBlank { "Dádiva sem nome" }, style = MaterialTheme.typography.titleSmall)
            SdoMetadataText(ability.compactSummary(), color = MaterialTheme.colorScheme.secondary)
        }
        Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            if (expanded) "Recolher dádiva" else "Expandir dádiva",
        )
        RemoveButton(true, "Remover dádiva", onClick = onRemove)
    }
}

private fun filterGrantableCatalog(
    entries: List<CatalogEntry>,
    query: String,
    filterKind: CatalogKind?,
): List<CatalogEntry> = entries.filter { entry ->
    val kindOk = filterKind == null || entry.kind == filterKind
    val textOk = query.isBlank() ||
        entry.name.contains(query, ignoreCase = true) ||
        entry.description.contains(query, ignoreCase = true)
    kindOk && textOk
}.take(60)

@Composable
private fun DivineGrantedCatalogPickerDialog(
    entries: List<CatalogEntry>,
    onDismiss: () -> Unit,
    onSelect: (CatalogEntry) -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    var filterKind by rememberSaveable { mutableStateOf<CatalogKind?>(null) }
    val filtered = remember(entries, search, filterKind) {
        filterGrantableCatalog(entries, search.trim(), filterKind)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = sharedDivineDialogShape(),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Catálogo de Poderes e Magias", color = DivineGoldAccent) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SheetTextField(label = "Buscar poder ou magia", value = search, onValue = { search = it })
                DivineGrantedCatalogFilterBar(selected = filterKind, onSelect = { filterKind = it })
                DivineGrantedCatalogList(
                    entries = filtered,
                    onSelect = onSelect,
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                )
            }
        },
        confirmButton = { SdoTextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineGrantedCatalogFilterBar(
    selected: CatalogKind?,
    onSelect: (CatalogKind?) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SdoFilterChip(label = "Todos", selected = selected == null, onClick = { onSelect(null) })
        SdoFilterChip(
            label = "Poderes",
            selected = selected == CatalogKind.POWER,
            onClick = { onSelect(CatalogKind.POWER) },
        )
        SdoFilterChip(
            label = "Magias",
            selected = selected == CatalogKind.MAGIC,
            onClick = { onSelect(CatalogKind.MAGIC) },
        )
    }
}

@Composable
private fun DivineGrantedCatalogList(
    entries: List<CatalogEntry>,
    onSelect: (CatalogEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (entries.isEmpty()) {
            Text(
                "Nenhum poder ou magia encontrado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            entries.forEach { entry ->
                DivineGrantedCatalogEntryCard(entry = entry, onSelect = { onSelect(entry) })
            }
        }
    }
}

@Composable
private fun DivineGrantedCatalogEntryCard(
    entry: CatalogEntry,
    onSelect: () -> Unit,
) {
    val isMagic = entry.kind == CatalogKind.MAGIC
    val accent = if (isMagic) DivinePinkAccent else DivineGoldAccent
    SdoInsetCard(
        modifier = Modifier.fillMaxWidth().sdoClickable(onClick = onSelect),
        accent = accent,
        contentPadding = 10.dp,
        verticalSpacing = 4.dp,
    ) {
        TelemetryTag(if (isMagic) "MAGIA" else "PODER", accent)
        SdoCardTitle(entry.name, style = MaterialTheme.typography.titleSmall)
        if (entry.description.isNotBlank()) {
            Text(
                entry.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
        }
    }
}
