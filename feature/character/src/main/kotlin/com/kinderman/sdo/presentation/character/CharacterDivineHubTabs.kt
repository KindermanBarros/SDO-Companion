package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.SpendableResource
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterDivineAscension
import com.kinderman.sdo.domain.model.CharacterDivineRuntime
import com.kinderman.sdo.domain.model.DerivedDivineEffects
import com.kinderman.sdo.domain.model.DivineFate
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.DivinePillars
import com.kinderman.sdo.domain.model.DivineRules
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.allCanonicalAbilitiesSafely
import com.kinderman.sdo.domain.model.convertVitalityOrAnchorToDestiny
import com.kinderman.sdo.domain.model.currentDivinePillars
import com.kinderman.sdo.domain.model.derivedDivineEffects
import com.kinderman.sdo.domain.model.divineLinkCapacity
import com.kinderman.sdo.domain.model.divineLinkLoad
import com.kinderman.sdo.domain.model.divineLinkOverloadCost
import com.kinderman.sdo.domain.model.isVesselAlive
import com.kinderman.sdo.domain.model.isVesselOperational
import com.kinderman.sdo.domain.model.resetDivineScene
import com.kinderman.sdo.domain.model.resolveAvailableDeityOptions
import com.kinderman.sdo.domain.model.violateDivineTabu
import com.kinderman.sdo.domain.model.withDivineAscension
import com.kinderman.sdo.domain.model.withHideVesselTabs
import com.kinderman.sdo.domain.model.withVesselActive
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoSwitch
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag

