package com.kinderman.sdo.presentation.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.domain.model.CampaignContentKind
import com.kinderman.sdo.domain.model.CampaignLibraryEntry
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.SessionOperation
import com.kinderman.sdo.domain.model.SessionOperationType
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.presentation.character.ChoiceField
import com.kinderman.sdo.presentation.character.DivineGoldAccent
import com.kinderman.sdo.presentation.character.DivinePinkAccent
import com.kinderman.sdo.presentation.historian.CompendiumDetails
import com.kinderman.sdo.presentation.historian.racialReferences
import com.kinderman.sdo.ui.HudBackground
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoCardTitle
import com.kinderman.sdo.domain.model.CampaignMember
import com.kinderman.sdo.domain.model.DeityDetailView
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.policy.DeityAccessPolicy
import com.kinderman.sdo.ui.SdoActionButton
import com.kinderman.sdo.ui.SdoActionStyle
import com.kinderman.sdo.ui.SdoCompactFilterBar
import com.kinderman.sdo.ui.SdoIconButton
import com.kinderman.sdo.ui.SdoFilterChip
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoPreferences
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SdoScreenMasthead
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.SdoThemeVariant
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.sdoClickable
import java.text.DateFormat
import java.util.Date

private enum class LibraryTab(val label: String) {
    COMPENDIUM("Compêndio"),
    RULES("Regras do Jogo"),
}

private enum class LibraryScopeFilter(val label: String) {
    ALL("Tudo"),
    BASE("Base local"),
    CAMPAIGN("Campanha"),
    SESSION("Sessão"),
}

private enum class LibraryKindFilter(val label: String) {
    ALL("Todas"),
    DEITY("Deidades"),
    PATH("Caminhos"),
    POWER("Poderes"),
    MYSTIC("Místico"),
    ITEM("Itens"),
    KNOWLEDGE("Conhecimentos"),
    CONDITION_NOTE("Condições / Notas"),
}

private fun LibraryKindFilter.matchesCatalog(kind: CatalogKind): Boolean = when (this) {
    LibraryKindFilter.ALL -> true
    LibraryKindFilter.DEITY -> kind == CatalogKind.DEITY
    LibraryKindFilter.PATH -> kind == CatalogKind.PATH
    LibraryKindFilter.POWER -> kind == CatalogKind.POWER
    LibraryKindFilter.MYSTIC -> kind in setOf(CatalogKind.MAGIC, CatalogKind.RUNE, CatalogKind.ASH)
    LibraryKindFilter.ITEM -> kind == CatalogKind.ITEM
    LibraryKindFilter.KNOWLEDGE -> kind in setOf(
        CatalogKind.ACQUIRED_KNOWLEDGE,
        CatalogKind.ARCANE_KNOWLEDGE,
        CatalogKind.BATTLE_TECHNIQUE,
    )
    LibraryKindFilter.CONDITION_NOTE -> false
}

private fun LibraryKindFilter.matchesCampaignEntry(kind: CampaignContentKind): Boolean = when (this) {
    LibraryKindFilter.ALL -> true
    LibraryKindFilter.DEITY -> false
    LibraryKindFilter.PATH -> false
    LibraryKindFilter.POWER -> kind == CampaignContentKind.POWER
    LibraryKindFilter.MYSTIC -> false
    LibraryKindFilter.ITEM -> kind == CampaignContentKind.ITEM
    LibraryKindFilter.KNOWLEDGE -> false
    LibraryKindFilter.CONDITION_NOTE -> kind in setOf(
        CampaignContentKind.CONDITION,
        CampaignContentKind.NOTE,
        CampaignContentKind.REWARD,
        CampaignContentKind.TEMPLATE,
    )
}

private fun LibraryKindFilter.matchesSessionOp(type: SessionOperationType): Boolean = when (this) {
    LibraryKindFilter.ALL -> true
    LibraryKindFilter.CONDITION_NOTE -> type in setOf(
        SessionOperationType.CONDITION_ADD,
        SessionOperationType.NOTE,
        SessionOperationType.REWARD,
    )
    LibraryKindFilter.ITEM -> type == SessionOperationType.ITEM_CONSUME
    LibraryKindFilter.POWER, LibraryKindFilter.MYSTIC -> type in setOf(
        SessionOperationType.ABILITY_USE,
        SessionOperationType.MODIFIER_APPLY,
        SessionOperationType.EFFECT_OPERATION,
    )
    else -> false
}

