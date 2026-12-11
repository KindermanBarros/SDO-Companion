package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterDivineAscension
import com.kinderman.sdo.domain.model.DivineAscensionActDraft
import com.kinderman.sdo.domain.model.DivineAscensionDraft
import com.kinderman.sdo.domain.model.DivineHeraldGiftDraft
import com.kinderman.sdo.domain.model.DivinePassiveCapability
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.DurationKind
import com.kinderman.sdo.domain.model.ExecutionKind
import com.kinderman.sdo.domain.model.RangeBand
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoIconButton
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.TechPanel

private val ascensionSteps = listOf(
    "Conceito Divino & Tabu",
    "Pilares Divinos",
    "Capacidades, Atos & Dádiva",
    "Revisão & Despertar",
)

@Composable
internal fun DivineAscensionWizard(
    character: Character,
    enabled: Boolean,
    canCancelPromotion: Boolean,
    onChange: (Character) -> Unit,
    modifier: Modifier = Modifier,
) {
    val targetTier = DivineAscensionCreation.targetTier(character) ?: DivineTier.LESSER_GOD
    val draft = DivineAscensionCreation.currentDraft(character)
    val step = draft.step.coerceIn(1, DivineAscensionCreation.STEP_COUNT)
    val error = DivineAscensionCreation.validateStep(step, character, draft)
    val expectedPillarTotal = DivineAscensionCreation.requiredTotalPillars(character, targetTier)

    fun saveDraft(updated: DivineAscensionDraft) {
        if (enabled) onChange(DivineAscensionCreation.updateDraft(character, updated))
    }

    Column(modifier.fillMaxSize().testTag("divine-ascension-wizard")) {
        AscensionWizardHeader(
            targetTier = targetTier,
            step = step,
            spentPillars = draft.pillars.totalPoints,
            expectedPillarTotal = expectedPillarTotal,
            error = error,
            canCancelPromotion = canCancelPromotion,
            enabled = enabled,
            onCancel = { onChange(DivineAscensionCreation.cancelPromotion(character)) },
        )

        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (step) {
                1 -> item("step-concept") {
                    AscensionConceptStep(targetTier, draft, enabled, ::saveDraft)
                }
                2 -> item("step-pillars") {
                    AscensionPillarsStep(character, targetTier, draft, enabled, ::saveDraft)
                }
                3 -> item("step-capabilities") {
                    AscensionCapabilitiesStep(targetTier, draft, enabled, ::saveDraft)
                }
                4 -> item("step-review") {
                    AscensionReviewStep(character, targetTier, draft)
                }
            }
        }

        AscensionWizardNavigation(
            character = character,
            targetTier = targetTier,
            draft = draft,
            step = step,
            error = error,
            enabled = enabled,
            onStepChange = { nextStep -> saveDraft(draft.copy(step = nextStep)) },
            onFinish = { onChange(DivineAscensionCreation.finish(DivineAscensionCreation.updateDraft(character, draft))) },
        )
    }
}

