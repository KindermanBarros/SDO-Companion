package com.kinderman.sdo.presentation.dashboard

import com.kinderman.sdo.presentation.character.DivineGoldAccent
import com.kinderman.sdo.presentation.character.DivinePinkAccent
import com.kinderman.sdo.ui.LocalSdoPreferences
import com.kinderman.sdo.ui.LocalSdoWindowClass
import com.kinderman.sdo.ui.SdoActionButton
import com.kinderman.sdo.ui.SdoActionStyle
import com.kinderman.sdo.ui.SdoResourceBar
import com.kinderman.sdo.ui.SdoTwoPaneLayout
import com.kinderman.sdo.ui.SdoVisualMode
import com.kinderman.sdo.ui.SdoWindowClass
import com.kinderman.sdo.ui.SdoCardTitle
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.border
import com.kinderman.sdo.ui.sdoClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.AlertDialog
import com.kinderman.sdo.ui.SdoCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import com.kinderman.sdo.ui.SdoIconButton
import androidx.compose.material3.MaterialTheme
import com.kinderman.sdo.ui.SdoOutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.kinderman.sdo.ui.SdoTextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.kinderman.sdo.domain.model.isConceptualDeity
import com.kinderman.sdo.domain.model.isVesselOperational
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.core.ui.R
import com.kinderman.sdo.domain.model.CampaignInvitePreview
import com.kinderman.sdo.domain.model.CampaignInvite
import com.kinderman.sdo.domain.model.CampaignDelivery
import com.kinderman.sdo.domain.model.CampaignDeliveryState
import com.kinderman.sdo.domain.model.CampaignMember
import com.kinderman.sdo.domain.model.CampaignRole
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterLock
import com.kinderman.sdo.domain.model.UserProfile
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.presentation.character.AddButton
import com.kinderman.sdo.presentation.character.CharacterActionButton
import com.kinderman.sdo.presentation.character.CharacterActionStyle
import com.kinderman.sdo.ui.Acid
import com.kinderman.sdo.ui.AcidCyan
import com.kinderman.sdo.ui.AdaptiveActionLabel
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.ui.CyberLoadingIndicator
import com.kinderman.sdo.ui.HudBackground
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.Ice
import com.kinderman.sdo.ui.LabelFunctional
import com.kinderman.sdo.ui.Muted
import com.kinderman.sdo.ui.Panel
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.SdoInsetCard
import com.kinderman.sdo.ui.SdoScreenMasthead
import com.kinderman.sdo.ui.SdoEmptyState
import com.kinderman.sdo.ui.Signal
import com.kinderman.sdo.ui.TechCutDark
import com.kinderman.sdo.ui.TechPanel
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.ui.Void
import com.kinderman.sdo.ui.SdoResponsiveGrid
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoShapeTokens

@Composable
fun DashboardScreen(
    characters: List<Character>,
    campaigns: List<Campaign>,
    memberships: List<CampaignMember>,
    campaignInvites: List<CampaignInvite>,
    campaignMembers: List<CampaignMember>,
    owners: List<UserProfile>,
    session: UserSession?,
    compactCards: Boolean,
    collapseCampaignCards: Boolean,
    showArchivedCampaigns: Boolean,
    invitePreview: CampaignInvitePreview?,
    snackbarHost: @Composable () -> Unit,
    onAdd: () -> Unit,
    onAddToCampaign: (Campaign, String) -> Unit,
    onLinkCharacter: (Character, Campaign) -> Unit,
    onUnlinkCharacter: (Character) -> Unit,
    onOpen: (String) -> Unit,
    onOwnerTransfer: (Character, UserProfile) -> Unit,
    onCreateCampaign: (String, String) -> Unit,
    onArchiveCampaign: (Campaign, Boolean) -> Unit,
    onDeleteCampaign: (Campaign) -> Unit,
    onLeaveCampaign: (Campaign) -> Unit,
    onPreviewInvite: (String) -> Unit,
    onAcceptInvite: (String, Character?, Boolean) -> Unit,
    onDismissInvitePreview: () -> Unit,
    onOpenSettings: () -> Unit,
    deliveries: List<CampaignDelivery>,
    onRespondDelivery: (CampaignDelivery, Boolean) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    cloudSyncing: Boolean = false,
    onOpenJournal: (Campaign) -> Unit = {},
) {
    val admin = session?.isAdmin == true
    val uid = session?.uid.orEmpty()
    val ownersById = remember(owners) { owners.associateBy(UserProfile::uid) }
    val rolesByCampaign = remember(memberships) { memberships.associateBy({ it.campaignId }, { it.role }) }
    var ownerTarget by remember { mutableStateOf<Character?>(null) }
    var createCampaign by remember { mutableStateOf(false) }
    var joinCampaign by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var campaignSearchQuery by rememberSaveable { mutableStateOf("") }
    var ownerFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var campaignFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var statusFilter by rememberSaveable { mutableStateOf(AdminCharacterStatus.ALL) }
    var showingAdminFilters by rememberSaveable { mutableStateOf(false) }
    var section by rememberSaveable { mutableStateOf(DashboardSection.CHARACTERS) }
    var assigningCampaign by remember { mutableStateOf<Campaign?>(null) }
    var linkingCampaign by remember { mutableStateOf<Campaign?>(null) }
    var deletingCampaign by remember { mutableStateOf<Campaign?>(null) }

    val dashboardData = remember(
        characters, campaigns, ownersById, searchQuery, campaignSearchQuery,
        ownerFilter, campaignFilter, statusFilter, showArchivedCampaigns, admin, uid,
    ) {
        computeDashboardViewData(
            characters = characters,
            campaigns = campaigns,
            ownersById = ownersById,
            searchQuery = searchQuery,
            campaignSearchQuery = campaignSearchQuery,
            ownerFilter = ownerFilter,
            campaignFilter = campaignFilter,
            statusFilter = statusFilter,
            showArchivedCampaigns = showArchivedCampaigns,
            admin = admin,
            uid = uid,
        )
    }

    HudBackground(modifier = modifier) {
        DashboardScaffoldContent(
            admin = admin,
            uid = uid,
            compactCards = compactCards,
            collapseCampaignCards = collapseCampaignCards,
            cloudSyncing = cloudSyncing,
            section = section,
            characters = characters,
            filteredCharacters = dashboardData.filteredCharacters,
            campaigns = campaigns,
            activeCampaigns = dashboardData.activeCampaigns,
            archivedCampaigns = dashboardData.archivedCampaigns,
            activeCampaignCount = dashboardData.activeCampaignCount,
            rolesByCampaign = rolesByCampaign,
            campaignInvites = campaignInvites,
            campaignMembers = campaignMembers,
            ownersById = ownersById,
            linkableCharacters = dashboardData.linkableCharacters,
            deliveries = deliveries,
            searchQuery = searchQuery,
            campaignSearchQuery = campaignSearchQuery,
            ownerFilter = ownerFilter,
            campaignFilter = campaignFilter,
            statusFilter = statusFilter,
            filtersActive = dashboardData.filtersActive,
            snackbarHost = snackbarHost,
            onSelectSection = { section = it },
            onAdd = onAdd,
            onOpenSettings = onOpenSettings,
            onLogout = onLogout,
            onRespondDelivery = onRespondDelivery,
            onCreateCampaign = { createCampaign = true },
            onJoinCampaign = { joinCampaign = true },
            onSearchChange = { searchQuery = it },
            onCampaignSearchChange = { campaignSearchQuery = it },
            onOpenAdminFilters = { showingAdminFilters = true },
            onOpen = onOpen,
            onOwnerClick = { ownerTarget = it },
            onUnlinkCharacter = onUnlinkCharacter,
            onLink = { linkingCampaign = it },
            onAddToCampaign = { campaign ->
                if (campaign.ownerId == uid || admin) assigningCampaign = campaign
                else onAddToCampaign(campaign, uid)
            },
            onArchiveCampaign = onArchiveCampaign,
            onDeleteCampaign = { deletingCampaign = it },
            onLeaveCampaign = onLeaveCampaign,
            onOpenJournal = onOpenJournal,
        )

        DashboardDialogs(
            uid = uid,
            admin = admin,
            characters = characters,
            campaignMembers = campaignMembers,
            owners = owners,
            linkableCharacters = dashboardData.linkableCharacters,
            invitePreview = invitePreview,
            deletingCampaign = deletingCampaign,
            ownerTarget = ownerTarget,
            createCampaign = createCampaign,
            joinCampaign = joinCampaign,
            assigningCampaign = assigningCampaign,
            linkingCampaign = linkingCampaign,
            onDismissDelete = { deletingCampaign = null },
            onConfirmDelete = { campaign -> deletingCampaign = null; onDeleteCampaign(campaign) },
            onDismissOwner = { ownerTarget = null },
            onSelectOwner = { character, owner -> ownerTarget = null; onOwnerTransfer(character, owner) },
            onDismissCreate = { createCampaign = false },
            onCreateCampaign = { name, desc -> createCampaign = false; onCreateCampaign(name, desc) },
            onDismissJoin = { joinCampaign = false },
            onPreviewInvite = { code -> joinCampaign = false; onPreviewInvite(code) },
            onDismissInvitePreview = onDismissInvitePreview,
            onAcceptInvite = onAcceptInvite,
            onDismissAssign = { assigningCampaign = null },
            onAssignCharacter = { campaign, targetOwner -> assigningCampaign = null; onAddToCampaign(campaign, targetOwner) },
            onDismissLink = { linkingCampaign = null },
            onLinkCharacter = { character, campaign -> linkingCampaign = null; onLinkCharacter(character, campaign) },
        )

        if (showingAdminFilters) {
            AdminFiltersModalFlow(
                characters = characters,
                campaigns = campaigns,
                ownersById = ownersById,
                initialOwnerFilter = ownerFilter,
                initialCampaignFilter = campaignFilter,
                initialStatusFilter = statusFilter,
                onDismiss = { showingAdminFilters = false },
                onApply = { nextOwner, nextCampaign, nextStatus, clearSearch ->
                    ownerFilter = nextOwner
                    campaignFilter = nextCampaign
                    statusFilter = nextStatus
                    if (clearSearch) searchQuery = ""
                    showingAdminFilters = false
                },
            )
        }
    }
}