@Composable
internal fun CharacterDivineEssenceTab(
    character: Character,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    editable: Boolean,
    canChangeAscension: Boolean,
    onChange: (Character) -> Unit,
) {
    val ascension = character.divineAscension
    val runtime = character.divineRuntime
    val effects = character.derivedDivineEffects()
    val currentPillars = character.currentDivinePillars()
    val maxCap = if (ascension.tier == DivineTier.GREATER_GOD) 5 else 4
    val vesselAlive = character.isVesselAlive()
    val vesselOperational = character.isVesselOperational()

    var showAscensionEditor by rememberSaveable(character.id) { mutableStateOf(false) }
    var showRollbackDialog by rememberSaveable(character.id) { mutableStateOf(false) }
    val rollbackTargets = DivineAscensionCreation.availableRollbackTargets(character)

    TechPanel(
        modifier = Modifier.fillMaxWidth().testTag("divine_essence_tab"),
        accent = DivineGoldAccent,
    ) {
        SectionHeader("01", "Essência Divina")
        DivineEssenceIdentityCard(character, ascension, runtime)
        if (ascension.tabu.isNotBlank()) {
            DivineEssenceTabuCard(ascension.tabu, effects.domainActsBlockedByTabu)
        }
        DivineEssencePillarsCard(ascension, currentPillars, maxCap)
        DivineEssenceResourcesCard(character, runtime, effects)
        DivineVesselVisibilityCard(character, runtime, vesselAlive, vesselOperational, editable, onChange)
        DivineActionLayersReminderCard()
        if (canChangeAscension && editable) {
            DivineEssenceMasterActions(
                canRollback = rollbackTargets.isNotEmpty(),
                onManageAscension = { showAscensionEditor = true },
                onRollback = { showRollbackDialog = true },
            )
        }
    }

    if (showAscensionEditor && canChangeAscension && editable) {
        val deityOptions = resolveAvailableDeityOptions(character, catalog, characters)
        CharacterAscensionEditor(
            ascension = character.divineAscension,
            deities = deityOptions,
            onDismiss = { showAscensionEditor = false },
            onSave = { updated ->
                onChange(character.withDivineAscension(updated))
                showAscensionEditor = false
            },
        )
    }

    val canManageRollback = canChangeAscension && editable && rollbackTargets.isNotEmpty()
    if (showRollbackDialog && canManageRollback) {
        DivineRollbackDialog(
            currentTier = ascension.tier,
            targets = rollbackTargets,
            onDismiss = { showRollbackDialog = false },
            onConfirm = { targetTier ->
                onChange(DivineAscensionCreation.rollbackAscension(character, targetTier))
                showRollbackDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineEssenceMasterActions(
    canRollback: Boolean,
    onManageAscension: () -> Unit,
    onRollback: () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SdoOutlinedButton(
            onClick = onManageAscension,
            modifier = Modifier.testTag("divine_essence_edit_ascension"),
        ) {
            Text("Gerenciar Ascensão (Mestre)")
        }
        if (canRollback) {
            SdoOutlinedButton(
                onClick = onRollback,
                modifier = Modifier.testTag("divine_essence_rollback_ascension"),
            ) {
                Text("Reverter Ascensão", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private fun divineFateBadgeLabel(fate: DivineFate): String = when (fate) {
    DivineFate.ACTIVE -> "ATIVA"
    DivineFate.DEFEATED -> "DERROTADA"
    DivineFate.SEALED -> "SELADA"
    DivineFate.ERASED -> "APAGADA"
}

@Composable
private fun DivineEssenceIdentityCard(
    character: Character,
    ascension: CharacterDivineAscension,
    runtime: CharacterDivineRuntime,
) {
    SdoInsetCard(accent = DivinePinkAccent, contentPadding = 12.dp, verticalSpacing = 6.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.kinderman.sdo.ui.SdoCharacterAvatar(
                photoUri = character.photoUri,
                name = character.name,
                size = 56.dp,
                accent = DivineGoldAccent,
            )
            DivineEssenceIdentityHeader(
                character = character,
                ascension = ascension,
                divineFate = runtime.divineFate,
                modifier = Modifier.weight(1f),
            )
        }
        if (ascension.postura.isNotBlank()) {
            SdoMetadataText(
                "POSTURA // ${ascension.postura}",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineEssenceIdentityHeader(
    character: Character,
    ascension: CharacterDivineAscension,
    divineFate: DivineFate,
    modifier: Modifier = Modifier,
) {
    val fateColor = if (divineFate == DivineFate.ACTIVE) DivinePinkAccent else MaterialTheme.colorScheme.error
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TelemetryTag(ascension.tier.label, DivineGoldAccent)
            TelemetryTag(divineFateBadgeLabel(divineFate), fateColor)
        }
        SdoCardTitle(
            character.name.ifBlank { "DEIDADE SEM NOME" }.uppercase(),
            color = DivineGoldAccent,
            style = MaterialTheme.typography.titleLarge,
        )
        if (ascension.dominio.isNotBlank()) {
            Text(
                "Domínio: ${ascension.dominio}",
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (ascension.santuario.isNotBlank()) {
            SdoMetadataText(
                "SANTUÁRIO // ${ascension.santuario}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun DivineEssenceTabuCard(tabu: String, blocked: Boolean) {
    val accent = if (blocked) MaterialTheme.colorScheme.error else DivinePinkAccent
    val tag = if (blocked) "TABU VIOLADO NA CENA · ATOS BLOQUEADOS" else "TABU SAGRADO"
    SdoInsetCard(accent = accent) {
        TelemetryTag(tag, accent)
        Text(tabu, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun DivineEssencePillarsCard(
    ascension: CharacterDivineAscension,
    currentPillars: DivinePillars,
    maxCap: Int,
) {
    SdoInsetCard(accent = DivineGoldAccent, contentPadding = 12.dp, verticalSpacing = 8.dp) {
        TelemetryTag("PILARES DIVINOS // BASE × ATUAL", DivineGoldAccent)
        DivinePillarKind.entries.forEach { pillar ->
            DivinePillarBarRow(
                pillar = pillar,
                base = ascension.pillars.get(pillar),
                current = currentPillars.get(pillar),
                maxCap = maxCap,
            )
        }
    }
}

@Composable
private fun DivineEssenceResourcesCard(
    character: Character,
    runtime: CharacterDivineRuntime,
    effects: DerivedDivineEffects,
) {
    val capacity = character.divineLinkCapacity()
    val load = character.divineLinkLoad()
    val overload = character.divineLinkOverloadCost()
    val pdFraction = if (character.destinyMaximum > 0) {
        character.destiny.current.toFloat() / character.destinyMaximum
    } else {
        0f
    }
    val presenceFraction = when {
        capacity > 0 -> (load.toFloat() / capacity).coerceIn(0f, 1f)
        load > 0 -> 1f
        else -> 0f
    }
    SdoInsetCard(accent = DivinePinkAccent, contentPadding = 12.dp, verticalSpacing = 10.dp) {
        TelemetryTag("RECURSOS DIVINOS", DivinePinkAccent)
        DivineMetricBar(
            label = "PONTOS DE DESTINO (PD)",
            valueText = "${character.destiny.current} / ${character.destinyMaximum}",
            fraction = pdFraction,
            accent = DivineGoldAccent,
            subtitle = "+${effects.pdPerSession} PD por sessão · Gasto na cena: ${runtime.pdSpentInCurrentScene} PD",
        )
        DivineMetricBar(
            label = "CORRUPÇÃO DIVINA",
            valueText = "${character.corruption.current}% · ${effects.corruptionStage.label}",
            fraction = (character.corruption.current / 100f).coerceIn(0f, 1f),
            accent = if (character.corruption.current >= 75) MaterialTheme.colorScheme.error else DivinePinkAccent,
            subtitle = effects.corruptionStage.summary,
        )
        DivineMetricBar(
            label = "CAPACIDADE DE PRESENÇA",
            valueText = "$load / $capacity" + if (overload > 0) " (Sobrecarga +$overload)" else "",
            fraction = presenceFraction,
            accent = if (overload > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
            subtitle = effects.presencaQualitativeSummary,
        )
    }
}

private fun vesselVisibilityTag(
    character: Character,
    runtime: CharacterDivineRuntime,
    vesselAlive: Boolean,
): String = when {
    !vesselAlive -> "RECEPTÁCULO // INDISPONÍVEL (CORPO CAÍDO)"
    !runtime.vesselActive -> "RECEPTÁCULO // DESATIVADO"
    runtime.hideVesselTabs -> "RECEPTÁCULO // ABAS OCULTAS"
    else -> "RECEPTÁCULO // ATIVO · PV ${character.life.current}/${character.lifeMaximum}"
}

@Composable
private fun DivineVesselVisibilityCard(
    character: Character,
    runtime: CharacterDivineRuntime,
    vesselAlive: Boolean,
    vesselOperational: Boolean,
    editable: Boolean,
    onChange: (Character) -> Unit,
) {
    SdoInsetCard(
        accent = if (vesselOperational) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
        contentPadding = 12.dp,
        verticalSpacing = 6.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                TelemetryTag(
                    vesselVisibilityTag(character, runtime, vesselAlive),
                    if (vesselOperational) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Ocultar abas do Receptáculo no navegador da ficha (ative ou desative o corpo físico em Atos e Vínculos).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.testTag("divine_toggle_vessel_tabs")) {
                SdoSwitch(
                    checked = !runtime.hideVesselTabs,
                    onCheckedChange = { visible -> if (editable) onChange(character.withHideVesselTabs(!visible)) },
                    enabled = editable && vesselOperational,
                )
            }
        }
    }
}

@Composable
private fun DivineActionLayersReminderCard() {
    SdoInsetCard(accent = MaterialTheme.colorScheme.outlineVariant, contentPadding = 10.dp, verticalSpacing = 4.dp) {
        TelemetryTag("REGRAS // 3 CAMADAS DE AÇÃO DIVINA")
        Text(
            "• 0 PD (à vontade): Manifestações menores do Domínio e Passivas Divinas.\n" +
                "• PD (Atos de Domínio): Sem rolagem contra o mundo comum; resistência de PJ = CD 15 + Pilar + PD extras.\n" +
                "• Receptáculo: Magias e combate tático apenas enquanto o corpo físico estiver ativo e vivo (PV > 0).",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun CharacterDivineActsLinksTab(
    character: Character,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    editable: Boolean,
    canChangeAscension: Boolean,
    onChange: (Character) -> Unit,
) {
    var error by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var confirmTabu by rememberSaveable(character.id) { mutableStateOf(false) }
    var confirmReset by rememberSaveable(character.id) { mutableStateOf(false) }
    var confirmRecover by rememberSaveable(character.id) { mutableStateOf(false) }

    TechPanel(
        modifier = Modifier.fillMaxWidth().testTag("divine_acts_links_tab"),
        accent = DivinePinkAccent,
    ) {
        SectionHeader("02", "Atos e Vínculos")
        error?.let {
            SdoInsetCard(accent = MaterialTheme.colorScheme.error) {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        }
        DivineVesselActivationCard(
            character = character,
            editable = editable,
            onSuccess = { next ->
                error = null
                onChange(next)
            },
            onFailure = { error = it },
        )
        DivineDomainActsCard(
            character = character,
            editable = editable,
            onExecuteAct = { next ->
                error = null
                onChange(next)
            },
            onConfirmTabu = { confirmTabu = true },
            onConfirmRecover = { confirmRecover = true },
            onConfirmReset = { confirmReset = true },
        )
        CharacterDivinePowerSection(
            character = character,
            editable = editable,
            canChangeAscension = canChangeAscension,
            onChange = onChange,
        )
        CharacterDivineMarksConditionPanel(
            character = character,
            catalog = catalog,
            characters = characters,
            enabled = editable,
            onChange = onChange,
            embedded = true,
        )
    }

    DivineSceneConfirmationDialogs(
        character = character,
        confirmTabu = confirmTabu,
        confirmReset = confirmReset,
        confirmRecover = confirmRecover,
        onDismissTabu = { confirmTabu = false },
        onDismissReset = { confirmReset = false },
        onDismissRecover = { confirmRecover = false },
        onChange = { next ->
            error = null
            onChange(next)
        },
        onError = { error = it },
    )
}

private fun vesselActivationDescription(
    character: Character,
    runtime: CharacterDivineRuntime,
    vesselAlive: Boolean,
): String = when {
    !vesselAlive -> "Corpo físico indisponível (PV ${character.life.current}/${character.lifeMaximum}, destino ${runtime.divineFate.name}). O Receptáculo só é válido enquanto estiver vivo."
    runtime.vesselActive -> "Receptáculo ativo (PV ${character.life.current}/${character.lifeMaximum}). Abas táticas habilitadas."
    else -> "Receptáculo desativado. Ative para encarnar no corpo físico e usar as abas táticas."
}

@Composable
private fun DivineVesselActivationCard(
    character: Character,
    editable: Boolean,
    onSuccess: (Character) -> Unit,
    onFailure: (String?) -> Unit,
) {
    val runtime = character.divineRuntime
    val vesselAlive = character.isVesselAlive()
    val vesselOperational = character.isVesselOperational()
    SdoInsetCard(
        accent = if (vesselOperational) DivineGoldAccent else MaterialTheme.colorScheme.outlineVariant,
        contentPadding = 12.dp,
        verticalSpacing = 8.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                TelemetryTag("RECEPTÁCULO // CORPO FÍSICO (CUSTO 2 PRESENÇA)", DivineGoldAccent)
                Text(
                    vesselActivationDescription(character, runtime, vesselAlive),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(Modifier.testTag("divine_vessel_active_switch")) {
                SdoSwitch(
                    checked = vesselOperational,
                    onCheckedChange = { enable ->
                        if (editable) {
                            runCatching { character.withVesselActive(enable) }
                                .onSuccess(onSuccess)
                                .onFailure { onFailure(it.message) }
                        }
                    },
                    enabled = editable && (vesselOperational || vesselAlive),
                )
            }
        }
    }
}

private fun canCastDomainAct(
    character: Character,
    effects: DerivedDivineEffects,
    editable: Boolean,
    pdCost: Int,
): Boolean {
    val fate = character.divineRuntime.divineFate
    val fateAllows = fate != DivineFate.SEALED && fate != DivineFate.ERASED
    return editable && !effects.domainActsBlockedByTabu && fateAllows && character.destiny.current >= pdCost
}

private fun spendDomainActPd(character: Character, pdCost: Int): Character = character.copy(
    destiny = character.destiny.copy(current = (character.destiny.current - pdCost).coerceAtLeast(0)),
    divineRuntime = character.divineRuntime.copy(
        pdSpentInCurrentScene = character.divineRuntime.pdSpentInCurrentScene + pdCost,
        channeledInCurrentScene = true,
    ),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineDomainActsCard(
    character: Character,
    editable: Boolean,
    onExecuteAct: (Character) -> Unit,
    onConfirmTabu: () -> Unit,
    onConfirmRecover: () -> Unit,
    onConfirmReset: () -> Unit,
) {
    val runtime = character.divineRuntime
    val ascension = character.divineAscension
    val effects = character.derivedDivineEffects()
    val currentPillars = character.currentDivinePillars()
    val baseDc = DivineRules.calculateDirectResistanceDc(currentPillars.dominio)
    val maxActCost = if (ascension.tier == DivineTier.GREATER_GOD) 7 else 5
    var showActCatalog by rememberSaveable(character.id) { mutableStateOf(false) }
    var showManualAct by rememberSaveable(character.id) { mutableStateOf(false) }
    val domainAbilities = character.allCanonicalAbilitiesSafely().filter {
        val cost = it.cost as? AbilityCost.PowerCost
        cost != null && (cost.resource == SpendableResource.PD || cost.isDivineOrLuckBased)
    }

    SdoInsetCard(accent = DivinePinkAccent, contentPadding = 12.dp, verticalSpacing = 10.dp) {
        TelemetryTag("ATOS DE DOMÍNIO · PD ${character.destiny.current}/${character.destinyMaximum}", DivinePinkAccent)
        SdoMetadataText(
            "CD BASE CONTRA PJs: $baseDc (15 + Domínio ${currentPillars.dominio} + PD extras)",
            color = MaterialTheme.colorScheme.secondary,
            style = MaterialTheme.typography.labelSmall,
        )
        if (editable) {
            DivineDomainActsActionRow(
                onOpenCatalog = { showActCatalog = true },
                onCreateManual = { showManualAct = true },
            )
        }
        if (effects.domainActsBlockedByTabu) {
            Text(
                stringResource(R.string.character_divine_blocked),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        DivineDomainActsList(
            character = character,
            domainAbilities = domainAbilities,
            effects = effects,
            baseDc = baseDc,
            editable = editable,
            onExecuteAct = onExecuteAct,
        )
        if (editable) {
            DivineDomainSceneActions(
                hasTabu = ascension.tabu.isNotBlank(),
                tabuBlocked = effects.domainActsBlockedByTabu,
                canRecover = character.destiny.current < character.destinyMaximum,
                hasSceneActivity = runtime.tabuViolatedInScene ||
                    runtime.pdSpentInCurrentScene > 0 ||
                    runtime.channeledInCurrentScene,
                onConfirmTabu = onConfirmTabu,
                onConfirmRecover = onConfirmRecover,
                onConfirmReset = onConfirmReset,
            )
        }
    }

    if (editable) {
        DivineDomainActsDialogHost(
            maxActCost = maxActCost,
            domainAbilities = domainAbilities,
            showActCatalog = showActCatalog,
            showManualAct = showManualAct,
            onDismissCatalog = { showActCatalog = false },
            onDismissManual = { showManualAct = false },
            onAddAbility = { ability ->
                onExecuteAct(character.copy(abilities = character.allCanonicalAbilitiesSafely() + ability))
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineDomainActsActionRow(
    onOpenCatalog: () -> Unit,
    onCreateManual: () -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SdoButton(
            onClick = onOpenCatalog,
            modifier = Modifier.testTag("divine_acts_catalog_btn"),
        ) {
            Text("Selecionar do catálogo")
        }
        SdoOutlinedButton(
            onClick = onCreateManual,
            modifier = Modifier.testTag("divine_acts_manual_btn"),
        ) {
            Text("Criar manualmente")
        }
    }
}

@Composable
private fun DivineDomainActsList(
    character: Character,
    domainAbilities: List<com.kinderman.sdo.domain.model.Ability>,
    effects: DerivedDivineEffects,
    baseDc: Int,
    editable: Boolean,
    onExecuteAct: (Character) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (domainAbilities.isEmpty()) {
            Text(
                "Nenhum Ato de Domínio com custo em PD cadastrado ainda.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            domainAbilities.forEach { act ->
                val pdCost = (act.cost as? AbilityCost.PowerCost)?.amount ?: 1
                DivineDomainActItemCard(
                    name = act.name,
                    effect = act.effect,
                    pdCost = pdCost,
                    baseDc = baseDc,
                    editable = editable,
                    canCast = canCastDomainAct(character, effects, editable, pdCost),
                    onExecute = { onExecuteAct(spendDomainActPd(character, pdCost)) },
                )
            }
        }
    }
}

@Composable
private fun DivineDomainActsDialogHost(
    maxActCost: Int,
    domainAbilities: List<com.kinderman.sdo.domain.model.Ability>,
    showActCatalog: Boolean,
    showManualAct: Boolean,
    onDismissCatalog: () -> Unit,
    onDismissManual: () -> Unit,
    onAddAbility: (com.kinderman.sdo.domain.model.Ability) -> Unit,
) {
    if (showActCatalog) {
        DivineDomainActPresetPickerDialog(
            maxActCost = maxActCost,
            existingActNames = domainAbilities.map { it.name.trim().lowercase() }.toSet(),
            onDismiss = onDismissCatalog,
            onSelect = { preset ->
                onAddAbility(preset.toCanonicalAbility())
                onDismissCatalog()
            },
        )
    }
    if (showManualAct) {
        DivineManualDomainActDialog(
            maxActCost = maxActCost,
            onDismiss = onDismissManual,
            onSave = { ability ->
                onAddAbility(ability)
                onDismissManual()
            },
        )
    }
}

@Composable
private fun DivineDomainActItemCard(
    name: String,
    effect: String,
    pdCost: Int,
    baseDc: Int,
    editable: Boolean,
    canCast: Boolean,
    onExecute: () -> Unit,
) {
    SdoInsetCard(accent = DivineGoldAccent, contentPadding = 10.dp, verticalSpacing = 4.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TelemetryTag("$pdCost PD · CD $baseDc", DivineGoldAccent)
        }
        if (effect.isNotBlank()) {
            Text(effect, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (editable) {
            SdoButton(
                onClick = onExecute,
                enabled = canCast,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Executar Ato (-$pdCost PD)")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineDomainSceneActions(
    hasTabu: Boolean,
    tabuBlocked: Boolean,
    canRecover: Boolean,
    hasSceneActivity: Boolean,
    onConfirmTabu: () -> Unit,
    onConfirmRecover: () -> Unit,
    onConfirmReset: () -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasTabu) {
            SdoOutlinedButton(onClick = onConfirmTabu, enabled = !tabuBlocked) {
                Text(stringResource(R.string.character_divine_break_tabu))
            }
        }
        SdoOutlinedButton(onClick = onConfirmRecover, enabled = canRecover) {
            Text(stringResource(R.string.character_divine_recover))
        }
        if (hasSceneActivity) {
            SdoOutlinedButton(onClick = onConfirmReset) {
                Text(stringResource(R.string.character_divine_reset))
            }
        }
    }
}

@Composable
private fun DivineSceneConfirmationDialogs(
    character: Character,
    confirmTabu: Boolean,
    confirmReset: Boolean,
    confirmRecover: Boolean,
    onDismissTabu: () -> Unit,
    onDismissReset: () -> Unit,
    onDismissRecover: () -> Unit,
    onChange: (Character) -> Unit,
    onError: (String?) -> Unit,
) {
    if (confirmTabu) {
        DivineConfirmation(
            title = R.string.character_divine_break_tabu,
            message = stringResource(R.string.character_divine_tabu_confirm, DivineRules.TABU_VIOLATION_PD_COST),
            dismiss = onDismissTabu,
            apply = {
                onDismissTabu()
                if (!character.divineRuntime.tabuViolatedInScene) onChange(character.violateDivineTabu())
            },
        )
    } else if (confirmReset) {
        DivineConfirmation(
            title = R.string.character_divine_reset,
            message = stringResource(R.string.character_divine_reset_confirm),
            dismiss = onDismissReset,
            apply = {
                onDismissReset()
                onChange(character.resetDivineScene())
            },
        )
    } else if (confirmRecover) {
        DivineConfirmation(
            title = R.string.character_divine_recover,
            message = stringResource(R.string.character_divine_recover_anchor),
            dismiss = onDismissRecover,
            apply = {
                onDismissRecover()
                runCatching { character.convertVitalityOrAnchorToDestiny() }
                    .onSuccess(onChange)
                    .onFailure { onError(it.message) }
            },
        )
    }
}

@Composable
internal fun DivinePillarBarRow(
    pillar: DivinePillarKind,
    base: Int,
    current: Int,
    maxCap: Int,
) {
    val suppressed = (base - current).coerceAtLeast(0)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        DivinePillarBarHeader(pillar, base, current, maxCap, suppressed)
        DivinePillarBarSegments(base, current, maxCap)
    }
}

@Composable
private fun DivinePillarBarHeader(
    pillar: DivinePillarKind,
    base: Int,
    current: Int,
    maxCap: Int,
    suppressed: Int,
) {
    val valueText = if (suppressed > 0) "$current / $maxCap (base $base)" else "$current / $maxCap"
    val valueColor = if (suppressed > 0) MaterialTheme.colorScheme.error else DivineGoldAccent
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(pillar.label.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (suppressed > 0) {
                TelemetryTag("SUPRIMIDO -$suppressed", MaterialTheme.colorScheme.error)
            }
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = valueColor)
        }
    }
}

@Composable
internal fun DivinePillarBarSegments(
    base: Int,
    current: Int,
    maxCap: Int,
) {
    val suppressedColor = MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
    val emptyColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (slot in 1..maxCap) {
            val color = pillarSlotColor(slot, current, base, suppressedColor, emptyColor)
            Box(
                Modifier
                    .weight(1f)
                    .height(8.dp)
                    .clip(CutCornerShape(topEnd = 4.dp, bottomStart = 4.dp))
                    .background(color),
            )
        }
    }
}

private fun pillarSlotColor(
    slot: Int,
    current: Int,
    base: Int,
    suppressedColor: Color,
    emptyColor: Color,
): Color = when {
    slot <= current -> DivineGoldAccent
    slot <= base -> suppressedColor
    else -> emptyColor
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DivineMetricBar(
    label: String,
    valueText: String,
    fraction: Float,
    accent: Color,
    subtitle: String = "",
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CutCornerShape(topEnd = 4.dp, bottomStart = 4.dp))
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0f, 1f))
                    .height(8.dp)
                    .background(accent),
            )
        }
        if (subtitle.isNotBlank()) {
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