@Composable
private fun AscensionWizardHeader(
    targetTier: DivineTier,
    step: Int,
    spentPillars: Int,
    expectedPillarTotal: Int,
    error: String?,
    canCancelPromotion: Boolean,
    enabled: Boolean,
    onCancel: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "ASCENSÃO A ${targetTier.label.uppercase()} // ETAPA $step/${DivineAscensionCreation.STEP_COUNT}",
                color = DivinePinkAccent,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f),
            )
            if (canCancelPromotion && enabled) {
                SdoTextButton(
                    onClick = onCancel,
                    modifier = Modifier.testTag("divine-ascension-cancel"),
                ) {
                    Text("CANCELAR PROMOÇÃO", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Text(
            ascensionSteps[step - 1].uppercase(),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        LinearProgressIndicator(
            progress = { step / DivineAscensionCreation.STEP_COUNT.toFloat() },
            modifier = Modifier.fillMaxWidth(),
            color = DivinePinkAccent,
        )
        if (step == 2) {
            AscensionPillarBudgetBar(spent = spentPillars, expectedTotal = expectedPillarTotal)
        }
        error?.let {
            Text(
                it,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("divine-ascension-error"),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun AscensionPillarBudgetBar(spent: Int, expectedTotal: Int) {
    val remaining = expectedTotal - spent
    val remainingLabel = if (remaining >= 0) "$remaining RESTANTES" else "${-remaining} ACIMA DO LIMITE"
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SdoMetadataText(
            "ORÇAMENTO DE PILARES // $spent / $expectedTotal PONTOS ($remainingLabel)",
            color = if (remaining == 0) DivinePinkAccent else MaterialTheme.colorScheme.error,
        )
        LinearProgressIndicator(
            progress = { (spent.toFloat() / expectedTotal.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = DivinePinkAccent,
        )
    }
}

@Composable
private fun AscensionWizardNavigation(
    character: Character,
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    step: Int,
    error: String?,
    enabled: Boolean,
    onStepChange: (Int) -> Unit,
    onFinish: () -> Unit,
) {
    val canFinish = enabled && DivineAscensionCreation.validateStep(4, character, draft) == null
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("divine-ascension-navigation"),
        ) {
        val narrow = maxWidth < 420.dp
        val content: @Composable (Modifier, Modifier) -> Unit = { backMod, forwardMod ->
            CharacterActionButton(
                label = "Voltar",
                enabled = enabled && step > 1,
                style = CharacterActionStyle.SECONDARY,
                modifier = backMod.testTag("divine-ascension-back"),
                onClick = { onStepChange(step - 1) },
            )
            if (step < DivineAscensionCreation.STEP_COUNT) {
                CharacterActionButton(
                    label = "Continuar",
                    enabled = enabled && error == null,
                    style = CharacterActionStyle.PRIMARY,
                    modifier = forwardMod.testTag("divine-ascension-forward"),
                    onClick = { onStepChange(step + 1) },
                )
            } else {
                CharacterActionButton(
                    label = "Despertar como ${targetTier.label}",
                    enabled = canFinish,
                    style = CharacterActionStyle.PRIMARY,
                    modifier = forwardMod.testTag("divine-ascension-finish"),
                    onClick = onFinish,
                )
            }
        }
        if (narrow) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                content(Modifier.fillMaxWidth(), Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                content(Modifier.weight(1f), Modifier.weight(1f))
            }
        }
    }
    }
}

@Composable
private fun AscensionConceptStep(
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        TechPanel(accent = DivinePinkAccent) {
            SectionHeader("01", "Conceito Divino, Postura & Tabu")
            Text(
                if (targetTier == DivineTier.LESSER_GOD) {
                    "Ao ascender a Deus Menor, sua ficha converte-se para a escala conceitual: defina o conceito governado, seu território sagrado e a filosofia inquebrável que sustenta seus milagres."
                } else {
                    "Ao ascender a Deus Maior, consolide seu Domínio pleno no Plano Onírico, seu assento planar e sua Restrição Material irreversível."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.7f), contentPadding = 16.dp, verticalSpacing = 14.dp) {
            SdoMetadataText("DOMÍNIO & SANTUÁRIO", color = DivinePinkAccent)
            DivineSuggestionSelector(
                label = "Domínio sugerido",
                currentValue = draft.dominio,
                options = suggestedDivineDomains,
                enabled = enabled,
                onSelect = { onSave(draft.copy(dominio = it)) },
                modifier = Modifier.testTag("ascension-suggest-dominio"),
            )
            HudTextField(
                label = "Domínio (conceito governado)",
                value = draft.dominio,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("ascension-field-dominio"),
                onValue = { onSave(draft.copy(dominio = it)) },
            )
            HudTextField(
                label = "Santuário / Âncora Planar (território ou refúgio consagrado)",
                value = draft.santuario,
                enabled = enabled,
                multiline = true,
                modifier = Modifier.fillMaxWidth().testTag("ascension-field-santuario"),
                onValue = { onSave(draft.copy(santuario = it)) },
            )
        }

        SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.7f), contentPadding = 16.dp, verticalSpacing = 14.dp) {
            SdoMetadataText("POSTURA & FILOSOFIA DIVINA", color = DivinePinkAccent)
            DivineSuggestionSelector(
                label = "Postura sugerida",
                currentValue = draft.postura,
                options = suggestedDivinePostures,
                enabled = enabled,
                onSelect = { onSave(draft.copy(postura = it)) },
                modifier = Modifier.testTag("ascension-suggest-postura"),
            )
            HudTextField(
                label = "Postura diante do Domínio",
                value = draft.postura,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("ascension-field-postura"),
                onValue = { onSave(draft.copy(postura = it)) },
            )
            HudTextField(
                label = "Linha de Pensamento (filosofia divina)",
                value = draft.linhaDePensamento,
                enabled = enabled,
                multiline = true,
                modifier = Modifier.fillMaxWidth().testTag("ascension-field-thought"),
                onValue = { onSave(draft.copy(linhaDePensamento = it)) },
            )
        }

        SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.7f), contentPadding = 16.dp, verticalSpacing = 14.dp) {
            SdoMetadataText("TABU MECÂNICO (−2 PD & BLOQUEIO NA CENA)", color = DivinePinkAccent)
            DivineSuggestionSelector(
                label = "Tabu sugerido",
                currentValue = draft.tabu,
                options = suggestedDivineTabus,
                enabled = enabled,
                onSelect = { onSave(draft.copy(tabu = it)) },
                modifier = Modifier.testTag("ascension-suggest-tabu"),
            )
            HudTextField(
                label = "Tabu Mecânico",
                value = draft.tabu,
                enabled = enabled,
                multiline = true,
                modifier = Modifier.fillMaxWidth().testTag("ascension-field-tabu"),
                onValue = { onSave(draft.copy(tabu = it)) },
            )
        }

        if (targetTier == DivineTier.GREATER_GOD) {
            SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.7f), contentPadding = 16.dp, verticalSpacing = 14.dp) {
                SdoMetadataText("RESTRIÇÃO MATERIAL (DEUS MAIOR)", color = DivinePinkAccent)
                HudTextField(
                    label = "Restrição Material (atuação em Nulvara e Intervenção Direta)",
                    value = draft.materialRestrictionNote,
                    enabled = enabled,
                    multiline = true,
                    modifier = Modifier.fillMaxWidth().testTag("ascension-field-restriction"),
                    onValue = { onSave(draft.copy(materialRestrictionNote = it)) },
                )
            }
        }
    }
}