private fun CatalogKind.displayLabel(): String = when (this) {
    CatalogKind.PATH -> "CAMINHO"
    CatalogKind.POWER -> "PODER"
    CatalogKind.MAGIC -> "MAGIA"
    CatalogKind.ASH -> "CINZA"
    CatalogKind.RUNE -> "RUNA"
    CatalogKind.ITEM -> "ITEM"
    CatalogKind.DEITY -> "DEIDADE"
    CatalogKind.ACQUIRED_KNOWLEDGE -> "CONHECIMENTO"
    CatalogKind.ARCANE_KNOWLEDGE -> "ARCANO"
    CatalogKind.BATTLE_TECHNIQUE -> "TÉCNICA"
}

private fun CampaignContentKind.displayLabel(): String = when (this) {
    CampaignContentKind.ITEM -> "ITEM"
    CampaignContentKind.POWER -> "PODER"
    CampaignContentKind.NOTE -> "NOTA"
    CampaignContentKind.REWARD -> "RECOMPENSA"
    CampaignContentKind.CONDITION -> "CONDIÇÃO"
    CampaignContentKind.TEMPLATE -> "MODELO"
}

private fun SessionOperationType.displayLabel(): String = when (this) {
    SessionOperationType.REWARD -> "RECOMPENSA DE SESSÃO"
    SessionOperationType.NOTE -> "NOTA DE SESSÃO"
    SessionOperationType.CONDITION_ADD -> "CONDIÇÃO APLICADA"
    SessionOperationType.MODIFIER_APPLY -> "MODIFICADOR"
    SessionOperationType.EFFECT_OPERATION -> "EFEITO CANÔNICO"
    SessionOperationType.ITEM_CONSUME -> "ITEM NA SESSÃO"
    else -> name
}

private val sessionAdditionTypes = setOf(
    SessionOperationType.REWARD,
    SessionOperationType.NOTE,
    SessionOperationType.CONDITION_ADD,
    SessionOperationType.MODIFIER_APPLY,
    SessionOperationType.EFFECT_OPERATION,
)