private data class DashboardViewData(
    val activeCampaigns: List<Campaign>,
    val archivedCampaigns: List<Campaign>,
    val activeCampaignCount: Int,
    val filtersActive: Boolean,
    val filteredCharacters: List<Character>,
    val linkableCharacters: List<Character>,
)

private fun computeDashboardViewData(
    characters: List<Character>,
    campaigns: List<Campaign>,
    ownersById: Map<String, UserProfile>,
    searchQuery: String,
    campaignSearchQuery: String,
    ownerFilter: String?,
    campaignFilter: String?,
    statusFilter: AdminCharacterStatus,
    showArchivedCampaigns: Boolean,
    admin: Boolean,
    uid: String,
): DashboardViewData {
    val visibleCampaigns = filterVisibleCampaigns(campaigns, campaignSearchQuery)
    return DashboardViewData(
        activeCampaigns = visibleCampaigns.filterNot(Campaign::isArchived),
        archivedCampaigns = if (showArchivedCampaigns) visibleCampaigns.filter(Campaign::isArchived) else emptyList(),
        activeCampaignCount = campaigns.count { !it.isArchived },
        filtersActive = searchQuery.isNotBlank() || ownerFilter != null ||
            campaignFilter != null || statusFilter != AdminCharacterStatus.ALL,
        filteredCharacters = filterDashboardCharacters(
            characters, ownersById, campaigns, searchQuery, ownerFilter, campaignFilter, statusFilter, admin, uid,
        ),
        linkableCharacters = characters.filter { character ->
            admin || (character.ownerId == uid && normalizeCampaignId(character.campaignId).isBlank())
        },
    )
}

private fun filterVisibleCampaigns(campaigns: List<Campaign>, query: String): List<Campaign> {
    val needle = query.trim()
    if (needle.isEmpty()) return campaigns
    return campaigns.filter { campaign ->
        listOf(campaign.name, campaign.description, campaign.id).any { it.contains(needle, ignoreCase = true) }
    }
}

@Composable
private fun DashboardScaffoldContent(
    admin: Boolean,
    uid: String,
    compactCards: Boolean,
    collapseCampaignCards: Boolean,
    cloudSyncing: Boolean,
    section: DashboardSection,
    characters: List<Character>,
    filteredCharacters: List<Character>,
    campaigns: List<Campaign>,
    activeCampaigns: List<Campaign>,
    archivedCampaigns: List<Campaign>,
    activeCampaignCount: Int,
    rolesByCampaign: Map<String, CampaignRole>,
    campaignInvites: List<CampaignInvite>,
    campaignMembers: List<CampaignMember>,
    ownersById: Map<String, UserProfile>,
    linkableCharacters: List<Character>,
    deliveries: List<CampaignDelivery>,
    searchQuery: String,
    campaignSearchQuery: String,
    ownerFilter: String?,
    campaignFilter: String?,
    statusFilter: AdminCharacterStatus,
    filtersActive: Boolean,
    snackbarHost: @Composable () -> Unit,
    onSelectSection: (DashboardSection) -> Unit,
    onAdd: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onRespondDelivery: (CampaignDelivery, Boolean) -> Unit,
    onCreateCampaign: () -> Unit,
    onJoinCampaign: () -> Unit,
    onSearchChange: (String) -> Unit,
    onCampaignSearchChange: (String) -> Unit,
    onOpenAdminFilters: () -> Unit,
    onOpen: (String) -> Unit,
    onOwnerClick: (Character) -> Unit,
    onUnlinkCharacter: (Character) -> Unit,
    onLink: (Campaign) -> Unit,
    onAddToCampaign: (Campaign) -> Unit,
    onArchiveCampaign: (Campaign, Boolean) -> Unit,
    onDeleteCampaign: (Campaign) -> Unit,
    onLeaveCampaign: (Campaign) -> Unit,
    onOpenJournal: (Campaign) -> Unit,
) {
    val isExpanded = LocalSdoWindowClass.current == SdoWindowClass.EXPANDED
    var inspectedCharacterId by rememberSaveable { mutableStateOf<String?>(null) }
    val inspectedCharacter = remember(filteredCharacters, inspectedCharacterId) {
        filteredCharacters.firstOrNull { it.id == inspectedCharacterId } ?: filteredCharacters.firstOrNull()
    }
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = snackbarHost,
    ) { padding ->
        DashboardAdaptiveBody(
            isExpanded = isExpanded && section == DashboardSection.CHARACTERS && inspectedCharacter != null,
            inspectedCharacter = inspectedCharacter,
            campaigns = campaigns,
            onOpen = onOpen,
            onOpenJournal = onOpenJournal,
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            DashboardPrimaryList(
                admin = admin,
                uid = uid,
                compactCards = compactCards,
                collapseCampaignCards = collapseCampaignCards,
                cloudSyncing = cloudSyncing,
                section = section,
                characters = characters,
                filteredCharacters = filteredCharacters,
                campaigns = campaigns,
                activeCampaigns = activeCampaigns,
                archivedCampaigns = archivedCampaigns,
                activeCampaignCount = activeCampaignCount,
                rolesByCampaign = rolesByCampaign,
                campaignInvites = campaignInvites,
                campaignMembers = campaignMembers,
                ownersById = ownersById,
                linkableCharacters = linkableCharacters,
                deliveries = deliveries,
                searchQuery = searchQuery,
                campaignSearchQuery = campaignSearchQuery,
                ownerFilter = ownerFilter,
                campaignFilter = campaignFilter,
                statusFilter = statusFilter,
                filtersActive = filtersActive,
                onSelectSection = onSelectSection,
                onAdd = onAdd,
                onOpenSettings = onOpenSettings,
                onLogout = onLogout,
                onRespondDelivery = onRespondDelivery,
                onCreateCampaign = onCreateCampaign,
                onJoinCampaign = onJoinCampaign,
                onSearchChange = onSearchChange,
                onCampaignSearchChange = onCampaignSearchChange,
                onOpenAdminFilters = onOpenAdminFilters,
                onOpen = { id ->
                    inspectedCharacterId = id
                    onOpen(id)
                },
                onOwnerClick = onOwnerClick,
                onUnlinkCharacter = onUnlinkCharacter,
                onLink = onLink,
                onAddToCampaign = onAddToCampaign,
                onArchiveCampaign = onArchiveCampaign,
                onDeleteCampaign = onDeleteCampaign,
                onLeaveCampaign = onLeaveCampaign,
                onOpenJournal = onOpenJournal,
            )
        }
    }
}

@Composable
private fun DashboardAdaptiveBody(
    isExpanded: Boolean,
    inspectedCharacter: Character?,
    campaigns: List<Campaign>,
    onOpen: (String) -> Unit,
    onOpenJournal: (Campaign) -> Unit,
    modifier: Modifier = Modifier,
    listContent: @Composable () -> Unit,
) {
    if (isExpanded && inspectedCharacter != null) {
        SdoTwoPaneLayout(
            modifier = modifier,
            primaryWeight = 0.56f,
            primaryPane = listContent,
            secondaryPane = {
                DashboardTabletInspectorPane(
                    character = inspectedCharacter,
                    campaign = campaigns.firstOrNull { it.id == normalizeCampaignId(inspectedCharacter.campaignId) },
                    onOpenSheet = { onOpen(inspectedCharacter.id) },
                    onOpenJournal = onOpenJournal,
                )
            },
        )
    } else {
        Box(modifier) { listContent() }
    }
}

