package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.DivineDomainActCatalog
import com.kinderman.sdo.domain.catalog.DivineDomainActPreset
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.allCanonicalAbilitiesSafely
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.Duration
import com.kinderman.sdo.domain.model.DurationKind
import com.kinderman.sdo.domain.model.Execution
import com.kinderman.sdo.domain.model.ExecutionKind
import com.kinderman.sdo.domain.model.NarrativeSourceId
import com.kinderman.sdo.domain.model.RangeBand
import com.kinderman.sdo.domain.model.RangeSpec
import com.kinderman.sdo.domain.model.Source
import com.kinderman.sdo.domain.model.SpendableResource
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoShapeTokens
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoVisualMode
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.sdoClickable
import java.util.UUID

internal val suggestedDivineDomains = listOf(
    "Bruma",
    "Ferrugem",
    "Último Sono",
    "Cinzas",
    "Escassez",
    "Limiar",
    "Juramentos",
    "Ecos",
    "Tempestade",
    "Colheita",
    "Silêncio",
    "Memória",
    "Sombras",
    "Forja",
    "Marés",
    "Destino",
    "Labirinto",
    "Aurora",
    "Ruína",
    "Vínculos",
)

internal val suggestedDivinePostures = listOf(
    "Preservação",
    "Cobrança",
    "Subversão",
    "Testemunho",
    "Provação",
    "Reforja",
    "Barganha",
    "Ressonância",
    "Vigilância",
    "Exílio",
    "Redenção",
    "Consagração",
    "Ruptura",
    "Equilíbrio",
    "Dominação",
    "Sussurro",
    "Sacrifício",
    "Revelação",
    "Colheita",
    "Transcendência",
)

internal val suggestedDivineTabus = listOf(
    "Jamais quebrar um juramento ou barganha selada em seu nome",
    "Jamais recusar abrigo a quem invoca legitimamente seu Santuário",
    "Jamais revelar ou trair quem busca proteção sob seu Domínio",
    "Jamais desperdiçar ou profanar a essência do próprio Domínio",
    "Jamais agir diretamente sem uma Âncora, súplica ou pacto",
    "Jamais mentir diante de um testemunho ou julgamento formal",
    "Jamais poupar quem profanou deliberadamente seu Santuário",
    "Jamais interferir diretamente no livre-arbítrio fora do seu Domínio",
    "Jamais conceder um milagre sem exigir sacrifício ou contrapartida justa",
    "Jamais permitir que uma dívida sagrada permaneça impaga após o prazo",
    "Jamais negar descanso final a quem pede o encerramento de seu ciclo",
    "Jamais destruir uma relíquia ou memória consagrada ao seu conceito",
    "Jamais abandonar um Arauto fiel que clama em perigo mortal",
    "Jamais atravessar o Santuário de outra divindade sem licença ou desafio",
    "Jamais silenciar uma verdade testemunhada sob sua Presença",
    "Jamais recuar diante de um desafio aberto à autoridade do seu Domínio",
    "Jamais aceitar oferenda obtida por traição contra um protegido seu",
    "Jamais permanecer oculto quando seu nome verdadeiro é invocado em rito",
    "Jamais corromper deliberadamente um inocente fora de provação consentida",
    "Jamais quebrar a hospitalidade após partilhar fogo, pão ou abrigo",
)

@Composable
internal fun divineDialogShape() =
    if (LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE) {
        CutCornerShape(topEnd = 14.dp, bottomStart = 14.dp)
    } else {
        SdoShapeTokens.panel
    }

@Composable
internal fun DivineSuggestionSelector(
    label: String,
    currentValue: String,
    options: List<String>,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by rememberSaveable(label) { mutableStateOf(false) }
    val cybergrunge = LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE
    val shape = if (cybergrunge) CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp) else SdoShapeTokens.control
    val summary = currentValue.takeIf(String::isNotBlank) ?: "Escolher entre ${options.size} sugestões..."

    SdoOutlinedButton(
        onClick = { open = true },
        enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = 54.dp),
        shape = shape,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SdoMetadataText(
                    text = "${label.uppercase()} (${options.size} SUGESTÕES)",
                    color = DivinePinkAccent,
                )
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (currentValue.isNotBlank()) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                )
            }
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = DivinePinkAccent,
                modifier = Modifier.size(22.dp),
            )
        }
    }

    if (open && enabled) {
        DivineSuggestionPickerDialog(
            label = label,
            currentValue = currentValue,
            options = options,
            onDismiss = { open = false },
            onSelect = { chosen ->
                onSelect(chosen)
                open = false
            },
        )
    }
}

