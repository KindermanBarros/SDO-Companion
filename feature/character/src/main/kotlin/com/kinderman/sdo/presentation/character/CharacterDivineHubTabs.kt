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
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.domain.catalog.DivinePillarGuide
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterDivineAscension
import com.kinderman.sdo.domain.model.CharacterDivineRuntime
import com.kinderman.sdo.domain.model.DerivedDivineEffects
import com.kinderman.sdo.domain.model.DivineFate
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.DivinePillars
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.allCanonicalAbilitiesSafely
import com.kinderman.sdo.domain.model.currentDivinePillars
import com.kinderman.sdo.domain.model.derivedDivineEffects
import com.kinderman.sdo.domain.model.divineLinkCapacity
import com.kinderman.sdo.domain.model.divineLinkLoad
import com.kinderman.sdo.domain.model.divineLinkOverloadCost
import com.kinderman.sdo.domain.model.domainActAbilities
import com.kinderman.sdo.domain.model.isVesselAlive
import com.kinderman.sdo.domain.model.isVesselOperational
import com.kinderman.sdo.domain.model.resolveAvailableDeityOptions
import com.kinderman.sdo.domain.model.withDivineAscension
import com.kinderman.sdo.domain.model.withDivineCorruption
import com.kinderman.sdo.domain.model.withHideVesselTabs
import com.kinderman.sdo.domain.model.withTrackedDestiny
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.ui.SdoInfoButton
import com.kinderman.sdo.ui.SdoInfoItem
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoSectionHeaderWithInfo
import com.kinderman.sdo.ui.SdoSwitch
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
        SdoSectionHeaderWithInfo(
            index = "01",
            title = "Essência Divina",
            infoTitle = "3 Camadas de Ação Divina",
            infoItems = divineActionLayersInfoItems,
            accent = DivineGoldAccent,
            infoButtonModifier = Modifier.testTag("divine_essence_info_btn"),
        )
        DivineEssenceIdentityCard(character, ascension, runtime)
        if (ascension.tabu.isNotBlank()) {
            DivineEssenceTabuCard(ascension.tabu, effects.domainActsBlockedByTabu)
        }
        DivineEssencePillarsCard(ascension, currentPillars, maxCap)
        DivineEssenceResourcesCard(character, runtime, effects, editable, onChange)
        DivineVesselVisibilityCard(character, runtime, vesselAlive, vesselOperational, editable, onChange)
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

@Composable
private fun DivineEssenceMasterActions(
    canRollback: Boolean,
    onManageAscension: () -> Unit,
    onRollback: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SdoOutlinedButton(
            onClick = onManageAscension,
            modifier = Modifier.fillMaxWidth().testTag("divine_essence_edit_ascension"),
        ) {
            AdaptiveSingleLineText(
                text = "Gerenciar Ascensão (Mestre)",
                style = MaterialTheme.typography.labelLarge,
                minimumSize = 8.sp,
            )
        }
        if (canRollback) {
            SdoOutlinedButton(
                onClick = onRollback,
                modifier = Modifier.fillMaxWidth().testTag("divine_essence_rollback_ascension"),
            ) {
                AdaptiveSingleLineText(
                    text = "Reverter Ascensão",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.labelLarge,
                    minimumSize = 8.sp,
                )
            }
        }
    }
}

