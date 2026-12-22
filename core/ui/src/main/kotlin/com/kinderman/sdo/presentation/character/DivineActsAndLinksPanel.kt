package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterDivineRuntime
import com.kinderman.sdo.domain.model.DivineLink
import com.kinderman.sdo.domain.model.DivineLinkTargetType
import com.kinderman.sdo.domain.model.DivineRules
import com.kinderman.sdo.domain.model.canPayDivineCost
import com.kinderman.sdo.domain.model.divineOverloadDue
import com.kinderman.sdo.domain.model.payDivineOverload
import com.kinderman.sdo.ui.SdoField
import com.kinderman.sdo.domain.model.payDivineCost
import com.kinderman.sdo.domain.model.convertVitalityOrAnchorToDestiny
import com.kinderman.sdo.domain.model.currentDivinePillars
import com.kinderman.sdo.domain.model.derivedDivineEffects
import com.kinderman.sdo.domain.model.divineLinkCapacity
import com.kinderman.sdo.domain.model.divineLinkLoad
import com.kinderman.sdo.domain.model.divineLinkOverloadCost
import com.kinderman.sdo.domain.model.divineLinkValidationError
import com.kinderman.sdo.domain.model.domainActAbilities
import com.kinderman.sdo.domain.model.isVesselAlive
import com.kinderman.sdo.domain.model.isVesselOperational
import com.kinderman.sdo.domain.model.resetDivineScene
import com.kinderman.sdo.domain.model.withDivineLink
import com.kinderman.sdo.domain.model.withRemovedDivineLink
import com.kinderman.sdo.domain.model.withVesselActive
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.ui.SdoButton
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoInfoButton
import com.kinderman.sdo.ui.SdoInfoItem
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SdoSwitch
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.TelemetryTag

private fun vesselActivationStatus(
    character: Character,
    runtime: CharacterDivineRuntime,
    vesselAlive: Boolean,
): String = when {
    !vesselAlive -> "Verifique o estado · PV ${character.life.current}/${character.lifeMaximum}"
    runtime.vesselActive -> "Ativo · PV ${character.life.current}/${character.lifeMaximum}"
    else -> "Desativado"
}

private val vesselInfoItems = listOf(
    SdoInfoItem(
        title = "Custo em Presença",
        body = "Ativar o Receptáculo consome 2 pontos de Presença (como um Avatar).",
        badge = "2 PRESENÇA",
    ),
    SdoInfoItem(
        title = "Condição do Corpo",
        body = "Confira os PV e o estado da deidade. A mesa decide se o corpo pode agir.",
        badge = "PV > 0",
    ),
    SdoInfoItem(
        title = "Combate & Magias",
        body = "A visibilidade das abas táticas é ajustada separadamente na ficha.",
    ),
)

private fun domainActsInfoItems(dominio: Int, baseDc: Int) = listOf(
    SdoInfoItem(
        title = "CD contra PJs: $baseDc",
        body = "Fórmula: 15 + Domínio ($dominio) + PD extras investidos. Contra o mundo comum, Atos de Domínio não exigem rolagem.",
        badge = "RESISTÊNCIA",
    ),
    SdoInfoItem(
        title = "Violação de Tabu",
        body = "A regra sugere ${DivineRules.TABU_VIOLATION_PD_COST} PD e pausa nos Atos até o fim da cena. A mesa decide.",
        badge = "TABU",
    ),
    SdoInfoItem(
        title = "Recuperação & Cena",
        body = "Recupere PD convertendo Vitalidade/Âncora ou reinicie os gastos e marcadores ao trocar de cena.",
    ),
)

private val divineLinksInfoItems = listOf(
    SdoInfoItem(
        title = "Custo de Presença",
        body = "Âncora / Arauto consome 1 Presença; Avatar consome 2 Presença. Capacidade total = 2 × Presença atual.",
        badge = "CAPACIDADE",
    ),
    SdoInfoItem(
        title = "Sobrecarga",
        body = "Sugestão: até 2 pontos extras, a 1 PD por ponto por cena. O pagamento é opcional e não altera vínculos.",
        badge = "LIMITE +2",
    ),
    SdoInfoItem(
        title = "Dádivas Concedidas",
        body = "Vincule companheiros da campanha ou NPCs manuais e associe Poderes ou Magias criados no molde oficial.",
        badge = "PODERES & MAGIAS",
    ),
)

