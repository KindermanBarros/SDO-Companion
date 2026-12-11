package com.kinderman.sdo.presentation.historian

import com.kinderman.sdo.ui.SdoCardTitle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import com.kinderman.sdo.ui.SdoIconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.kinderman.sdo.ui.SdoTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.domain.model.CampaignAlertSettings
import com.kinderman.sdo.domain.model.CampaignContentKind
import com.kinderman.sdo.domain.model.CampaignDelivery
import com.kinderman.sdo.domain.model.CampaignLibraryEntry
import com.kinderman.sdo.domain.model.CampaignMember
import com.kinderman.sdo.domain.model.CampaignRole
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.currentDivinePillars
import com.kinderman.sdo.domain.model.divineLinkCapacity
import com.kinderman.sdo.domain.model.divineLinkLoad
import com.kinderman.sdo.domain.model.isConceptualDeity
import com.kinderman.sdo.domain.model.isVesselOperational
import com.kinderman.sdo.presentation.character.DivineGoldAccent
import com.kinderman.sdo.presentation.character.DivinePinkAccent
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.Power
import com.kinderman.sdo.domain.model.ConditionEffect
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.SessionCommand
import com.kinderman.sdo.domain.model.SessionOperation
import com.kinderman.sdo.domain.model.SessionOperationType
import com.kinderman.sdo.domain.model.SessionResource
import com.kinderman.sdo.domain.model.AbilityCostType
import com.kinderman.sdo.domain.model.AbilityDuration
import com.kinderman.sdo.domain.model.AbilityExecution
import com.kinderman.sdo.domain.model.AbilityRange
import com.kinderman.sdo.domain.model.AbilityResistance
import com.kinderman.sdo.domain.model.AbilitySource
import com.kinderman.sdo.domain.model.AbilityTimeUnit
import com.kinderman.sdo.domain.model.BodyRegionSlot
import com.kinderman.sdo.domain.model.ConditionKind
import com.kinderman.sdo.domain.model.ConditionPayload
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.domain.model.canonicalBodyState
import com.kinderman.sdo.domain.model.canonicalConditions
import com.kinderman.sdo.presentation.character.ChoiceField
import com.kinderman.sdo.presentation.character.IntegerField
import com.kinderman.sdo.ui.Acid
import com.kinderman.sdo.ui.HudBackground
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.Ice
import com.kinderman.sdo.ui.Muted
import com.kinderman.sdo.ui.Signal
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.ui.SdoActionButton
import com.kinderman.sdo.ui.SdoActionStyle
import com.kinderman.sdo.domain.model.DeityDetailView
import com.kinderman.sdo.domain.policy.DeityAccessPolicy
import com.kinderman.sdo.presentation.library.DeityDetailButton
import com.kinderman.sdo.presentation.library.DeityDetailDialog
import com.kinderman.sdo.ui.SdoCompactFilterBar
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoOutlinedButton
import com.kinderman.sdo.ui.SdoShapeTokens
import com.kinderman.sdo.ui.SdoDataModules
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.SdoScreenMasthead
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.SdoVisualMode
import java.text.DateFormat
import java.util.Date

private enum class HistorianSection(val label: String) {
    OPERATION("OPERAÇÃO"),
    LIBRARY("BIBLIOTECA"),
    AUDIT("HISTÓRICO"),
}

private enum class LibrarySource(val label: String) { ALL("TUDO"), CAMPAIGN("MODELOS"), CATALOG("CATÁLOGO") }

private enum class LibraryCategory(val label: String) {
    ALL("TODAS"), DEITY("DEIDADES"), ITEM("ITENS"), ABILITY("HABILIDADES"), CONDITION("CONDIÇÕES"), KNOWLEDGE("CONHECIMENTOS"), NOTE("NOTAS")
}

private fun LibraryCategory.matches(kind: CampaignContentKind): Boolean = when (this) {
    LibraryCategory.ALL -> true
    LibraryCategory.DEITY -> false
    LibraryCategory.ITEM -> kind == CampaignContentKind.ITEM
    LibraryCategory.ABILITY -> kind == CampaignContentKind.POWER
    LibraryCategory.CONDITION -> kind == CampaignContentKind.CONDITION
    LibraryCategory.KNOWLEDGE -> false
    LibraryCategory.NOTE -> kind in setOf(CampaignContentKind.NOTE, CampaignContentKind.REWARD, CampaignContentKind.TEMPLATE)
}

private fun LibraryCategory.matches(kind: CatalogKind): Boolean = when (this) {
    LibraryCategory.ALL -> true
    LibraryCategory.DEITY -> kind == CatalogKind.DEITY
    LibraryCategory.ITEM -> kind == CatalogKind.ITEM
    LibraryCategory.ABILITY -> kind in setOf(CatalogKind.POWER, CatalogKind.MAGIC, CatalogKind.RUNE, CatalogKind.ASH, CatalogKind.BATTLE_TECHNIQUE)
    LibraryCategory.CONDITION, LibraryCategory.NOTE -> false
    LibraryCategory.KNOWLEDGE -> kind in setOf(CatalogKind.ACQUIRED_KNOWLEDGE, CatalogKind.ARCANE_KNOWLEDGE)
}

private fun CatalogKind.labelResource(): Int = when (this) {
    CatalogKind.PATH -> R.string.library_kind_path
    CatalogKind.POWER -> R.string.library_kind_power
    CatalogKind.MAGIC -> R.string.library_kind_magic
    CatalogKind.ASH -> R.string.library_kind_ash
    CatalogKind.RUNE -> R.string.library_kind_rune
    CatalogKind.ITEM -> R.string.library_kind_item
    CatalogKind.DEITY -> R.string.library_kind_deity
    CatalogKind.ACQUIRED_KNOWLEDGE -> R.string.library_kind_acquired_knowledge
    CatalogKind.ARCANE_KNOWLEDGE -> R.string.library_kind_arcane_knowledge
    CatalogKind.BATTLE_TECHNIQUE -> R.string.library_kind_battle_technique
}

private fun CampaignLibraryEntry.matchesSearch(query: String): Boolean {
    if (query.isBlank()) return true
    val structured = listOfNotNull(
        itemSnapshot?.let { listOf(it.name, it.category, it.effect).joinToString(" ") },
        powerSnapshot?.let { listOf(it.name, it.category, it.effect, it.canonicalSource.label).joinToString(" ") },
        conditionSnapshot?.let { listOf(it.name, it.summary, it.intensity, it.duration, it.origin).joinToString(" ") },
    )
    return (listOf(name, summary, payload, kind.name, catalogEntryId) + structured)
        .any { it.contains(query.trim(), ignoreCase = true) }
}

