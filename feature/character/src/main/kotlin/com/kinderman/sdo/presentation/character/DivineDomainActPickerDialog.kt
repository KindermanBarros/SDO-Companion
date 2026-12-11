package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.DivineDomainActCatalog
import com.kinderman.sdo.domain.catalog.DivineDomainActPreset
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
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
import java.util.UUID
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.TelemetryTag

internal val suggestedDivinePostures = listOf(
    "Preservação",
    "Cobrança",
    "Subversão",
    "Testemunho",
    "Provação",
    "Reforja",
    "Barganha",
    "Ressonância",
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
)

@Composable
internal fun DivineDomainActPresetPickerDialog(
    maxActCost: Int,
    existingActNames: Set<String>,
    onDismiss: () -> Unit,
    onSelect: (DivineDomainActPreset) -> Unit,
) {
    var search by rememberSaveable { mutableStateOf("") }
    var pillarFilter by rememberSaveable { mutableStateOf<String?>(null) }
    val filtered = filterDomainActPresets(maxActCost, pillarFilter, search)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catálogo de Atos de Domínio", color = DivinePinkAccent) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SheetTextField(
                    label = "Buscar ato de domínio",
                    value = search,
                    modifier = Modifier.testTag("divine_act_preset_search"),
                    onValue = { search = it },
                )
                DivinePillarFilterRow(
                    selectedPillar = pillarFilter,
                    spacing = 6.dp,
                    onSelectPillar = { pillarFilter = it },
                )
                filtered.forEach { preset ->
                    DivineDomainActPresetCard(
                        preset = preset,
                        alreadyAdded = preset.name.lowercase() in existingActNames,
                        onSelect = { onSelect(preset) },
                    )
                }
            }
        },
        confirmButton = { SdoTextButton(onClick = onDismiss) { Text("Fechar") } },
    )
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
            preset.description.contains(query, ignoreCase = true)
        pillarOk && textOk
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineDomainActPresetCard(
    preset: DivineDomainActPreset,
    alreadyAdded: Boolean,
    onSelect: () -> Unit,
) {
    SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.7f), contentPadding = 12.dp, verticalSpacing = 6.dp) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag(preset.pillar.label, DivineGoldAccent)
            TelemetryTag("${preset.costPd} PD", DivinePinkAccent)
            TelemetryTag(preset.executionKind.label, MaterialTheme.colorScheme.secondary)
        }
        Text(preset.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
        SdoMetadataText(
            "${preset.rangeBand.label.uppercase()} // ${preset.durationKind.label.uppercase()}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(preset.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        SdoOutlinedButton(
            onClick = onSelect,
            enabled = !alreadyAdded,
            modifier = Modifier.fillMaxWidth().testTag("divine_act_preset_${preset.id}"),
        ) {
            Text(if (alreadyAdded) "Já adicionado" else "Selecionar do catálogo")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DivineRollbackDialog(
    currentTier: DivineTier,
    targets: List<DivineTier>,
    onDismiss: () -> Unit,
    onConfirm: (DivineTier) -> Unit,
) {
    var selected by rememberSaveable(currentTier) { mutableStateOf(targets.firstOrNull() ?: DivineTier.MORTAL) }
    val summary = rollbackImpactSummary(selected)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reverter Ascensão Divina", color = MaterialTheme.colorScheme.error) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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

private fun rollbackImpactSummary(targetTier: DivineTier): String = when (targetTier) {
    DivineTier.MORTAL ->
        "Remove a ascensão divina, Pilares, vínculos, passivas e atos divinos gerados na ascensão, restaurando a ficha mortal (5 PD)."
    DivineTier.AVATAR, DivineTier.DEMIGOD ->
        "Remove a escala conceitual (Pilares, passivas e atos divinos gerados na ascensão) e ajusta a reserva para ${targetTier.label} (5 PD)."
    DivineTier.LESSER_GOD ->
        "Reverte de Deus Maior para Deus Menor: rebalanceia Pilares para 8 pontos (máx. 4), remove a Restrição Material e ajusta o teto para 5 PD."
    DivineTier.GREATER_GOD, DivineTier.PRIMORDIAL -> ""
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