@Composable
internal fun DivineSuggestionPickerDialog(
    label: String,
    currentValue: String,
    options: List<String>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    var search by rememberSaveable(label) { mutableStateOf("") }
    val query = search.trim()
    val filtered = if (query.isBlank()) options else options.filter { it.contains(query, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = divineDialogShape(),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(label, color = DivinePinkAccent, style = MaterialTheme.typography.titleMedium)
                SdoMetadataText(
                    "${filtered.size} DE ${options.size} OPÇÕES",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetTextField(
                    label = "Buscar sugestão",
                    value = search,
                    onValue = { search = it },
                )
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    filtered.forEach { option ->
                        DivineSuggestionOptionCard(
                            option = option,
                            selected = option.equals(currentValue.trim(), ignoreCase = true),
                            onSelect = { onSelect(option) },
                        )
                    }
                }
            }
        },
        confirmButton = { SdoTextButton(onClick = onDismiss) { Text("Fechar") } },
    )
}

@Composable
private fun DivineSuggestionOptionCard(
    option: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    SdoInsetCard(
        modifier = Modifier.fillMaxWidth().sdoClickable(onClick = onSelect),
        accent = if (selected) DivinePinkAccent else MaterialTheme.colorScheme.outlineVariant,
        contentPadding = 12.dp,
        verticalSpacing = 4.dp,
    ) {
        Text(
            text = option,
            style = if (selected) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = if (selected) DivinePinkAccent else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun DivineDomainActPresetPickerDialog(
    maxActCost: Int,
    existingActNames: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (DivineDomainActPreset) -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    var pillarFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedPresetId by rememberSaveable { mutableStateOf<String?>(null) }
    val availableTotal = DivineDomainActCatalog.availableForMaxCost(maxActCost).size
    val filtered = filterDomainActPresets(maxActCost, pillarFilter, search)

    DivineCatalogPickerDialog(
        title = "Catálogo de Atos de Domínio",
        accent = DivinePinkAccent,
        searchLabel = "Buscar ato de domínio",
        searchQuery = search,
        onSearchQueryChange = { search = it },
        searchTestTag = "divine_act_preset_search",
        selectedPillar = pillarFilter,
        onSelectPillar = { pillarFilter = it },
        resultSummary = "${filtered.size} de $availableTotal atos · toque em um card para expandir",
        infoTitle = "Palavras-chave dos Atos de Domínio",
        infoSummary = "Entenda custos em PD, execução, alcance, duração, resistência e choques divinos.",
        infoItems = divineDomainActKeywordInfoItems,
        onDismiss = onDismiss,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(filtered, key = { it.id }) { preset ->
                DivineDomainActPresetCard(
                    preset = preset,
                    expanded = expandedPresetId == preset.id,
                    alreadyAdded = preset.name.lowercase() in existingActNames,
                    onToggleExpand = {
                        expandedPresetId = if (expandedPresetId == preset.id) null else preset.id
                    },
                    onSelect = { onSelect(preset) },
                )
            }
        }
    }
}

private fun filterDomainActPresets(
    maxActCost: Int,
    pillarFilter: String?,
    search: String,
): List<DivineDomainActPreset> {
    val query = search.trim()
    return DivineDomainActCatalog.availableForMaxCost(maxActCost).filter { preset ->
        val pillarOk = pillarFilter == null || preset.pillar.name == pillarFilter
        val textOk = query.isBlank() ||
            preset.name.contains(query, ignoreCase = true) ||
            preset.description.contains(query, ignoreCase = true) ||
            preset.executionKind.label.contains(query, ignoreCase = true)
        pillarOk && textOk
    }
}

@Composable
private fun DivineDomainActPresetCard(
    preset: DivineDomainActPreset,
    expanded: Boolean,
    alreadyAdded: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit,
) {
    ExpandableDivinePickerCard(
        title = preset.name,
        accent = DivinePinkAccent.copy(alpha = 0.8f),
        expanded = expanded,
        alreadyAdded = alreadyAdded,
        actionTestTag = "divine_act_preset_${preset.id}",
        addLabel = "Selecionar do catálogo",
        addedLabel = "Já adicionado",
        onToggleExpand = onToggleExpand,
        onSelect = onSelect,
        badges = {
            TelemetryTag("${preset.costPd} PD", DivinePinkAccent)
            TelemetryTag(preset.pillar.label, DivineGoldAccent)
            TelemetryTag(preset.executionKind.label, MaterialTheme.colorScheme.secondary)
        },
        expandedContent = {
            SdoMetadataText(
                "${preset.rangeBand.label.uppercase()} // ${preset.durationKind.label.uppercase()}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
            Text(
                preset.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DivineRollbackDialog(
    character: Character,
    targets: List<DivineTier>,
    onDismiss: () -> Unit,
    onConfirm: (DivineTier) -> Unit,
) {
    val currentTier = character.divineAscension.tier
    var selected by rememberSaveable(character.id, currentTier) { mutableStateOf(targets.firstOrNull() ?: DivineTier.MORTAL) }
    val summary = rollbackImpactSummary(character, selected)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = divineDialogShape(),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Reverter Ascensão Divina", color = MaterialTheme.colorScheme.error) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Selecione a categoria para a qual deseja reverter este personagem (atual: ${currentTier.label}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    targets.forEach { tier ->
                        SdoFilterChip(
                            label = tier.label,
                            selected = selected == tier,
                            onClick = { selected = tier },
                            modifier = Modifier.testTag("divine_rollback_target_${tier.name}"),
                        )
                    }
                }
                SdoInsetCard(accent = MaterialTheme.colorScheme.error.copy(alpha = 0.7f), contentPadding = 12.dp) {
                    Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("Cancelar") } },
        confirmButton = {
            SdoButton(
                onClick = { onConfirm(selected) },
                modifier = Modifier.testTag("divine_rollback_confirm"),
            ) {
                Text("Confirmar rollback")
            }
        },
    )
}

private fun rollbackImpactSummary(character: Character, targetTier: DivineTier): String {
    val next = DivineAscensionCreation.rollbackAscension(character, targetTier)
    val retained = next.allCanonicalAbilitiesSafely().map { it.id }.toSet()
    val removed = character.allCanonicalAbilitiesSafely().filterNot { it.id in retained }
    val pillars = next.divineAscension.pillars
    return buildString {
        appendLine("Destino após a mudança: ${next.destiny.current}/${next.destinyMaximum} PD.")
        if (targetTier == DivineTier.LESSER_GOD) {
            appendLine("Remove a restrição material e ajusta os pilares.")
            appendLine(DivinePillarKind.entries.joinToString { "${it.label} ${pillars.get(it)}" })
        } else {
            appendLine("Limpa pilares, supressões e vínculos. Desativa o Receptáculo e redefine o estado da deidade.")
            character.divineRuntime.links.forEach { appendLine("− ${it.displayName()}") }
        }
        val passives = character.divineAscension.passiveCapabilities - next.divineAscension.passiveCapabilities.toSet()
        passives.forEach { appendLine("− Passiva: ${it.name}") }
        removed.forEach { appendLine("− Habilidade: ${it.name}") }
    }.trim()
}

@Composable
internal fun DivineManualDomainActDialog(
    maxActCost: Int,
    onDismiss: () -> Unit,
    onSave: (Ability) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var costPd by rememberSaveable { mutableIntStateOf(1) }
    var execution by rememberSaveable { mutableStateOf(ExecutionKind.Action) }
    var range by rememberSaveable { mutableStateOf(RangeBand.Medium) }
    var duration by rememberSaveable { mutableStateOf(DurationKind.Scene) }
    var description by rememberSaveable { mutableStateOf("") }
    val canSave = name.isNotBlank() && description.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = divineDialogShape(),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Novo Ato de Domínio", color = DivinePinkAccent) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetTextField(label = "Nome do Ato de Domínio", value = name, onValue = { name = it })
                TwoFields(
                    { mod ->
                        ChoiceField(
                            "Custo em PD",
                            costPd.coerceIn(0, maxActCost),
                            (0..maxActCost).toList(),
                            true,
                            mod,
                            display = { "$it PD" },
                        ) { costPd = it }
                    },
                    { mod ->
                        ChoiceField(
                            "Execução",
                            execution,
                            listOf(ExecutionKind.Action, ExecutionKind.Free, ExecutionKind.Reaction, ExecutionKind.Turn),
                            true,
                            mod,
                            display = ExecutionKind::label,
                        ) { execution = it }
                    },
                )
                TwoFields(
                    { mod ->
                        ChoiceField("Alcance", range, RangeBand.entries, true, mod, display = RangeBand::label) {
                            range = it
                        }
                    },
                    { mod ->
                        ChoiceField("Duração", duration, DurationKind.entries, true, mod, display = DurationKind::label) {
                            duration = it
                        }
                    },
                )
                SheetTextField(
                    label = "Efeito do Milagre",
                    value = description,
                    multiline = true,
                    onValue = { description = it },
                )
            }
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("Cancelar") } },
        confirmButton = {
            SdoButton(
                onClick = {
                    onSave(
                        Ability(
                            id = "divine-act:${UUID.randomUUID()}",
                            name = name.trim(),
                            kind = AbilityKind.POWER,
                            source = Source.narrative(NarrativeSourceId("divine-ascension")),
                            execution = Execution(execution),
                            range = RangeSpec(range),
                            duration = Duration(duration),
                            cost = AbilityCost.PowerCost(
                                amount = costPd.coerceIn(0, maxActCost),
                                resource = SpendableResource.PD,
                                isDivineOrLuckBased = true,
                            ),
                            effect = description.trim(),
                        ),
                    )
                },
                enabled = canSave,
            ) { Text("Adicionar") }
        },
    )
}