@Composable
fun LibraryScreen(
    campaigns: List<Campaign>,
    characters: List<Character>,
    catalog: List<CatalogEntry>,
    campaignLibrary: List<CampaignLibraryEntry>,
    audit: List<SessionOperation>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    session: UserSession? = null,
    memberships: List<CampaignMember> = emptyList(),
    loadDeityDetail: suspend (String, String?) -> DeityDetailView? = { _, _ -> null },
) {
    BackHandler(onBack = onBack)
    var activeTab by rememberSaveable { mutableStateOf(LibraryTab.COMPENDIUM) }
    var search by rememberSaveable { mutableStateOf("") }
    var scopeFilter by rememberSaveable { mutableStateOf(LibraryScopeFilter.ALL) }
    var kindFilter by rememberSaveable { mutableStateOf(LibraryKindFilter.ALL) }
    var selectedCampaignId by rememberSaveable { mutableStateOf("") }
    var ruleSearch by rememberSaveable { mutableStateOf("") }
    var ruleCategory by rememberSaveable { mutableStateOf("Todas") }
    var ruleKeyword by rememberSaveable { mutableStateOf("Todas") }
    var deityId by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val handbookRules = remember(context) { GameRulesGuide.load(context) }

    val campaignById = remember(campaigns) { campaigns.associateBy { it.id } }
    val characterById = remember(characters) { characters.associateBy { it.id } }
    val campaignOptions = remember(campaigns) { listOf("") + campaigns.map(Campaign::id) }
    val activeCampaignId = selectedCampaignId.takeIf { it in campaignOptions }.orEmpty()
    val query = search.trim()

    val filteredCampaignEntries = remember(campaignLibrary, activeCampaignId, kindFilter, query, scopeFilter) {
        filterCampaignEntries(campaignLibrary, activeCampaignId, kindFilter, query, scopeFilter)
    }
    val filteredSessionAdditions = remember(audit, activeCampaignId, kindFilter, query, scopeFilter, characterById) {
        filterSessionAdditions(audit, activeCampaignId, kindFilter, query, scopeFilter, characterById)
    }
    val filteredBaseEntries = remember(catalog, kindFilter, query, scopeFilter) {
        filterBaseEntries(catalog, kindFilter, query, scopeFilter)
    }
    val ruleQuery = ruleSearch.trim()
    val filteredRules = remember(handbookRules, ruleQuery, ruleCategory, ruleKeyword) {
        filterHandbookRules(handbookRules, ruleQuery, ruleCategory, ruleKeyword)
    }

    HudBackground(modifier = modifier) {
        Scaffold(containerColor = Color.Transparent) { padding ->
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item(key = "masthead") {
                    SdoScreenMasthead(
                        eyebrow = "LIB//COMPENDIUM",
                        title = "BIBLIOTECA",
                        metadata = "BASE LOCAL // CAMPANHAS // REGRAS DO JOGO",
                    )
                }

                item(key = "section-selector") {
                    LibraryTabSelector(activeTab = activeTab, onSelectTab = { activeTab = it })
                }

                if (activeTab == LibraryTab.COMPENDIUM) {
                    compendiumItems(
                        campaigns = campaigns,
                        campaignOptions = campaignOptions,
                        campaignById = campaignById,
                        characterById = characterById,
                        activeCampaignId = activeCampaignId,
                        search = search,
                        scopeFilter = scopeFilter,
                        kindFilter = kindFilter,
                        filteredCampaignEntries = filteredCampaignEntries,
                        filteredSessionAdditions = filteredSessionAdditions,
                        filteredBaseEntries = filteredBaseEntries,
                        onSearchChange = { search = it },
                        onScopeChange = { scopeFilter = it },
                        onKindChange = { kindFilter = it },
                        onCampaignChange = { selectedCampaignId = it },
                        onClearFilters = {
                            scopeFilter = LibraryScopeFilter.ALL
                            kindFilter = LibraryKindFilter.ALL
                            selectedCampaignId = ""
                        },
                        onOpenDeity = { deityId = it },
                    )
                } else {
                    handbookRuleItems(
                        ruleSearch = ruleSearch,
                        ruleQuery = ruleQuery,
                        ruleCategory = ruleCategory,
                        ruleKeyword = ruleKeyword,
                        filteredRules = filteredRules,
                        onRuleSearchChange = { ruleSearch = it },
                        onRuleCategoryChange = { ruleCategory = it },
                        onRuleKeywordChange = { ruleKeyword = it },
                        onClearRuleFilters = {
                            ruleSearch = ""
                            ruleCategory = "Todas"
                            ruleKeyword = "Todas"
                        },
                    )
                }
            }
        }
    }
    deityId?.let { id ->
        val activeMemberCampaignIds = memberships
            .filter { it.isActive && it.userId == session?.uid }
            .mapTo(mutableSetOf()) { it.campaignId }
        val campaignContext = DeityAccessPolicy.resolveLibraryCampaignContext(
            session,
            activeCampaignId,
            campaigns,
            activeMemberCampaignIds,
        )
        val canShowGm = DeityAccessPolicy.canReadGmContent(session, campaignContext, campaignById)
        DeityDetailDialog(id, campaignContext, session, canShowGm, loadDeityDetail) { deityId = null }
    }
}

private fun filterCampaignEntries(
    campaignLibrary: List<CampaignLibraryEntry>,
    activeCampaignId: String,
    kindFilter: LibraryKindFilter,
    query: String,
    scopeFilter: LibraryScopeFilter,
): Map<String, List<CampaignLibraryEntry>> {
    if (scopeFilter == LibraryScopeFilter.BASE || scopeFilter == LibraryScopeFilter.SESSION) return emptyMap()
    return campaignLibrary.filter { entry ->
        !entry.archived &&
            (activeCampaignId.isBlank() || normalizeCampaignId(entry.campaignId) == activeCampaignId) &&
            kindFilter.matchesCampaignEntry(entry.kind) &&
            (query.isBlank() || listOf(entry.name, entry.summary, entry.payload, entry.kind.name)
                .any { it.contains(query, ignoreCase = true) })
    }.groupBy { normalizeCampaignId(it.campaignId) }
}

