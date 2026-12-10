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
import com.kinderman.sdo.R
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.SpendableResource
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.DivineFate
import com.kinderman.sdo.domain.model.DivinePillarKind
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CharacterDivineEssenceTab(
    character: Character,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    editable: Boolean,
    canChangeAscension: Boolean,
    onChange: (Character) -> Unit,
    onOpenPhotoPicker: () -> Unit,
) {
    val ascension = character.divineAscension
    val runtime = character.divineRuntime
    val effects = character.derivedDivineEffects()
    val currentPillars = character.currentDivinePillars()
    val maxCap = if (ascension.tier == DivineTier.GREATER_GOD) 5 else 4
    val capacity = character.divineLinkCapacity()
    val load = character.divineLinkLoad()
    val overload = character.divineLinkOverloadCost()
    val vesselAlive = character.isVesselAlive()
    val vesselOperational = character.isVesselOperational()

    var showAscensionEditor by rememberSaveable(character.id) { mutableStateOf(false) }

    TechPanel(
        modifier = Modifier.fillMaxWidth().testTag("divine_essence_tab"),
        accent = DivineGoldAccent,
    ) {
        SectionHeader("01", "Essência Divina")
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
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TelemetryTag(ascension.tier.label, DivineGoldAccent)
                        TelemetryTag(
                            when (runtime.divineFate) {
                                DivineFate.ACTIVE -> "ATIVA"
                                DivineFate.DEFEATED -> "DERROTADA"
                                DivineFate.SEALED -> "SELADA"
                                DivineFate.ERASED -> "APAGADA"
                            },
                            if (runtime.divineFate == DivineFate.ACTIVE) DivinePinkAccent else MaterialTheme.colorScheme.error,
                        )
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
            if (ascension.postura.isNotBlank()) {
                SdoMetadataText(
                    "POSTURA // ${ascension.postura}",
                    color = MaterialTheme.colorScheme.secondary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
            if (ascension.tabu.isNotBlank()) {
                SdoInsetCard(accent = if (effects.domainActsBlockedByTabu) MaterialTheme.colorScheme.error else DivinePinkAccent) {
                    TelemetryTag(
                        if (effects.domainActsBlockedByTabu) "TABU VIOLADO NA CENA · ATOS BLOQUEADOS" else "TABU SAGRADO",
                        if (effects.domainActsBlockedByTabu) MaterialTheme.colorScheme.error else DivinePinkAccent,
                    )
                    Text(ascension.tabu, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }

        // --- 4 Divine Pillar Bars ---
        SdoInsetCard(accent = DivineGoldAccent, contentPadding = 12.dp, verticalSpacing = 8.dp) {
            TelemetryTag("PILARES DIVINOS // BASE × ATUAL", DivineGoldAccent)
            DivinePillarKind.entries.forEach { pillar ->
                val base = ascension.pillars.get(pillar)
                val current = currentPillars.get(pillar)
                DivinePillarBarRow(pillar = pillar, base = base, current = current, maxCap = maxCap)
            }
        }

        // --- PD, Corruption, Presence Capacity Bars ---
        SdoInsetCard(accent = DivinePinkAccent, contentPadding = 12.dp, verticalSpacing = 10.dp) {
            TelemetryTag("RECURSOS DIVINOS", DivinePinkAccent)
            DivineMetricBar(
                label = "PONTOS DE DESTINO (PD)",
                valueText = "${character.destiny.current} / ${character.destinyMaximum}",
                fraction = if (character.destinyMaximum > 0) character.destiny.current.toFloat() / character.destinyMaximum else 0f,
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
                fraction = if (capacity > 0) (load.toFloat() / capacity).coerceIn(0f, 1f) else if (load > 0) 1f else 0f,
                accent = if (overload > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                subtitle = effects.presencaQualitativeSummary,
            )
        }

        // --- Receptáculo quick tab toggle ---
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
                        when {
                            !vesselAlive -> "RECEPTÁCULO // INDISPONÍVEL (CORPO CAÍDO)"
                            !runtime.vesselActive -> "RECEPTÁCULO // DESATIVADO"
                            runtime.hideVesselTabs -> "RECEPTÁCULO // ABAS OCULTAS"
                            else -> "RECEPTÁCULO // ATIVO · PV ${character.life.current}/${character.lifeMaximum}"
                        },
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

        // --- 3 Action Layers Rule Reminder ---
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

        if (canChangeAscension && editable) {
            SdoOutlinedButton(
                onClick = { showAscensionEditor = true },
                modifier = Modifier.testTag("divine_essence_edit_ascension"),
            ) {
                Text("Gerenciar Ascensão (Mestre)")
            }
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
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CharacterDivineActsLinksTab(
    character: Character,
    catalog: List<CatalogEntry>,
    characters: List<Character>,
    editable: Boolean,
    canChangeAscension: Boolean,
    onChange: (Character) -> Unit,
) {
    val runtime = character.divineRuntime
    val ascension = character.divineAscension
    val effects = character.derivedDivineEffects()
    val currentPillars = character.currentDivinePillars()
    val vesselAlive = character.isVesselAlive()
    val vesselOperational = character.isVesselOperational()

    var error by rememberSaveable(character.id) { mutableStateOf<String?>(null) }
    var confirmTabu by rememberSaveable(character.id) { mutableStateOf(false) }
    var confirmReset by rememberSaveable(character.id) { mutableStateOf(false) }
    var confirmRecover by rememberSaveable(character.id) { mutableStateOf(false) }

    val domainAbilities = character.allCanonicalAbilitiesSafely().filter {
        val cost = it.cost as? AbilityCost.PowerCost
        cost != null && (cost.resource == SpendableResource.PD || cost.isDivineOrLuckBased)
    }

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

        // --- Receptáculo (Physical Body) Activation Control ---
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
                        when {
                            !vesselAlive -> "Corpo físico indisponível (PV ${character.life.current}/${character.lifeMaximum}, destino ${runtime.divineFate.name}). O Receptáculo só é válido enquanto estiver vivo."
                            runtime.vesselActive -> "Receptáculo ativo (PV ${character.life.current}/${character.lifeMaximum}). Abas táticas habilitadas."
                            else -> "Receptáculo desativado. Ative para encarnar no corpo físico e usar as abas táticas."
                        },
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
                                    .onSuccess {
                                        error = null
                                        onChange(it)
                                    }
                                    .onFailure { error = it.message }
                            }
                        },
                        enabled = editable && (vesselOperational || vesselAlive),
                    )
                }
            }
        }

        // --- Domain Acts & Scene Actions ---
        SdoInsetCard(accent = DivinePinkAccent, contentPadding = 12.dp, verticalSpacing = 8.dp) {
            TelemetryTag("ATOS DE DOMÍNIO · PD ${character.destiny.current}/${character.destinyMaximum}", DivinePinkAccent)
            val baseDc = DivineRules.calculateDirectResistanceDc(currentPillars.dominio)
            SdoMetadataText(
                "CD BASE CONTRA PJs: $baseDc (15 + Domínio ${currentPillars.dominio} + PD extras)",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelSmall,
            )
            if (effects.domainActsBlockedByTabu) {
                Text(
                    stringResource(R.string.character_divine_blocked),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (domainAbilities.isEmpty()) {
                Text(
                    "Nenhum Ato de Domínio com custo em PD cadastrado ainda.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                domainAbilities.forEach { act ->
                    val pdCost = (act.cost as? AbilityCost.PowerCost)?.amount ?: 1
                    val canCast = editable && !effects.domainActsBlockedByTabu &&
                        runtime.divineFate != DivineFate.SEALED &&
                        runtime.divineFate != DivineFate.ERASED &&
                        character.destiny.current >= pdCost
                    SdoInsetCard(accent = DivineGoldAccent, contentPadding = 10.dp, verticalSpacing = 4.dp) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(act.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            TelemetryTag("$pdCost PD · CD $baseDc", DivineGoldAccent)
                        }
                        if (act.effect.isNotBlank()) {
                            Text(act.effect, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (editable) {
                            SdoButton(
                                onClick = {
                                    val next = character.copy(
                                        destiny = character.destiny.copy(current = (character.destiny.current - pdCost).coerceAtLeast(0)),
                                        divineRuntime = character.divineRuntime.copy(
                                            pdSpentInCurrentScene = character.divineRuntime.pdSpentInCurrentScene + pdCost,
                                            channeledInCurrentScene = true,
                                        ),
                                    )
                                    error = null
                                    onChange(next)
                                },
                                enabled = canCast,
                            ) {
                                Text("Executar Ato (-$pdCost PD)")
                            }
                        }
                    }
                }
            }
            if (editable) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ascension.tabu.isNotBlank()) {
                        SdoOutlinedButton(
                            onClick = { confirmTabu = true },
                            enabled = !effects.domainActsBlockedByTabu,
                        ) { Text(stringResource(R.string.character_divine_break_tabu)) }
                    }
                    SdoOutlinedButton(
                        onClick = { confirmRecover = true },
                        enabled = character.destiny.current < character.destinyMaximum,
                    ) { Text(stringResource(R.string.character_divine_recover)) }
                    if (runtime.tabuViolatedInScene || runtime.pdSpentInCurrentScene > 0 || runtime.channeledInCurrentScene) {
                        SdoOutlinedButton(onClick = { confirmReset = true }) {
                            Text(stringResource(R.string.character_divine_reset))
                        }
                    }
                }
            }
        }

        // --- Links, Pillar Suppression & Fate ---
        CharacterDivinePowerSection(
            character = character,
            editable = editable,
            canChangeAscension = canChangeAscension,
            onChange = onChange,
        )

        // --- Divine Marks (Arauto / Marcado) ---
        SdoInsetCard(accent = MaterialTheme.colorScheme.outlineVariant, contentPadding = 12.dp, verticalSpacing = 6.dp) {
            TelemetryTag("MARCAS DIVINAS // ARAUTOS E VÍNCULOS")
            CharacterDivineMarksConditionPanel(
                character = character,
                catalog = catalog,
                characters = characters,
                enabled = editable,
                onChange = onChange,
            )
        }
    }

    if (confirmTabu) {
        DivineConfirmation(
            title = R.string.character_divine_break_tabu,
            message = stringResource(R.string.character_divine_tabu_confirm, DivineRules.TABU_VIOLATION_PD_COST),
            dismiss = { confirmTabu = false },
            apply = {
                confirmTabu = false
                if (!character.divineRuntime.tabuViolatedInScene) onChange(character.violateDivineTabu())
            },
        )
    }
    if (confirmReset) {
        DivineConfirmation(
            title = R.string.character_divine_reset,
            message = stringResource(R.string.character_divine_reset_confirm),
            dismiss = { confirmReset = false },
            apply = {
                confirmReset = false
                onChange(character.resetDivineScene())
            },
        )
    }
    if (confirmRecover) {
        DivineConfirmation(
            title = R.string.character_divine_recover,
            message = stringResource(R.string.character_divine_recover_anchor),
            dismiss = { confirmRecover = false },
            apply = {
                confirmRecover = false
                runCatching { character.convertVitalityOrAnchorToDestiny() }
                    .onSuccess { error = null; onChange(it) }
                    .onFailure { error = it.message }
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(pillar.label.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (suppressed > 0) {
                    TelemetryTag("SUPRIMIDO -$suppressed", MaterialTheme.colorScheme.error)
                }
                Text(
                    "$current / $maxCap" + if (suppressed > 0) " (base $base)" else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (suppressed > 0) MaterialTheme.colorScheme.error else DivineGoldAccent,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (slot in 1..maxCap) {
                val color = when {
                    slot <= current -> DivineGoldAccent
                    slot <= base -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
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
}

@Composable
internal fun DivineMetricBar(
    label: String,
    valueText: String,
    fraction: Float,
    accent: Color,
    subtitle: String = "",
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CutCornerShape(topEnd = 4.dp, bottomStart = 4.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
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