private fun CampaignContentKind.displayLabel(): String = when (this) {
    CampaignContentKind.ITEM -> "ITEM"
    CampaignContentKind.POWER -> "HABILIDADE"
    CampaignContentKind.NOTE -> "NOTA"
    CampaignContentKind.REWARD -> "RECOMPENSA"
    CampaignContentKind.CONDITION -> "CONDIÇÃO"
    CampaignContentKind.TEMPLATE -> "MODELO"
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun HistorianDashboardScreen(
    session: UserSession,
    campaigns: List<Campaign>,
    memberships: List<CampaignMember>,
    characters: List<Character>,
    catalog: List<CatalogEntry>,
    audit: List<SessionOperation>,
    library: List<CampaignLibraryEntry>,
    deliveries: List<CampaignDelivery>,
    alertSettings: List<CampaignAlertSettings>,
    readOnly: Boolean = false,
    offlineEditableIds: Set<String> = emptySet(),
    onApplyCommand: (Character, SessionCommand) -> Unit,
    onSaveCharacter: (Character) -> Unit = {},
    onSaveLibrary: (CampaignLibraryEntry) -> Unit,
    onDuplicateLibrary: (CampaignLibraryEntry) -> Unit,
    onArchiveLibrary: (CampaignLibraryEntry, Boolean) -> Unit,
    onDeliverLibrary: (CampaignLibraryEntry, List<Character>, Map<String, String>) -> Unit,
    onSaveAlertSettings: (CampaignAlertSettings) -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenSheet: (String) -> Unit,
    onBack: () -> Unit,
    loadDeityDetail: suspend (String, String?) -> DeityDetailView? = { _, _ -> null },
) {
    BackHandler(onBack = onBack)
    var section by rememberSaveable { mutableStateOf(HistorianSection.OPERATION) }
    var search by rememberSaveable { mutableStateOf("") }
    var operationSearch by rememberSaveable { mutableStateOf("") }
    var operationFilter by rememberSaveable { mutableStateOf(OperationFilter.ALL) }
    var selectedDeityId by rememberSaveable { mutableStateOf<String?>(null) }
    var singleStatTarget by remember { mutableStateOf<Pair<String, HistorianSingleStatField>?>(null) }
    var librarySource by rememberSaveable { mutableStateOf(LibrarySource.ALL) }
    var libraryCategory by rememberSaveable { mutableStateOf(LibraryCategory.ALL) }
    var libraryChoice by rememberSaveable { mutableStateOf<String?>(null) }
    var showArchivedLibrary by rememberSaveable { mutableStateOf(false) }
    var actionTarget by remember { mutableStateOf<Pair<String, QuickActionKind?>?>(null) }
    var ascensionTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingLibrary by remember { mutableStateOf<CampaignLibraryEntry?>(null) }
    var delivering by remember { mutableStateOf<CampaignLibraryEntry?>(null) }
    var choosingCampaign by remember { mutableStateOf(false) }
    var selectedCampaignId by rememberSaveable { mutableStateOf("") }
    var auditSearch by rememberSaveable { mutableStateOf("") }
    var auditType by rememberSaveable { mutableStateOf<SessionOperationType?>(null) }
    val historianCampaignIds = remember(session, campaigns, memberships) {
        val memberCampaignIds = memberships.filter {
            it.userId == session.uid && it.isActive && it.role == CampaignRole.HISTORIAN
        }.map(CampaignMember::campaignId)
        campaigns.filter { campaign ->
            session.isAdmin || campaign.ownerId == session.uid || campaign.id in memberCampaignIds
        }.mapTo(linkedSetOf(), Campaign::id)
    }
    val visibleCampaigns = campaigns.filter { it.id in historianCampaignIds }
    LaunchedEffect(visibleCampaigns.map(Campaign::id)) {
        if (selectedCampaignId !in historianCampaignIds) selectedCampaignId = visibleCampaigns.firstOrNull()?.id.orEmpty()
    }
    val selectedCampaign = visibleCampaigns.firstOrNull { it.id == selectedCampaignId }
    val selectedCharacters = characters.filter { !it.deleted && selectedCampaignId.isNotBlank() && normalizeCampaignId(it.campaignId) == selectedCampaignId }
    val availableAuditTypes = remember(audit, selectedCampaignId) {
        audit.asSequence()
            .filter { it.campaignId == selectedCampaignId }
            .map(SessionOperation::type)
            .distinct()
            .sortedBy(SessionOperationType::name)
            .toList()
    }
    LaunchedEffect(availableAuditTypes) {
        if (auditType != null && auditType !in availableAuditTypes) auditType = null
    }
    val selectedAudit = audit.filter { operation ->
        val characterName = characters.firstOrNull { it.id == operation.characterId }?.name.orEmpty()
        operation.campaignId == selectedCampaignId &&
            (auditType == null || operation.type == auditType) &&
            (auditSearch.isBlank() || listOf(operation.target, operation.reason, operation.type.name, characterName)
                .any { it.contains(auditSearch.trim(), ignoreCase = true) })
    }.sortedByDescending(SessionOperation::createdAt)
    val selectedLibrary = library.filter { it.campaignId == selectedCampaignId }
    val operationWritable = selectedCampaign != null && !selectedCampaign.isArchived && !readOnly
    fun canOperate(character: Character): Boolean = selectedCampaign != null && !selectedCampaign.isArchived &&
        (!readOnly || character.id in offlineEditableIds)
    val libraryWritable = operationWritable
    val cybergrunge = LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE

    HudBackground {
        Scaffold(
            containerColor = Color.Transparent,
        ) { padding ->
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize().testTag("historian_screen_list"),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    SdoScreenMasthead(
                        eyebrow = "HISTORIAN//CONTROL",
                        title = "PAINEL DO HISTORIADOR",
                        metadata = "${visibleCampaigns.size} CAMPANHAS // ${selectedCharacters.size} FICHAS",
                    )
                }
                item {
                    SdoResponsiveGrid(
                        HistorianSection.entries.toList(),
                        minItemWidth = if (cybergrunge) 144.dp else 104.dp,
                        maxColumns = 3,
                    ) { target, modifier ->
                        SdoFilterChip(target.label, section == target, { section = target }, modifier)
                    }
                }
                item {
                    androidx.compose.foundation.layout.Box {
                        SdoTextButton(
                            onClick = { choosingCampaign = true },
                            enabled = visibleCampaigns.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("${selectedCampaign?.name ?: "Nenhuma campanha"} ▾", maxLines = 1) }
                        androidx.compose.material3.DropdownMenu(choosingCampaign, { choosingCampaign = false }) {
                            visibleCampaigns.forEach { campaign ->
                                androidx.compose.material3.DropdownMenuItem(
                                    text = { Text(campaign.name) },
                                    onClick = { selectedCampaignId = campaign.id; choosingCampaign = false },
                                )
                            }
                        }
                    }
                }
                when (section) {
                    HistorianSection.OPERATION -> {
                        if (visibleCampaigns.isEmpty()) item {
                            TechPanel(accent = MaterialTheme.colorScheme.error) {
                                Text("Nenhuma campanha com acesso de Historiador.", color = MaterialTheme.colorScheme.onSurface)
                                Text("Entre como Historiador ou responsável por uma campanha para acessar esta visão.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        selectedCampaign?.let { campaign ->
                            val campaignCharacters = selectedCharacters
                            val campaignSettings = alertSettings.firstOrNull { it.campaignId == campaign.id } ?: CampaignAlertSettings(campaign.id)
                            val telemetryByCharacterId = campaignCharacters.associate { character ->
                                character.id to evaluateOperationalTelemetry(character, campaignSettings)
                            }
                            val filteredCharacters = campaignCharacters.filter { character ->
                                val telemetry = telemetryByCharacterId.getValue(character.id)
                                val matchesSearch = operationSearch.isBlank() || listOf(
                                    character.name,
                                    character.race,
                                    character.pathName,
                                ).any { it.contains(operationSearch.trim(), ignoreCase = true) }
                                val matchesFilter = when (operationFilter) {
                                    OperationFilter.ALL -> true
                                    OperationFilter.WITH_ALERTS -> telemetry.alerts.isNotEmpty()
                                    OperationFilter.CRITICAL -> telemetry.isCritical
                                    OperationFilter.CONDITIONS -> telemetry.conditionCount > 0
                                }
                                matchesSearch && matchesFilter
                            }
                            val alertCount = telemetryByCharacterId.values.count { it.alerts.isNotEmpty() }
                            val criticalCount = telemetryByCharacterId.values.count { it.isCritical }
                            val conditionedCount = telemetryByCharacterId.values.count { it.conditionCount > 0 }
                            val failureCount = telemetryByCharacterId.values.sumOf { it.failureCount }
                            val dirtyCount = campaignCharacters.count { it.dirty }

                            item("campaign:${campaign.id}") {
                                TechPanel(accent = if (campaign.isArchived || readOnly) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        TelemetryTag(
                                            when {
                                                campaign.isArchived -> "ARCHIVED"
                                                readOnly -> "SOMENTE LEITURA"
                                                else -> "LIVE"
                                            },
                                        )
                                        TelemetryTag("FILES.${campaignCharacters.size}")
                                    }
                                    SectionHeader("01", campaign.name)
                                    SdoDataModules(
                                        listOf(
                                            "Com alerta" to "$alertCount/${campaignCharacters.size}",
                                            "Críticos" to criticalCount.toString(),
                                            "Condições" to conditionedCount.toString(),
                                            "Falhas / Sync" to "$failureCount / $dirtyCount pend.",
                                        ),
                                    )
                                    if (campaignCharacters.isEmpty()) Text("Nenhuma ficha vinculada.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    AlertSettingsRow(
                                        settings = campaignSettings,
                                        enabled = operationWritable,
                                        onSave = onSaveAlertSettings,
                                    )
                                }
                            }
                            if (campaignCharacters.isNotEmpty()) {
                                item("operation_filters:${campaign.id}") {
                                    HudTextField(
                                        label = "Buscar personagem",
                                        value = operationSearch,
                                        onValue = { operationSearch = it },
                                    )
                                    SdoCompactFilterBar(
                                        activeFilters = listOfNotNull(
                                            operationFilter.takeUnless { it == OperationFilter.ALL }?.label,
                                        ),
                                        onClear = { operationFilter = OperationFilter.ALL },
                                        modifier = Modifier.testTag("historian_filter_trigger"),
                                    ) {
                                        SdoResponsiveGrid(OperationFilter.entries, minItemWidth = 120.dp) { filter, modifier ->
                                            SdoFilterChip(filter.label, operationFilter == filter, { operationFilter = filter }, modifier)
                                        }
                                    }
                                }
                            }
                            if (campaignCharacters.isNotEmpty() && filteredCharacters.isEmpty()) {
                                item("operation_empty:${campaign.id}") {
                                    SdoInsetCard {
                                        Text(
                                            "Nenhuma ficha corresponde aos filtros atuais.",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            items(filteredCharacters, key = { "operative:${campaign.id}:${it.id}" }) { character ->
                                OperationalCharacterCard(
                                    character = character,
                                    telemetry = telemetryByCharacterId.getValue(character.id),
                                    writable = canOperate(character),
                                    onOpenSession = onOpenSession,
                                    onOpenSheet = onOpenSheet,
                                    onQuickAction = { preset ->
                                        if (canOperate(character)) actionTarget = character.id to preset
                                    },
                                    onAdjustStat = { statField ->
                                        if (canOperate(character)) singleStatTarget = character.id to statField
                                    },
                                    onManageAscension = {
                                        if (canOperate(character)) ascensionTargetId = character.id
                                    },
                                    onRemoveCondition = { condition ->
                                        if (canOperate(character)) {
                                            onApplyCommand(
                                                character,
                                                SessionCommand(
                                                    type = SessionOperationType.CONDITION_REMOVE,
                                                    conditionId = condition.instanceId,
                                                    targetId = condition.instanceId.value,
                                                    reason = "Removida pelo Historiador",
                                                ),
                                            )
                                        }
                                    },
                                )
                            }
                        }
                    }
                    HistorianSection.LIBRARY -> {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SectionHeader("02", "Biblioteca de referência")
                                HudTextField(
                                    label = stringResource(R.string.library_search_label),
                                    value = search,
                                    modifier = Modifier.fillMaxWidth().testTag("library_search"),
                                    onValue = { search = it },
                                )
                                val textScale = LocalDensity.current.fontScale * LocalSdoPreferences.current.fontScale.multiplier
                                BoxWithConstraints(Modifier.fillMaxWidth()) {
                                    if (maxWidth >= (500 * textScale).dp) {
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            LibrarySelector(stringResource(R.string.library_origin_label), librarySource.label, "library_origin_trigger", Modifier.weight(.45f)) { libraryChoice = "origin" }
                                            LibrarySelector(stringResource(R.string.library_category_label), libraryCategory.label, "library_category_trigger", Modifier.weight(.55f)) { libraryChoice = "category" }
                                        }
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            LibrarySelector(stringResource(R.string.library_origin_label), librarySource.label, "library_origin_trigger", Modifier.fillMaxWidth()) { libraryChoice = "origin" }
                                            LibrarySelector(stringResource(R.string.library_category_label), libraryCategory.label, "library_category_trigger", Modifier.fillMaxWidth()) { libraryChoice = "category" }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        .toggleable(value = showArchivedLibrary, role = Role.Checkbox, onValueChange = { showArchivedLibrary = it })
                                        .testTag("library_archived_toggle"),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    AdaptiveSingleLineText(stringResource(R.string.library_include_archived), modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall, minimumSize = 9.sp)
                                    Checkbox(checked = showArchivedLibrary, onCheckedChange = null)
                                }
                                SdoActionButton(stringResource(R.string.library_new_template), {
                                    selectedCampaign?.takeUnless { it.isArchived }?.let { editingLibrary = CampaignLibraryEntry(campaignId = it.id, createdBy = session.uid) }
                                }, enabled = libraryWritable, style = SdoActionStyle.PRIMARY, modifier = Modifier.fillMaxWidth())
                                if (!libraryWritable && selectedCampaign != null) {
                                    Text("Campanha arquivada: biblioteca disponível somente para leitura.", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        val filteredLibrary = selectedLibrary.filter { entry ->
                            (showArchivedLibrary || !entry.archived) &&
                                libraryCategory.matches(entry.kind) &&
                                entry.matchesSearch(search)
                        }
                        val filtered = (catalog + racialReferences() + characterReferences(selectedCharacters)).filter { entry ->
                            libraryCategory.matches(entry.kind) && (search.isBlank() || entry.searchableText().contains(search.trim(), true))
                        }
                        item {
                            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                SdoMetadataText(
                                    stringResource(R.string.library_result_counts, if (librarySource == LibrarySource.CATALOG) 0 else filteredLibrary.size, if (librarySource == LibrarySource.CAMPAIGN) 0 else filtered.size),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                                Text(
                                    stringResource(R.string.library_pending_deliveries, deliveries.count { it.campaignId == selectedCampaignId && it.state.name == "PENDING" }),
                                    modifier = Modifier.testTag("library_pending_count"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        if (librarySource != LibrarySource.CATALOG) {
                            item { SectionHeader("02.A", "Modelos da campanha") }
                            items(filteredLibrary, key = { "library:${it.id}" }) { entry ->
                                LibraryCard(entry, enabled = libraryWritable, onEdit = { editingLibrary = entry }, onDuplicate = { onDuplicateLibrary(entry) }, onArchive = { onArchiveLibrary(entry, !entry.archived) }, onDeliver = { delivering = entry })
                            }
                        }
                        if (librarySource != LibrarySource.CAMPAIGN) {
                            item { SectionHeader("02.B", "Catálogo local de referência") }
                            items(filtered, key = { "catalog:${it.id}" }) { entry ->
                                CatalogReferenceCard(entry)
                                if (entry.kind == CatalogKind.DEITY) {
                                    DeityDetailButton(onClick = { selectedDeityId = entry.id })
                                }
                            }
                        }
                        val visibleResultCount =
                            (if (librarySource == LibrarySource.CATALOG) 0 else filteredLibrary.size) +
                                (if (librarySource == LibrarySource.CAMPAIGN) 0 else filtered.size)
                        if (visibleResultCount == 0) item("library-empty") {
                            SdoInsetCard { Text("Nenhum registro corresponde aos filtros.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                    HistorianSection.AUDIT -> {
                        item {
                            TechPanel(accent = MaterialTheme.colorScheme.secondary) {
                                TelemetryTag("APPEND_ONLY.${selectedAudit.size}")
                                Text("HISTÓRICO DA CAMPANHA", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleLarge)
                                Text("Ações mais recentes primeiro. Busque por personagem, alvo, motivo ou tipo.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                HudTextField("Buscar no histórico", auditSearch, onValue = { auditSearch = it })
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SdoTextButton(onClick = {
                                        val options = listOf<SessionOperationType?>(null) + availableAuditTypes
                                        auditType = options[(options.indexOf(auditType) + 1) % options.size]
                                    }, enabled = availableAuditTypes.isNotEmpty(), modifier = Modifier.weight(1f)) {
                                        com.kinderman.sdo.ui.AdaptiveActionLabel("TIPO // ${auditType?.displayLabel() ?: "TODOS"}")
                                    }
                                    SdoTextButton(onClick = { auditSearch = ""; auditType = null }, modifier = Modifier.weight(1f)) { Text("LIMPAR") }
                                }
                            }
                        }
                        if (selectedAudit.isEmpty()) item("audit-empty") {
                            Text(
                                if (auditSearch.isBlank() && auditType == null) "Nenhuma ação registrada nesta campanha." else "Nenhum registro corresponde aos filtros.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        items(selectedAudit, key = { "audit:${it.id}" }) { operation ->
                            TechPanel(accent = if (operation.dirty) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    TelemetryTag(operation.type.name)
                                    TelemetryTag(if (operation.dirty) "LOCAL_DELTA" else "SYNC_OK")
                                }
                                val characterName = characters.firstOrNull { !it.deleted && it.id == operation.characterId }?.name
                                    ?: "${operation.characterId.take(10)} (excluída)"
                                Text("$characterName // ${operation.target.ifBlank { operation.type.name }}", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
                                Text("${operation.previousValue.ifBlank { "—" }} → ${operation.newValue.ifBlank { "—" }}", color = MaterialTheme.colorScheme.onSurface)
                                Text("${formatAuditTime(operation.createdAt)} // ATOR ${operation.actorId.take(10)}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                                if (operation.reason.isNotBlank()) Text(operation.reason, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
    if (libraryChoice == "origin") {
        LibraryChoiceDialog(
            title = stringResource(R.string.library_origin_label),
            options = LibrarySource.entries.map { it.name to it.label },
            selected = librarySource.name,
            onDismiss = { libraryChoice = null },
            onSelect = { value ->
                librarySource = LibrarySource.entries.first { it.name == value }
                libraryChoice = null
            },
        )
    }
    if (libraryChoice == "category") {
        LibraryChoiceDialog(
            title = stringResource(R.string.library_category_label),
            options = LibraryCategory.entries.map { it.name to it.label },
            selected = libraryCategory.name,
            onDismiss = { libraryChoice = null },
            onSelect = { value ->
                libraryCategory = LibraryCategory.entries.first { it.name == value }
                libraryChoice = null
            },
        )
    }
    selectedDeityId?.let { id ->
        val canShowGm = DeityAccessPolicy.canReadGmContent(
            session,
            selectedCampaignId,
            campaigns.associateBy(Campaign::id),
        )
        DeityDetailDialog(id, selectedCampaignId, session, canShowGm, loadDeityDetail) {
            selectedDeityId = null
        }
    }
    singleStatTarget?.let { (characterId, statField) ->
        val character = selectedCharacters.firstOrNull { it.id == characterId }
        if (character == null) {
            singleStatTarget = null
        } else {
            SingleStatQuickAdjustDialog(
                character = character,
                field = statField,
                writable = canOperate(character),
                onDismiss = { singleStatTarget = null },
                onApply = { command ->
                    if (canOperate(character)) onApplyCommand(character, command)
                    singleStatTarget = null
                },
            )
        }
    }
    ascensionTargetId?.let { id ->
        val target = selectedCharacters.firstOrNull { it.id == id }
        if (target == null) {
            ascensionTargetId = null
        } else {
            val pending = target.divineAscension.pendingPromotionTier
            val nextTier = when (target.divineAscension.tier) {
                DivineTier.LESSER_GOD -> DivineTier.GREATER_GOD
                DivineTier.GREATER_GOD -> null
                else -> DivineTier.LESSER_GOD
            }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { ascensionTargetId = null },
                title = { Text("ASCENSÃO DIVINA // ${target.name.uppercase()}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Categoria atual: ${target.divineAscension.tier.label}.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        if (pending != null) {
                            Text(
                                "Ascensão para ${pending.label} já está liberada. Ao abrir a ficha, o jogador verá imediatamente o assistente de Ascensão.",
                                color = DivinePinkAccent,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else if (nextTier != null) {
                            Text(
                                "Liberar ascensão para ${nextTier.label}? Assim que o jogador abrir esta ficha, o fluxo de Ascensão Divina será a primeira tela exibida.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        } else {
                            Text(
                                "Esta ficha já alcançou a categoria máxima jogável (Deus Maior).",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                },
                confirmButton = {
                    if (pending != null) {
                        com.kinderman.sdo.ui.SdoTextButton(
                            onClick = {
                                if (canOperate(target)) {
                                    onSaveCharacter(DivineAscensionCreation.cancelPromotion(target))
                                }
                                ascensionTargetId = null
                            },
                        ) { Text("CANCELAR ASCENSÃO") }
                    } else if (nextTier != null) {
                        com.kinderman.sdo.ui.SdoTextButton(
                            onClick = {
                                if (canOperate(target)) {
                                    onSaveCharacter(DivineAscensionCreation.unlockPromotion(target, nextTier))
                                }
                                ascensionTargetId = null
                            },
                        ) { Text("LIBERAR ${nextTier.label.uppercase()}") }
                    }
                },
                dismissButton = {
                    com.kinderman.sdo.ui.SdoTextButton(onClick = { ascensionTargetId = null }) { Text("FECHAR") }
                },
            )
        }
    }
    actionTarget?.let { (characterId, preset) ->
        val character = selectedCharacters.firstOrNull { it.id == characterId }
        if (character == null) {
            actionTarget = null
        } else {
            QuickActionsDialog(
                character = character,
                campaignCharacters = selectedCharacters.filter(::canOperate),
                initialAction = preset,
                writable = canOperate(character),
                onDismiss = { actionTarget = null },
                onApply = { commands ->
                    commands.forEach { (target, command) -> if (canOperate(target)) onApplyCommand(target, command) }
                    actionTarget = null
                },
            )
        }
    }
    editingLibrary?.takeIf { libraryWritable }?.let { entry -> LibraryEditorDialog(entry, visibleCampaigns.filterNot { it.isArchived }, { editingLibrary = null }) { onSaveLibrary(it); editingLibrary = null } }
    delivering?.takeIf { libraryWritable }?.let { entry -> DeliveryDialog(entry, characters.filter { normalizeCampaignId(it.campaignId) == entry.campaignId }, { delivering = null }) { selected, mappings -> onDeliverLibrary(entry, selected, mappings); delivering = null } }
}

@Composable
private fun LibrarySelector(label: String, value: String, tag: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    SdoOutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp).testTag(tag),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 5.dp),
    ) {
        AdaptiveSingleLineText(
            text = "${label.uppercase()} // $value",
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.labelSmall,
            minimumSize = 9.sp,
        )
        Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun LibraryChoiceDialog(title: String, options: List<Pair<String, String>>, selected: String, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = SdoShapeTokens.panel,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items(options, key = { it.first }) { (value, label) ->
                    val isSelected = value == selected
                    SdoFilterChip(
                        label = label,
                        selected = isSelected,
                        onClick = { onSelect(value) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .semantics { this.selected = isSelected }
                            .testTag("library_choice_$value"),
                    )
                }
            }
        },
        confirmButton = { SdoTextButton(onClick = onDismiss) { Text(stringResource(R.string.library_choices_close)) } },
    )
}

private fun formatAuditTime(timestamp: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))

private enum class HistorianSingleStatField(
    val label: String,
    val operationType: SessionOperationType,
    val resource: SessionResource? = null,
) {
    LIFE("Vida", SessionOperationType.RESOURCE, SessionResource.LIFE),
    SANITY("Sanidade", SessionOperationType.RESOURCE, SessionResource.SANITY),
    ENERGY("Energia", SessionOperationType.RESOURCE, SessionResource.ENERGY),
    ARCANE("Arcano", SessionOperationType.RESOURCE, SessionResource.ARCANE),
    EXHAUSTION("Exaustão", SessionOperationType.RESOURCE, SessionResource.EXHAUSTION),
    DESTINY("Destino", SessionOperationType.DESTINY, SessionResource.DESTINY),
    CORRUPTION("Corrupção", SessionOperationType.RESOURCE, SessionResource.CORRUPTION),
    MONEY("Dinheiro", SessionOperationType.MONEY, null),
}

@Composable
private fun SingleStatQuickAdjustDialog(
    character: Character,
    field: HistorianSingleStatField,
    writable: Boolean,
    onDismiss: () -> Unit,
    onApply: (SessionCommand) -> Unit,
) {
    var delta by rememberSaveable(character.id, field.name) { mutableIntStateOf(0) }
    var reason by rememberSaveable(character.id, field.name) { mutableStateOf("") }
    val currentDisplay = when (field) {
        HistorianSingleStatField.LIFE -> "${character.life.current}/${character.lifeMaximum}"
        HistorianSingleStatField.SANITY -> "${character.sanity.current}/${character.sanityMaximum}"
        HistorianSingleStatField.ENERGY -> "${character.energy.current}/${character.energyMaximum}"
        HistorianSingleStatField.ARCANE -> "${character.arcane.current}/${character.arcaneMaximum}"
        HistorianSingleStatField.EXHAUSTION -> "${character.exhaustion.current}/${character.exhaustion.maximum}"
        HistorianSingleStatField.DESTINY -> "${character.destiny.current}/${character.destinyMaximum}"
        HistorianSingleStatField.CORRUPTION -> "${character.corruption.current}%"
        HistorianSingleStatField.MONEY -> "${character.money}"
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(field.label.uppercase(), style = MaterialTheme.typography.titleMedium)
                Text("${character.name} · Atual: $currentDisplay", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(-5, -1, 1, 5).forEach { step ->
                        SdoOutlinedButton(
                            onClick = { delta += step },
                            enabled = writable,
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        ) { Text(if (step > 0) "+$step" else "$step") }
                    }
                }
                IntegerField("Ajuste (${if (delta >= 0) "+$delta" else "$delta"})", delta, writable) { delta = it }
                HudTextField("Motivo (opcional)", reason, enabled = writable, onValue = { reason = it })
            }
        },
        confirmButton = {
            SdoTextButton(
                onClick = {
                    onApply(
                        SessionCommand(
                            type = field.operationType,
                            resource = field.resource,
                            amount = delta,
                            reason = reason.trim(),
                        ),
                    )
                },
                enabled = writable && delta != 0,
            ) { Text("APLICAR") }
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun OperationalCharacterCard(
    character: Character,
    telemetry: OperationalTelemetry,
    writable: Boolean,
    onOpenSession: (String) -> Unit,
    onOpenSheet: (String) -> Unit,
    onQuickAction: (QuickActionKind?) -> Unit,
    onAdjustStat: (HistorianSingleStatField) -> Unit,
    onManageAscension: () -> Unit = {},
    onRemoveCondition: (com.kinderman.sdo.domain.model.ConditionInstance) -> Unit,
) {
    var expanded by rememberSaveable(character.id) { mutableStateOf(false) }
    val typedConditions = character.canonicalConditions()
    val body = runCatching { character.canonicalBodyState() }.getOrNull()
    val failedRegions = body?.regions.orEmpty().filter { it.failures > 0 }
    val failedOrgans = body?.organs.orEmpty().filter { it.failures > 0 }
    val alerts = telemetry.alerts
    val isDeity = character.isConceptualDeity()
    val pendingAscension = character.divineAscension.pendingPromotionTier
    val accentColor = when {
        alerts.isNotEmpty() -> MaterialTheme.colorScheme.error
        isDeity -> DivineGoldAccent
        pendingAscension != null -> DivinePinkAccent
        else -> MaterialTheme.colorScheme.primary
    }

    TechPanel(accent = accentColor) {
        Row(
            Modifier.fillMaxWidth().sdoClickable { expanded = !expanded },
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            com.kinderman.sdo.ui.SdoCharacterAvatar(
                photoUri = character.photoUri,
                name = character.name,
                size = 48.dp,
                accent = accentColor,
            )
            Column(Modifier.weight(1f)) {
                SdoCardTitle(
                    character.name.uppercase(),
                    color = if (isDeity) DivineGoldAccent else MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (isDeity) {
                        val p = character.currentDivinePillars()
                        "${character.divineAscension.tier.label.uppercase()} · A${p.aspecto} D${p.dominio} S${p.santuario} P${p.presenca} · Presença ${character.divineLinkLoad()}/${character.divineLinkCapacity()}"
                    } else {
                        "${character.race.ifBlank { "SEM RAÇA" }} // ${character.pathName.ifBlank { "SEM CAMINHO" }}"
                    },
                    color = if (isDeity) DivinePinkAccent else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 2,
                )
                if (pendingAscension != null) {
                    TelemetryTag("ASCENSÃO LIBERADA: ${pendingAscension.label.uppercase()}", DivinePinkAccent)
                } else if (isDeity) {
                    TelemetryTag(
                        if (character.isVesselOperational()) "RECEPTÁCULO ATIVO" else "RECEPTÁCULO INATIVO",
                        if (character.isVesselOperational()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                TelemetryTag(
                    if (isDeity) "${character.destiny.current}/${character.destinyMaximum} PD" else "NV.${character.level}",
                    if (isDeity) DivineGoldAccent else MaterialTheme.colorScheme.primary,
                )
                Icon(
                    if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    if (expanded) "Recolher personagem" else "Expandir personagem",
                )
            }
        }
        val clickableStats = if (isDeity) {
            listOf(
                Triple("Destino (PD)", "${character.destiny.current}/${character.destinyMaximum}", HistorianSingleStatField.DESTINY),
                Triple("Corrupção", "${character.corruption.current}%", HistorianSingleStatField.CORRUPTION),
                Triple("Receptáculo PV", "${character.life.current}/${character.lifeMaximum}", HistorianSingleStatField.LIFE),
                Triple("Sanidade", "${character.sanity.current}/${character.sanityMaximum}", HistorianSingleStatField.SANITY),
                Triple("Energia", "${character.energy.current}/${character.energyMaximum}", HistorianSingleStatField.ENERGY),
                Triple("Arcano", "${character.arcane.current}/${character.arcaneMaximum}", HistorianSingleStatField.ARCANE),
            )
        } else {
            listOf(
                Triple("Vida", "${character.life.current}/${character.lifeMaximum}", HistorianSingleStatField.LIFE),
                Triple("Sanidade", "${character.sanity.current}/${character.sanityMaximum}", HistorianSingleStatField.SANITY),
                Triple("Energia", "${character.energy.current}/${character.energyMaximum}", HistorianSingleStatField.ENERGY),
                Triple("Arcano", "${character.arcane.current}/${character.arcaneMaximum}", HistorianSingleStatField.ARCANE),
                Triple("Exaustão", "${character.exhaustion.current}/${character.exhaustion.maximum}", HistorianSingleStatField.EXHAUSTION),
                Triple("Destino", "${character.destiny.current}/${character.destinyMaximum}", HistorianSingleStatField.DESTINY),
                Triple("Corrupção", "${character.corruption.current}%", HistorianSingleStatField.CORRUPTION),
                Triple("Dinheiro", "${character.money}", HistorianSingleStatField.MONEY),
            )
        }
        SdoResponsiveGrid(clickableStats, minItemWidth = 128.dp, maxColumns = 2) { (label, value, field), tileModifier ->
            SdoInsetCard(
                modifier = tileModifier.then(if (writable) Modifier.sdoClickable { onAdjustStat(field) } else Modifier),
                contentPadding = 8.dp,
                verticalSpacing = 2.dp,
            ) {
                Text(label.uppercase(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
                Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (alerts.isNotEmpty()) {
            SdoInsetCard(accent = MaterialTheme.colorScheme.error) {
                Text("ALERTAS", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                Text(alerts.joinToString("\n"), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (typedConditions.isNotEmpty()) {
            SdoInsetCard(accent = MaterialTheme.colorScheme.tertiary, verticalSpacing = 6.dp) {
                Text("CONDIÇÕES ATIVAS (${typedConditions.size})", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.labelSmall)
                typedConditions.forEach { condition ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = condition.summaryLabel(),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                        )
                        if (writable) {
                            SdoActionButton(
                                label = "Remover",
                                onClick = { onRemoveCondition(condition) },
                                style = SdoActionStyle.DESTRUCTIVE,
                            )
                        }
                    }
                }
            }
        }
        if (failedRegions.isNotEmpty() || failedOrgans.isNotEmpty()) {
            SdoInsetCard(accent = MaterialTheme.colorScheme.error, verticalSpacing = 4.dp) {
                Text("FALHAS CORPORAIS", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                Text(
                    buildList {
                        addAll(failedRegions.map { "${it.region.label.uppercase()} ${it.failures}/4" })
                        addAll(failedOrgans.map { "${it.organ.label.uppercase()} ${it.failures}/3" })
                    }.joinToString(" • "),
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        SdoActionButton(
            label = stringResource(R.string.historian_quick_action),
            onClick = { onQuickAction(null) },
            modifier = Modifier.fillMaxWidth(),
            enabled = writable,
            style = SdoActionStyle.PRIMARY,
        )
        if (expanded) {
            SdoDataModules(
                listOf(
                    "Proteção geral" to character.protectionTotal("Geral").toString(),
                    "Esquiva" to character.protectionTotal("Esquiva").toString(),
                    "Postura" to character.protectionTotal("Postura").toString(),
                    "Mental / Arcana" to "${character.protectionTotal("Mental")} / ${character.protectionTotal("Arcana")}",
                ),
            )
            SdoResponsiveGrid(
                buildList {
                    add("SESSION")
                    add("SHEET")
                    if (writable && (character.divineAscension.tier != DivineTier.GREATER_GOD || pendingAscension != null)) {
                        add("ASCENSION")
                    }
                },
                minItemWidth = 136.dp,
            ) { action, modifier ->
                when (action) {
                    "SESSION" -> SdoActionButton("ABRIR SESSÃO", { onOpenSession(character.id) }, modifier, style = SdoActionStyle.PRIMARY)
                    "ASCENSION" -> SdoActionButton(
                        if (pendingAscension != null) "ASCENSÃO (PENDENTE)" else "HABILITAR ASCENSÃO",
                        onManageAscension,
                        modifier,
                    )
                    else -> SdoActionButton("ABRIR FICHA", { onOpenSheet(character.id) }, modifier)
                }
            }
        }
    }
}

private fun SessionOperationType.displayLabel(): String = when (this) {
    SessionOperationType.DAMAGE -> "DANO"
    SessionOperationType.HEAL -> "CURA"
    SessionOperationType.RESOURCE -> "RECURSO"
    SessionOperationType.CONDITION_ADD -> "CONDIÇÃO +"
    SessionOperationType.CONDITION_REMOVE -> "CONDIÇÃO −"
    SessionOperationType.MONEY -> "DINHEIRO"
    SessionOperationType.DESTINY -> "DESTINO"
    SessionOperationType.REWARD -> "RECOMPENSA"
    SessionOperationType.NOTE -> "ANOTAÇÃO"
    SessionOperationType.REGION_FAILURE -> "FALHA CORPORAL"
    SessionOperationType.ABILITY_USE -> "HABILIDADE"
    SessionOperationType.USAGE_RESET -> "REINÍCIO"
    SessionOperationType.EFFECT_OPERATION -> "OPERAÇÃO CANÔNICA"
    SessionOperationType.MODIFIER_APPLY -> "MODIFICADOR"
    SessionOperationType.ITEM_CONSUME -> "CONSUMO"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogReferenceCard(entry: CatalogEntry) {
    TechPanel(accent = MaterialTheme.colorScheme.secondary) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TelemetryTag(stringResource(entry.kind.labelResource()))
            TelemetryTag("V.${entry.version}")
        }
        SdoCardTitle(entry.name, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
        Text(entry.group, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        Text(entry.summary, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        CompendiumDetails(entry)
    }
}

@Composable
private fun AlertSettingsRow(
    settings: CampaignAlertSettings,
    enabled: Boolean,
    onSave: (CampaignAlertSettings) -> Unit,
) {
    SdoInsetCard(verticalSpacing = 8.dp) {
        Text("ALERTAS // VIDA ≤${settings.lifeThresholdPercent}% // SAN ≤${settings.sanityThresholdPercent}% // EXA ≥${settings.exhaustionThresholdPercent}%", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        SdoResponsiveGrid(listOf("LIFE_DOWN", "LIFE_UP", "SYNC"), minItemWidth = 112.dp) { action, modifier ->
            when (action) {
                "LIFE_DOWN" -> SdoActionButton("VIDA −", { onSave(settings.copy(lifeThresholdPercent = (settings.lifeThresholdPercent - 5).coerceAtLeast(5))) }, modifier, enabled = enabled)
                "LIFE_UP" -> SdoActionButton("VIDA +", { onSave(settings.copy(lifeThresholdPercent = (settings.lifeThresholdPercent + 5).coerceAtMost(95))) }, modifier, enabled = enabled)
                else -> SdoActionButton("SYNC ${settings.staleAfterHours}H", { onSave(settings.copy(staleAfterHours = if (settings.staleAfterHours == 24) 48 else 24)) }, modifier, enabled = enabled)
            }
        }
    }
}

@Composable
private fun LibraryCard(
    entry: CampaignLibraryEntry,
    enabled: Boolean,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onArchive: () -> Unit,
    onDeliver: () -> Unit,
) {
    TechPanel(accent = if (entry.archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TelemetryTag(entry.kind.displayLabel())
                if (entry.archived) TelemetryTag("ARQUIVADO", MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TelemetryTag(if (entry.dirty) "LOCAL_DELTA" else "V.${entry.version}")
        }
        SdoCardTitle(entry.name.ifBlank { "Modelo sem nome" }, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
        if (entry.summary.isNotBlank()) Text(entry.summary, color = MaterialTheme.colorScheme.onSurfaceVariant)
        LibraryStructuredDetails(entry)
        if (entry.payload.isNotBlank()) SdoInsetCard {
            Text("NOTAS", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            Text(entry.payload, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (entry.knowledgeBonus != 0) TelemetryTag("CONHECIMENTO ${if (entry.knowledgeBonus > 0) "+" else ""}${entry.knowledgeBonus}", MaterialTheme.colorScheme.secondary)
        SdoResponsiveGrid(listOf("EDIT", "DUPLICATE", "ARCHIVE", "DELIVER"), minItemWidth = 128.dp) { action, modifier ->
            when (action) {
                "EDIT" -> SdoActionButton("EDITAR", onEdit, modifier, enabled)
                "DUPLICATE" -> SdoActionButton("DUPLICAR", onDuplicate, modifier, enabled)
                "ARCHIVE" -> SdoActionButton(if (entry.archived) "RESTAURAR" else "ARQUIVAR", onArchive, modifier, enabled, SdoActionStyle.DESTRUCTIVE)
                else -> SdoActionButton("ENTREGAR", onDeliver, modifier, enabled && !entry.archived, SdoActionStyle.PRIMARY)
            }
        }
    }
}

@Composable
private fun LibraryStructuredDetails(entry: CampaignLibraryEntry) {
    val fields = when (entry.kind) {
        CampaignContentKind.ITEM -> entry.itemSnapshot?.let { item -> buildList {
            add("Categoria" to item.category.ifBlank { "Item" })
            add("Carga" to item.load.toString())
            if (item.durabilityMax > 0) add("Durabilidade" to "${item.durabilityCurrent}/${item.durabilityMax}")
            if (item.pg != 0 || item.pl != 0) add("Proteção" to "PG ${item.pg} // PL ${item.pl}")
            if (item.effect.isNotBlank()) add("Efeito" to item.effect)
        } }.orEmpty()
        CampaignContentKind.POWER -> entry.powerSnapshot?.let { power -> buildList {
            add("Categoria" to power.category.ifBlank { power.canonicalSource.label })
            add("Custo" to "${power.costType.label} ${power.costValue}".trim())
            add("Execução" to power.executionType.label)
            add("Alcance" to power.rangeType.label)
            if (power.targetArea.isNotBlank()) add("Alvo / Área" to power.targetArea)
            add("Duração" to power.durationType.label)
            add("Resistência" to power.resistance.label)
            if (power.effect.isNotBlank()) add("Efeito" to power.effect)
        } }.orEmpty()
        CampaignContentKind.CONDITION -> entry.conditionSnapshot?.let { condition -> buildList {
            if (condition.intensity.isNotBlank()) add("Intensidade" to condition.intensity)
            if (condition.duration.isNotBlank()) add("Duração" to condition.duration)
            if (condition.origin.isNotBlank()) add("Origem" to condition.origin)
            if (condition.summary.isNotBlank()) add("Efeito" to condition.summary)
        } }.orEmpty()
        else -> emptyList()
    }
    SdoDataModules(fields)
}

@Composable
private fun LibraryEditorDialog(
    initial: CampaignLibraryEntry,
    campaigns: List<Campaign>,
    onDismiss: () -> Unit,
    onSave: (CampaignLibraryEntry) -> Unit,
) {
    var value by remember(initial.id) { mutableStateOf(initial) }
    val campaignCanChange = initial.version == 1 && initial.lastSyncedAt == 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("MODELO DA BIBLIOTECA") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    SdoTextButton({
                        val options = CampaignContentKind.entries
                        val kind = options[(options.indexOf(value.kind) + 1) % options.size]
                        value = value.copy(
                            kind = kind,
                            itemSnapshot = if (kind == CampaignContentKind.ITEM) value.itemSnapshot ?: InventoryItem(name = value.name, effect = value.summary) else null,
                            powerSnapshot = if (kind == CampaignContentKind.POWER) value.powerSnapshot ?: Power(name = value.name, effect = value.summary) else null,
                            conditionSnapshot = if (kind == CampaignContentKind.CONDITION) value.conditionSnapshot ?: ConditionEffect(name = value.name, summary = value.summary) else null,
                        )
                    }) { Text("TIPO // ${value.kind.name}") }
                    SdoTextButton({
                        val options = campaigns
                        if (options.isNotEmpty()) value = value.copy(campaignId = options[(options.indexOfFirst { it.id == value.campaignId } + 1).coerceAtLeast(0) % options.size].id)
                    }, enabled = campaignCanChange) { Text("CAMPANHA // ${campaigns.firstOrNull { it.id == value.campaignId }?.name ?: "FIXA"}") }
                    HudTextField("Nome", value.name, onValue = { value = value.copy(name = it) })
                    HudTextField("Resumo", value.summary, multiline = true, onValue = { value = value.copy(summary = it) })
                    when (value.kind) {
                        CampaignContentKind.ITEM -> {
                            val item = value.itemSnapshot ?: InventoryItem(name = value.name, effect = value.summary)
                            HudTextField("Categoria", item.category, onValue = { value = value.copy(itemSnapshot = item.copy(category = it)) })
                            HudTextField("Carga", item.load.toString(), onValue = { raw -> value = value.copy(itemSnapshot = item.copy(load = raw.toIntOrNull()?.coerceAtLeast(0) ?: 0)) })
                            HudTextField("Durabilidade atual", item.durabilityCurrent.toString(), onValue = { raw -> value = value.copy(itemSnapshot = item.copy(durabilityCurrent = raw.toIntOrNull()?.coerceIn(0, item.durabilityMax) ?: 0)) })
                            HudTextField("Durabilidade máxima", item.durabilityMax.toString(), onValue = { raw ->
                                val maximum = raw.toIntOrNull()?.coerceAtLeast(0) ?: 0
                                value = value.copy(itemSnapshot = item.copy(durabilityMax = maximum, durabilityCurrent = item.durabilityCurrent.coerceAtMost(maximum)))
                            })
                            HudTextField("PG", item.pg.toString(), onValue = { raw -> value = value.copy(itemSnapshot = item.copy(pg = raw.toIntOrNull() ?: 0)) })
                            HudTextField("PL", item.pl.toString(), onValue = { raw -> value = value.copy(itemSnapshot = item.copy(pl = raw.toIntOrNull() ?: 0)) })
                            HudTextField("Efeito estruturado", item.effect, multiline = true, onValue = { value = value.copy(itemSnapshot = item.copy(name = value.name, effect = it)) })
                        }
                        CampaignContentKind.POWER -> {
                            val power = value.powerSnapshot ?: Power(name = value.name, effect = value.summary)
                            ChoiceField("Fonte", power.canonicalSource, AbilitySource.entries, true, display = { it.label }) {
                                value = value.copy(powerSnapshot = power.copy(canonicalSource = it, knowledgeId = "", knowledgeLevel = null, linkedItemId = "", active = false))
                            }
                            ChoiceField("Custo", power.costType, AbilityCostType.entries.filterNot { it == AbilityCostType.DOSE }, true, display = { it.label }) {
                                value = value.copy(powerSnapshot = power.copy(costType = it, costValue = if (it == AbilityCostType.NONE) 0 else power.costValue))
                            }
                            if (power.costType != AbilityCostType.NONE) IntegerField("Valor do custo", power.costValue, true) {
                                value = value.copy(powerSnapshot = power.copy(costValue = it.coerceAtLeast(0)))
                            }
                            ChoiceField("Execução", power.executionType, AbilityExecution.entries, true, display = { it.label }) {
                                value = value.copy(powerSnapshot = power.copy(executionType = it))
                            }
                            if (power.executionType == AbilityExecution.TIME) {
                                IntegerField("Tempo de execução", power.timeValue, true) { raw -> value = value.copy(powerSnapshot = power.copy(timeValue = raw.coerceAtLeast(0))) }
                                ChoiceField("Unidade da execução", power.timeUnit, AbilityTimeUnit.entries, true, display = { it.label }) { unit -> value = value.copy(powerSnapshot = power.copy(timeUnit = unit)) }
                            }
                            ChoiceField("Alcance", power.rangeType, AbilityRange.entries, true, display = { it.label }) {
                                value = value.copy(powerSnapshot = power.copy(rangeType = it))
                            }
                            HudTextField("Alvo / Área (opcional)", power.targetArea, onValue = { value = value.copy(powerSnapshot = power.copy(targetArea = it)) })
                            if (power.executionType != AbilityExecution.PASSIVE) {
                                ChoiceField("Duração", power.durationType, AbilityDuration.entries, true, display = { it.label }) {
                                    value = value.copy(powerSnapshot = power.copy(durationType = it))
                                }
                                if (power.durationType == AbilityDuration.TURNS) IntegerField("Quantidade de turnos", power.durationValue, true) { raw ->
                                    value = value.copy(powerSnapshot = power.copy(durationValue = raw.coerceAtLeast(0)))
                                }
                                if (power.durationType == AbilityDuration.TIME) {
                                    IntegerField("Tempo de duração", power.durationValue, true) { raw -> value = value.copy(powerSnapshot = power.copy(durationValue = raw.coerceAtLeast(0))) }
                                    ChoiceField("Unidade da duração", power.durationUnit, listOf(AbilityTimeUnit.HOURS, AbilityTimeUnit.DAYS), true, display = { it.label }) { unit -> value = value.copy(powerSnapshot = power.copy(durationUnit = unit)) }
                                }
                            }
                            ChoiceField("Resistência", power.resistance, AbilityResistance.entries, true, display = { it.label }) {
                                value = value.copy(powerSnapshot = power.copy(resistance = it))
                            }
                            HudTextField("Categoria", power.category, onValue = { value = value.copy(powerSnapshot = power.copy(category = it)) })
                            HudTextField("Efeito estruturado", power.effect, multiline = true, onValue = { value = value.copy(powerSnapshot = power.copy(name = value.name, effect = it)) })
                        }
                        CampaignContentKind.CONDITION -> {
                            val condition = value.conditionSnapshot ?: ConditionEffect(name = value.name, summary = value.summary)
                            HudTextField("Intensidade", condition.intensity, onValue = { value = value.copy(conditionSnapshot = condition.copy(intensity = it)) })
                            HudTextField("Duração", condition.duration, onValue = { value = value.copy(conditionSnapshot = condition.copy(duration = it)) })
                            HudTextField("Origem", condition.origin, onValue = { value = value.copy(conditionSnapshot = condition.copy(origin = it)) })
                            HudTextField("Efeito estruturado", condition.summary, multiline = true, onValue = { value = value.copy(conditionSnapshot = condition.copy(name = value.name, summary = it)) })
                        }
                        else -> Unit
                    }
                    HudTextField("Notas adicionais", value.payload, multiline = true, onValue = { value = value.copy(payload = it) })
                    HudTextField("Bônus em Conhecimento Adquirido", value.knowledgeBonus.toString(), onValue = { value = value.copy(knowledgeBonus = it.toIntOrNull() ?: 0) })
                }
            }
        },
        confirmButton = { SdoTextButton({
            val synchronized = value.copy(
                itemSnapshot = value.itemSnapshot?.copy(name = value.name),
                powerSnapshot = value.powerSnapshot?.copy(name = value.name),
                conditionSnapshot = value.conditionSnapshot?.copy(name = value.name),
            )
            onSave(synchronized.copy(version = if (value.updatedAt == initial.updatedAt) value.version + 1 else value.version))
        }) { Text("SALVAR") } },
        dismissButton = { SdoTextButton(onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun DeliveryDialog(
    entry: CampaignLibraryEntry,
    candidates: List<Character>,
    onDismiss: () -> Unit,
    onDeliver: (List<Character>, Map<String, String>) -> Unit,
) {
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var mappings by remember { mutableStateOf(emptyMap<String, String>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ENTREGAR // ${entry.name}") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(candidates, key = Character::id) { character ->
                    Column {
                        Row(Modifier.fillMaxWidth()) {
                            Checkbox(character.id in selected, { checked -> selected = if (checked) selected + character.id else selected - character.id })
                            Text(character.name, modifier = Modifier.padding(12.dp))
                        }
                        if (entry.knowledgeBonus != 0 && character.id in selected) HudTextField(
                            "Conhecimento Adquirido de ${character.name}",
                            mappings[character.id].orEmpty(),
                            onValue = { mappings = mappings + (character.id to it) },
                        )
                    }
                }
            }
        },
        confirmButton = { SdoTextButton({ onDeliver(candidates.filter { it.id in selected }, mappings) }, enabled = selected.isNotEmpty()) { Text("ENVIAR") } },
        dismissButton = { SdoTextButton(onDismiss) { Text("CANCELAR") } },
    )
}