internal fun divinePillarInfoItems(): List<SdoInfoItem> =
    DivinePillarKind.entries.map { kind ->
        val info = DivinePillarGuide.info(kind)
        SdoInfoItem(
            title = "${kind.label} — ${info.shortTitle}",
            body = "${info.summary} ${info.mechanicalImpact}",
            badge = "PILAR",
        )
    } + DivinePillarGuide.scaleLegend.map { (rank, meaning) ->
        SdoInfoItem(title = rank, body = meaning, badge = "ESCALA")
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
            verticalAlignment = Alignment.Top,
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
        if (ascension.postura.isNotBlank()) {
            SdoMetadataText(
                "POSTURA // ${ascension.postura}",
                color = MaterialTheme.colorScheme.secondary,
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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TelemetryTag(
                "PILARES · BASE × ATUAL",
                DivineGoldAccent,
                modifier = Modifier.weight(1f, fill = false),
            )
            SdoInfoButton(
                title = "Pilares Divinos & Escala (0 a 5)",
                summary = "Cada Pilar mede uma dimensão do poder divino de 0 (Latente) a 5 (Absoluto).",
                items = divinePillarInfoItems(),
                accent = DivineGoldAccent,
            )
        }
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
    editable: Boolean,
    onChange: (Character) -> Unit,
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
    val corruptionAccent = if (character.corruption.current >= 75) MaterialTheme.colorScheme.error else DivinePinkAccent
    val resourceInfo = listOf(
        SdoInfoItem(
            title = "Pontos de Destino (PD)",
            body = "+${effects.pdPerSession} PD por sessão · Gasto na cena: ${runtime.pdSpentInCurrentScene} PD.",
            badge = "${character.destiny.current}/${character.destinyMaximum}",
        ),
        SdoInfoItem(
            title = "Corrupção: ${effects.corruptionStage.label}",
            body = effects.corruptionStage.summary,
            badge = "${character.corruption.current}%",
        ),
        SdoInfoItem(
            title = "Presença",
            body = effects.presencaQualitativeSummary,
            badge = "$load/$capacity",
        ),
    )
    SdoInsetCard(accent = DivinePinkAccent, contentPadding = 12.dp, verticalSpacing = 10.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TelemetryTag("RECURSOS DIVINOS", DivinePinkAccent, modifier = Modifier.weight(1f, fill = false))
            SdoInfoButton(
                title = "Recursos Divinos",
                items = resourceInfo,
                accent = DivinePinkAccent,
            )
        }
        DivineMetricBar(
            label = "DESTINO (PD)",
            valueText = "${character.destiny.current} / ${character.destinyMaximum}",
            fraction = pdFraction,
            accent = DivineGoldAccent,
            subtitle = "+${effects.pdPerSession}/sessão · Cena: ${runtime.pdSpentInCurrentScene} PD",
        )
        if (editable) {
            ResourceCurrentControls(
                label = stringResource(R.string.session_destiny),
                current = character.destiny.current,
                maximum = character.destinyMaximum,
                accent = DivineGoldAccent,
                enabled = true,
            ) { onChange(character.withTrackedDestiny(character.destiny.copy(current = it))) }
        }
        DivineMetricBar(
            label = "CORRUPÇÃO",
            valueText = "${character.corruption.current}% · ${effects.corruptionStage.label}",
            fraction = (character.corruption.current / 100f).coerceIn(0f, 1f),
            accent = corruptionAccent,
        )
        if (editable) {
            ResourceCurrentControls(
                label = stringResource(R.string.character_divine_corruption),
                current = character.corruption.current,
                maximum = 100,
                accent = corruptionAccent,
                enabled = true,
            ) { onChange(character.withDivineCorruption(character.corruption.copy(current = it))) }
        }
        DivineMetricBar(
            label = "PRESENÇA",
            valueText = "$load / $capacity" + if (overload > 0) " (+$overload)" else "",
            fraction = presenceFraction,
            accent = if (overload > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
        )
    }
}

private fun vesselVisibilityTag(
    character: Character,
    runtime: CharacterDivineRuntime,
    vesselAlive: Boolean,
): String = when {
    !vesselAlive -> "RECEPTÁCULO · INDISPONÍVEL"
    !runtime.vesselActive -> "RECEPTÁCULO · DESATIVADO"
    runtime.hideVesselTabs -> "RECEPTÁCULO · OCULTO"
    else -> "RECEPTÁCULO · PV ${character.life.current}/${character.lifeMaximum}"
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
        verticalSpacing = 8.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TelemetryTag(
                vesselVisibilityTag(character, runtime, vesselAlive),
                if (vesselOperational) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SdoInfoButton(
                title = "Abas do Receptáculo",
                message = "Mostra ou oculta as abas táticas do corpo físico no navegador da ficha. Ative ou desative o Receptáculo em Atos e Vínculos.",
                accent = MaterialTheme.colorScheme.secondary,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Exibir abas do Receptáculo",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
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

private val divineActionLayersInfoItems = listOf(
    SdoInfoItem(
        title = "0 PD · À vontade",
        body = "Manifestações menores do Domínio e Passivas Divinas sempre disponíveis.",
        badge = "CAMADA 1",
    ),
    SdoInfoItem(
        title = "PD · Atos de Domínio",
        body = "Sem rolagem contra o mundo comum; resistência de PJ = CD 15 + Pilar + PD extras.",
        badge = "CAMADA 2",
    ),
    SdoInfoItem(
        title = "Receptáculo Físico",
        body = "Magias e combate tático apenas enquanto o corpo físico estiver ativo e vivo (PV > 0).",
        badge = "CAMADA 3",
    ),
)

private val divineActsLinksOverviewInfo = listOf(
    SdoInfoItem(
        title = "Receptáculo & Abas Táticas",
        body = "Ativar o corpo físico consome 2 Presença e habilita combate e magias da ficha mortal.",
    ),
    SdoInfoItem(
        title = "Atos de Domínio",
        body = "Cadastre milagres em PD pelo catálogo ou manualmente e use-os durante a sessão.",
    ),
    SdoInfoItem(
        title = "Vínculos & Marcas",
        body = "Vincule companheiros de mesa ou NPCs para conceder Poderes e Magias, e gerencie Marcas Divinas.",
    ),
)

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
    var confirmReset by rememberSaveable(character.id) { mutableStateOf(false) }
    var confirmRecover by rememberSaveable(character.id) { mutableStateOf(false) }
    var showActCatalog by rememberSaveable(character.id) { mutableStateOf(false) }
    var showManualAct by rememberSaveable(character.id) { mutableStateOf(false) }
    var showAdvancedGmControls by rememberSaveable(character.id) { mutableStateOf(false) }
    val maxActCost = if (character.divineAscension.tier == DivineTier.GREATER_GOD) 7 else 5

    TechPanel(
        modifier = Modifier.fillMaxWidth().testTag("divine_acts_links_tab"),
        accent = DivinePinkAccent,
    ) {
        SdoSectionHeaderWithInfo(
            index = "02",
            title = "Atos e Vínculos",
            infoTitle = "Atos e Vínculos",
            infoItems = divineActsLinksOverviewInfo,
            accent = DivinePinkAccent,
            infoButtonModifier = Modifier.testTag("divine_acts_links_info_btn"),
        )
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
            onOpenCatalog = { showActCatalog = true },
            onCreateManual = { showManualAct = true },
            onConfirmRecover = { confirmRecover = true },
            onConfirmReset = { confirmReset = true },
        )
        DivineLinksSection(
            character = character,
            characters = characters,
            catalog = catalog,
            editable = editable,
            onChange = onChange,
            onError = { error = it },
        )
        CharacterDivineMarksConditionPanel(
            character = character,
            catalog = catalog,
            characters = characters,
            enabled = editable,
            onChange = onChange,
            embedded = true,
        )
        if (canChangeAscension) {
            SdoOutlinedButton(
                onClick = { showAdvancedGmControls = !showAdvancedGmControls },
                modifier = Modifier.fillMaxWidth().testTag("divine_gm_controls_toggle"),
            ) {
                Text(
                    if (showAdvancedGmControls) {
                        "Ocultar Controles Avançados (Mestre)"
                    } else {
                        "Controles de Pilares e Destino (Mestre)"
                    },
                )
            }
            if (showAdvancedGmControls) {
                CharacterDivinePowerSection(
                    character = character,
                    editable = editable,
                    canChangeAscension = canChangeAscension,
                    onChange = onChange,
                )
            }
        }
    }

    if (editable) {
        DivineDomainActsDialogHost(
            maxActCost = maxActCost,
            domainAbilities = character.domainActAbilities(),
            showActCatalog = showActCatalog,
            showManualAct = showManualAct,
            onDismissCatalog = { showActCatalog = false },
            onDismissManual = { showManualAct = false },
            onAddAbility = { ability ->
                error = null
                onChange(character.copy(abilities = character.allCanonicalAbilitiesSafely() + ability))
            },
        )
    }

    DivineSceneConfirmationDialogs(
        character = character,
        confirmReset = editable && confirmReset,
        confirmRecover = editable && confirmRecover,
        onDismissReset = { confirmReset = false },
        onDismissRecover = { confirmRecover = false },
        onChange = { next ->
            error = null
            onChange(next)
        },
        onError = { error = it },
    )
}

@Composable
private fun DivineDomainActsDialogHost(
    maxActCost: Int,
    domainAbilities: List<Ability>,
    showActCatalog: Boolean,
    showManualAct: Boolean,
    onDismissCatalog: () -> Unit,
    onDismissManual: () -> Unit,
    onAddAbility: (Ability) -> Unit,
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
