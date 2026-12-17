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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.catalog.DivineAscensionTemplate
import com.kinderman.sdo.domain.catalog.DivineAscensionTemplates
import com.kinderman.sdo.domain.catalog.DivinePillarGuide
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterDivineAscension
import com.kinderman.sdo.domain.model.DivineAscensionActDraft
import com.kinderman.sdo.domain.model.DivineAscensionDraft
import com.kinderman.sdo.domain.model.DivineHeraldGiftDraft
import com.kinderman.sdo.domain.model.DivinePassiveCapability
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.DivinePillars
import com.kinderman.sdo.domain.model.DivineRules
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.DurationKind
import com.kinderman.sdo.domain.model.ExecutionKind
import com.kinderman.sdo.domain.model.RangeBand
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoCharacterAvatar
import com.kinderman.sdo.ui.SdoDataModules
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoIconButton
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SdoSwitch
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.sdoClickable

private val ascensionSteps = listOf(
    "Conceito Divino & Tabu",
    "Pilares Divinos",
    "Passivas, Atos & Dádiva",
    "Revisão & Despertar",
)

private enum class AscensionIdentityMode { TEMPLATE, MANUAL }

private enum class IdentitySuggestionField(val label: String, val options: List<String>) {
    DOMINIO("Domínio sugerido", suggestedDivineDomains),
    POSTURA("Postura sugerida", suggestedDivinePostures),
    TABU("Tabu sugerido", suggestedDivineTabus),
}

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
    val stepScrollStates = ascensionSteps.map { rememberLazyListState() }
    var appliedTemplateId by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var confirmCancel by rememberSaveable(character.id) { mutableStateOf(false) }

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
            onRequestCancel = { confirmCancel = true },
        )

        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            state = stepScrollStates[step - 1],
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (step) {
                1 -> item("step-concept") {
                    AscensionConceptStep(
                        targetTier = targetTier,
                        draft = draft,
                        appliedTemplateId = appliedTemplateId,
                        enabled = enabled,
                        onSelectTemplate = { template ->
                            appliedTemplateId = template.id
                            saveDraft(DivineAscensionTemplates.applyToDraft(draft, template, targetTier))
                        },
                        onSave = ::saveDraft,
                    )
                }
                2 -> item("step-pillars") {
                    AscensionPillarsStep(
                        character = character,
                        targetTier = targetTier,
                        draft = draft,
                        appliedTemplate = appliedTemplateId?.let(DivineAscensionTemplates::find),
                        enabled = enabled,
                        onSave = ::saveDraft,
                    )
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

    if (confirmCancel && canCancelPromotion && enabled) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            shape = divineDialogShape(),
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Cancelar promoção divina?", color = MaterialTheme.colorScheme.error) },
            text = {
                Text(
                    "O rascunho atual da ascensão a ${targetTier.label} será descartado e a ficha voltará ao modo normal.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            dismissButton = { SdoTextButton(onClick = { confirmCancel = false }) { Text("Continuar editando") } },
            confirmButton = {
                SdoButton(
                    onClick = {
                        confirmCancel = false
                        onChange(DivineAscensionCreation.cancelPromotion(character))
                    },
                    modifier = Modifier.testTag("divine-ascension-cancel-confirm"),
                ) { Text("Descartar promoção") }
            },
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
    onRequestCancel: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TelemetryTag(
                text = targetTier.label.uppercase(),
                color = DivineGoldAccent,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (canCancelPromotion && enabled) {
                SdoTextButton(
                    onClick = onRequestCancel,
                    modifier = Modifier.testTag("divine-ascension-cancel"),
                ) {
                    com.kinderman.sdo.ui.AdaptiveActionLabel("CANCELAR", color = MaterialTheme.colorScheme.error)
                }
            }
        }
        Text(
            "ETAPA $step/${DivineAscensionCreation.STEP_COUNT} // ${ascensionSteps[step - 1].uppercase()}",
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
        )
        LinearProgressIndicator(
            progress = { step / DivineAscensionCreation.STEP_COUNT.toFloat() },
            modifier = Modifier.fillMaxWidth(),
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
    val statusText = when {
        remaining > 0 -> "$remaining RESTANTES"
        remaining < 0 -> "${-remaining} ACIMA DO LIMITE"
        else -> "DISTRIBUIÇÃO COMPLETA"
    }
    val statusColor = if (remaining == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            "PILARES // $spent / $expectedTotal PONTOS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        LinearProgressIndicator(
            progress = { (spent.toFloat() / expectedTotal.coerceAtLeast(1)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth(),
            color = if (remaining == 0) DivineGoldAccent else MaterialTheme.colorScheme.primary,
        )
        Text(statusText, style = MaterialTheme.typography.labelSmall, color = statusColor)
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
                .padding(horizontal = 14.dp, vertical = 10.dp)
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
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

private fun initialIdentityMode(targetTier: DivineTier, draft: DivineAscensionDraft): AscensionIdentityMode {
    val hasIdentityStarted = listOf(
        draft.dominio,
        draft.santuario,
        draft.postura,
        draft.linhaDePensamento,
        draft.tabu,
    ).any(String::isNotBlank)
    return if (targetTier == DivineTier.LESSER_GOD && !hasIdentityStarted) {
        AscensionIdentityMode.TEMPLATE
    } else {
        AscensionIdentityMode.MANUAL
    }
}

private fun suggestionValueFor(draft: DivineAscensionDraft, field: IdentitySuggestionField): String = when (field) {
    IdentitySuggestionField.DOMINIO -> draft.dominio
    IdentitySuggestionField.POSTURA -> draft.postura
    IdentitySuggestionField.TABU -> draft.tabu
}

private fun applySuggestionToDraft(
    draft: DivineAscensionDraft,
    field: IdentitySuggestionField,
    value: String,
): DivineAscensionDraft = when (field) {
    IdentitySuggestionField.DOMINIO -> draft.copy(dominio = value)
    IdentitySuggestionField.POSTURA -> draft.copy(postura = value)
    IdentitySuggestionField.TABU -> draft.copy(tabu = value)
}

@Composable
private fun AscensionConceptStep(
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    appliedTemplateId: String?,
    enabled: Boolean,
    onSelectTemplate: (DivineAscensionTemplate) -> Unit,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    var mode by rememberSaveable(targetTier) { mutableStateOf(initialIdentityMode(targetTier, draft)) }
    var activeSuggestion by rememberSaveable { mutableStateOf<IdentitySuggestionField?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AscensionConceptIntroPanel(
            targetTier = targetTier,
            mode = mode,
            appliedTemplate = appliedTemplateId?.let(DivineAscensionTemplates::find),
            onModeChange = { mode = it },
        )
        if (mode == AscensionIdentityMode.TEMPLATE) {
            AscensionTemplatePickerSection(
                selectedId = appliedTemplateId,
                targetTier = targetTier,
                enabled = enabled,
                onApply = { template ->
                    onSelectTemplate(template)
                    mode = AscensionIdentityMode.MANUAL
                },
            )
        } else {
            AscensionManualIdentityFields(
                targetTier = targetTier,
                draft = draft,
                enabled = enabled,
                onOpenSuggestions = { activeSuggestion = it },
                onSave = onSave,
            )
        }
    }

    activeSuggestion?.let { field ->
        DivineSuggestionPickerDialog(
            label = field.label,
            currentValue = suggestionValueFor(draft, field),
            options = field.options,
            onDismiss = { activeSuggestion = null },
            onSelect = { chosen ->
                onSave(applySuggestionToDraft(draft, field, chosen))
                activeSuggestion = null
            },
        )
    }
}

@Composable
private fun AscensionConceptIntroPanel(
    targetTier: DivineTier,
    mode: AscensionIdentityMode,
    appliedTemplate: DivineAscensionTemplate?,
    onModeChange: (AscensionIdentityMode) -> Unit,
) {
    val introCopy = if (targetTier == DivineTier.LESSER_GOD) {
        "Escolha um template pronto de arquétipo divino para começar rápido ou personalize cada campo manualmente."
    } else {
        "Revise o conceito, o Santuário e a Restrição Material do Deus Maior antes de distribuir +4 Pilares."
    }
    TechPanel(accent = DivineGoldAccent) {
        SectionHeader("01", "Conceito Divino, Postura & Tabu")
        Text(introCopy, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SdoResponsiveGrid(
            items = listOf(AscensionIdentityMode.TEMPLATE, AscensionIdentityMode.MANUAL),
            minItemWidth = 136.dp,
            maxColumns = 2,
        ) { option, chipMod ->
            val label = if (option == AscensionIdentityMode.TEMPLATE) "Usar template" else "Personalizar"
            val tag = if (option == AscensionIdentityMode.TEMPLATE) "ascension-mode-template" else "ascension-mode-manual"
            SdoFilterChip(
                label = label,
                selected = mode == option,
                onClick = { onModeChange(option) },
                modifier = chipMod.testTag(tag),
            )
        }
        appliedTemplate?.let { template ->
            AscensionAppliedTemplateBanner(
                template = template,
                showEditAction = mode == AscensionIdentityMode.TEMPLATE,
                onEditFields = { onModeChange(AscensionIdentityMode.MANUAL) },
            )
        }
    }
}

@Composable
private fun AscensionAppliedTemplateBanner(
    template: DivineAscensionTemplate,
    showEditAction: Boolean,
    onEditFields: () -> Unit,
) {
    SdoInsetCard(accent = DivineGoldAccent, contentPadding = 10.dp, verticalSpacing = 4.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoMetadataText(
                "TEMPLATE ATIVO // ${template.title.uppercase()}",
                color = DivineGoldAccent,
                modifier = Modifier.weight(1f),
            )
            if (showEditAction) {
                SdoTextButton(onClick = onEditFields) { Text("EDITAR CAMPOS") }
            }
        }
        Text(
            "Você já pode avançar ou personalizar qualquer campo, Pilar, Passiva ou Ato nas etapas seguintes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AscensionTemplatePickerSection(
    selectedId: String?,
    targetTier: DivineTier,
    enabled: Boolean,
    onApply: (DivineAscensionTemplate) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DivineAscensionTemplates.entries.forEach { template ->
            AscensionTemplateCard(
                template = template,
                selected = template.id == selectedId,
                showSuggestedPillars = targetTier == DivineTier.LESSER_GOD,
                enabled = enabled,
                onApply = { onApply(template) },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AscensionTemplateCard(
    template: DivineAscensionTemplate,
    selected: Boolean,
    showSuggestedPillars: Boolean,
    enabled: Boolean,
    onApply: () -> Unit,
) {
    val p = template.suggestedPillars
    SdoInsetCard(
        modifier = Modifier.fillMaxWidth().testTag("ascension-template-${template.id}"),
        accent = if (selected) DivineGoldAccent else MaterialTheme.colorScheme.outlineVariant,
        contentPadding = 12.dp,
        verticalSpacing = 6.dp,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag(template.dominio.uppercase(), DivineGoldAccent)
            TelemetryTag(template.postura.uppercase(), MaterialTheme.colorScheme.secondary)
            if (showSuggestedPillars) {
                TelemetryTag(
                    "ASP ${p.aspecto} · DOM ${p.dominio} · SAN ${p.santuario} · PRE ${p.presenca}",
                    MaterialTheme.colorScheme.primary,
                )
            }
        }
        SdoCardTitle(
            text = template.title,
            color = if (selected) DivineGoldAccent else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            template.tagline,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SdoMetadataText(
            "TABU // ${template.tabu}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        CharacterActionButton(
            label = if (selected) "Template aplicado · Editar" else "Usar este template",
            enabled = enabled,
            style = if (selected) CharacterActionStyle.SECONDARY else CharacterActionStyle.PRIMARY,
            modifier = Modifier.fillMaxWidth().testTag("ascension-apply-${template.id}"),
            onClick = onApply,
        )
    }
}

@Composable
private fun AscensionManualIdentityFields(
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onOpenSuggestions: (IdentitySuggestionField) -> Unit,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SdoInsetCard(accent = MaterialTheme.colorScheme.outlineVariant, contentPadding = 12.dp, verticalSpacing = 10.dp) {
            IdentityGroupHeader(
                title = "DOMÍNIO & SANTUÁRIO",
                suggestionCount = suggestedDivineDomains.size,
                enabled = enabled,
                buttonTag = "ascension-suggest-dominio",
                onSuggest = { onOpenSuggestions(IdentitySuggestionField.DOMINIO) },
            )
            HudTextField(
                label = "Domínio (conceito governado)",
                value = draft.dominio,
                placeholder = "Ex.: Bruma, Forja, Juramentos, Tempestade",
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("ascension-field-dominio"),
                onValue = { onSave(draft.copy(dominio = it)) },
            )
            HudTextField(
                label = "Santuário / Âncora Planar",
                value = draft.santuario,
                placeholder = "Território, templo ou refúgio consagrado",
                enabled = enabled,
                multiline = true,
                modifier = Modifier.fillMaxWidth().testTag("ascension-field-santuario"),
                onValue = { onSave(draft.copy(santuario = it)) },
            )
        }

        SdoInsetCard(accent = MaterialTheme.colorScheme.outlineVariant, contentPadding = 12.dp, verticalSpacing = 10.dp) {
            IdentityGroupHeader(
                title = "POSTURA & FILOSOFIA DIVINA",
                suggestionCount = suggestedDivinePostures.size,
                enabled = enabled,
                buttonTag = "ascension-suggest-postura",
                onSuggest = { onOpenSuggestions(IdentitySuggestionField.POSTURA) },
            )
            HudTextField(
                label = "Postura diante do Domínio",
                value = draft.postura,
                placeholder = "Ex.: Preservação, Cobrança, Reforja",
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("ascension-field-postura"),
                onValue = { onSave(draft.copy(postura = it)) },
            )
            HudTextField(
                label = "Linha de Pensamento (filosofia)",
                value = draft.linhaDePensamento,
                placeholder = "Princípio que orienta seus milagres e julgamentos",
                enabled = enabled,
                multiline = true,
                modifier = Modifier.fillMaxWidth().testTag("ascension-field-thought"),
                onValue = { onSave(draft.copy(linhaDePensamento = it)) },
            )
        }

        SdoInsetCard(accent = DivinePinkAccent.copy(alpha = 0.65f), contentPadding = 12.dp, verticalSpacing = 10.dp) {
            IdentityGroupHeader(
                title = "TABU MECÂNICO (−2 PD & BLOQUEIO NA CENA)",
                suggestionCount = suggestedDivineTabus.size,
                enabled = enabled,
                buttonTag = "ascension-suggest-tabu",
                onSuggest = { onOpenSuggestions(IdentitySuggestionField.TABU) },
            )
            HudTextField(
                label = "Tabu Mecânico",
                value = draft.tabu,
                placeholder = "Regra sagrada que a divindade não pode violar sem custo",
                enabled = enabled,
                multiline = true,
                modifier = Modifier.fillMaxWidth().testTag("ascension-field-tabu"),
                onValue = { onSave(draft.copy(tabu = it)) },
            )
        }

        if (targetTier == DivineTier.GREATER_GOD) {
            SdoInsetCard(accent = DivineGoldAccent.copy(alpha = 0.7f), contentPadding = 12.dp, verticalSpacing = 10.dp) {
                SdoMetadataText("RESTRIÇÃO MATERIAL (DEUS MAIOR)", color = DivineGoldAccent)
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
private fun IdentityGroupHeader(
    title: String,
    suggestionCount: Int,
    enabled: Boolean,
    buttonTag: String,
    onSuggest: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SdoMetadataText(
            text = title,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (enabled) {
            SdoTextButton(
                onClick = onSuggest,
                modifier = Modifier.testTag(buttonTag),
            ) {
                Text("SUGESTÕES ($suggestionCount)")
            }
        }
    }
}

@Composable
private fun AscensionPillarsStep(
    character: Character,
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    appliedTemplate: DivineAscensionTemplate?,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    val maxCap = DivineAscensionCreation.maxPerPillar(targetTier)
    val expectedTotal = DivineAscensionCreation.requiredTotalPillars(character, targetTier)
    val baseDc = DivineRules.calculateDirectResistanceDc(draft.pillars.dominio)
    val linkCapacity = 2 * draft.pillars.presenca
    var showScaleGuide by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TechPanel(accent = DivineGoldAccent) {
            SectionHeader("02", "Pilares Divinos")
            Text(
                if (targetTier == DivineTier.LESSER_GOD) {
                    "Os 4 Pilares substituem a escala mortal nos atos divinos. Distribua exatamente 8 pontos (0 a 4 por Pilar)."
                } else {
                    "Distribua exatamente +4 pontos adicionais (máx. 5 por Pilar) sem reduzir os Pilares já consolidados."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SdoDataModules(
                listOf(
                    "CD dos Atos" to "$baseDc (15 + Domínio)",
                    "Vínculos" to "$linkCapacity pts (2 × Presença)",
                ),
            )
            PillarScaleGuideCard(expanded = showScaleGuide, onToggle = { showScaleGuide = !showScaleGuide })
            if (targetTier == DivineTier.LESSER_GOD && enabled) {
                AscensionPillarQuickActions(
                    draft = draft,
                    appliedTemplate = appliedTemplate,
                    onSave = onSave,
                )
            }
        }

        DivinePillarKind.entries.forEach { pillar ->
            AscensionPillarEditorCard(
                pillar = pillar,
                currentVal = draft.pillars.get(pillar),
                minVal = DivineAscensionCreation.minForPillar(character, targetTier, pillar),
                maxCap = maxCap,
                totalPoints = draft.pillars.totalPoints,
                expectedTotal = expectedTotal,
                enabled = enabled,
                onChangeValue = { nextVal ->
                    onSave(draft.copy(pillars = draft.pillars.with(pillar, nextVal)))
                },
            )
        }
    }
}

@Composable
private fun PillarScaleGuideCard(expanded: Boolean, onToggle: () -> Unit) {
    SdoInsetCard(
        accent = MaterialTheme.colorScheme.outlineVariant,
        contentPadding = 10.dp,
        verticalSpacing = 6.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ascension-pillars-guide-toggle")
                .sdoClickable(onClick = onToggle),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoMetadataText(
                text = "ENTENDA A ESCALA DOS PILARES (0 A 5)",
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Recolher guia dos Pilares" else "Expandir guia dos Pilares",
                tint = MaterialTheme.colorScheme.secondary,
            )
        }
        if (expanded) {
            DivinePillarGuide.scaleLegend.forEach { (rank, meaning) ->
                Text(
                    "$rank — $meaning",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AscensionPillarQuickActions(
    draft: DivineAscensionDraft,
    appliedTemplate: DivineAscensionTemplate?,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    val showTemplateBtn = appliedTemplate != null && draft.pillars != appliedTemplate.suggestedPillars
    val showResetBtn = draft.pillars.totalPoints > 0
    if (!showTemplateBtn && !showResetBtn) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        appliedTemplate?.takeIf { draft.pillars != it.suggestedPillars }?.let { template ->
            SdoOutlinedButton(
                onClick = { onSave(draft.copy(pillars = template.suggestedPillars)) },
                modifier = Modifier.testTag("ascension-pillars-use-template"),
            ) {
                Text("Usar pilares do template")
            }
        }
        if (showResetBtn) {
            SdoTextButton(
                onClick = { onSave(draft.copy(pillars = DivinePillars())) },
                modifier = Modifier.testTag("ascension-pillars-reset"),
            ) {
                Text("Zerar distribuição")
            }
        }
    }
}

@Composable
private fun AscensionPillarEditorCard(
    pillar: DivinePillarKind,
    currentVal: Int,
    minVal: Int,
    maxCap: Int,
    totalPoints: Int,
    expectedTotal: Int,
    enabled: Boolean,
    onChangeValue: (Int) -> Unit,
) {
    var expanded by rememberSaveable(pillar) { mutableStateOf(false) }
    val rankLabel = DivinePillarGuide.rankLabel(currentVal)
    val canAdd = enabled && currentVal < maxCap && totalPoints < expectedTotal
    val canRemove = enabled && currentVal > minVal

    SdoInsetCard(
        accent = if (currentVal > 0) DivineGoldAccent.copy(alpha = 0.75f) else MaterialTheme.colorScheme.outlineVariant,
        contentPadding = 12.dp,
        verticalSpacing = 8.dp,
    ) {
        AscensionPillarHeader(pillar, expanded, onToggle = { expanded = !expanded })
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SdoMetadataText(
                "$currentVal/$maxCap · ${rankLabel.uppercase()}",
                color = if (currentVal > 0) DivineGoldAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                SdoIconButton(
                    onClick = { onChangeValue(currentVal - 1) },
                    enabled = canRemove,
                    modifier = Modifier.testTag("ascension-pillar-dec-${pillar.name}"),
                ) {
                    Icon(Icons.Default.Remove, "Diminuir ${pillar.label}")
                }
                SdoIconButton(
                    onClick = { onChangeValue(currentVal + 1) },
                    enabled = canAdd,
                    modifier = Modifier.testTag("ascension-pillar-inc-${pillar.name}"),
                ) {
                    Icon(Icons.Default.Add, "Aumentar ${pillar.label}")
                }
            }
        }
        DivinePillarBarSegments(base = currentVal, current = currentVal, maxCap = maxCap)
        if (expanded) {
            AscensionPillarExplanation(pillar, currentVal, rankLabel)
        }
    }
}

@Composable
private fun AscensionPillarHeader(pillar: DivinePillarKind, expanded: Boolean, onToggle: () -> Unit) {
    val description = if (expanded) R.string.ascension_pillar_collapse else R.string.ascension_pillar_expand
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SdoCardTitle(
            pillar.label.uppercase(),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        SdoIconButton(
            onClick = onToggle,
            modifier = Modifier.testTag("ascension-pillar-toggle-${pillar.name}"),
        ) {
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = stringResource(description, pillar.label),
            )
        }
    }
}

@Composable
private fun AscensionPillarExplanation(pillar: DivinePillarKind, currentVal: Int, rankLabel: String) {
    val info = DivinePillarGuide.info(pillar)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(info.shortTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(info.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        Text(
            info.mechanicalImpact,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
        )
        SdoMetadataText(
            "NÍVEL ATUAL ($currentVal · ${rankLabel.uppercase()}): ${DivinePillarGuide.rankDescription(pillar, currentVal)}",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AscensionCapabilitiesStep(
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AscensionPassivesPanel(targetTier, draft, enabled, onSave)
        AscensionDomainActsPanel(targetTier, draft, enabled, onSave)
        AscensionHeraldGiftPanel(draft, enabled, onSave)
    }
}

@Composable
private fun AscensionCatalogOrManualButtons(
    enabled: Boolean,
    catalogTag: String,
    manualTag: String,
    onCatalog: () -> Unit,
    onManual: () -> Unit,
) {
    SdoResponsiveGrid(
        items = listOf(true, false),
        minItemWidth = 136.dp,
        maxColumns = 2,
    ) { isCatalog, btnMod ->
        CharacterActionButton(
            label = if (isCatalog) "Escolher do catálogo" else "Criar manualmente",
            enabled = enabled,
            style = if (isCatalog) CharacterActionStyle.PRIMARY else CharacterActionStyle.SECONDARY,
            modifier = btnMod.testTag(if (isCatalog) catalogTag else manualTag),
            onClick = if (isCatalog) onCatalog else onManual,
        )
    }
}

private fun openOrAddManualPassive(
    draft: DivineAscensionDraft,
    onExpand: (String) -> Unit,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    val blank = draft.passiveCapabilities.firstOrNull { it.name.isBlank() && it.description.isBlank() }
    if (blank != null) {
        onExpand(blank.id)
    } else {
        val created = DivinePassiveCapability()
        onExpand(created.id)
        onSave(draft.copy(passiveCapabilities = draft.passiveCapabilities + created))
    }
}

private fun visiblePassiveEntries(
    passives: List<DivinePassiveCapability>,
    expandedPassiveId: String?,
): List<Pair<Int, DivinePassiveCapability>> = passives.mapIndexedNotNull { idx, item ->
    val isBlank = item.name.isBlank() && item.description.isBlank()
    if (!isBlank || expandedPassiveId == item.id) idx to item else null
}

private fun countFilledPassives(passives: List<DivinePassiveCapability>): Int =
    passives.count { it.name.isNotBlank() && it.description.isNotBlank() }

private fun canAddPassiveSlot(targetTier: DivineTier, passives: List<DivinePassiveCapability>, enabled: Boolean): Boolean {
    if (!enabled) return false
    val maxSlots = if (targetTier == DivineTier.GREATER_GOD) Int.MAX_VALUE else 3
    val hasBlankSlot = passives.any { it.name.isBlank() && it.description.isBlank() }
    return passives.size < maxSlots || hasBlankSlot
}

@Composable
private fun AscensionPassivesPanel(
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    var showCatalog by rememberSaveable { mutableStateOf(false) }
    var expandedPassiveId by rememberSaveable { mutableStateOf<String?>(null) }
    val filledCount = countFilledPassives(draft.passiveCapabilities)
    val canAddNewSlot = canAddPassiveSlot(targetTier, draft.passiveCapabilities, enabled)
    val visiblePassives = visiblePassiveEntries(draft.passiveCapabilities, expandedPassiveId)
    val requiredRange = if (targetTier == DivineTier.LESSER_GOD) "2 a 3" else "mín. 2"

    TechPanel(accent = DivineGoldAccent) {
        SectionHeader("03A", "Capacidades Passivas (0 PD)")
        SdoMetadataText(
            "DEFINIDAS // $filledCount ($requiredRange OBRIGATÓRIAS)",
            color = if (filledCount >= 2) DivineGoldAccent else MaterialTheme.colorScheme.primary,
        )
        Text(
            "Escolha modelos prontos do catálogo ou crie manualmente. Toque em EDITAR em qualquer item para personalizar.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (canAddNewSlot) {
            AscensionCatalogOrManualButtons(
                enabled = enabled,
                catalogTag = "ascension-passive-catalog-btn",
                manualTag = "ascension-passive-manual-btn",
                onCatalog = { showCatalog = true },
                onManual = { openOrAddManualPassive(draft, { expandedPassiveId = it }, onSave) },
            )
        }
        AscensionPassivesList(
            visiblePassives = visiblePassives,
            expandedPassiveId = expandedPassiveId,
            enabled = enabled,
            onToggle = { id -> expandedPassiveId = id.takeUnless { it == expandedPassiveId } },
            onUpdate = { index, updated ->
                onSave(draft.copy(passiveCapabilities = replacePassiveAt(draft.passiveCapabilities, index, updated)))
            },
            onRemove = { id ->
                if (expandedPassiveId == id) expandedPassiveId = null
                onSave(draft.copy(passiveCapabilities = draft.passiveCapabilities.filterNot { it.id == id }))
            },
        )
    }
    if (showCatalog && canAddNewSlot) {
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

@Composable
private fun AscensionPassivesList(
    visiblePassives: List<Pair<Int, DivinePassiveCapability>>,
    expandedPassiveId: String?,
    enabled: Boolean,
    onToggle: (String) -> Unit,
    onUpdate: (Int, DivinePassiveCapability) -> Unit,
    onRemove: (String) -> Unit,
) {
    if (visiblePassives.isEmpty()) {
        SdoInsetCard(accent = MaterialTheme.colorScheme.outlineVariant, contentPadding = 10.dp) {
            Text(
                "Nenhuma Passiva Divina definida ainda. Use \"Escolher do catálogo\" para modelos prontos ou \"Criar manualmente\" para escrever a sua.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    visiblePassives.forEach { (index, passive) ->
        AscensionPassiveCard(
            index = index,
            passive = passive,
            expanded = expandedPassiveId == passive.id,
            enabled = enabled,
            onToggle = { onToggle(passive.id) },
            onUpdate = { onUpdate(index, it) },
            onRemove = { onRemove(passive.id) },
        )
    }
}

private fun replacePassiveAt(
    passives: List<DivinePassiveCapability>,
    index: Int,
    updated: DivinePassiveCapability,
): List<DivinePassiveCapability> = passives.mapIndexed { idx, p -> if (idx == index) updated else p }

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
private fun AscensionCardActionRow(
    expanded: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onRemove: () -> Unit,
) {
    if (!enabled) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SdoOutlinedButton(onClick = onToggle, modifier = Modifier.weight(1f)) {
            Text(if (expanded) "FECHAR" else "EDITAR")
        }
        SdoOutlinedButton(onClick = onRemove, modifier = Modifier.weight(1f)) {
            Text("REMOVER", color = MaterialTheme.colorScheme.error)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AscensionPassiveCard(
    index: Int,
    passive: DivinePassiveCapability,
    expanded: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onUpdate: (DivinePassiveCapability) -> Unit,
    onRemove: () -> Unit,
) {
    SdoInsetCard(
        accent = if (expanded) MaterialTheme.colorScheme.primary else DivineGoldAccent.copy(alpha = 0.65f),
        contentPadding = 12.dp,
        verticalSpacing = 8.dp,
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag(passive.pillar.label, DivineGoldAccent)
            TelemetryTag("PASSIVA · 0 PD", MaterialTheme.colorScheme.secondary)
        }
        SdoCardTitle(
            text = passive.name.ifBlank { "PASSIVA ${(index + 1).toString().padStart(2, '0')}" },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!expanded) {
            Text(
                passive.description.ifBlank { "Sem efeito descrito." },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AscensionCardActionRow(expanded = false, enabled = enabled, onToggle = onToggle, onRemove = onRemove)
            return@SdoInsetCard
        }
        HudTextField(
            label = "Nome da Capacidade Passiva",
            value = passive.name,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag("ascension-passive-name-$index"),
            onValue = { onUpdate(passive.copy(name = it)) },
        )
        HudTextField(
            label = "Efeito permanente (0 PD)",
            value = passive.description,
            enabled = enabled,
            multiline = true,
            modifier = Modifier.fillMaxWidth().testTag("ascension-passive-desc-$index"),
            onValue = { onUpdate(passive.copy(description = it)) },
        )
        AscensionCardActionRow(expanded = true, enabled = enabled, onToggle = onToggle, onRemove = onRemove)
    }
}

private fun openOrAddManualAct(
    draft: DivineAscensionDraft,
    onExpand: (String) -> Unit,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    val blank = draft.domainActs.firstOrNull { it.name.isBlank() && it.description.isBlank() }
    if (blank != null) {
        onExpand(blank.id)
    } else {
        val created = DivineAscensionActDraft(costPd = 1)
        onExpand(created.id)
        onSave(draft.copy(domainActs = draft.domainActs + created))
    }
}

private fun visibleActEntries(
    acts: List<DivineAscensionActDraft>,
    expandedActId: String?,
): List<Pair<Int, DivineAscensionActDraft>> = acts.mapIndexedNotNull { idx, item ->
    val isBlank = item.name.isBlank() && item.description.isBlank()
    if (!isBlank || expandedActId == item.id) idx to item else null
}

private fun countFilledActs(acts: List<DivineAscensionActDraft>): Int =
    acts.count { it.name.isNotBlank() && it.description.isNotBlank() }

private fun existingDomainActNames(acts: List<DivineAscensionActDraft>): Set<String> =
    acts.mapNotNull { it.name.trim().lowercase().takeIf(String::isNotBlank) }.toSet()

private fun replaceActAt(
    acts: List<DivineAscensionActDraft>,
    index: Int,
    updated: DivineAscensionActDraft,
): List<DivineAscensionActDraft> = acts.mapIndexed { idx, a -> if (idx == index) updated else a }

@Composable
private fun AscensionDomainActsPanel(
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    var showCatalog by rememberSaveable { mutableStateOf(false) }
    var expandedActId by rememberSaveable { mutableStateOf<String?>(null) }
    val maxActCost = if (targetTier == DivineTier.GREATER_GOD) 7 else 5
    val erasureHint = if (targetTier == DivineTier.GREATER_GOD) " · 7 PD Apagamento" else ""
    val filledCount = countFilledActs(draft.domainActs)
    val visibleActs = visibleActEntries(draft.domainActs, expandedActId)

    TechPanel(accent = MaterialTheme.colorScheme.primary) {
        SectionHeader("03B", "Atos de Domínio Ativos (PD)")
        SdoMetadataText(
            "DEFINIDOS // $filledCount (MÍN. 1 OBRIGATÓRIO)",
            color = if (filledCount >= 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "0 PD Sinais · 1–2 PD Menor · 3–4 PD Maior · 5 PD Mítico$erasureHint. Todos serão registrados na ficha em PD.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (enabled) {
            AscensionCatalogOrManualButtons(
                enabled = true,
                catalogTag = "ascension-act-catalog-btn",
                manualTag = "ascension-act-manual-btn",
                onCatalog = { showCatalog = true },
                onManual = { openOrAddManualAct(draft, { expandedActId = it }, onSave) },
            )
        }
        AscensionDomainActsList(
            visibleActs = visibleActs,
            maxActCost = maxActCost,
            expandedActId = expandedActId,
            enabled = enabled,
            onToggle = { id -> expandedActId = id.takeUnless { it == expandedActId } },
            onUpdate = { index, updated ->
                onSave(draft.copy(domainActs = replaceActAt(draft.domainActs, index, updated)))
            },
            onRemove = { id ->
                if (expandedActId == id) expandedActId = null
                onSave(draft.copy(domainActs = draft.domainActs.filterNot { it.id == id }))
            },
        )
    }
    if (showCatalog && enabled) {
        DivineDomainActPresetPickerDialog(
            maxActCost = maxActCost,
            existingActNames = existingDomainActNames(draft.domainActs),
            onDismiss = { showCatalog = false },
            onSelect = { preset ->
                onSave(draft.copy(domainActs = insertDomainActIntoList(draft.domainActs, preset.toActDraft())))
                showCatalog = false
            },
        )
    }
}

@Composable
private fun AscensionDomainActsList(
    visibleActs: List<Pair<Int, DivineAscensionActDraft>>,
    maxActCost: Int,
    expandedActId: String?,
    enabled: Boolean,
    onToggle: (String) -> Unit,
    onUpdate: (Int, DivineAscensionActDraft) -> Unit,
    onRemove: (String) -> Unit,
) {
    if (visibleActs.isEmpty()) {
        SdoInsetCard(accent = MaterialTheme.colorScheme.outlineVariant, contentPadding = 10.dp) {
            Text(
                "Nenhum Ato de Domínio definido ainda. Selecione um milagre do catálogo ou crie manualmente.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    visibleActs.forEach { (index, act) ->
        AscensionDomainActCard(
            index = index,
            act = act,
            maxActCost = maxActCost,
            expanded = expandedActId == act.id,
            enabled = enabled,
            onToggle = { onToggle(act.id) },
            onUpdate = { onUpdate(index, it) },
            onRemove = { onRemove(act.id) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AscensionDomainActCard(
    index: Int,
    act: DivineAscensionActDraft,
    maxActCost: Int,
    expanded: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
    onUpdate: (DivineAscensionActDraft) -> Unit,
    onRemove: () -> Unit,
) {
    SdoInsetCard(
        accent = if (expanded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        contentPadding = 12.dp,
        verticalSpacing = 8.dp,
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag("${act.costPd} PD", DivineGoldAccent)
            TelemetryTag(act.executionKind.label, MaterialTheme.colorScheme.secondary)
            TelemetryTag(act.rangeBand.label, MaterialTheme.colorScheme.primary)
        }
        SdoCardTitle(
            text = act.name.ifBlank { "ATO ${(index + 1).toString().padStart(2, '0')}" },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (!expanded) {
            Text(
                act.description.ifBlank { "Sem efeito descrito." },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AscensionCardActionRow(expanded = false, enabled = enabled, onToggle = onToggle, onRemove = onRemove)
            return@SdoInsetCard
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
        AscensionCardActionRow(expanded = true, enabled = enabled, onToggle = onToggle, onRemove = onRemove)
    }
}

@Composable
private fun AscensionHeraldGiftPanel(
    draft: DivineAscensionDraft,
    enabled: Boolean,
    onSave: (DivineAscensionDraft) -> Unit,
) {
    val gift = draft.heraldGift
    val hasContent = gift.name.isNotBlank() || gift.effect.isNotBlank() || gift.downside.isNotBlank()
    var includeGift by rememberSaveable { mutableStateOf(hasContent) }
    val expanded = includeGift || hasContent
    fun saveGift(updated: DivineHeraldGiftDraft) = onSave(draft.copy(heraldGift = updated))

    TechPanel(accent = MaterialTheme.colorScheme.secondary) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SdoMetadataText("03C // DÁDIVA DE ARAUTO (OPCIONAL)", color = MaterialTheme.colorScheme.secondary)
                Text(
                    "Conceda um benefício e contrapartida para mortais marcados como Arautos.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SdoSwitch(
                checked = expanded,
                onCheckedChange = { checked ->
                    includeGift = checked
                    if (!checked) saveGift(DivineHeraldGiftDraft())
                },
                enabled = enabled,
                modifier = Modifier.testTag("ascension-herald-gift-toggle"),
            )
        }
        if (expanded) {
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
}

@Composable
private fun AscensionReviewStep(
    character: Character,
    targetTier: DivineTier,
    draft: DivineAscensionDraft,
) {
    val baseCeiling = if (targetTier == DivineTier.GREATER_GOD) 10 else 5
    val maxCap = DivineAscensionCreation.maxPerPillar(targetTier)
    TechPanel(accent = DivineGoldAccent) {
        SectionHeader("04", "Revisão & Despertar")
        SdoInsetCard(accent = DivineGoldAccent, contentPadding = 12.dp, verticalSpacing = 8.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SdoCharacterAvatar(
                    photoUri = character.photoUri,
                    name = character.name,
                    size = 52.dp,
                    accent = DivineGoldAccent,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    TelemetryTag("DESPERTAR · ${targetTier.label.uppercase()}", DivineGoldAccent)
                    SdoCardTitle(
                        character.name.ifBlank { "Sem nome" }.uppercase(),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        "${draft.dominio} // ${draft.postura}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text("Santuário: ${draft.santuario}", style = MaterialTheme.typography.bodySmall)
            Text("Filosofia: ${draft.linhaDePensamento}", style = MaterialTheme.typography.bodySmall)
            Text("Tabu: ${draft.tabu}", style = MaterialTheme.typography.bodySmall, color = DivinePinkAccent)
            SdoMetadataText(
                "DESTINO: ${targetTier.pdPerSession} PD/SESSÃO (BASE $baseCeiling PD) · VÍNCULOS: ${2 * draft.pillars.presenca}",
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        SdoResponsiveGrid(
            items = DivinePillarKind.entries,
            minItemWidth = 132.dp,
            maxColumns = 2,
        ) { pillar, tileMod ->
            val value = draft.pillars.get(pillar)
            SdoInsetCard(
                modifier = tileMod,
                accent = DivineGoldAccent.copy(alpha = 0.65f),
                contentPadding = 10.dp,
                verticalSpacing = 4.dp,
            ) {
                SdoMetadataText(pillar.label.uppercase(), color = DivineGoldAccent)
                Text(
                    "$value / $maxCap · ${DivinePillarGuide.rankLabel(value)}",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                DivinePillarBarSegments(base = value, current = value, maxCap = maxCap)
            }
        }
        SdoInsetCard(accent = MaterialTheme.colorScheme.outlineVariant, contentPadding = 12.dp, verticalSpacing = 6.dp) {
            SdoMetadataText("PASSIVAS & ATOS EM PD", color = MaterialTheme.colorScheme.primary)
            draft.passiveCapabilities.filter { it.name.isNotBlank() }.forEach { p ->
                Text("• [Passiva · 0 PD] ${p.name}: ${p.description}", style = MaterialTheme.typography.bodySmall)
            }
            draft.domainActs.filter { it.name.isNotBlank() }.forEach { a ->
                Text(
                    "• [Ato · ${a.costPd} PD · ${a.executionKind.label}] ${a.name}: ${a.description}",
                    style = MaterialTheme.typography.bodySmall,
                )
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
            "Ao confirmar, a ficha será convertida para ${targetTier.label}, os Pilares permanentes serão fixados e suas capacidades serão integradas à ficha divina.",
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