private fun filterSessionAdditions(
    audit: List<SessionOperation>,
    activeCampaignId: String,
    kindFilter: LibraryKindFilter,
    query: String,
    scopeFilter: LibraryScopeFilter,
    characterById: Map<String, Character>,
): List<SessionOperation> {
    if (scopeFilter == LibraryScopeFilter.BASE || scopeFilter == LibraryScopeFilter.CAMPAIGN) return emptyList()
    return audit.asSequence()
        .filter { it.type in sessionAdditionTypes }
        .filter { activeCampaignId.isBlank() || normalizeCampaignId(it.campaignId) == activeCampaignId }
        .filter { kindFilter.matchesSessionOp(it.type) }
        .filter { op ->
            query.isBlank() || listOf(
                op.target,
                op.newValue,
                op.reason,
                characterById[op.characterId]?.name.orEmpty(),
                op.type.displayLabel(),
            ).any { it.contains(query, ignoreCase = true) }
        }
        .sortedByDescending { it.createdAt }
        .toList()
}

private fun filterBaseEntries(
    catalog: List<CatalogEntry>,
    kindFilter: LibraryKindFilter,
    query: String,
    scopeFilter: LibraryScopeFilter,
): List<CatalogEntry> {
    if (scopeFilter == LibraryScopeFilter.CAMPAIGN || scopeFilter == LibraryScopeFilter.SESSION) return emptyList()
    return (catalog + racialReferences()).filter { entry ->
        kindFilter.matchesCatalog(entry.kind) &&
            (query.isBlank() || listOf(entry.name, entry.group, entry.summary, entry.mechanicalEffect)
                .plus(entry.keywords)
                .any { it.contains(query, ignoreCase = true) })
    }
}

private fun filterHandbookRules(
    handbookRules: List<GameRuleTopic>,
    ruleQuery: String,
    ruleCategory: String,
    ruleKeyword: String,
): List<GameRuleTopic> = handbookRules.filter { topic ->
    val keywords = topic.effectiveKeywords()
    val matchesCategory = ruleCategory == "Todas" || topic.category == ruleCategory
    val matchesKeyword = ruleKeyword == "Todas" || keywords.any { it.equals(ruleKeyword, ignoreCase = true) }
    matchesCategory && matchesKeyword && (ruleQuery.isBlank() || topicMatchesQuery(topic, keywords, ruleQuery))
}

private fun topicMatchesQuery(
    topic: GameRuleTopic,
    keywords: List<String>,
    query: String,
): Boolean = listOf(topic.title, topic.chapter, topic.part, topic.category, topic.summary)
    .asSequence()
    .plus(keywords)
    .plus(topic.formulas)
    .plus(topic.scales)
    .plus(topic.examples)
    .plus(topic.blocks.flatMap { listOf(it.heading) + it.paragraphs + it.bullets })
    .any { it.contains(query, ignoreCase = true) }