@Composable
private fun AscensionPillarsStep(
    character: Character,
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    val maxCap = DivineAscensionCreation.maxPerPillar(targetTier)
    val expectedTotal = DivineAscensionCreation.requiredTotalPillars(character, targetTier)
    val descriptions = mapOf(
        DivinePillarKind.ASPECTO to "Feitos corporais, sensoriais e mentais sobre-humanos na manifestação.",
        DivinePillarKind.DOMINIO to "Autoridade direta para Criar, Preservar, Destruir, Alterar ou Saber sobre seu conceito.",
        DivinePillarKind.SANTUARIO to "Poder exercido no próprio território consagrado e desempate em choques divinos.",
        DivinePillarKind.PRESENCA to "Densidade espiritual, resistência e capacidade de vínculos (2 × Presença).",
    )

    TechPanel(accent = DivinePinkAccent) {
        SectionHeader("02", "Alocação dos Quatro Pilares Divinos")
        Text(
            if (targetTier == DivineTier.LESSER_GOD) {
                "Distribua exatamente 8 pontos entre os quatro Pilares (mínimo 0, máximo 4 por Pilar)."
            } else {
                "Some exatamente +4 pontos aos seus Pilares atuais (máximo 5 por Pilar, sem reduzir valores anteriores)."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        DivinePillarKind.entries.forEach { pillar ->
            val currentVal = draft.pillars.get(pillar)
            val minVal = DivineAscensionCreation.minForPillar(character, targetTier, pillar)
            val canAdd = enabled && currentVal < maxCap && draft.pillars.totalPoints < expectedTotal
            val canRemove = enabled && currentVal > minVal
            SdoInsetCard(
                accent = DivinePinkAccent.copy(alpha = 0.7f),
                contentPadding = 14.dp,
                verticalSpacing = 8.dp,
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SdoCardTitle(pillar.label.uppercase(), color = DivinePinkAccent)
                        Text(
                            descriptions.getValue(pillar),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (pillar == DivinePillarKind.PRESENCA) {
                            SdoMetadataText(
                                "CAPACIDADE DE VÍNCULOS: ${2 * currentVal} (ÂNCORA = 1, AVATAR = 2)",
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SdoIconButton(
                            onClick = { onSave(draft.copy(pillars = draft.pillars.with(pillar, currentVal - 1))) },
                            enabled = canRemove,
                            modifier = Modifier.testTag("ascension-pillar-dec-${pillar.name}"),
                        ) {
                            Icon(Icons.Default.Remove, "Diminuir ${pillar.label}", tint = DivinePinkAccent)
                        }
                        Text(
                            currentVal.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            color = DivinePinkAccent,
                            modifier = Modifier.padding(horizontal = 10.dp),
                        )
                        SdoIconButton(
                            onClick = { onSave(draft.copy(pillars = draft.pillars.with(pillar, currentVal + 1))) },
                            enabled = canAdd,
                            modifier = Modifier.testTag("ascension-pillar-inc-${pillar.name}"),
                        ) {
                            Icon(Icons.Default.Add, "Aumentar ${pillar.label}", tint = DivinePinkAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AscensionCapabilitiesStep(
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AscensionPassivesPanel(targetTier, draft, enabled, onSave)
        AscensionDomainActsPanel(targetTier, draft, enabled, onSave)
        AscensionHeraldGiftPanel(draft, enabled, onSave)
    }
}

@Composable
private fun AscensionPassivesPanel(
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    var showCatalog by rememberSaveable { mutableStateOf(false) }
    val hasBlankSlot = draft.passiveCapabilities.any { it.name.isBlank() && it.description.isBlank() }
    val canAddNewSlot = enabled && (targetTier == DivineTier.GREATER_GOD || draft.passiveCapabilities.size < 3)
    val canSelectFromCatalog = enabled && (canAddNewSlot || hasBlankSlot)
    val hint = passiveStepHint(targetTier)
    TechPanel(accent = DivinePinkAccent) {
        SectionHeader("03A", "Capacidades Passivas (0 PD)")
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        draft.passiveCapabilities.forEachIndexed { index, passive ->
            AscensionPassiveCard(
                index = index,
                passive = passive,
                canRemove = draft.passiveCapabilities.size > 2 && enabled,
                enabled = enabled,
                onUpdate = { updated ->
                    onSave(draft.copy(passiveCapabilities = replacePassiveAt(draft.passiveCapabilities, index, updated)))
                },
                onRemove = {
                    onSave(draft.copy(passiveCapabilities = draft.passiveCapabilities.filterNot { it.id == passive.id }))
                },
            )
        }
        if (canSelectFromCatalog || canAddNewSlot) {
            AscensionPassiveActionsRow(
                canSelectFromCatalog = canSelectFromCatalog,
                canAddNewSlot = canAddNewSlot,
                onOpenCatalog = { showCatalog = true },
                onAddManual = { onSave(draft.copy(passiveCapabilities = draft.passiveCapabilities + DivinePassiveCapability())) },
            )
        }
    }
    if (showCatalog && canSelectFromCatalog) {
        DivinePassivePresetPickerDialog(
            existingPresetIds = draft.passiveCapabilities.mapNotNull { it.presetId.takeIf(String::isNotBlank) }.toSet(),
            onDismiss = { showCatalog = false },
            onSelect = { preset ->
                onSave(draft.copy(passiveCapabilities = insertPassiveIntoList(draft.passiveCapabilities, preset.toCapability())))
                showCatalog = false
            },
        )
    }
}

private fun passiveStepHint(targetTier: DivineTier): String = if (targetTier == DivineTier.LESSER_GOD) {
    "Defina de 2 a 3 Capacidades Passivas permanentes (do catálogo ou manuais). Elas serão registradas na aba Poderes (Passiva · 0 PD)."
} else {
    "Revise ou expanda suas Capacidades Passivas permanentes do catálogo ou manualmente (mínimo 2)."
}

private fun replacePassiveAt(
    passives: List<DivinePassiveCapability>,
    index: Int,
    updated: DivinePassiveCapability,
): List<DivinePassiveCapability> = passives.mapIndexed { idx, p -> if (idx == index) updated else p }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AscensionPassiveActionsRow(
    canSelectFromCatalog: Boolean,
    canAddNewSlot: Boolean,
    onOpenCatalog: () -> Unit,
    onAddManual: () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (canSelectFromCatalog) {
            SdoButton(
                onClick = onOpenCatalog,
                modifier = Modifier.testTag("ascension-passive-catalog-btn"),
            ) {
                Text("Selecionar do catálogo")
            }
        }
        if (canAddNewSlot) {
            SdoOutlinedButton(
                onClick = onAddManual,
                modifier = Modifier.testTag("ascension-passive-manual-btn"),
            ) {
                Text("Criar manualmente")
            }
        }
    }
}

private fun insertPassiveIntoList(
    current: List<DivinePassiveCapability>,
    added: DivinePassiveCapability,
): List<DivinePassiveCapability> {
    val blankIndex = current.indexOfFirst { it.name.isBlank() && it.description.isBlank() }
    return if (blankIndex >= 0) {
        current.mapIndexed { idx, item -> if (idx == blankIndex) added else item }
    } else {
        current + added
    }
}

@Composable
private fun AscensionPassiveCard(
    index: Int,
    passive: DivinePassiveCapability,
    canRemove: Boolean,
    enabled: Boolean,
    onUpdate: (DivinePassiveCapability) -> Unit,
    onRemove: () -> Unit,
) {
    SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.55f), contentPadding = 14.dp, verticalSpacing = 10.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SdoMetadataText(
                "PASSIVA ${(index + 1).toString().padStart(2, '0')}",
                color = DivinePinkAccent,
                modifier = Modifier.weight(1f),
            )
            if (canRemove) {
                RemoveButton(true, "Remover passiva", onClick = onRemove)
            }
        }
        HudTextField(
            label = "Nome da Capacidade Passiva",
            value = passive.name,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag("ascension-passive-name-$index"),
            onValue = { onUpdate(passive.copy(name = it)) },
        )
        HudTextField(
            label = "Efeito permanente",
            value = passive.description,
            enabled = enabled,
            multiline = true,
            modifier = Modifier.fillMaxWidth().testTag("ascension-passive-desc-$index"),
            onValue = { onUpdate(passive.copy(description = it)) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AscensionDomainActsPanel(
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    var showCatalog by rememberSaveable { mutableStateOf(false) }
    val maxActCost = if (targetTier == DivineTier.GREATER_GOD) 7 else 5
    val erasureHint = if (targetTier == DivineTier.GREATER_GOD) " · 7 PD Apagamento" else ""
    TechPanel(accent = DivinePinkAccent) {
        SectionHeader("03B", "Atos de Domínio Ativos (PD)")
        Text(
            "Selecione do catálogo ou crie manualmente seus milagres (0 PD Sinais · 1–2 PD Menor · 3–4 PD Maior · 5 PD Mítico$erasureHint). Todos serão adicionados como Poderes em PD.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        draft.domainActs.forEachIndexed { index, act ->
            AscensionDomainActCard(
                index = index,
                act = act,
                maxActCost = maxActCost,
                canRemove = draft.domainActs.size > 1 && enabled,
                enabled = enabled,
                onUpdate = { updated ->
                    val next = draft.domainActs.mapIndexed { idx, a -> if (idx == index) updated else a }
                    onSave(draft.copy(domainActs = next))
                },
                onRemove = {
                    onSave(draft.copy(domainActs = draft.domainActs.filterNot { it.id == act.id }))
                },
            )
        }
        if (enabled) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SdoButton(
                    onClick = { showCatalog = true },
                    modifier = Modifier.testTag("ascension-act-catalog-btn"),
                ) {
                    Text("Selecionar do catálogo")
                }
                SdoOutlinedButton(
                    onClick = { onSave(draft.copy(domainActs = draft.domainActs + DivineAscensionActDraft(costPd = 1))) },
                    modifier = Modifier.testTag("ascension-act-manual-btn"),
                ) {
                    Text("Criar manualmente")
                }
            }
        }
    }
    if (showCatalog && enabled) {
        DivineDomainActPresetPickerDialog(
            maxActCost = maxActCost,
            existingActNames = draft.domainActs.mapNotNull { it.name.trim().lowercase().takeIf(String::isNotBlank) }.toSet(),
            onDismiss = { showCatalog = false },
            onSelect = { preset ->
                onSave(draft.copy(domainActs = insertDomainActIntoList(draft.domainActs, preset.toActDraft())))
                showCatalog = false
            },
        )
    }
}

private fun insertDomainActIntoList(
    current: List<DivineAscensionActDraft>,
    added: DivineAscensionActDraft,
): List<DivineAscensionActDraft> {
    val blankIndex = current.indexOfFirst { it.name.isBlank() && it.description.isBlank() }
    return if (blankIndex >= 0) {
        current.mapIndexed { idx, item -> if (idx == blankIndex) added else item }
    } else {
        current + added
    }
}

@Composable
private fun AscensionDomainActCard(
    index: Int,
    act: DivineAscensionActDraft,
    maxActCost: Int,
    canRemove: Boolean,
    enabled: Boolean,
    onUpdate: (DivineAscensionActDraft) -> Unit,
    onRemove: () -> Unit,
) {
    SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.55f), contentPadding = 14.dp, verticalSpacing = 10.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SdoMetadataText(
                "ATO ${(index + 1).toString().padStart(2, '0')} // ${act.costPd} PD",
                color = DivinePinkAccent,
                modifier = Modifier.weight(1f),
            )
            if (canRemove) {
                RemoveButton(true, "Remover Ato de Domínio", onClick = onRemove)
            }
        }
        HudTextField(
            label = "Nome do Ato de Domínio",
            value = act.name,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag("ascension-act-name-$index"),
            onValue = { onUpdate(act.copy(name = it)) },
        )
        TwoFields(
            { mod ->
                ChoiceField(
                    "Custo em PD",
                    act.costPd.coerceIn(0, maxActCost),
                    (0..maxActCost).toList(),
                    enabled,
                    mod,
                    display = { "$it PD" },
                ) { onUpdate(act.copy(costPd = it)) }
            },
            { mod ->
                ChoiceField(
                    "Execução",
                    act.executionKind,
                    listOf(ExecutionKind.Action, ExecutionKind.Free, ExecutionKind.Reaction, ExecutionKind.Turn),
                    enabled,
                    mod,
                    display = ExecutionKind::label,
                ) { onUpdate(act.copy(executionKind = it)) }
            },
        )
        TwoFields(
            { mod ->
                ChoiceField("Alcance", act.rangeBand, RangeBand.entries, enabled, mod, display = RangeBand::label) {
                    onUpdate(act.copy(rangeBand = it))
                }
            },
            { mod ->
                ChoiceField("Duração", act.durationKind, DurationKind.entries, enabled, mod, display = DurationKind::label) {
                    onUpdate(act.copy(durationKind = it))
                }
            },
        )
        HudTextField(
            label = "Efeito do Milagre",
            value = act.description,
            enabled = enabled,
            multiline = true,
            modifier = Modifier.fillMaxWidth().testTag("ascension-act-desc-$index"),
            onValue = { onUpdate(act.copy(description = it)) },
        )
    }
}

@Composable
private fun AscensionHeraldGiftPanel(
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    val gift = draft.heraldGift
    fun saveGift(updated: DivineHeraldGiftDraft) = onSave(draft.copy(heraldGift = updated))
    TechPanel(accent = DivinePinkAccent) {
        SectionHeader("03C", "Dádiva de Arauto (Opcional)")
        Text(
            "Se desejar marcar mortais ou companheiros da mesa como seus Arautos/Âncoras, defina a Dádiva concedida e sua contrapartida obrigatória.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HudTextField(
            label = "Nome da Dádiva de Arauto",
            value = gift.name,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
            onValue = { saveGift(gift.copy(name = it)) },
        )
        ChoiceField(
            label = "Execução da Dádiva",
            value = gift.executionKind,
            options = listOf(ExecutionKind.Free, ExecutionKind.Reaction, ExecutionKind.Passive, ExecutionKind.Action),
            enabled = enabled,
            display = ExecutionKind::label,
        ) { saveGift(gift.copy(executionKind = it)) }
        HudTextField(
            label = "Efeito concedido ao Arauto",
            value = gift.effect,
            enabled = enabled,
            multiline = true,
            modifier = Modifier.fillMaxWidth(),
            onValue = { saveGift(gift.copy(effect = it)) },
        )
        HudTextField(
            label = "Contrapartida negativa obrigatória",
            value = gift.downside,
            enabled = enabled,
            multiline = true,
            modifier = Modifier.fillMaxWidth(),
            onValue = { saveGift(gift.copy(downside = it)) },
        )
    }
}

@Composable
private fun AscensionReviewStep(
    character: Character,
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
) {
    val baseCeiling = if (targetTier == DivineTier.GREATER_GOD) 10 else 5
    TechPanel(accent = DivinePinkAccent) {
        SectionHeader("04", "Revisão da Ascensão Divina")
        SdoInsetCard(accent = DivinePinkAccent, contentPadding = 12.dp, verticalSpacing = 6.dp) {
            SdoMetadataText("DESPERTAR DIVINO", color = DivinePinkAccent)
            SdoCardTitle("${character.name.ifBlank { "Sem nome" }} → ${targetTier.label.uppercase()}", color = DivinePinkAccent)
            Text("Domínio: ${draft.dominio} // Santuário: ${draft.santuario}")
            Text("Postura: ${draft.postura}")
            Text("Linha de Pensamento: ${draft.linhaDePensamento}")
            Text("Tabu: ${draft.tabu}", color = DivinePinkAccent)
            Text("Destino: ${targetTier.pdPerSession} PD/sessão (reserva base $baseCeiling PD) // Capacidade de Vínculos: ${2 * draft.pillars.presenca}")
        }
        SdoResponsiveGrid(DivinePillarKind.entries, minItemWidth = 132.dp) { pillar, modifier ->
            SdoInsetCard(modifier = modifier, accent = DivinePinkAccent.copy(alpha = 0.6f), contentPadding = 10.dp) {
                SdoMetadataText(pillar.label.uppercase(), color = DivinePinkAccent)
                Text(draft.pillars.get(pillar).toString(), style = MaterialTheme.typography.headlineSmall, color = DivinePinkAccent)
            }
        }
        SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.5f), contentPadding = 10.dp, verticalSpacing = 4.dp) {
            SdoMetadataText("CAPACIDADES PASSIVAS & ATOS EM PD", color = DivinePinkAccent)
            draft.passiveCapabilities.filter { it.name.isNotBlank() }.forEach { p ->
                Text("• [Passiva · 0 PD] ${p.name}: ${p.description}", style = MaterialTheme.typography.bodySmall)
            }
            draft.domainActs.filter { it.name.isNotBlank() }.forEach { a ->
                Text("• [Ato · ${a.costPd} PD · ${a.executionKind.label}] ${a.name}: ${a.description}", style = MaterialTheme.typography.bodySmall)
            }
            if (draft.heraldGift.name.isNotBlank()) {
                Text(
                    "• [Dádiva de Arauto · ${draft.heraldGift.executionKind.label}] ${draft.heraldGift.name} — Contrapartida: ${draft.heraldGift.downside}",
                    style = MaterialTheme.typography.bodySmall,
                    color = DivinePinkAccent,
                )
            }
        }
        Text(
            "Ao confirmar, a ficha será convertida para ${targetTier.label}, os Pilares permanentes serão fixados e suas capacidades ativas e passivas serão adicionadas à aba Poderes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@PreviewLightDark
@Composable
private fun DivineAscensionWizardPreview() {
    SdoTheme {
        DivineAscensionWizard(
            character = DivineAscensionCreation.unlockPromotion(
                Character(id = "char-1", name = "Kaelen", divineAscension = CharacterDivineAscension()),
                DivineTier.LESSER_GOD,
            ),
            enabled = true,
            canCancelPromotion = true,
            onChange = {},
        )
    }
}