@Composable
fun DivineVesselActivationCard(
    character: Character,
    editable: Boolean,
    onSuccess: (Character) -> Unit,
    onFailure: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val runtime = character.divineRuntime
    val vesselAlive = character.isVesselAlive()
    val vesselOperational = character.isVesselOperational()
    SdoInsetCard(
        modifier = modifier,
        accent = if (vesselOperational) DivineGoldAccent else MaterialTheme.colorScheme.outlineVariant,
        contentPadding = 12.dp,
        verticalSpacing = 4.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TelemetryTag("RECEPTÁCULO · 2 PRESENÇA", DivineGoldAccent)
                Text(
                    vesselActivationStatus(character, runtime, vesselAlive),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SdoInfoButton(
                title = "Receptáculo Físico",
                items = vesselInfoItems,
                accent = DivineGoldAccent,
                modifier = Modifier.testTag("divine_vessel_info_btn"),
            )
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
                    enabled = editable,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DivineDomainActsCard(
    character: Character,
    editable: Boolean,
    onConfirmRecover: () -> Unit,
    onConfirmReset: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenCatalog: (() -> Unit)? = null,
    onCreateManual: (() -> Unit)? = null,
    onPayAct: ((Character) -> Unit)? = null,
) {
    val runtime = character.divineRuntime
    val effects = character.derivedDivineEffects()
    val currentPillars = character.currentDivinePillars()
    val baseDc = DivineRules.calculateDirectResistanceDc(currentPillars.dominio)
    val domainAbilities = character.domainActAbilities()

    SdoInsetCard(
        modifier = modifier.testTag("divine_domain_acts_card"),
        accent = DivinePinkAccent,
        contentPadding = 12.dp,
        verticalSpacing = 10.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TelemetryTag("ATOS · PD ${character.destiny.current}/${character.destinyMaximum}", DivinePinkAccent)
                TelemetryTag("CD $baseDc", MaterialTheme.colorScheme.secondary)
            }
            SdoInfoButton(
                title = "Atos de Domínio",
                items = domainActsInfoItems(currentPillars.dominio, baseDc),
                accent = DivinePinkAccent,
                modifier = Modifier.testTag("divine_acts_info_btn"),
            )
        }
        if (editable && onOpenCatalog != null && onCreateManual != null) {
            DivineDomainActsActionRow(onOpenCatalog = onOpenCatalog, onCreateManual = onCreateManual)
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
            baseDc = baseDc,
            onPayAct = onPayAct?.takeIf { editable },
        )
        if (editable) {
            DivineDomainSceneActions(
                canRecover = character.destiny.current < character.destinyMaximum,
                hasSceneActivity = runtime.scenePillarSuppression.totalPoints > 0 || runtime.tabuViolatedInScene ||
                    runtime.pdSpentInCurrentScene > 0 ||
                    runtime.channeledInCurrentScene,
                onConfirmRecover = onConfirmRecover,
                onConfirmReset = onConfirmReset,
            )
        }
    }
}

@Composable
private fun DivineDomainActsActionRow(
    onOpenCatalog: () -> Unit,
    onCreateManual: () -> Unit,
) {
    val compactPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
    val actions = listOf(
        Triple("Do catálogo", "divine_acts_catalog_btn", true to onOpenCatalog),
        Triple("Criar manual", "divine_acts_manual_btn", false to onCreateManual),
    )
    SdoResponsiveGrid(
        items = actions,
        minItemWidth = 132.dp,
        maxColumns = 2,
        horizontalSpacing = 8.dp,
        verticalSpacing = 8.dp,
    ) { (label, tag, actionSpec), itemModifier ->
        val (primary, onClick) = actionSpec
        if (primary) {
            SdoButton(onClick = onClick, modifier = itemModifier.testTag(tag)) {
                AdaptiveSingleLineText(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    minimumSize = 10.sp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        } else {
            SdoOutlinedButton(onClick = onClick, modifier = itemModifier.testTag(tag), contentPadding = compactPadding) {
                AdaptiveSingleLineText(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    minimumSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
private fun DivineDomainActsList(
    character: Character,
    domainAbilities: List<Ability>,
    baseDc: Int,
    onPayAct: ((Character) -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (domainAbilities.isEmpty()) {
            Text(
                "Nenhum Ato de Domínio cadastrado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            domainAbilities.forEach { act ->
                val pdCost = (act.cost as? AbilityCost.PowerCost)?.amount ?: 1
                DivineDomainActItemCard(
                    act = act,
                    pdCost = pdCost,
                    baseDc = baseDc,
                    canPay = character.canPayDivineCost(pdCost),
                    onPay = onPayAct?.let { execute ->
                        { execute(character.payDivineCost(pdCost)) }
                    },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineDomainActItemCard(
    act: Ability,
    pdCost: Int,
    baseDc: Int,
    canPay: Boolean,
    onPay: (() -> Unit)?,
) {
    SdoInsetCard(accent = DivineGoldAccent, contentPadding = 12.dp, verticalSpacing = 6.dp) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag("$pdCost PD", DivineGoldAccent)
            TelemetryTag("CD $baseDc", DivinePinkAccent)
        }
        SdoCardTitle(
            text = act.name.ifBlank { "Ato sem nome" },
            style = MaterialTheme.typography.titleSmall,
        )
        if (act.effect.isNotBlank()) {
            Text(act.effect, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onPay != null && pdCost > 0) {
            SdoButton(
                onClick = onPay,
                enabled = canPay,
                modifier = Modifier.fillMaxWidth().testTag("divine_execute_act_${act.id}"),
            ) {
                Text(if (canPay) "Descontar $pdCost PD" else "PD insuficientes para o desconto")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineDomainSceneActions(
    canRecover: Boolean,
    hasSceneActivity: Boolean,
    onConfirmRecover: () -> Unit,
    onConfirmReset: () -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
fun DivineLinksSection(
    character: Character,
    characters: List<Character>,
    catalog: List<CatalogEntry>,
    editable: Boolean,
    onChange: (Character) -> Unit,
    onError: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val charactersById = remember(characters) { characters.associateBy(Character::id) }
    val links = character.divineRuntime.links
    val load = character.divineLinkLoad()
    val capacity = character.divineLinkCapacity()
    val overload = character.divineLinkOverloadCost()
    var editingLink by remember(character.id) { mutableStateOf<DivineLink?>(null) }
    var creatingLink by rememberSaveable(character.id) { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth().testTag("divine_links_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        DivineLinksHeader(load = load, capacity = capacity, overload = overload)
        if (editable && overload > 0) {
            DivineOverloadPayment(character, onChange)
        }
        if (editable) {
            SdoButton(
                onClick = { creatingLink = true },
                modifier = Modifier.fillMaxWidth().testTag("divine_links_add_btn"),
            ) {
                Text("+ Adicionar Vínculo")
            }
        }
        if (links.isEmpty()) {
            Text(
                "Nenhum vínculo cadastrado.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            links.forEach { link ->
                DivineLinkCard(
                    link = link,
                    displayName = link.displayName(charactersById),
                    editable = editable,
                    onToggleActive = {
                        applyDivineLinkUpdate(character, link.copy(active = !link.active), onChange, onError)
                    },
                    onEdit = { editingLink = link },
                    onRemove = {
                        onError(null)
                        onChange(character.withRemovedDivineLink(link.id))
                    },
                )
            }
        }
    }

    if (editable && (creatingLink || editingLink != null)) {
        DivineLinkEditorDialog(
            deity = character,
            characters = characters,
            catalog = catalog,
            existing = editingLink,
            onDismiss = {
                creatingLink = false
                editingLink = null
            },
            onSave = { saved ->
                applyDivineLinkUpdate(character, saved, onChange, onError)
                creatingLink = false
                editingLink = null
            },
        )
    }
}

@Composable
private fun DivineOverloadPayment(character: Character, onChange: (Character) -> Unit) {
    var scene by rememberSaveable(character.id) { mutableStateOf("") }
    val due = character.divineOverloadDue(scene)
    val canPay = character.canPayDivineCost(due)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SdoField(
            label = "Cena para pagamento opcional",
            value = scene,
            onValueChange = { scene = it },
            supportingText = "Use o mesmo identificador para descontar o que já foi pago nesta cena.",
            modifier = Modifier.fillMaxWidth(),
        )
        SdoOutlinedButton(
            onClick = { onChange(character.payDivineOverload(scene)) },
            enabled = scene.isNotBlank() && due > 0 && canPay,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                when {
                    due == 0 -> "Sobrecarga já paga nesta cena"
                    !canPay -> "Saldo insuficiente para pagar $due PD"
                    else -> "Pagar sobrecarga ($due PD)"
                },
            )
        }
    }
}

private fun applyDivineLinkUpdate(
    character: Character,
    link: DivineLink,
    onChange: (Character) -> Unit,
    onError: (String?) -> Unit,
) {
    val validationError = divineLinkValidationError(link)
    if (validationError != null) {
        onError(validationError)
        return
    }
    onError(null)
    onChange(character.withDivineLink(link))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineLinksHeader(load: Int, capacity: Int, overload: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag("VÍNCULOS · $load/$capacity", DivineGoldAccent)
            if (overload > 0) {
                TelemetryTag("EXCESSO +$overload", MaterialTheme.colorScheme.error)
            }
        }
        SdoInfoButton(
            title = "Vínculos & Presença",
            items = divineLinksInfoItems,
            accent = DivineGoldAccent,
            modifier = Modifier.testTag("divine_links_info_btn"),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineLinkCard(
    link: DivineLink,
    displayName: String,
    editable: Boolean,
    onToggleActive: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val isVessel = link.targetType == DivineLinkTargetType.VESSEL
    val accent = when {
        !link.active -> MaterialTheme.colorScheme.outlineVariant
        isVessel -> DivineGoldAccent
        else -> DivinePinkAccent
    }
    SdoInsetCard(
        modifier = Modifier.testTag("divine_link_card_${link.id}"),
        accent = accent,
        contentPadding = 12.dp,
        verticalSpacing = 8.dp,
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag(link.targetType.label, MaterialTheme.colorScheme.secondary)
            TelemetryTag("${link.kind.label} (${link.kind.capacityCost})", DivineGoldAccent)
            TelemetryTag(
                if (link.active) "Ativo" else "Suspenso",
                if (link.active) DivinePinkAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SdoCardTitle(text = displayName, style = MaterialTheme.typography.titleSmall)
        if (link.notes.isNotBlank()) {
            Text(link.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DivineLinkGrantedSummary(abilities = link.grantedAbilities)
        if (editable) {
            DivineLinkCardActions(
                isVessel = isVessel,
                active = link.active,
                onToggleActive = onToggleActive,
                onEdit = onEdit,
                onRemove = onRemove,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DivineLinkGrantedSummary(abilities: List<Ability>) {
    if (abilities.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SdoMetadataText("CONCEDIDOS (${abilities.size})", color = DivineGoldAccent)
        abilities.forEachIndexed { index, ability ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TelemetryTag(
                        ability.kind.label,
                        if (ability.kind == AbilityKind.SPELL) DivinePinkAccent else DivineGoldAccent,
                    )
                }
                Text(
                    ability.name.ifBlank { "Dádiva sem nome" },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                SdoMetadataText(ability.compactSummary(), color = MaterialTheme.colorScheme.secondary)
                if (ability.effect.isNotBlank()) {
                    Text(
                        ability.effect,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                    )
                }
            }
        }
    }
}

@Composable
private fun DivineLinkCardActions(
    isVessel: Boolean,
    active: Boolean,
    onToggleActive: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) {
    val compactPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!isVessel) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SdoOutlinedButton(
                    onClick = onToggleActive,
                    modifier = Modifier.weight(1f),
                    contentPadding = compactPadding,
                ) {
                    AdaptiveSingleLineText(
                        text = if (active) "Pausar" else "Ativar",
                        style = MaterialTheme.typography.labelLarge,
                        minimumSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                SdoOutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                    contentPadding = compactPadding,
                ) {
                    AdaptiveSingleLineText(
                        text = "Editar",
                        style = MaterialTheme.typography.labelLarge,
                        minimumSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            SdoOutlinedButton(
                onClick = onRemove,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = compactPadding,
            ) {
                AdaptiveSingleLineText(
                    text = "Remover vínculo",
                    style = MaterialTheme.typography.labelLarge,
                    minimumSize = 10.sp,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        } else {
            SdoOutlinedButton(
                onClick = onEdit,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = compactPadding,
            ) {
                AdaptiveSingleLineText(
                    text = "Editar dádivas do Receptáculo",
                    style = MaterialTheme.typography.labelLarge,
                    minimumSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun DivineSceneConfirmationDialogs(
    character: Character,
    confirmReset: Boolean,
    confirmRecover: Boolean,
    onDismissReset: () -> Unit,
    onDismissRecover: () -> Unit,
    onChange: (Character) -> Unit,
    onError: (String?) -> Unit,
) {
    if (confirmReset) {
        DivineSimpleConfirmationDialog(
            title = stringResource(R.string.character_divine_reset),
            message = stringResource(R.string.character_divine_reset_confirm),
            onDismiss = onDismissReset,
            onConfirm = {
                onDismissReset()
                onChange(character.resetDivineScene())
            },
        )
    } else if (confirmRecover) {
        DivineSimpleConfirmationDialog(
            title = stringResource(R.string.character_divine_recover),
            message = stringResource(R.string.character_divine_recover_anchor),
            onDismiss = onDismissRecover,
            onConfirm = {
                onDismissRecover()
                runCatching { character.convertVitalityOrAnchorToDestiny() }
                    .onSuccess(onChange)
                    .onFailure { onError(it.message) }
            },
        )
    }
}

@Composable
private fun DivineSimpleConfirmationDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = sharedDivineDialogShape(),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, color = DivinePinkAccent) },
        text = { Text(message) },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("Cancelar") } },
        confirmButton = { SdoButton(onClick = onConfirm) { Text("Confirmar") } },
    )
}