@Composable
private fun DashboardPrimaryList(
    admin: Boolean,
    uid: String,
    compactCards: Boolean,
    collapseCampaignCards: Boolean,
    cloudSyncing: Boolean,
    section: DashboardSection,
    characters: List<Character>,
    filteredCharacters: List<Character>,
    campaigns: List<Campaign>,
    activeCampaigns: List<Campaign>,
    archivedCampaigns: List<Campaign>,
    activeCampaignCount: Int,
    rolesByCampaign: Map<String, CampaignRole>,
    campaignInvites: List<CampaignInvite>,
    campaignMembers: List<CampaignMember>,
    ownersById: Map<String, UserProfile>,
    linkableCharacters: List<Character>,
    deliveries: List<CampaignDelivery>,
    searchQuery: String,
    campaignSearchQuery: String,
    ownerFilter: String?,
    campaignFilter: String?,
    statusFilter: AdminCharacterStatus,
    filtersActive: Boolean,
    onSelectSection: (DashboardSection) -> Unit,
    onAdd: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onRespondDelivery: (CampaignDelivery, Boolean) -> Unit,
    onCreateCampaign: () -> Unit,
    onJoinCampaign: () -> Unit,
    onSearchChange: (String) -> Unit,
    onCampaignSearchChange: (String) -> Unit,
    onOpenAdminFilters: () -> Unit,
    onOpen: (String) -> Unit,
    onOwnerClick: (Character) -> Unit,
    onUnlinkCharacter: (Character) -> Unit,
    onLink: (Campaign) -> Unit,
    onAddToCampaign: (Campaign) -> Unit,
    onArchiveCampaign: (Campaign, Boolean) -> Unit,
    onDeleteCampaign: (Campaign) -> Unit,
    onLeaveCampaign: (Campaign) -> Unit,
    onOpenJournal: (Campaign) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(if (compactCards) 9.dp else 14.dp),
    ) {
        item {
            DashboardHeaderSection(
                admin = admin,
                uid = uid,
                compactCards = compactCards,
                section = section,
                characters = characters,
                filteredCharacterCount = filteredCharacters.size,
                activeCampaignCount = activeCampaignCount,
                deliveries = deliveries,
                onSelectSection = onSelectSection,
                onAdd = onAdd,
                onOpenSettings = onOpenSettings,
                onLogout = onLogout,
                onRespondDelivery = onRespondDelivery,
                onCreateCampaign = onCreateCampaign,
                onJoinCampaign = onJoinCampaign,
            )
        }
        if (section == DashboardSection.CHARACTERS) {
            item("character-filters") {
                DashboardCharacterSearchBlock(
                    admin = admin,
                    searchQuery = searchQuery,
                    ownerFilter = ownerFilter,
                    campaignFilter = campaignFilter,
                    statusFilter = statusFilter,
                    ownersById = ownersById,
                    campaigns = campaigns,
                    onSearchChange = onSearchChange,
                    onOpenAdminFilters = onOpenAdminFilters,
                )
            }
        }
        if (cloudSyncing) item("sync-loading") { DashboardSyncLoadingPanel() }
        when (section) {
            DashboardSection.CHARACTERS -> dashboardCharacterItems(
                filteredCharacters = filteredCharacters,
                filtersActive = filtersActive,
                admin = admin,
                compactCards = compactCards,
                ownersById = ownersById,
                campaigns = campaigns,
                onOpen = onOpen,
                onOwnerClick = onOwnerClick,
            )
            DashboardSection.CAMPAIGNS -> dashboardCampaignItems(
                campaignSearchQuery = campaignSearchQuery,
                activeCampaigns = activeCampaigns,
                archivedCampaigns = archivedCampaigns,
                uid = uid,
                admin = admin,
                rolesByCampaign = rolesByCampaign,
                campaignInvites = campaignInvites,
                characters = characters,
                campaignMembers = campaignMembers,
                linkableCharacters = linkableCharacters,
                compactCards = compactCards,
                collapseCampaignCards = collapseCampaignCards,
                onSearchChange = onCampaignSearchChange,
                onOpen = onOpen,
                onUnlinkCharacter = onUnlinkCharacter,
                onLink = onLink,
                onAddToCampaign = onAddToCampaign,
                onArchiveCampaign = onArchiveCampaign,
                onDeleteCampaign = onDeleteCampaign,
                onLeaveCampaign = onLeaveCampaign,
                onOpenJournal = onOpenJournal,
            )
        }
    }
}

@Composable
private fun DashboardCharacterSearchBlock(
    admin: Boolean,
    searchQuery: String,
    ownerFilter: String?,
    campaignFilter: String?,
    statusFilter: AdminCharacterStatus,
    ownersById: Map<String, UserProfile>,
    campaigns: List<Campaign>,
    onSearchChange: (String) -> Unit,
    onOpenAdminFilters: () -> Unit,
) {
    if (admin) {
        AdminCharacterFilters(
            query = searchQuery,
            ownerLabel = ownerFilter?.let { ownersById[it]?.firstName ?: it.take(8) } ?: ALL_OWNERS_LABEL,
            campaignLabel = resolveCampaignFilterLabel(campaignFilter, campaigns),
            statusLabel = statusFilter.label,
            onQueryChange = onSearchChange,
            filtersSelected = ownerFilter != null || campaignFilter != null || statusFilter != AdminCharacterStatus.ALL,
            onOpenFilters = onOpenAdminFilters,
        )
    } else {
        CompactSearchField(
            label = "Buscar minhas fichas",
            query = searchQuery,
            placeholder = "Nome, raça ou ocupação",
            onQueryChange = onSearchChange,
        )
    }
}

private fun filterDashboardCharacters(
    characters: List<Character>,
    ownersById: Map<String, UserProfile>,
    campaigns: List<Campaign>,
    searchQuery: String,
    ownerFilter: String?,
    campaignFilter: String?,
    statusFilter: AdminCharacterStatus,
    admin: Boolean,
    uid: String,
): List<Character> {
    val needle = searchQuery.trim()
    val campaignsById = campaigns.associateBy(Campaign::id)
    return characters.filter { character ->
        val visible = admin || character.ownerId == uid
        val campaignId = normalizeCampaignId(character.campaignId)
        visible &&
            matchesCharacterQuery(character, ownersById[character.ownerId], campaignsById[campaignId], needle) &&
            matchesAdminCharacterFilters(character, campaignId, ownerFilter, campaignFilter, statusFilter, admin)
    }
}

private fun matchesCharacterQuery(
    character: Character,
    owner: UserProfile?,
    campaign: Campaign?,
    needle: String,
): Boolean {
    if (needle.isEmpty()) return true
    return listOf(
        character.name,
        character.race,
        character.occupation,
        character.ownerId,
        owner?.displayName.orEmpty(),
        owner?.email.orEmpty(),
        campaign?.name.orEmpty(),
    ).any { it.contains(needle, ignoreCase = true) }
}

private fun matchesAdminCharacterFilters(
    character: Character,
    campaignId: String,
    ownerFilter: String?,
    campaignFilter: String?,
    statusFilter: AdminCharacterStatus,
    admin: Boolean,
): Boolean {
    if (!admin) return true
    val ownerOk = ownerFilter == null || character.ownerId == ownerFilter
    val campaignOk = when (campaignFilter) {
        null -> true
        STANDALONE_FILTER -> campaignId.isBlank()
        else -> campaignId == campaignFilter
    }
    val statusOk = when (statusFilter) {
        AdminCharacterStatus.ALL -> true
        AdminCharacterStatus.SYNCED -> !character.dirty
        AdminCharacterStatus.PENDING -> character.dirty
        AdminCharacterStatus.LOCKED -> character.isLocked
    }
    return ownerOk && campaignOk && statusOk
}

private fun resolveCampaignFilterLabel(campaignFilter: String?, campaigns: List<Campaign>): String =
    when (campaignFilter) {
        null -> ALL_CAMPAIGNS_LABEL
        STANDALONE_FILTER -> NO_CAMPAIGN_LABEL
        else -> campaigns.firstOrNull { it.id == campaignFilter }?.name ?: "Campanha"
    }

@Composable
private fun DashboardHeaderSection(
    admin: Boolean,
    uid: String,
    compactCards: Boolean,
    section: DashboardSection,
    characters: List<Character>,
    filteredCharacterCount: Int,
    activeCampaignCount: Int,
    deliveries: List<CampaignDelivery>,
    onSelectSection: (DashboardSection) -> Unit,
    onAdd: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onRespondDelivery: (CampaignDelivery, Boolean) -> Unit,
    onCreateCampaign: () -> Unit,
    onJoinCampaign: () -> Unit,
) {
    val metadata = if (admin) {
        "$filteredCharacterCount/${characters.size} FICHAS // $activeCampaignCount CAMPANHAS ATIVAS"
    } else {
        val standaloneCount = characters.count { it.ownerId == uid && normalizeCampaignId(it.campaignId).isBlank() }
        "$activeCampaignCount CAMPANHAS ATIVAS // $standaloneCount FICHAS SEM CAMPANHA"
    }
    Column(verticalArrangement = Arrangement.spacedBy(if (compactCards) 8.dp else 12.dp)) {
        DashboardTopAccessBar(admin = admin, onOpenSettings = onOpenSettings, onLogout = onLogout)
        SdoScreenMasthead(
            eyebrow = "SDO // FIELD ARCHIVE",
            title = if (admin) "PAINEL ADMINISTRATIVO" else "MINHAS FICHAS",
            metadata = metadata,
        )
        DashboardSectionSwitcher(section = section, onSelectSection = onSelectSection)
        val pendingDeliveries = deliveries.filter { it.state == CampaignDeliveryState.PENDING }
        if (pendingDeliveries.isNotEmpty()) {
            PendingDeliveriesPanel(deliveries = pendingDeliveries, onRespondDelivery = onRespondDelivery)
        }
        if (section == DashboardSection.CHARACTERS) {
            SdoActionButton(
                label = "+ NOVA FICHA",
                onClick = onAdd,
                style = SdoActionStyle.PRIMARY,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dashboard_add_character")
                    .semantics { contentDescription = "Criar personagem sem campanha" },
            )
        }
        if (section == DashboardSection.CAMPAIGNS) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SdoOutlinedButton(onClick = onCreateCampaign, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    AdaptiveSingleLineText("+ CAMPANHA", style = MaterialTheme.typography.labelLarge, minimumSize = 9.sp)
                }
                SdoOutlinedButton(onClick = onJoinCampaign, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) {
                    AdaptiveSingleLineText("CÓDIGO", style = MaterialTheme.typography.labelLarge, minimumSize = 9.sp)
                }
            }
        }
    }
}

