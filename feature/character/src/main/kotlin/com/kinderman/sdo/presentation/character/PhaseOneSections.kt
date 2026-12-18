package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import com.kinderman.sdo.ui.SdoSwitch
import androidx.compose.material3.Text
import com.kinderman.sdo.ui.SdoTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.domain.catalog.previewPathChange
import com.kinderman.sdo.domain.catalog.toStructuredPower
import com.kinderman.sdo.domain.catalog.withStructuredPathPreset
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.Power
import com.kinderman.sdo.domain.model.PowerSourceType
import com.kinderman.sdo.domain.model.SpecialKnowledge
import com.kinderman.sdo.domain.model.AbilityCostType
import com.kinderman.sdo.domain.model.AbilityDuration
import com.kinderman.sdo.domain.model.AbilityExecution
import com.kinderman.sdo.domain.model.AbilityModifier
import com.kinderman.sdo.domain.model.AbilityModifierTarget
import com.kinderman.sdo.domain.model.AbilityRange
import com.kinderman.sdo.domain.model.AbilityResistance
import com.kinderman.sdo.domain.model.AbilitySource
import com.kinderman.sdo.domain.model.AbilityTimeUnit
import com.kinderman.sdo.domain.model.formattedAbilityCost
import com.kinderman.sdo.domain.model.formattedAbilityExecution
import com.kinderman.sdo.domain.model.withAddedPower
import com.kinderman.sdo.domain.model.withUpdatedPower
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.TechPanel

internal val LocalAcquiredKnowledgeTargets = compositionLocalOf { emptyList<String>() }