@Composable
private fun LibraryTabSelector(
    activeTab: LibraryTab,
    onSelectTab: (LibraryTab) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LibraryTab.entries.forEach { tab ->
            SdoActionButton(
                label = tab.label,
                onClick = { onSelectTab(tab) },
                style = if (activeTab == tab) SdoActionStyle.PRIMARY else SdoActionStyle.SECONDARY,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

private fun LazyListScope.compendiumItems(
    campaigns: List<Campaign>,
    campaignOptions: List<String>,
    campaignById: Map<String, Campaign>,
    characterById: Map<String, Character>,
    activeCampaignId: String,
    search: String,
    scopeFilter: LibraryScopeFilter,
    kindFilter: LibraryKindFilter,
    filteredCampaignEntries: Map<String, List<CampaignLibraryEntry>>,
    filteredSessionAdditions: List<SessionOperation>,
    filteredBaseEntries: List<CatalogEntry>,
    onSearchChange: (String) -> Unit,
    onScopeChange: (LibraryScopeFilter) -> Unit,
    onKindChange: (LibraryKindFilter) -> Unit,
    onCampaignChange: (String) -> Unit,
    onClearFilters: () -> Unit,
    onOpenDeity: (String) -> Unit,
) {
    item(key = "filters") {
        val total = filteredCampaignEntries.values.sumOf { it.size } +
            filteredSessionAdditions.size +
            filteredBaseEntries.size
        CompendiumFilterPanel(
            campaigns = campaigns,
            campaignOptions = campaignOptions,
            campaignById = campaignById,
            activeCampaignId = activeCampaignId,
            search = search,
            scopeFilter = scopeFilter,
            kindFilter = kindFilter,
            totalCount = total,
            onSearchChange = onSearchChange,
            onScopeChange = onScopeChange,
            onKindChange = onKindChange,
            onCampaignChange = onCampaignChange,
            onClearFilters = onClearFilters,
        )
    }

    if (filteredSessionAdditions.isNotEmpty()) {
        item(key = "session-header") { SectionHeader("02", "Adições em sessão pelo Mestre") }
        items(filteredSessionAdditions, key = { "session:${it.id}" }) { op ->
            SessionAdditionCard(
                op = op,
                campaignName = campaignById[normalizeCampaignId(op.campaignId)]?.name,
                charName = characterById[op.characterId]?.name,
            )
        }
    }

    if (filteredCampaignEntries.isNotEmpty()) {
        campaignEntryItems(filteredCampaignEntries, campaignById)
    }

    if (filteredBaseEntries.isNotEmpty()) {
        item(key = "base-header") { SectionHeader("04", "Conhecimento base local") }
        items(filteredBaseEntries, key = { "base:${it.id}" }) { entry ->
            BaseCatalogEntryCard(entry = entry, onOpenDeity = onOpenDeity)
        }
    }

    if (filteredCampaignEntries.isEmpty() && filteredSessionAdditions.isEmpty() && filteredBaseEntries.isEmpty()) {
        item(key = "empty") {
            SdoInsetCard(contentPadding = 16.dp) {
                Text(
                    "Nenhum registro encontrado para os filtros selecionados.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun LazyListScope.campaignEntryItems(
    filteredCampaignEntries: Map<String, List<CampaignLibraryEntry>>,
    campaignById: Map<String, Campaign>,
) {
    item(key = "campaign-header") { SectionHeader("03", "Modelos por campanha") }
    filteredCampaignEntries.forEach { (cid, entries) ->
        val campaignName = campaignById[cid]?.name ?: "Campanha"
        item(key = "campaign-group:$cid") {
            SdoMetadataText(
                "CAMPANHA // ${campaignName.uppercase()} (${entries.size})",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        items(entries, key = { "camp:${it.id}" }) { entry ->
            CampaignLibraryEntryCard(entry = entry)
        }
    }
}

@Composable
private fun CompendiumFilterPanel(
    campaigns: List<Campaign>,
    campaignOptions: List<String>,
    campaignById: Map<String, Campaign>,
    activeCampaignId: String,
    search: String,
    scopeFilter: LibraryScopeFilter,
    kindFilter: LibraryKindFilter,
    totalCount: Int,
    onSearchChange: (String) -> Unit,
    onScopeChange: (LibraryScopeFilter) -> Unit,
    onKindChange: (LibraryKindFilter) -> Unit,
    onCampaignChange: (String) -> Unit,
    onClearFilters: () -> Unit,
) {
    TechPanel(accent = MaterialTheme.colorScheme.primary) {
        HudTextField(
            label = "Buscar na biblioteca",
            value = search,
            placeholder = "Nome, efeito ou campanha",
            onValue = onSearchChange,
        )
        SdoCompactFilterBar(
            activeFilters = buildList {
                if (scopeFilter != LibraryScopeFilter.ALL) add(scopeFilter.label)
                if (kindFilter != LibraryKindFilter.ALL) add(kindFilter.label)
                campaignById[activeCampaignId]?.name?.let(::add)
            },
            onClear = onClearFilters,
            modifier = Modifier.testTag("library_filter_trigger"),
        ) {
            SdoResponsiveGrid(LibraryScopeFilter.entries, minItemWidth = 112.dp) { option, modifier ->
                SdoFilterChip(option.label, scopeFilter == option, { onScopeChange(option) }, modifier)
            }
            if (campaigns.isNotEmpty()) {
                ChoiceField(
                    label = "Campanha",
                    value = activeCampaignId,
                    options = campaignOptions,
                    enabled = true,
                    display = { campaignById[it]?.name ?: "Todas as campanhas" },
                    onValue = onCampaignChange,
                )
            }
            SdoResponsiveGrid(LibraryKindFilter.entries, minItemWidth = 116.dp) { option, modifier ->
                SdoFilterChip(option.label, kindFilter == option, { onKindChange(option) }, modifier)
            }
        }
        SdoMetadataText("$totalCount REGISTROS")
    }
}

@Composable
private fun SessionAdditionCard(
    op: SessionOperation,
    campaignName: String?,
    charName: String?,
) {
    TechPanel(accent = MaterialTheme.colorScheme.tertiary) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag(op.type.displayLabel(), MaterialTheme.colorScheme.tertiary)
            if (!campaignName.isNullOrBlank()) {
                TelemetryTag(campaignName.uppercase(), MaterialTheme.colorScheme.secondary)
            }
        }
        SdoCardTitle(
            text = listOfNotNull(charName?.uppercase(), op.target.takeIf(String::isNotBlank))
                .joinToString(" // ")
                .ifBlank { op.type.displayLabel() },
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (op.newValue.isNotBlank()) {
            Text(
                text = op.newValue,
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        if (op.reason.isNotBlank()) {
            Text(
                text = op.reason,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        SdoMetadataText(
            text = formatLibraryTime(op.createdAt),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CampaignLibraryEntryCard(entry: CampaignLibraryEntry) {
    TechPanel(accent = MaterialTheme.colorScheme.secondary) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TelemetryTag(entry.kind.displayLabel(), MaterialTheme.colorScheme.secondary)
            TelemetryTag("V.${entry.version}")
        }
        SdoCardTitle(entry.name, color = MaterialTheme.colorScheme.primary)
        if (entry.summary.isNotBlank()) {
            Text(
                text = entry.summary,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (entry.payload.isNotBlank()) {
            SdoInsetCard(contentPadding = 10.dp) {
                Text(
                    text = entry.payload,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun BaseCatalogEntryCard(
    entry: CatalogEntry,
    onOpenDeity: (String) -> Unit,
) {
    if (entry.kind == CatalogKind.DEITY) {
        DeityCatalogEntryCard(entry = entry, onOpenDeity = onOpenDeity)
        return
    }
    TechPanel(accent = MaterialTheme.colorScheme.secondary) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag(entry.kind.displayLabel(), MaterialTheme.colorScheme.primary)
            TelemetryTag("BASE LOCAL", MaterialTheme.colorScheme.secondary)
            TelemetryTag("V.${entry.version}")
        }
        SdoCardTitle(entry.name, color = MaterialTheme.colorScheme.onSurface)
        if (entry.group.isNotBlank()) {
            Text(entry.group, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        }
        if (entry.summary.isNotBlank()) {
            Text(entry.summary, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        CompendiumDetails(entry)
    }
}

@Composable
private fun DeityCatalogEntryCard(
    entry: CatalogEntry,
    onOpenDeity: (String) -> Unit,
) {
    TechPanel(accent = DivineGoldAccent) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            TelemetryTag(entry.kind.displayLabel(), DivineGoldAccent)
            if (entry.group.isNotBlank()) {
                TelemetryTag(entry.group.uppercase(), DivinePinkAccent)
            }
        }
        SdoCardTitle(entry.name, color = DivineGoldAccent)
        if (entry.summary.isNotBlank()) {
            Text(entry.summary, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        DeityDetailButton(onClick = { onOpenDeity(entry.id) })
    }
}

private fun LazyListScope.handbookRuleItems(
    ruleSearch: String,
    ruleQuery: String,
    ruleCategory: String,
    ruleKeyword: String,
    filteredRules: List<GameRuleTopic>,
    onRuleSearchChange: (String) -> Unit,
    onRuleCategoryChange: (String) -> Unit,
    onRuleKeywordChange: (String) -> Unit,
    onClearRuleFilters: () -> Unit,
) {
    item(key = "rules-filters") {
        RulesFilterPanel(
            ruleSearch = ruleSearch,
            ruleQuery = ruleQuery,
            ruleCategory = ruleCategory,
            ruleKeyword = ruleKeyword,
            resultCount = filteredRules.size,
            onRuleSearchChange = onRuleSearchChange,
            onRuleCategoryChange = onRuleCategoryChange,
            onRuleKeywordChange = onRuleKeywordChange,
            onClearRuleFilters = onClearRuleFilters,
        )
    }

    if (filteredRules.isEmpty()) {
        item(key = "rules-empty") {
            SdoInsetCard(contentPadding = 16.dp, verticalSpacing = 8.dp) {
                Text(
                    "Nenhuma regra encontrada para os filtros selecionados.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SdoTextButton(onClick = onClearRuleFilters) { Text("LIMPAR FILTROS") }
            }
        }
    } else {
        items(filteredRules, key = { "rule:${it.id}" }) { topic ->
            GameRuleCard(
                topic = topic,
                forceExpanded = ruleQuery.isNotBlank(),
                activeKeyword = ruleKeyword,
                onSelectKeyword = { selected ->
                    onRuleKeywordChange(if (ruleKeyword == selected) "Todas" else selected)
                },
            )
        }
    }
}

private fun buildActiveRuleFilters(
    ruleQuery: String,
    ruleKeyword: String,
    ruleCategory: String,
): List<String> = buildList {
    if (ruleQuery.isNotBlank()) add("\"$ruleQuery\"")
    if (ruleKeyword != "Todas") add(ruleKeyword)
    if (ruleCategory != "Todas") add(ruleCategory)
}

@Composable
private fun RulesFilterPanel(
    ruleSearch: String,
    ruleQuery: String,
    ruleCategory: String,
    ruleKeyword: String,
    resultCount: Int,
    onRuleSearchChange: (String) -> Unit,
    onRuleCategoryChange: (String) -> Unit,
    onRuleKeywordChange: (String) -> Unit,
    onClearRuleFilters: () -> Unit,
) {
    val activeFilters = buildActiveRuleFilters(ruleQuery, ruleKeyword, ruleCategory)
    TechPanel(accent = MaterialTheme.colorScheme.primary) {
        SectionHeader("01", "Livro do Jogador • Regras")
        HudTextField(
            label = "Buscar regra ou keyword",
            value = ruleSearch,
            placeholder = "Combate, deidades, runas...",
            onValue = onRuleSearchChange,
        )
        SdoCompactFilterBar(
            activeFilters = activeFilters,
            onClear = onClearRuleFilters,
        ) {
            SdoMetadataText("KEYWORDS", color = MaterialTheme.colorScheme.primary)
            RuleFilterChipStrip(
                options = GameRulesGuide.featuredKeywords,
                selected = ruleKeyword,
                onToggle = { onRuleKeywordChange(if (ruleKeyword == it) "Todas" else it) },
            )
            SdoMetadataText("TEMA", color = MaterialTheme.colorScheme.secondary)
            RuleFilterChipStrip(
                options = GameRulesGuide.categories,
                selected = ruleCategory,
                onToggle = { onRuleCategoryChange(if (ruleCategory == it) "Todas" else it) },
            )
        }
        SdoMetadataText(
            "$resultCount regras encontradas",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun RuleFilterChipStrip(
    options: List<String>,
    selected: String,
    onToggle: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEach { option ->
            SdoFilterChip(
                label = option,
                selected = selected == option,
                onClick = { onToggle(option) },
            )
        }
    }
}

@Composable
private fun GameRuleCard(
    topic: GameRuleTopic,
    forceExpanded: Boolean,
    activeKeyword: String,
    onSelectKeyword: (String) -> Unit,
) {
    var expanded by rememberSaveable(topic.id) { mutableStateOf(false) }
    val isExpanded = forceExpanded || expanded
    val keywords = remember(topic) { topic.effectiveKeywords() }

    TechPanel(accent = MaterialTheme.colorScheme.primary) {
        GameRuleHeader(
            topic = topic,
            isExpanded = isExpanded,
            forceExpanded = forceExpanded,
            onToggleExpand = { expanded = !expanded },
        )

        if (keywords.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                keywords.forEach { keyword ->
                    val selected = activeKeyword.equals(keyword, ignoreCase = true)
                    RuleKeywordPill(
                        label = "#${keyword.uppercase()}",
                        selected = selected,
                        onClick = { onSelectKeyword(keyword) },
                    )
                }
            }
        }

        if (!isExpanded) {
            GameRuleCollapsedSummary(topic = topic)
        } else {
            GameRuleExpandedContent(topic = topic)
        }
    }
}

@Composable
private fun RuleKeywordPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = CutCornerShape(topEnd = 6.dp, bottomStart = 4.dp)
    val accent = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }
    val textColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Text(
        text = label,
        color = textColor,
        style = MaterialTheme.typography.labelSmall,
        maxLines = 1,
        modifier = Modifier
            .clip(shape)
            .background(containerColor, shape)
            .border(if (selected) 1.5.dp else 1.dp, accent, shape)
            .sdoClickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
    )
}

@Composable
private fun GameRuleHeader(
    topic: GameRuleTopic,
    isExpanded: Boolean,
    forceExpanded: Boolean,
    onToggleExpand: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SdoMetadataText(
                text = "${topic.category.uppercase()} // ${topic.chapter.uppercase()}",
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelSmall,
            )
            SdoCardTitle(topic.title, color = MaterialTheme.colorScheme.onSurface)
        }
        SdoIconButton(onClick = onToggleExpand, enabled = !forceExpanded) {
            Icon(
                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (isExpanded) "Recolher regra" else "Expandir regra",
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun GameRuleCollapsedSummary(topic: GameRuleTopic) {
    val preview = topic.summary.ifBlank {
        topic.formulas.firstOrNull() ?: topic.scales.firstOrNull().orEmpty()
    }
    if (preview.isNotBlank()) {
        Text(
            text = preview,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
        )
    }
    val detailCount = topic.blocks.sumOf { it.paragraphs.size + it.bullets.size } +
        topic.formulas.size + topic.scales.size + topic.examples.size
    SdoMetadataText(
        text = "TOQUE PARA LER A REGRA COMPLETA ($detailCount ITENS)",
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelSmall,
    )
}

@Composable
private fun GameRuleExpandedContent(topic: GameRuleTopic) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    if (topic.formulas.isNotEmpty()) {
        SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 6.dp) {
            SdoMetadataText("FÓRMULA / REGRA-CHAVE", color = MaterialTheme.colorScheme.primary)
            topic.formulas.forEach { formula ->
                Text(
                    text = formula,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleSmall.copy(lineHeight = 21.sp),
                )
            }
        }
    }
    topic.blocks.forEach { block -> GameRuleBlockSection(block = block) }
    if (topic.scales.isNotEmpty()) {
        SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 6.dp) {
            SdoMetadataText("ESCALA / REFERÊNCIA", color = MaterialTheme.colorScheme.secondary)
            topic.scales.forEachIndexed { index, row ->
                Text(
                    text = row,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                )
                if (index < topic.scales.lastIndex) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    }
    if (topic.examples.isNotEmpty()) {
        SdoInsetCard(contentPadding = 12.dp, verticalSpacing = 6.dp) {
            SdoMetadataText("EXEMPLO PRÁTICO", color = MaterialTheme.colorScheme.primary)
            topic.examples.forEach { example ->
                Text(
                    text = example,
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
                )
            }
        }
    }
}

@Composable
private fun GameRuleBlockSection(block: RuleBlock) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (block.heading.isNotBlank()) {
            SdoMetadataText(
                text = block.heading.uppercase(),
                color = MaterialTheme.colorScheme.secondary,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        block.paragraphs.forEach { paragraph ->
            Text(
                text = paragraph,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 22.sp),
            )
        }
        if (block.bullets.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                block.bullets.forEach { bullet ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "▸",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = bullet,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

private fun formatLibraryTime(timestamp: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(timestamp))

@PreviewLightDark
@Composable
private fun LibraryScreenPreview() {
    SdoTheme(preferences = SdoPreferences(theme = SdoThemeVariant.SYSTEM)) {
        LibraryScreen(
            campaigns = listOf(Campaign(id = "camp-1", name = "Crônicas de Neon-4")),
            characters = listOf(Character(id = "char-1", name = "Kaelen")),
            catalog = emptyList(),
            campaignLibrary = emptyList(),
            audit = emptyList(),
            onBack = {},
        )
    }
}