@Composable
private fun DashboardTopAccessBar(
    admin: Boolean,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        TelemetryTag(if (admin) "ADMIN_ACCESS" else "ACCOUNT_ACCESS")
        Row {
            SdoIconButton(onClick = onOpenSettings, modifier = Modifier.testTag("dashboard_quick_settings")) {
                Icon(
                    Icons.Default.Settings,
                    stringResource(R.string.dashboard_quick_settings),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            SdoIconButton(onLogout) { Icon(Icons.AutoMirrored.Filled.Logout, "Sair", tint = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun DashboardSectionSwitcher(
    section: DashboardSection,
    onSelectSection: (DashboardSection) -> Unit,
) {
    SdoResponsiveGrid(DashboardSection.entries.toList(), minItemWidth = 148.dp, maxColumns = 2) { target, itemModifier ->
        val selected = section == target
        SdoActionButton(
            label = target.label,
            onClick = { onSelectSection(target) },
            style = if (selected) SdoActionStyle.PRIMARY else SdoActionStyle.SECONDARY,
            modifier = itemModifier.testTag("dashboard_tab_${target.name.lowercase()}"),
        )
    }
}

@Composable
private fun PendingDeliveriesPanel(
    deliveries: List<CampaignDelivery>,
    onRespondDelivery: (CampaignDelivery, Boolean) -> Unit,
) {
    TechPanel(accent = MaterialTheme.colorScheme.error) {
        TelemetryTag("INBOX.${deliveries.size}", MaterialTheme.colorScheme.error)
        Text("Entregas da campanha", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
        deliveries.forEach { delivery ->
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SdoMetadataText("${delivery.snapshotKind.name} // ${delivery.snapshotName}", color = MaterialTheme.colorScheme.onSurface)
                Text(delivery.snapshotSummary, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SdoTextButton({ onRespondDelivery(delivery, true) }, modifier = Modifier.weight(1f)) { Text("ACEITAR") }
                    SdoTextButton({ onRespondDelivery(delivery, false) }, modifier = Modifier.weight(1f)) { Text("RECUSAR", color = MaterialTheme.colorScheme.error) }
                }
            }
        }
    }
}

@Composable
private fun DashboardSyncLoadingPanel() {
    TechPanel(accent = MaterialTheme.colorScheme.primary) {
        TelemetryTag("SINCRONIZAÇÃO")
        CyberLoadingIndicator("Sincronizando campanhas e personagens")
        Text("Atualizando alterações recebidas da nuvem", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.dashboardCharacterItems(
    filteredCharacters: List<Character>,
    filtersActive: Boolean,
    admin: Boolean,
    compactCards: Boolean,
    ownersById: Map<String, UserProfile>,
    campaigns: List<Campaign>,
    onOpen: (String) -> Unit,
    onOwnerClick: (Character) -> Unit,
) {
    if (filteredCharacters.isEmpty()) item("empty-characters") {
        SdoEmptyState(
            title = if (filtersActive) "Nenhuma ficha encontrada" else "Sem fichas",
            message = if (filtersActive) "Ajuste ou limpe os filtros de pesquisa." else "Crie uma ficha para iniciar o arquivo.",
        )
    }
    items(filteredCharacters, key = { "character:${it.id}" }) { character ->
        CharacterAccessCard(
            character = character,
            master = admin,
            compact = compactCards,
            owner = ownersById[character.ownerId],
            campaignName = campaigns.firstOrNull { it.id == normalizeCampaignId(character.campaignId) }?.name,
            onOpen = { onOpen(character.id) },
            onOwnerClick = { onOwnerClick(character) },
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.dashboardCampaignItems(
    campaignSearchQuery: String,
    activeCampaigns: List<Campaign>,
    archivedCampaigns: List<Campaign>,
    uid: String,
    admin: Boolean,
    rolesByCampaign: Map<String, CampaignRole>,
    campaignInvites: List<CampaignInvite>,
    characters: List<Character>,
    campaignMembers: List<CampaignMember>,
    linkableCharacters: List<Character>,
    compactCards: Boolean,
    collapseCampaignCards: Boolean,
    onSearchChange: (String) -> Unit,
    onOpen: (String) -> Unit,
    onUnlinkCharacter: (Character) -> Unit,
    onLink: (Campaign) -> Unit,
    onAddToCampaign: (Campaign) -> Unit,
    onArchiveCampaign: (Campaign, Boolean) -> Unit,
    onDeleteCampaign: (Campaign) -> Unit,
    onLeaveCampaign: (Campaign) -> Unit,
    onOpenJournal: (Campaign) -> Unit,
) {
    item("campaign-search") {
        CompactSearchField(
            label = "Buscar campanhas",
            query = campaignSearchQuery,
            placeholder = "Nome, descrição ou ID",
            onQueryChange = onSearchChange,
        )
    }
    if (activeCampaigns.isEmpty() && archivedCampaigns.isEmpty()) item("empty-campaigns") {
        SdoEmptyState(
            title = if (campaignSearchQuery.isBlank()) "Nenhuma campanha detectada" else "Nenhuma campanha encontrada",
            message = if (campaignSearchQuery.isBlank()) "Crie uma campanha ou entre usando um código de convite." else "Revise o termo pesquisado.",
        )
    }
    val context = DashboardCampaignPanelContext(
        uid = uid,
        admin = admin,
        rolesByCampaign = rolesByCampaign,
        campaignInvites = campaignInvites,
        characters = characters,
        campaignMembers = campaignMembers,
        linkableCharacters = linkableCharacters,
        compactCards = compactCards,
        collapseCampaignCards = collapseCampaignCards,
        onOpen = onOpen,
        onUnlinkCharacter = onUnlinkCharacter,
        onLink = onLink,
        onAddToCampaign = onAddToCampaign,
        onArchiveCampaign = onArchiveCampaign,
        onDeleteCampaign = onDeleteCampaign,
        onLeaveCampaign = onLeaveCampaign,
        onOpenJournal = onOpenJournal,
    )
    activeCampaigns.forEachIndexed { campaignIndex, campaign ->
        item("campaign-${campaign.id}") {
            DashboardCampaignPanelItem(campaign, false, (campaignIndex + 1).toString().padStart(2, '0'), context)
        }
    }
    if (archivedCampaigns.isNotEmpty()) item("archived-header") { SectionHeader("AR", "Campanhas arquivadas") }
    archivedCampaigns.forEach { campaign ->
        item("archived-${campaign.id}") {
            DashboardCampaignPanelItem(campaign, true, "AR", context)
        }
    }
}

private data class DashboardCampaignPanelContext(
    val uid: String,
    val admin: Boolean,
    val rolesByCampaign: Map<String, CampaignRole>,
    val campaignInvites: List<CampaignInvite>,
    val characters: List<Character>,
    val campaignMembers: List<CampaignMember>,
    val linkableCharacters: List<Character>,
    val compactCards: Boolean,
    val collapseCampaignCards: Boolean,
    val onOpen: (String) -> Unit,
    val onUnlinkCharacter: (Character) -> Unit,
    val onLink: (Campaign) -> Unit,
    val onAddToCampaign: (Campaign) -> Unit,
    val onArchiveCampaign: (Campaign, Boolean) -> Unit,
    val onDeleteCampaign: (Campaign) -> Unit,
    val onLeaveCampaign: (Campaign) -> Unit,
    val onOpenJournal: (Campaign) -> Unit,
)

@Composable
private fun DashboardCampaignPanelItem(
    campaign: Campaign,
    archived: Boolean,
    index: String,
    context: DashboardCampaignPanelContext,
) {
    val canAdd = !archived && (context.admin || campaign.ownerId == context.uid || context.rolesByCampaign[campaign.id] != null)
    val canLink = !archived && context.linkableCharacters.any { normalizeCampaignId(it.campaignId) != campaign.id }
    CampaignPanel(
        campaign = campaign,
        owner = campaign.ownerId == context.uid,
        administrator = context.admin,
        canAdd = canAdd,
        role = context.rolesByCampaign[campaign.id],
        archived = archived,
        inviteCode = context.campaignInvites.firstOrNull { it.campaignId == campaign.id }?.code.orEmpty(),
        characters = context.characters.filter { normalizeCampaignId(it.campaignId) == campaign.id },
        memberCount = context.campaignMembers.count { it.campaignId == campaign.id && it.isActive },
        viewerId = context.uid,
        canLink = canLink,
        compact = context.compactCards,
        initiallyExpanded = !context.collapseCampaignCards,
        onOpenCharacter = { context.onOpen(it.id) },
        onUnlinkCharacter = context.onUnlinkCharacter,
        onLink = { if (!archived) context.onLink(campaign) },
        onAdd = { if (!archived) context.onAddToCampaign(campaign) },
        onArchive = { context.onArchiveCampaign(campaign, !archived) },
        onDelete = { context.onDeleteCampaign(campaign) },
        onLeave = { if (!archived) context.onLeaveCampaign(campaign) },
        onOpenJournal = { context.onOpenJournal(campaign) },
        index = index,
    )
}

@Composable
private fun DashboardDialogs(
    uid: String,
    admin: Boolean,
    characters: List<Character>,
    campaignMembers: List<CampaignMember>,
    owners: List<UserProfile>,
    linkableCharacters: List<Character>,
    invitePreview: CampaignInvitePreview?,
    deletingCampaign: Campaign?,
    ownerTarget: Character?,
    createCampaign: Boolean,
    joinCampaign: Boolean,
    assigningCampaign: Campaign?,
    linkingCampaign: Campaign?,
    onDismissDelete: () -> Unit,
    onConfirmDelete: (Campaign) -> Unit,
    onDismissOwner: () -> Unit,
    onSelectOwner: (Character, UserProfile) -> Unit,
    onDismissCreate: () -> Unit,
    onCreateCampaign: (String, String) -> Unit,
    onDismissJoin: () -> Unit,
    onPreviewInvite: (String) -> Unit,
    onDismissInvitePreview: () -> Unit,
    onAcceptInvite: (String, Character?, Boolean) -> Unit,
    onDismissAssign: () -> Unit,
    onAssignCharacter: (Campaign, String) -> Unit,
    onDismissLink: () -> Unit,
    onLinkCharacter: (Character, Campaign) -> Unit,
) {
    deletingCampaign?.let { campaign ->
        AlertDialog(
            onDismissRequest = onDismissDelete,
            title = { Text("Excluir campanha?") },
            text = { Text("Excluir “${campaign.name}”? Esta ação não pode ser desfeita. As fichas serão preservadas, sem campanha. É necessário estar online.") },
            confirmButton = {
                SdoTextButton(onClick = { onConfirmDelete(campaign) }) { Text("Excluir", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { SdoTextButton(onClick = onDismissDelete) { Text("Cancelar") } },
        )
    }
    ownerTarget?.let { character ->
        OwnerPickerDialog(
            character = character,
            owners = owners,
            onDismiss = onDismissOwner,
            onSelect = { owner -> onSelectOwner(character, owner) },
        )
    }
    if (createCampaign) {
        CreateCampaignDialog(onDismiss = onDismissCreate, onCreate = onCreateCampaign)
    }
    if (joinCampaign) {
        JoinCampaignDialog(onDismiss = onDismissJoin, onPreview = onPreviewInvite)
    }
    invitePreview?.let { preview ->
        InvitePreviewDialog(
            preview = preview,
            characters = characters.filter { it.ownerId == uid && normalizeCampaignId(it.campaignId).isBlank() },
            onDismiss = onDismissInvitePreview,
            onAccept = onAcceptInvite,
        )
    }
    assigningCampaign?.let { campaign ->
        val activePlayers = campaignMembers.filter {
            it.campaignId == campaign.id && it.isActive && it.userId != campaign.ownerId
        }
        AssignCharacterDialog(
            campaign = campaign,
            ownerId = campaign.ownerId,
            players = activePlayers,
            onDismiss = onDismissAssign,
            onSelect = { ownerId -> onAssignCharacter(campaign, ownerId) },
        )
    }
    linkingCampaign?.let { campaign ->
        LinkCharacterDialog(
            campaign = campaign,
            characters = linkableCharacters.filter { normalizeCampaignId(it.campaignId) != campaign.id },
            administrator = admin,
            onDismiss = onDismissLink,
            onSelect = { character -> onLinkCharacter(character, campaign) },
        )
    }
}

@Composable
private fun AdminFiltersModalFlow(
    characters: List<Character>,
    campaigns: List<Campaign>,
    ownersById: Map<String, UserProfile>,
    initialOwnerFilter: String?,
    initialCampaignFilter: String?,
    initialStatusFilter: AdminCharacterStatus,
    onDismiss: () -> Unit,
    onApply: (String?, String?, AdminCharacterStatus, Boolean) -> Unit,
) {
    var pendingOwnerFilter by rememberSaveable { mutableStateOf(initialOwnerFilter) }
    var pendingCampaignFilter by rememberSaveable { mutableStateOf(initialCampaignFilter) }
    var pendingStatusFilter by rememberSaveable { mutableStateOf(initialStatusFilter) }
    var clearPendingSearch by rememberSaveable { mutableStateOf(false) }
    var choosingOwner by rememberSaveable { mutableStateOf(false) }
    var choosingCampaign by rememberSaveable { mutableStateOf(false) }
    var choosingStatus by rememberSaveable { mutableStateOf(false) }

    val pendingOwnerLabel = pendingOwnerFilter?.let { ownersById[it]?.firstName ?: it.take(8) } ?: ALL_OWNERS_LABEL
    AdminFilterDialog(
        ownerLabel = pendingOwnerLabel,
        campaignLabel = resolveCampaignFilterLabel(pendingCampaignFilter, campaigns),
        statusLabel = pendingStatusFilter.label,
        onChooseOwner = { choosingOwner = true },
        onChooseCampaign = { choosingCampaign = true },
        onChooseStatus = { choosingStatus = true },
        onClear = {
            pendingOwnerFilter = null
            pendingCampaignFilter = null
            pendingStatusFilter = AdminCharacterStatus.ALL
            clearPendingSearch = true
        },
        onDismiss = onDismiss,
        onApply = { onApply(pendingOwnerFilter, pendingCampaignFilter, pendingStatusFilter, clearPendingSearch) },
    )
    if (choosingOwner) {
        val ownerOptions = characters.map(Character::ownerId).distinct().map { ownerId ->
            ownerId to (ownersById[ownerId]?.let { "${it.firstName} // ${it.email}" } ?: "UID.${ownerId.take(8)}")
        }.sortedBy { it.second }
        FilterSelectionDialog(
            title = "FILTRAR POR OWNER",
            options = listOf(null to ALL_OWNERS_LABEL) + ownerOptions,
            selectedValue = pendingOwnerFilter,
            onDismiss = { choosingOwner = false },
            onSelect = { pendingOwnerFilter = it; choosingOwner = false },
        )
    }
    if (choosingCampaign) {
        FilterSelectionDialog(
            title = "FILTRAR POR CAMPANHA",
            options = listOf(
                null to ALL_CAMPAIGNS_LABEL,
                STANDALONE_FILTER to NO_CAMPAIGN_LABEL,
            ) + campaigns.sortedBy(Campaign::name).map { it.id to it.name },
            selectedValue = pendingCampaignFilter,
            onDismiss = { choosingCampaign = false },
            onSelect = { pendingCampaignFilter = it; choosingCampaign = false },
        )
    }
    if (choosingStatus) {
        FilterSelectionDialog(
            title = "FILTRAR POR STATUS",
            options = AdminCharacterStatus.entries.map { it.name to it.label },
            selectedValue = pendingStatusFilter.name,
            onDismiss = { choosingStatus = false },
            onSelect = { value ->
                pendingStatusFilter = AdminCharacterStatus.entries.firstOrNull { it.name == value } ?: AdminCharacterStatus.ALL
                choosingStatus = false
            },
        )
    }
}

private const val STANDALONE_FILTER = "__standalone__"
private const val ALL_OWNERS_LABEL = "Todos os owners"
private const val ALL_CAMPAIGNS_LABEL = "Todas as campanhas"
private const val NO_CAMPAIGN_LABEL = "Sem campanha"

private enum class DashboardSection(val label: String) {
    CHARACTERS("FICHAS"),
    CAMPAIGNS("CAMPANHAS"),
}

private enum class AdminCharacterStatus(val label: String) {
    ALL("Todos os status"),
    SYNCED("Sincronizadas"),
    PENDING("Pendentes"),
    LOCKED("Bloqueadas"),
}

@Composable
private fun AdminCharacterFilters(
    query: String,
    ownerLabel: String,
    campaignLabel: String,
    statusLabel: String,
    onQueryChange: (String) -> Unit,
    filtersSelected: Boolean,
    onOpenFilters: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            HudTextField(
                label = stringResource(R.string.dashboard_search_label),
                value = query,
                modifier = Modifier.weight(1f).testTag("dashboard_search"),
                placeholder = stringResource(R.string.dashboard_search_hint),
                onValue = onQueryChange,
            )
            SdoOutlinedButton(
                onClick = onOpenFilters,
                modifier = Modifier.heightIn(min = 48.dp).testTag("dashboard_filter_trigger"),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Icon(Icons.Default.FilterList, null, modifier = Modifier.size(18.dp), tint = if (filtersSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.dashboard_filters_label))
            }
        }
        if (filtersSelected) {
            SdoMetadataText("$ownerLabel // $campaignLabel // $statusLabel", style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun AdminFilterDialog(
    ownerLabel: String,
    campaignLabel: String,
    statusLabel: String,
    onChooseOwner: () -> Unit,
    onChooseCampaign: () -> Unit,
    onChooseStatus: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = SdoShapeTokens.panel,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.dashboard_filters_title), modifier = Modifier.weight(1f))
                SdoIconButton(onClick = onDismiss, modifier = Modifier.testTag("dashboard_filters_cancel")) {
                    Icon(Icons.Default.Close, stringResource(R.string.dashboard_filters_close))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterDialogTrigger(stringResource(R.string.dashboard_filters_owner), ownerLabel, "dashboard_filter_owner", onChooseOwner)
                FilterDialogTrigger(stringResource(R.string.dashboard_filters_campaign), campaignLabel, "dashboard_filter_campaign", onChooseCampaign)
                FilterDialogTrigger(stringResource(R.string.dashboard_filters_status), statusLabel, "dashboard_filter_status", onChooseStatus)
            }
        },
        confirmButton = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SdoOutlinedButton(onClick = onClear, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("dashboard_filters_clear"), contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(stringResource(R.string.dashboard_filters_clear))
                }
                SdoOutlinedButton(onClick = onApply, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("dashboard_filters_apply"), contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(stringResource(R.string.dashboard_filters_apply))
                }
            }
        },
    )
}

@Composable
private fun FilterDialogTrigger(label: String, value: String, tag: String, onClick: () -> Unit) {
    SdoOutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(tag),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(value, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun CompactSearchField(
    label: String,
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
) {
    SdoInsetCard(contentPadding = 8.dp, verticalSpacing = 0.dp) {
        HudTextField(label = label, value = query, placeholder = placeholder, onValue = onQueryChange)
    }
}

@Composable
private fun FilterSelectionDialog(
    title: String,
    options: List<Pair<String?, String>>,
    selectedValue: String?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = SdoShapeTokens.panel,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title) },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                items(options, key = { "${it.first.orEmpty()}:${it.second}" }) { (value, label) ->
                    SdoTextButton(onClick = { onSelect(value) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("dashboard_filter_option_${value ?: "ALL"}")) {
                        androidx.compose.material3.RadioButton(selected = value == selectedValue, onClick = null)
                        Text(label)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun AssignCharacterDialog(
    campaign: Campaign,
    ownerId: String,
    players: List<CampaignMember>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ATRIBUIR NOVA FICHA") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                item {
                    SdoTextButton(onClick = { onSelect(ownerId) }, modifier = Modifier.fillMaxWidth()) {
                        Text("PARA MIM // MESTRE")
                    }
                }
                items(players, key = CampaignMember::userId) { player ->
                    SdoTextButton(onClick = { onSelect(player.userId) }, modifier = Modifier.fillMaxWidth()) {
                        Text("JOGADOR // ${player.userId.take(12).uppercase()}")
                    }
                }
                if (players.isEmpty()) item {
                    Text("Nenhum jogador convidado está ativo em ${campaign.name}.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {},
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun LinkCharacterDialog(
    campaign: Campaign,
    characters: List<Character>,
    administrator: Boolean,
    onDismiss: () -> Unit,
    onSelect: (Character) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("VINCULAR FICHA") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                item {
                    Text(
                        if (administrator) "Como administrador, escolha qualquer ficha para vincular ou transferir para ${campaign.name}. A propriedade continuará inalterada."
                        else "Escolha uma ficha sua sem campanha para vincular a ${campaign.name}. A propriedade continuará sendo sua.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(characters, key = Character::id) { character ->
                    SdoTextButton(onClick = { onSelect(character) }, modifier = Modifier.fillMaxWidth()) {
                        Text("${character.name.uppercase()} // ${character.race.uppercase()}")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampaignPanel(
    campaign: Campaign,
    owner: Boolean,
    administrator: Boolean,
    canAdd: Boolean,
    role: CampaignRole?,
    archived: Boolean,
    inviteCode: String,
    characters: List<Character>,
    memberCount: Int,
    viewerId: String,
    canLink: Boolean,
    compact: Boolean,
    initiallyExpanded: Boolean,
    onOpenCharacter: (Character) -> Unit,
    onUnlinkCharacter: (Character) -> Unit,
    onLink: () -> Unit,
    onAdd: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onLeave: () -> Unit,
    onOpenJournal: () -> Unit,
    index: String,
) {
    var expanded by rememberSaveable(campaign.id) { mutableStateOf(initiallyExpanded) }
    val accent = if (archived) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.secondary
    val cardShape = CutCornerShape(topEnd = 22.dp, bottomStart = 14.dp)
    SdoCard(
        modifier = Modifier.fillMaxWidth(),
        shape = cardShape,
        border = BorderStroke(1.dp, accent),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = .96f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            Modifier.padding(if (compact) 11.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        ) {
            CampaignPanelHeader(
                campaign = campaign,
                index = index,
                accent = accent,
                archived = archived,
                administrator = administrator,
                owner = owner,
                role = role,
                compact = compact,
                expanded = expanded,
                onToggle = { expanded = !expanded },
            )

            CampaignInviteCodeBanner(inviteCode = inviteCode, accent = accent, compact = compact)

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = tween(150), expandFrom = Alignment.Top) +
                    fadeIn(animationSpec = tween(90)),
                exit = shrinkVertically(animationSpec = tween(130), shrinkTowards = Alignment.Top) +
                    fadeOut(animationSpec = tween(80)),
            ) {
                CampaignPanelDetails(
                    campaign = campaign,
                    index = index,
                    accent = accent,
                    owner = owner,
                    administrator = administrator,
                    canAdd = canAdd,
                    archived = archived,
                    characters = characters,
                    memberCount = memberCount,
                    viewerId = viewerId,
                    canLink = canLink,
                    compact = compact,
                    onOpenCharacter = onOpenCharacter,
                    onUnlinkCharacter = onUnlinkCharacter,
                    onLink = onLink,
                    onAdd = onAdd,
                    onArchive = onArchive,
                    onDelete = onDelete,
                    onLeave = onLeave,
                    onOpenJournal = onOpenJournal,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampaignPanelHeader(
    campaign: Campaign,
    index: String,
    accent: Color,
    archived: Boolean,
    administrator: Boolean,
    owner: Boolean,
    role: CampaignRole?,
    compact: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val roleLabel = when {
        administrator -> "ADMIN"
        owner -> "MESTRE"
        else -> role?.name ?: "PLAYER"
    }
    val spacing = if (compact) 8.dp else 12.dp
    val titleStyle = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).sdoClickable(onClick = onToggle),
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 7.dp)) {
            CampaignHeaderTags(index = index, accent = accent, archived = archived, roleLabel = roleLabel)
            Text(
                campaign.name.ifBlank { "CAMPANHA SEM NOME" }.uppercase(),
                color = MaterialTheme.colorScheme.onSurface,
                style = titleStyle,
            )
        }
        CampaignExpandIconBox(expanded = expanded, accent = accent)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CampaignHeaderTags(index: String, accent: Color, archived: Boolean, roleLabel: String) {
    val statusColor = if (archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TelemetryTag("CMP.$index", accent)
        TelemetryTag(if (archived) "ARCHIVED" else "ACTIVE", statusColor)
        TelemetryTag(roleLabel)
    }
}

@Composable
private fun CampaignExpandIconBox(expanded: Boolean, accent: Color) {
    val icon = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown
    val description = if (expanded) "Recolher campanha" else "Expandir campanha"
    Box(
        Modifier.size(48.dp).border(1.dp, accent, CutCornerShape(topEnd = 12.dp, bottomStart = 8.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, description, tint = accent)
    }
}

@Composable
private fun CampaignInviteCodeBanner(inviteCode: String, accent: Color, compact: Boolean) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, CutCornerShape(topEnd = 12.dp, bottomStart = 8.dp))
            .border(1.dp, accent.copy(alpha = .72f), CutCornerShape(topEnd = 12.dp, bottomStart = 8.dp))
            .padding(horizontal = 12.dp, vertical = if (compact) 7.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Text("CÓDIGO DE ACESSO // CONVITE", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        androidx.compose.foundation.text.selection.SelectionContainer {
            Text(
                inviteCode.ifBlank { "SINCRONIZANDO" },
                color = accent,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
            )
        }
    }
}

@Composable
private fun CampaignPanelDetails(
    campaign: Campaign,
    index: String,
    accent: Color,
    owner: Boolean,
    administrator: Boolean,
    canAdd: Boolean,
    archived: Boolean,
    characters: List<Character>,
    memberCount: Int,
    viewerId: String,
    canLink: Boolean,
    compact: Boolean,
    onOpenCharacter: (Character) -> Unit,
    onUnlinkCharacter: (Character) -> Unit,
    onLink: () -> Unit,
    onAdd: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onLeave: () -> Unit,
    onOpenJournal: () -> Unit,
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)) {
        if (campaign.description.isNotBlank()) {
            Text(campaign.description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CampaignMetric("FICHAS", characters.size.toString(), Modifier.weight(1f), accent, compact)
            CampaignMetric("PARTICIPANTES", memberCount.toString(), Modifier.weight(1f), accent, compact)
        }
        Text("ARQUIVO DE PERSONAGENS", color = accent, style = MaterialTheme.typography.labelLarge)
        if (characters.isEmpty()) {
            Text("Nenhum personagem vinculado.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            characters.sortedBy { it.name }.forEach { character ->
                val canOpen = administrator || owner || character.ownerId == viewerId
                CampaignCharacterRow(
                    character = character,
                    canOpen = canOpen,
                    canUnlink = canOpen,
                    administrator = administrator,
                    campaignOwner = owner,
                    viewerId = viewerId,
                    compact = compact,
                    onOpen = { onOpenCharacter(character) },
                    onUnlink = { onUnlinkCharacter(character) },
                )
            }
        }
        SdoOutlinedButton(
            onClick = onOpenJournal,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("campaign_open_journal_${campaign.id}"),
        ) {
            Text(stringResource(com.kinderman.sdo.core.ui.R.string.journal_open_action))
        }
        if (!archived && canAdd) {
            CampaignAddCharacterActions(accent = accent, canLink = canLink, onAdd = onAdd, onLink = onLink)
        }
        CampaignLifecycleActions(
            owner = owner,
            administrator = administrator,
            archived = archived,
            onArchive = onArchive,
            onLeave = onLeave,
            onDelete = onDelete,
        )
        Text("ID ${campaign.id.take(12).uppercase()} // REG.$index", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun CampaignAddCharacterActions(
    accent: Color,
    canLink: Boolean,
    onAdd: () -> Unit,
    onLink: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("AÇÕES DA CAMPANHA", color = accent, style = MaterialTheme.typography.labelSmall)
        AddButton("Nova ficha", true, onClick = onAdd)
        CharacterActionButton(
            label = "Vincular ficha existente",
            enabled = canLink,
            style = CharacterActionStyle.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
            onClick = onLink,
        )
        if (!canLink) {
            Text(
                "Para vincular, tenha uma ficha desta conta que ainda esteja sem campanha.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun CampaignLifecycleActions(
    owner: Boolean,
    administrator: Boolean,
    archived: Boolean,
    onArchive: () -> Unit,
    onLeave: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (owner || administrator) {
                SdoTextButton(onClick = onArchive, modifier = Modifier.weight(1f)) { Text(if (archived) "RESTAURAR" else "ARQUIVAR") }
            } else if (!archived) {
                SdoTextButton(onClick = onLeave, modifier = Modifier.weight(1f)) { Text("SAIR", color = MaterialTheme.colorScheme.error) }
            }
        }
        if (owner || administrator) {
            SdoTextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                Text("APAGAR DEFINITIVAMENTE", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun CampaignMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.secondary,
    compact: Boolean = false,
) {
    Column(
        modifier
            .background(MaterialTheme.colorScheme.surfaceVariant, CutCornerShape(topEnd = 12.dp, bottomStart = 8.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CutCornerShape(topEnd = 12.dp, bottomStart = 8.dp))
            .padding(if (compact) 7.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        Text(value, color = accent, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun CampaignCharacterRow(
    character: Character,
    canOpen: Boolean,
    canUnlink: Boolean,
    administrator: Boolean,
    campaignOwner: Boolean,
    viewerId: String,
    compact: Boolean,
    onOpen: () -> Unit,
    onUnlink: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CutCornerShape(topEnd = 10.dp, bottomStart = 8.dp))
            .sdoClickable(enabled = canOpen, onClick = onOpen)
            .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 9.dp)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        com.kinderman.sdo.ui.SdoCharacterAvatar(
            photoUri = character.photoUri,
            name = character.name,
            size = if (compact) 36.dp else 42.dp,
        )
        Column(Modifier.weight(1f)) {
            Text(character.name.ifBlank { "PERSONAGEM SEM NOME" }.uppercase(), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleSmall)
            Text(
                listOf(character.race, "LV.${character.level}").filter(String::isNotBlank).joinToString(" // "),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        TelemetryTag(
            when {
                character.ownerId == viewerId -> "MINHA FICHA"
                administrator -> "ADMIN"
                campaignOwner -> "ACESSO MESTRE"
                else -> "VISUALIZAÇÃO"
            },
            if (canOpen) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline,
        )
        if (canUnlink) SdoIconButton(onClick = onUnlink) {
            Icon(Icons.Default.LinkOff, "Desvincular ${character.name} da campanha", tint = MaterialTheme.colorScheme.error)
        }
        if (canOpen) Icon(Icons.Default.ChevronRight, "Abrir ficha", tint = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun CreateCampaignDialog(onDismiss: () -> Unit, onCreate: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("NOVA CAMPANHA") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HudTextField("Nome", name) { name = it }
                HudTextField("Descrição", description, multiline = true) { description = it }
            }
        },
        confirmButton = {
            SdoTextButton(enabled = name.isNotBlank(), onClick = { onCreate(name, description) }) { Text("CRIAR") }
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun JoinCampaignDialog(onDismiss: () -> Unit, onPreview: (String) -> Unit) {
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ENTRAR POR CÓDIGO") },
        text = {
            HudTextField("Código do convite", code, placeholder = "XXXXXXXX") {
                code = it.uppercase().filter(Char::isLetterOrDigit).take(8)
            }
        },
        confirmButton = {
            SdoTextButton(enabled = code.length == 8, onClick = { onPreview(code) }) { Text("VER CAMPANHA") }
        },
        dismissButton = { SdoTextButton(onClick = onDismiss) { Text("CANCELAR") } },
    )
}

@Composable
private fun InvitePreviewDialog(
    preview: CampaignInvitePreview,
    characters: List<Character>,
    onDismiss: () -> Unit,
    onAccept: (String, Character?, Boolean) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(preview.campaign.name.uppercase()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (preview.campaign.description.isNotBlank()) Text(preview.campaign.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("CONVITE // ${preview.invite.code}", color = MaterialTheme.colorScheme.primary)
                if (preview.alreadyMember) {
                    Text("Você já participa desta campanha.", color = MaterialTheme.colorScheme.secondary)
                } else {
                    Text("Escolha uma ficha sem campanha ou crie uma nova.", color = MaterialTheme.colorScheme.onSurface)
                    characters.forEach { character ->
                        SdoTextButton(
                            onClick = { onAccept(preview.invite.code, character, false) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("USAR // ${character.name.uppercase()}") }
                    }
                    SdoTextButton(
                        onClick = { onAccept(preview.invite.code, null, true) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("+ CRIAR NOVA FICHA") }
                    SdoTextButton(
                        onClick = { onAccept(preview.invite.code, null, false) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("ENTRAR SEM VINCULAR FICHA") }
                }
            }
        },
        confirmButton = {
            if (preview.alreadyMember) SdoTextButton(onClick = onDismiss) { Text("FECHAR") }
        },
        dismissButton = {
            if (!preview.alreadyMember) SdoTextButton(onClick = onDismiss) { Text("CANCELAR") }
        },
    )
}

private data class CharacterCardVisuals(
    val isDeity: Boolean,
    val pendingAscension: com.kinderman.sdo.domain.model.DivineTier?,
    val deityGold: Color,
    val deityMagenta: Color,
    val cardAccent: Color,
    val borderWidth: androidx.compose.ui.unit.Dp,
    val borderAlpha: Float,
    val containerColor: Color,
)

@Composable
private fun rememberCharacterCardVisuals(character: Character): CharacterCardVisuals {
    val isDeity = character.isConceptualDeity()
    val pendingAscension = character.divineAscension.pendingPromotionTier
    val hasDivineStyle = isDeity || pendingAscension != null
    val deityMagenta = DivinePinkAccent
    val deityGold = DivineGoldAccent
    val deityContainer = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) Color(0xFF280A20) else Color(0xFFFCE8F3)
    val cardAccent = resolveCharacterCardAccent(character, isDeity, pendingAscension, deityGold)
    return CharacterCardVisuals(
        isDeity = isDeity,
        pendingAscension = pendingAscension,
        deityGold = deityGold,
        deityMagenta = deityMagenta,
        cardAccent = cardAccent,
        borderWidth = if (hasDivineStyle) 1.5.dp else 1.dp,
        borderAlpha = if (hasDivineStyle) 0.92f else 0.72f,
        containerColor = if (hasDivineStyle) deityContainer else MaterialTheme.colorScheme.surface.copy(alpha = .96f),
    )
}

@Composable
private fun CharacterAccessCard(
    character: Character,
    master: Boolean,
    compact: Boolean,
    owner: UserProfile?,
    campaignName: String?,
    onOpen: () -> Unit,
    onOwnerClick: () -> Unit,
) {
    val visuals = rememberCharacterCardVisuals(character)
    val cybergrunge = LocalSdoPreferences.current.visualMode == SdoVisualMode.CYBERGRUNGE
    val padding = if (compact) 10.dp else 14.dp
    val spacing = if (compact) 5.dp else 7.dp
    // CyberGrungePanel already applies outer padding and chrome, so only pad in Standard mode.
    val contentModifier = if (cybergrunge) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().padding(padding)
    SdoCard(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = CutCornerShape(topEnd = 24.dp, bottomStart = 12.dp),
        border = BorderStroke(visuals.borderWidth, visuals.cardAccent.copy(alpha = visuals.borderAlpha)),
        accent = visuals.cardAccent,
        colors = CardDefaults.cardColors(containerColor = visuals.containerColor, contentColor = MaterialTheme.colorScheme.onSurface),
    ) {
        Column(contentModifier, verticalArrangement = Arrangement.spacedBy(spacing)) {
            CharacterAccessCardTopTags(character, visuals.isDeity, visuals.pendingAscension, visuals.deityGold, visuals.deityMagenta, visuals.cardAccent)
            CharacterAccessCardBody(character, visuals.isDeity, master, compact, owner, campaignName, visuals.deityGold, visuals.cardAccent, onOwnerClick)
            if (!compact) {
                CharacterAccessCardVitalsStrip(
                    character = character,
                    isDeity = visuals.isDeity,
                    deityGold = visuals.deityGold,
                    deityMagenta = visuals.deityMagenta,
                )
            }
        }
    }
}

private data class CharacterVitalsStripData(
    val current: Int,
    val maximum: Int,
    val primaryLabel: String,
    val secondaryLabel: String,
    val isLow: Boolean,
)

private fun buildCharacterVitalsStripData(character: Character, isDeity: Boolean): CharacterVitalsStripData =
    if (isDeity) {
        val current = character.destiny.current
        val maximum = character.destinyMaximum
        CharacterVitalsStripData(
            current = current,
            maximum = maximum,
            primaryLabel = "PD $current/$maximum",
            secondaryLabel = if (character.isVesselOperational()) "RECEPTÁCULO ATIVO" else "RECEPTÁCULO OFF",
            isLow = false,
        )
    } else {
        val current = character.life.current
        val maximum = character.lifeMaximum
        CharacterVitalsStripData(
            current = current,
            maximum = maximum,
            primaryLabel = "VIDA $current/$maximum",
            secondaryLabel = "SAN ${character.sanity.current}/${character.sanityMaximum} · EN ${character.energy.current}/${character.energyMaximum}",
            isLow = maximum > 0 && current * 10 <= maximum * 3,
        )
    }

@Composable
private fun CharacterAccessCardVitalsStrip(
    character: Character,
    isDeity: Boolean,
    deityGold: Color,
    deityMagenta: Color,
) {
    val data = remember(character, isDeity) { buildCharacterVitalsStripData(character, isDeity) }
    val barAccent = when {
        isDeity -> deityGold
        data.isLow -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }
    val secondaryColor = if (isDeity) deityMagenta else MaterialTheme.colorScheme.onSurfaceVariant
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(data.primaryLabel, color = barAccent, style = MaterialTheme.typography.labelSmall)
            Text(data.secondaryLabel, color = secondaryColor, style = MaterialTheme.typography.labelSmall)
        }
        SdoResourceBar(current = data.current, maximum = data.maximum, accent = barAccent, height = 6.dp)
    }
}

@Composable
private fun resolveCharacterCardAccent(
    character: Character,
    isDeity: Boolean,
    pendingAscension: com.kinderman.sdo.domain.model.DivineTier?,
    deityGold: Color,
): Color = when {
    character.isLocked -> MaterialTheme.colorScheme.error
    isDeity || pendingAscension != null -> deityGold
    character.dirty -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.secondary
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CharacterAccessCardTopTags(
    character: Character,
    isDeity: Boolean,
    pendingAscension: com.kinderman.sdo.domain.model.DivineTier?,
    deityGold: Color,
    deityMagenta: Color,
    cardAccent: Color,
) {
    val hasDivineStyle = isDeity || pendingAscension != null
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        when {
            isDeity -> TelemetryTag(
                "${character.divineAscension.tier.label.uppercase()} · ${character.destiny.current}/${character.destinyMaximum} PD",
                deityGold,
            )
            pendingAscension != null -> TelemetryTag(
                "ASCENSÃO LIBERADA · ${pendingAscension.label.uppercase()}",
                deityMagenta,
            )
            else -> TelemetryTag("NV.${character.level}", MaterialTheme.colorScheme.secondary)
        }
        TelemetryTag(
            when {
                character.lockType == CharacterLock.HISTORIAN -> "LOCK.H"
                character.lockType == CharacterLock.PLAYER -> "LOCK.P"
                character.dirty -> "LOCAL_DELTA"
                else -> "SYNC_OK"
            },
            if (hasDivineStyle && !character.isLocked) deityMagenta else cardAccent,
        )
    }
}

@Composable
private fun CharacterAccessCardBody(
    character: Character,
    isDeity: Boolean,
    master: Boolean,
    compact: Boolean,
    owner: UserProfile?,
    campaignName: String?,
    deityGold: Color,
    cardAccent: Color,
    onOwnerClick: () -> Unit,
) {
    val avatarAccent = if (isDeity) deityGold else cardAccent
    val trailingIcon = when {
        character.isLocked -> Icons.Default.Lock
        master -> Icons.Default.AdminPanelSettings
        else -> Icons.Default.ChevronRight
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        com.kinderman.sdo.ui.SdoCharacterAvatar(
            photoUri = character.photoUri,
            name = character.name,
            size = if (compact) 44.dp else 52.dp,
            accent = avatarAccent,
        )
        Spacer(Modifier.size(if (compact) 9.dp else 12.dp))
        CharacterAccessCardInfoColumn(
            character = character,
            isDeity = isDeity,
            master = master,
            compact = compact,
            owner = owner,
            campaignName = campaignName,
            deityGold = deityGold,
            cardAccent = cardAccent,
            onOwnerClick = onOwnerClick,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.size(if (compact) 6.dp else 10.dp))
        Icon(trailingIcon, null, tint = cardAccent)
    }
}

@Composable
private fun CharacterAccessCardInfoColumn(
    character: Character,
    isDeity: Boolean,
    master: Boolean,
    compact: Boolean,
    owner: UserProfile?,
    campaignName: String?,
    deityGold: Color,
    cardAccent: Color,
    onOwnerClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val featuredAchievement = remember(character.achievements) { resolveFeaturedAchievement(character) }
    val subtitle = remember(character, isDeity) { formatCharacterCardSubtitle(character, isDeity) }
    val titleColor = if (isDeity) deityGold else MaterialTheme.colorScheme.primary
    val titleStyle = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge
    val campaignColor = if (campaignName != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                SdoCardTitle(character.name.uppercase(), color = titleColor, style = titleStyle)
            }
            featuredAchievement?.let { badge ->
                com.kinderman.sdo.ui.AchievementEmblemBadge(
                    icon = badge.icon,
                    label = badge.name,
                    accent = cardAccent,
                    iconSize = if (compact) 20.dp else 24.dp,
                    selected = true,
                )
            }
        }
        Text(subtitle, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodySmall)
        Text(campaignName?.uppercase() ?: NO_CAMPAIGN_LABEL, color = campaignColor, style = MaterialTheme.typography.labelSmall)
        if (master) {
            CharacterOwnerButton(owner = owner, onOwnerClick = onOwnerClick)
        }
    }
}

@Composable
private fun CharacterOwnerButton(owner: UserProfile?, onOwnerClick: () -> Unit) {
    val ownerFirstName = owner?.firstName?.trim()?.takeIf(String::isNotBlank) ?: "SEM PERFIL"
    SdoOutlinedButton(
        onClick = onOwnerClick,
        modifier = Modifier.wrapContentWidth(Alignment.Start),
        shape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.72f)),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = "DONO: ${ownerFirstName.uppercase()}",
            color = MaterialTheme.colorScheme.tertiary,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
    }
}

private fun resolveFeaturedAchievement(character: Character): com.kinderman.sdo.domain.model.Achievement? {
    val featuredId = character.achievements.featuredId
    if (featuredId.isNullOrBlank()) return null
    val hasAward = character.achievements.awards.any { it.achievementId == featuredId }
    if (!hasAward) return null
    return (com.kinderman.sdo.domain.catalog.AchievementCatalog.entries + character.achievements.custom)
        .firstOrNull { it.id == featuredId }
}

private fun formatCharacterCardSubtitle(character: Character, isDeity: Boolean): String =
    if (isDeity) {
        listOfNotNull(
            character.divineAscension.dominio.takeIf(String::isNotBlank),
            character.divineAscension.postura.takeIf(String::isNotBlank),
        ).joinToString(" · ").ifBlank { character.divineAscension.tier.label }
    } else {
        listOf(character.race, character.occupation).filter(String::isNotBlank).joinToString(" · ")
            .ifBlank { "Sem raça ou ocupação" }
    }

@Composable
private fun DashboardTabletInspectorPane(
    character: Character,
    campaign: Campaign?,
    onOpenSheet: () -> Unit,
    onOpenJournal: (Campaign) -> Unit,
) {
    val isDeity = character.isConceptualDeity()
    val accent = if (isDeity) DivineGoldAccent else MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(18.dp)
            .testTag("dashboard_tablet_inspector"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        TechPanel(accent = accent) {
            TelemetryTag(
                text = if (isDeity) character.divineAscension.tier.label else "INSPEÇÃO // FICHA",
                color = accent,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                com.kinderman.sdo.ui.SdoCharacterAvatar(
                    photoUri = character.photoUri,
                    name = character.name,
                    size = 64.dp,
                    accent = accent,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SdoCardTitle(character.name.uppercase(), color = accent, style = MaterialTheme.typography.titleLarge)
                    Text(
                        formatCharacterCardSubtitle(character, isDeity),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        campaign?.name?.uppercase() ?: NO_CAMPAIGN_LABEL,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            DashboardInspectorStats(character = character, isDeity = isDeity)
            SdoActionButton(
                label = "ABRIR FICHA COMPLETA",
                onClick = onOpenSheet,
                style = SdoActionStyle.PRIMARY,
                modifier = Modifier.fillMaxWidth(),
            )
            if (campaign != null) {
                SdoActionButton(
                    label = "ABRIR DIÁRIO DA CAMPANHA",
                    onClick = { onOpenJournal(campaign) },
                    style = SdoActionStyle.SECONDARY,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DashboardInspectorStats(character: Character, isDeity: Boolean) {
    val items = if (isDeity) {
        val pillars = character.divineAscension.pillars
        listOf(
            "ASPECTO" to "${pillars.aspecto}",
            "DOMÍNIO" to "${pillars.dominio}",
            "SANTUÁRIO" to "${pillars.santuario}",
            "PRESENÇA" to "${pillars.presenca}",
            "DESTINO (PD)" to "${character.destiny.current}/${character.destinyMaximum}",
            "CORRUPÇÃO" to "${character.corruption.current}",
        )
    } else {
        listOf(
            "VIDA" to "${character.life.current}/${character.lifeMaximum}",
            "SANIDADE" to "${character.sanity.current}/${character.sanityMaximum}",
            "ENERGIA" to "${character.energy.current}/${character.energyMaximum}",
            "ARCANO" to "${character.arcane.current}/${character.arcaneMaximum}",
            "DESTINO" to "${character.destiny.current}/${character.destinyMaximum}",
            "EXAUSTÃO" to "${character.exhaustion.current}",
        )
    }
    SdoResponsiveGrid(items, minItemWidth = 124.dp, maxColumns = 3) { (label, value), itemModifier ->
        SdoInsetCard(modifier = itemModifier) {
            Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
            Text(value, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
        }
    }
}