@Composable
internal fun PhaseOnePathSection(
    character: Character,
    catalog: List<CatalogEntry>,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    var selecting by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<CatalogEntry?>(null) }
    var editing by rememberSaveable(character.id) { mutableStateOf(character.pathName.isBlank()) }
    val showEditor = enabled && editing
    TechPanel(accent = MaterialTheme.colorScheme.error) {
        SectionShowcaseHeader(
            index = "07",
            title = "Caminho",
            subtitle = "CAMINHO DO PERSONAGEM",
            editing = editing,
            enabled = enabled,
            onToggle = { editing = !editing },
        )
        if (showEditor) {
            SheetTextField("Nome do Caminho", character.pathName, enabled = enabled, fieldKey = "path/name") { onChange(character.copy(pathName = it)) }
            AddButton("Preencher pelo catálogo", enabled && catalog.isNotEmpty()) { selecting = true }
            SheetTextField("Lema", character.pathMotto, enabled = enabled, fieldKey = "path/motto") { onChange(character.copy(pathMotto = it)) }
            Text("PALAVRAS-CHAVE // 3", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            character.pathKeywords.forEachIndexed { index, keyword ->
                SheetTextField("Palavra-chave ${index + 1}", keyword, enabled = enabled, fieldKey = "path/keyword/$index") {
                    onChange(character.copy(pathKeywords = character.pathKeywords.replace(index, it)))
                }
            }
            Text("PILARES // 3", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            character.pathPillars.forEachIndexed { index, pillar ->
                SheetTextField("Pilar ${index + 1}", pillar, multiline = true, enabled = enabled, fieldKey = "path/pillar/$index") {
                    onChange(character.copy(pathPillars = character.pathPillars.replace(index, it)))
                }
            }
        } else {
            PathReadOnlyShowcase(character)
        }
    }
    if (selecting) {
        CatalogPickerDialog("SELECIONAR CAMINHO", catalog, { selecting = false }) { entry ->
            pending = entry
            selecting = false
        }
    }
    pending?.let { entry ->
        val preview = character.previewPathChange(entry)
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("TROCAR CAMINHO // ${entry.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("SERÃO REMOVIDOS // ${preview.removed.size}", color = MaterialTheme.colorScheme.error)
                    preview.removed.forEach { Text("− ${it.name}", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    Text("SERÃO ADICIONADOS // ${preview.added.size}", color = MaterialTheme.colorScheme.primary)
                    preview.added.forEach { Text("+ ${it.name}", color = MaterialTheme.colorScheme.onSurface) }
                    Text("Poderes raciais, de itens, Conhecimentos, recompensas narrativas e registros manuais são preservados.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                SdoTextButton(onClick = {
                    onChange(character.withStructuredPathPreset(entry))
                    pending = null
                }) { Text("CONFIRMAR") }
            },
            dismissButton = { SdoTextButton(onClick = { pending = null }) { Text("CANCELAR") } },
        )
    }
}

@Composable
private fun PathReadOnlyShowcase(character: Character) {
    val pathName = character.pathName.trim()
    val motto = character.pathMotto.trim()
    val keywords = character.pathKeywords.map { it.trim() }.filter { it.isNotEmpty() }
    val pillars = character.pathPillars.map { it.trim() }.filter { it.isNotEmpty() }

    SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 8.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = pathName.ifBlank { "Caminho não definido" },
                color = if (pathName.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.titleLarge,
            )
            if (motto.isNotBlank()) {
                Text(
                    text = "“$motto”",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (keywords.isNotEmpty()) {
                SdoMetadataText(
                    "PALAVRAS-CHAVE",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                com.kinderman.sdo.ui.SdoResponsiveGrid(keywords, minItemWidth = 140.dp) { keyword, modifier ->
                    SdoInsetCard(
                        modifier = modifier,
                        contentPadding = 10.dp,
                    ) {
                        Text(
                            text = keyword,
                            color = MaterialTheme.colorScheme.tertiary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
            if (pillars.isNotEmpty()) {
                SdoMetadataText(
                    "PILARES",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    pillars.forEachIndexed { index, pillar ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "${(index + 1).toString().padStart(2, '0')}.",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge,
                            )
                            Text(
                                text = pillar,
                                color = MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

private val nonInitialPowerSources = setOf(
    PowerSourceType.RACE,
    PowerSourceType.PATH,
    PowerSourceType.KNOWLEDGE,
    PowerSourceType.ITEM,
)

private fun Character.initialPowerCount(): Int = powers.count { it.sourceType !in nonInitialPowerSources }

private fun canSelectCatalogPower(character: Character, entry: CatalogEntry, selectionLimit: Int?): Boolean {
    val withinLimit = selectionLimit == null || character.initialPowerCount() < selectionLimit
    val allowedDuplicate = entry.repeatable || character.powers.none { it.catalogEntryId == entry.id }
    return withinLimit && allowedDuplicate
}

@Composable
internal fun PhaseOnePowerSection(
    character: Character,
    catalog: List<CatalogEntry>,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    selectionLimit: Int? = null,
) {
    var selecting by remember { mutableStateOf(false) }
    var expandedPowerId by remember(character.id) { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    fun applyPowerChange(block: () -> Character) {
        runCatching(block).onSuccess(onChange).onFailure {
            android.widget.Toast.makeText(context, it.message, android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val selectedInitialPowers = character.initialPowerCount()
    val canAddPower = selectionLimit == null || selectedInitialPowers < selectionLimit

    TechPanel(accent = MaterialTheme.colorScheme.primary) {
        SectionHeader("08", "Poderes")
        Text("REGISTROS // ${character.powers.size}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        selectionLimit?.let { limit ->
            Text("PODERES INICIAIS // $selectedInitialPowers / $limit", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
            Text("Poderes raciais não entram neste limite.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (character.powers.isEmpty()) {
            Text(
                "Nenhum poder registrado. Selecione um padrão do catálogo ou crie um registro manual.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        character.powers.forEachIndexed { index, power ->
            StructuredPowerEditor(
                index = index,
                power = power,
                character = character,
                enabled = enabled,
                expanded = expandedPowerId == power.id,
                onToggle = { expandedPowerId = power.id.takeUnless { it == expandedPowerId } },
                onRemove = {
                    if (expandedPowerId == power.id) expandedPowerId = null
                    onChange(character.copy(powers = character.powers.filterNot { it.id == power.id }))
                },
                onValue = { value -> applyPowerChange { character.withUpdatedPower(value.copy(revision = power.revision + 1)) } },
            )
        }
        AddButton("Selecionar poder do catálogo", enabled && canAddPower && catalog.isNotEmpty()) { selecting = true }
        AddButton("Adicionar poder manualmente", enabled && canAddPower) {
            val power = Power(sourceType = PowerSourceType.MANUAL)
            expandedPowerId = power.id
            applyPowerChange { character.withAddedPower(power) }
        }
    }
    if (selecting) {
        CatalogPickerDialog(
            title = "SELECIONAR PODER",
            entries = catalog,
            onDismiss = { selecting = false },
            alreadyAddedCatalogIds = character.powers.mapNotNull { it.catalogEntryId.takeIf(String::isNotBlank) }.toSet(),
            onSelect = { entry ->
                if (canSelectCatalogPower(character, entry, selectionLimit)) {
                    val power = entry.toStructuredPower()
                    expandedPowerId = power.id
                    applyPowerChange { character.withAddedPower(power) }
                }
                selecting = false
            },
        )
    }
}

@Composable
private fun StructuredPowerEditor(
    index: Int,
    power: Power,
    character: Character,
    enabled: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
    onValue: (Power) -> Unit,
) {
    SdoInsetCard(accent = MaterialTheme.colorScheme.primary) {
        StructuredPowerHeader(
            index = index,
            power = power,
            enabled = enabled,
            expanded = expanded,
            onToggle = onToggle,
            onRemove = onRemove,
        )
        if (!expanded) {
            Text(
                power.effect.ifBlank { "Sem efeito descrito." },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 3,
            )
            return@SdoInsetCard
        }
        SheetTextField("Nome", power.name, enabled = enabled, fieldKey = "powers/${power.id}/name") {
            onValue(power.copy(name = it))
        }
        StructuredPowerSourceFields(power = power, character = character, enabled = enabled, onValue = onValue)
        StructuredPowerCostAndExecutionFields(power = power, enabled = enabled, onValue = onValue)
        SheetTextField("Alvo / Área (opcional)", power.targetArea, enabled = enabled, fieldKey = "powers/${power.id}/targetArea") {
            onValue(power.copy(targetArea = it))
        }
        if (power.executionType != AbilityExecution.PASSIVE) {
            StructuredPowerDurationFields(power = power, enabled = enabled, onValue = onValue)
        }
        AbilityAvailabilityEditor(power.favorite, power.available, enabled) { favorite, available ->
            onValue(power.copy(favorite = favorite, available = available))
        }
        StructuredPowerPassiveAndEffectSection(power = power, character = character, enabled = enabled, onValue = onValue)
    }
}

@Composable
private fun StructuredPowerHeader(
    index: Int,
    power: Power,
    enabled: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(
                power.name.ifBlank { "PODER ${(index + 1).toString().padStart(2, '0')}" },
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                listOf(
                    power.canonicalSource.label,
                    formattedAbilityExecution(power.executionType, power.timeValue, power.timeUnit),
                    formattedAbilityCost(power.costType, power.costValue),
                ).joinToString(" // "),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        SdoTextButton(onClick = onToggle) { Text(if (expanded) "FECHAR" else "EDITAR") }
        RemoveButton(
            enabled && power.sourceType != PowerSourceType.RACE && power.sourceType != PowerSourceType.PATH,
            "Remover poder",
            onClick = onRemove,
        )
    }
}

@Composable
private fun StructuredPowerSourceFields(
    power: Power,
    character: Character,
    enabled: Boolean,
    onValue: (Power) -> Unit,
) {
    val knowledges = character.learnedKnowledges + character.arcaneKnowledges + character.battleTechniques
    val sourceOptions = AbilitySource.entries.filterNot { it == AbilitySource.KNOWLEDGE && knowledges.isEmpty() }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ChoiceField("Fonte", power.canonicalSource, sourceOptions, enabled, display = { it.label }) { source ->
            val selectedKnowledge = knowledges.firstOrNull()
            val selectedItem = character.inventory.firstOrNull { it.linkedAshId.isBlank() }
            onValue(
                power.copy(
                    canonicalSource = source,
                    knowledgeId = selectedKnowledge?.id.orEmpty().takeIf { source == AbilitySource.KNOWLEDGE }.orEmpty(),
                    knowledgeLevel = if (source == AbilitySource.KNOWLEDGE) 0 else null,
                    linkedItemId = selectedItem?.id.orEmpty().takeIf { source == AbilitySource.ITEM }.orEmpty(),
                    active = false,
                ),
            )
        }
        if (power.canonicalSource == AbilitySource.KNOWLEDGE) {
            StructuredPowerKnowledgeLinkFields(power, knowledges, enabled, onValue)
        }
        if (power.canonicalSource == AbilitySource.ITEM) {
            StructuredPowerItemLinkFields(power, character, enabled, onValue)
        }
    }
}

@Composable
private fun StructuredPowerKnowledgeLinkFields(
    power: Power,
    knowledges: List<SpecialKnowledge>,
    enabled: Boolean,
    onValue: (Power) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (knowledges.isEmpty()) {
            Text("Adicione um Conhecimento à ficha antes de selecionar esta fonte.", color = MaterialTheme.colorScheme.error)
        } else {
            val selected = knowledges.firstOrNull { it.id == power.knowledgeId } ?: knowledges.first()
            ChoiceField("Conhecimento", selected, knowledges, enabled, display = { it.name }) {
                onValue(power.copy(knowledgeId = it.id, knowledgeLevel = (power.knowledgeLevel ?: 0).coerceIn(0, it.value)))
            }
            ChoiceField("Nível", (power.knowledgeLevel ?: 0).coerceIn(0, selected.value), (0..selected.value).toList(), enabled) {
                onValue(power.copy(knowledgeId = selected.id, knowledgeLevel = it))
            }
        }
    }
}

@Composable
private fun StructuredPowerItemLinkFields(
    power: Power,
    character: Character,
    enabled: Boolean,
    onValue: (Power) -> Unit,
) {
    val items = character.inventory.filter { it.linkedAshId.isBlank() }
    Column(Modifier.fillMaxWidth()) {
        if (items.isEmpty()) {
            Text("Adicione um item ao inventário antes de vincular o poder.", color = MaterialTheme.colorScheme.error)
        } else {
            val selectedId = power.linkedItemId.takeIf { id -> items.any { it.id == id } } ?: items.first().id
            ChoiceField(
                "Item",
                selectedId,
                items.map { it.id },
                enabled,
                display = { id -> items.firstOrNull { it.id == id }?.name.orEmpty() },
            ) { onValue(power.copy(linkedItemId = it, active = false)) }
        }
    }
}

private fun powerCostOptions(destinyEligible: Boolean): List<AbilityCostType> = buildList {
    add(AbilityCostType.ENERGY)
    add(AbilityCostType.LIFE)
    add(AbilityCostType.SANITY)
    if (destinyEligible) add(AbilityCostType.DESTINY)
}

private fun Power.withDestinyEligibility(eligible: Boolean): Power = copy(
    destinyCostEligible = eligible,
    costType = if (!eligible && costType == AbilityCostType.DESTINY) AbilityCostType.ENERGY else costType,
)

private fun Power.withExecutionType(value: AbilityExecution, costOptions: List<AbilityCostType>): Power {
    val isPassive = value == AbilityExecution.PASSIVE
    val nextCostType = if (isPassive) AbilityCostType.ENERGY else costType.takeIf { it in costOptions } ?: AbilityCostType.ENERGY
    val nextCostValue = if (isPassive) 0 else costValue.coerceAtLeast(1)
    return copy(executionType = value, action = value.label, costType = nextCostType, costValue = nextCostValue)
}

@Composable
private fun StructuredPowerCostAndExecutionFields(
    power: Power,
    enabled: Boolean,
    onValue: (Power) -> Unit,
) {
    val costOptions = powerCostOptions(power.destinyCostEligible)
    val nonPassive = power.executionType != AbilityExecution.PASSIVE
    val costEnabled = enabled && nonPassive
    val selectedCostType = power.costType.takeIf { it in costOptions } ?: AbilityCostType.ENERGY
    val displayedCostValue = if (nonPassive) power.costValue else 0

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        PowerDestinyEligibilityRow(
            checked = power.destinyCostEligible,
            enabled = enabled,
            onCheckChange = { eligible -> onValue(power.withDestinyEligibility(eligible)) },
        )
        TwoFields(
            { field ->
                ChoiceField("Custo", selectedCostType, costOptions, costEnabled, field, display = { it.label }) { value ->
                    onValue(power.copy(costType = value))
                }
            },
            { field ->
                IntegerField("Valor do custo", displayedCostValue, costEnabled, field) { value ->
                    onValue(power.copy(costValue = value.coerceAtLeast(1)))
                }
            },
        )
        TwoFields(
            { field ->
                ChoiceField("Execução", power.executionType, AbilityExecution.entries, enabled, field, display = { it.label }) { value ->
                    onValue(power.withExecutionType(value, costOptions))
                }
            },
            { field ->
                ChoiceField("Alcance", power.rangeType, AbilityRange.entries, enabled, field, display = { it.label }) { value ->
                    onValue(power.copy(rangeType = value, range = value.label))
                }
            },
        )
        if (power.executionType == AbilityExecution.TIME) {
            TwoFields(
                { field -> IntegerField("Tempo de execução", power.timeValue, enabled, field) { value -> onValue(power.copy(timeValue = value.coerceAtLeast(0))) } },
                { field -> ChoiceField("Unidade", power.timeUnit, AbilityTimeUnit.entries, enabled, field, display = { it.label }) { value -> onValue(power.copy(timeUnit = value)) } },
            )
        }
    }
}

@Composable
private fun PowerDestinyEligibilityRow(
    checked: Boolean,
    enabled: Boolean,
    onCheckChange: (Boolean) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onCheckChange, enabled = enabled)
        Text(
            "Poder divino ou ligado a sorte, Destino, probabilidades ou porcentagens (permite PD)",
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun StructuredPowerDurationFields(
    power: Power,
    enabled: Boolean,
    onValue: (Power) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        TwoFields(
            { field -> ChoiceField("Duração", power.durationType, AbilityDuration.entries, enabled, field, display = { it.label }) { value -> onValue(power.copy(durationType = value, duration = value.label)) } },
            { field -> ChoiceField("Resistência", power.resistance, AbilityResistance.entries, enabled, field, display = { it.label }) { value -> onValue(power.copy(resistance = value)) } },
        )
        if (power.durationType == AbilityDuration.TURNS) {
            IntegerField("Quantidade de turnos", power.durationValue, enabled) { value -> onValue(power.copy(durationValue = value.coerceAtLeast(0))) }
        }
        if (power.durationType == AbilityDuration.TIME) {
            TwoFields(
                { field -> IntegerField("Tempo de duração", power.durationValue, enabled, field) { value -> onValue(power.copy(durationValue = value.coerceAtLeast(0))) } },
                { field -> ChoiceField("Unidade da duração", power.durationUnit, listOf(AbilityTimeUnit.HOURS, AbilityTimeUnit.DAYS), enabled, field, display = { it.label }) { value -> onValue(power.copy(durationUnit = value)) } },
            )
        }
    }
}

@Composable
private fun StructuredPowerPassiveAndEffectSection(
    power: Power,
    character: Character,
    enabled: Boolean,
    onValue: (Power) -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (power.executionType == AbilityExecution.PASSIVE) {
            Row(Modifier.fillMaxWidth()) {
                Checkbox(power.grantsPermanentBonus, { onValue(power.copy(grantsPermanentBonus = it)) }, enabled = enabled)
                Text("Concede bônus permanente", modifier = Modifier.weight(1f))
                if (power.canonicalSource != AbilitySource.ITEM) {
                    SdoSwitch(power.active, { onValue(power.copy(active = it)) }, enabled = enabled)
                }
            }
            if (power.grantsPermanentBonus) {
                power.modifiers.forEachIndexed { modifierIndex, modifier ->
                    PowerModifierEditor(
                        character = character,
                        modifier = modifier,
                        enabled = enabled,
                        onRemove = { onValue(power.copy(modifiers = power.modifiers.filterIndexed { i, _ -> i != modifierIndex })) },
                        onValue = { onValue(power.copy(modifiers = power.modifiers.replace(modifierIndex, it))) },
                    )
                }
                AddButton("Adicionar modificador", enabled) { onValue(power.copy(modifiers = power.modifiers + AbilityModifier())) }
                return@Column
            }
        }
        SheetTextField("Efeito", power.effect, multiline = true, enabled = enabled, fieldKey = "powers/${power.id}/effect") {
            onValue(power.copy(effect = it))
        }
    }
}

@Composable
private fun PowerModifierEditor(character: Character, modifier: AbilityModifier, enabled: Boolean, onRemove: () -> Unit, onValue: (AbilityModifier) -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            ChoiceField("Alvo", modifier.targetType, AbilityModifierTarget.entries, enabled, Modifier.weight(1f), display = { it.label }) {
                onValue(modifier.copy(targetType = it, targetId = ""))
            }
            RemoveButton(enabled, "Remover modificador", onClick = onRemove)
        }
        val targets = when (modifier.targetType) {
            AbilityModifierTarget.ATTRIBUTE -> character.attributes.map { it.acronym to it.name }
            AbilityModifierTarget.KNOWLEDGE -> (character.learnedKnowledges + character.arcaneKnowledges + character.battleTechniques).map { it.id to it.name }
            AbilityModifierTarget.RESOURCE_MAXIMUM -> listOf("LIFE" to "Vida", "SANITY" to "Sanidade", "ARCANE" to "Arcano", "ENERGY" to "Energia", "DESTINY" to "Destino")
            AbilityModifierTarget.PROTECTION -> listOf("Geral", "Esquiva", "Postura", "Mental", "Arcana").map { it to it }
        }
        if (targets.isNotEmpty()) {
            val targetId = modifier.targetId.takeIf { id -> targets.any { it.first == id } } ?: targets.first().first
            ChoiceField("Aplicar em", targetId, targets.map { it.first }, enabled, display = { id -> targets.first { it.first == id }.second }) {
                onValue(modifier.copy(targetId = it))
            }
        }
        IntegerField("Modificador", modifier.value, enabled) { onValue(modifier.copy(value = it)) }
    }
}

@Composable
internal fun PhaseOneInventorySection(
    character: Character,
    catalog: List<CatalogEntry>,
    enabled: Boolean,
    onChange: (Character) -> Unit,
) {
    val acquiredTargets = character.learnedKnowledges.map(SpecialKnowledge::name).filter(String::isNotBlank).distinct()
    CompositionLocalProvider(LocalAcquiredKnowledgeTargets provides acquiredTargets) {
        InventorySection(character, catalog, enabled, onChange)
    }
}
