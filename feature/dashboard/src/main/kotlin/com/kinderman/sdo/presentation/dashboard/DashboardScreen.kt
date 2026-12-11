package com.kinderman.sdo.presentation.dashboard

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.FloatingActionButton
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
import com.kinderman.sdo.ui.Barcode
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
    syncing: Boolean,
    cloudSyncing: Boolean = false,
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
    onOpenJournal: (Campaign) -> Unit = {},
    onPreviewInvite: (String) -> Unit,
    onAcceptInvite: (String, Character?, Boolean) -> Unit,
    onDismissInvitePreview: () -> Unit,
    onSync: () -> Unit,
    onOpenSession: () -> Unit,
    onOpenHistorian: () -> Unit,
    onOpenSettings: () -> Unit,
    deliveries: List<CampaignDelivery>,
    onRespondDelivery: (CampaignDelivery, Boolean) -> Unit,
    onLogout: () -> Unit,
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
    var choosingOwner by rememberSaveable { mutableStateOf(false) }
    var choosingCampaign by rememberSaveable { mutableStateOf(false) }
    var choosingStatus by rememberSaveable { mutableStateOf(false) }
    var pendingOwnerFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCampaignFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingStatusFilter by rememberSaveable { mutableStateOf(AdminCharacterStatus.ALL) }
    var clearPendingSearch by rememberSaveable { mutableStateOf(false) }
    var section by rememberSaveable { mutableStateOf(DashboardSection.CHARACTERS) }
    var assigningCampaign by remember { mutableStateOf<Campaign?>(null) }
    var linkingCampaign by remember { mutableStateOf<Campaign?>(null) }
    var deletingCampaign by remember { mutableStateOf<Campaign?>(null) }
    val visibleCampaigns = remember(campaigns, campaignSearchQuery) {
        val needle = campaignSearchQuery.trim()
        campaigns.filter { campaign ->
            needle.isEmpty() || listOf(campaign.name, campaign.description, campaign.id)
                .any { it.contains(needle, ignoreCase = true) }
        }
    }
    val activeCampaigns = visibleCampaigns.filterNot(Campaign::isArchived)
    val archivedCampaigns = if (showArchivedCampaigns) visibleCampaigns.filter(Campaign::isArchived) else emptyList()
    val activeCampaignCount = campaigns.count { !it.isArchived }
    val filtersActive = searchQuery.isNotBlank() || ownerFilter != null ||
        campaignFilter != null || statusFilter != AdminCharacterStatus.ALL
    val filteredCharacters = remember(
        characters, ownersById, campaigns, searchQuery, ownerFilter, campaignFilter, statusFilter, admin, uid,
    ) {
        characters.filter { character ->
            val visibleInPersonalList = admin || character.ownerId == uid
            val campaignId = normalizeCampaignId(character.campaignId)
            val owner = ownersById[character.ownerId]
            val campaign = campaigns.firstOrNull { it.id == campaignId }
            val queryMatches = searchQuery.isBlank() || listOf(
                character.name,
                character.race,
                character.occupation,
                character.ownerId,
                owner?.displayName.orEmpty(),
                owner?.email.orEmpty(),
                campaign?.name.orEmpty(),
            ).any { it.contains(searchQuery.trim(), ignoreCase = true) }
            val ownerMatches = !admin || ownerFilter == null || character.ownerId == ownerFilter
            val campaignMatches = when (campaignFilter) {
                null -> true
                STANDALONE_FILTER -> campaignId.isBlank()
                else -> campaignId == campaignFilter
            }.let { !admin || it }
            val statusMatches = when (statusFilter) {
                AdminCharacterStatus.ALL -> true
                AdminCharacterStatus.SYNCED -> !character.dirty
                AdminCharacterStatus.PENDING -> character.dirty
                AdminCharacterStatus.LOCKED -> character.isLocked
            }.let { !admin || it }
            visibleInPersonalList && queryMatches && ownerMatches && campaignMatches && statusMatches
        }
    }
    val linkableCharacters = characters.filter { character ->
        if (admin) true else character.ownerId == uid && normalizeCampaignId(character.campaignId).isBlank()
    }

    HudBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = snackbarHost,
            floatingActionButton = {
                if (section == DashboardSection.CHARACTERS) {
                    FloatingActionButton(
                        onClick = onAdd,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = CutCornerShape(topEnd = 16.dp, bottomStart = 16.dp),
                    ) { Icon(Icons.Default.Add, "Criar personagem sem campanha") }
                }
            },
        ) { padding ->
            LazyColumn(
                Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(18.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactCards) 9.dp else 14.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(if (compactCards) 8.dp else 12.dp)) {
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
                    SdoScreenMasthead(
                        eyebrow = "SDO // FIELD ARCHIVE",
                        title = if (admin) "PAINEL ADMINISTRATIVO" else "MINHAS FICHAS",
                        metadata =
                        if (admin) "${filteredCharacters.size}/${characters.size} FICHAS // $activeCampaignCount CAMPANHAS ATIVAS"
                        else "$activeCampaignCount CAMPANHAS ATIVAS // ${characters.count { it.ownerId == uid && normalizeCampaignId(it.campaignId).isBlank() }} FICHAS SEM CAMPANHA",
                    )
                    SdoResponsiveGrid(DashboardSection.entries.toList(), minItemWidth = 148.dp, maxColumns = 2) { target, itemModifier ->
                            val selected = section == target
                            SdoOutlinedButton(
                                onClick = { section = target },
                                modifier = itemModifier.testTag("dashboard_tab_${target.name.lowercase()}"),
                                shape = CutCornerShape(topEnd = 10.dp, bottomStart = 10.dp),
                                border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline),
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                AdaptiveActionLabel(target.label, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                    }
                    val pendingDeliveries = deliveries.filter { it.state == CampaignDeliveryState.PENDING }
                    if (pendingDeliveries.isNotEmpty()) TechPanel(accent = MaterialTheme.colorScheme.error) {
                        TelemetryTag("INBOX.${pendingDeliveries.size}", MaterialTheme.colorScheme.error)
                        Text("Entregas da campanha", color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.titleMedium)
                        pendingDeliveries.forEach { delivery ->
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
                    if (section == DashboardSection.CAMPAIGNS) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SdoOutlinedButton(onClick = { createCampaign = true }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) { AdaptiveSingleLineText("+ CAMPANHA", style = MaterialTheme.typography.labelLarge, minimumSize = 9.sp) }
                            SdoOutlinedButton(onClick = { joinCampaign = true }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 4.dp)) { AdaptiveSingleLineText("CÓDIGO", style = MaterialTheme.typography.labelLarge, minimumSize = 9.sp) }
                        }
                    }
                    }
                }

                if (admin && section == DashboardSection.CHARACTERS) item("admin-filters") {
                    AdminCharacterFilters(
                        query = searchQuery,
                        ownerLabel = ownerFilter?.let { ownersById[it]?.firstName ?: it.take(8) } ?: ALL_OWNERS_LABEL,
                        campaignLabel = when (campaignFilter) {
                            null -> ALL_CAMPAIGNS_LABEL
                            STANDALONE_FILTER -> NO_CAMPAIGN_LABEL
                            else -> campaigns.firstOrNull { it.id == campaignFilter }?.name ?: "Campanha"
                        },
                        statusLabel = statusFilter.label,
                        onQueryChange = { searchQuery = it },
                        filtersSelected = ownerFilter != null || campaignFilter != null || statusFilter != AdminCharacterStatus.ALL,
                        onOpenFilters = {
                            pendingOwnerFilter = ownerFilter
                            pendingCampaignFilter = campaignFilter
                            pendingStatusFilter = statusFilter
                            clearPendingSearch = false
                            showingAdminFilters = true
                        },
                    )
                }

                if (!admin && section == DashboardSection.CHARACTERS) item("character-search") {
                    CompactSearchField(
                        label = "Buscar minhas fichas",
                        query = searchQuery,
                        placeholder = "Nome, raça ou ocupação",
                        onQueryChange = { searchQuery = it },
                    )
                }

                if (cloudSyncing) item("sync-loading") {
                    TechPanel(accent = MaterialTheme.colorScheme.primary) {
                        TelemetryTag("SINCRONIZAÇÃO")
                        CyberLoadingIndicator("Sincronizando campanhas e personagens")
                        Text("Atualizando alterações recebidas da nuvem", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                }

                when (section) {
                    DashboardSection.CHARACTERS -> {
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
                                campaignName = campaigns.firstOrNull {
                                    it.id == normalizeCampaignId(character.campaignId)
                                }?.name,
                                onOpen = { onOpen(character.id) },
                                onOwnerClick = { ownerTarget = character },
                            )
                        }
                    }

                    DashboardSection.CAMPAIGNS -> {
                        item("campaign-search") {
                            CompactSearchField(
                                label = "Buscar campanhas",
                                query = campaignSearchQuery,
                                placeholder = "Nome, descrição ou ID",
                                onQueryChange = { campaignSearchQuery = it },
                            )
                        }
                        if (activeCampaigns.isEmpty() && archivedCampaigns.isEmpty()) item("empty-campaigns") {
                            SdoEmptyState(
                                title = if (campaignSearchQuery.isBlank()) "Nenhuma campanha detectada" else "Nenhuma campanha encontrada",
                                message = if (campaignSearchQuery.isBlank()) "Crie uma campanha ou entre usando um código de convite." else "Revise o termo pesquisado.",
                            )
                        }
                        activeCampaigns.forEachIndexed { campaignIndex, campaign ->
                            item("campaign-${campaign.id}") {
                                CampaignPanel(
                                    campaign = campaign,
                                    owner = campaign.ownerId == uid,
                                    administrator = admin,
                                    canAdd = admin || campaign.ownerId == uid || rolesByCampaign[campaign.id] != null,
                                    role = rolesByCampaign[campaign.id],
                                    archived = false,
                                    inviteCode = campaignInvites.firstOrNull { it.campaignId == campaign.id }?.code.orEmpty(),
                                    characters = characters.filter { normalizeCampaignId(it.campaignId) == campaign.id },
                                    memberCount = campaignMembers.count { it.campaignId == campaign.id && it.isActive },
                                    viewerId = uid,
                                    canLink = linkableCharacters.any { normalizeCampaignId(it.campaignId) != campaign.id },
                                    compact = compactCards,
                                    initiallyExpanded = !collapseCampaignCards,
                                    onOpenCharacter = { onOpen(it.id) },
                                    onUnlinkCharacter = onUnlinkCharacter,
                                    onLink = { linkingCampaign = campaign },
                                    onAdd = {
                                        if (campaign.ownerId == uid || admin) assigningCampaign = campaign
                                        else onAddToCampaign(campaign, uid)
                                    },
                                    onArchive = { onArchiveCampaign(campaign, true) },
                                    onDelete = { deletingCampaign = campaign },
                                    onLeave = { onLeaveCampaign(campaign) },
                                    onOpenJournal = { onOpenJournal(campaign) },
                                    index = (campaignIndex + 1).toString().padStart(2, '0'),
                                )
                            }
                        }
                        if (archivedCampaigns.isNotEmpty()) item("archived-header") {
                            SectionHeader("AR", "Campanhas arquivadas")
                        }
                        archivedCampaigns.forEach { campaign ->
                            item("archived-${campaign.id}") {
                                CampaignPanel(
                                    campaign = campaign,
                                    owner = campaign.ownerId == uid,
                                    administrator = admin,
                                    canAdd = false,
                                    role = rolesByCampaign[campaign.id],
                                    archived = true,
                                    inviteCode = campaignInvites.firstOrNull { it.campaignId == campaign.id }?.code.orEmpty(),
                                    characters = characters.filter { normalizeCampaignId(it.campaignId) == campaign.id },
                                    memberCount = campaignMembers.count { it.campaignId == campaign.id && it.isActive },
                                    viewerId = uid,
                                    canLink = false,
                                    compact = compactCards,
                                    initiallyExpanded = !collapseCampaignCards,
                                    onOpenCharacter = { onOpen(it.id) },
                                    onUnlinkCharacter = onUnlinkCharacter,
                                    onLink = {},
                                    onAdd = {},
                                    onArchive = { onArchiveCampaign(campaign, false) },
                                    onDelete = { deletingCampaign = campaign },
                                    onLeave = {},
                                    onOpenJournal = { onOpenJournal(campaign) },
                                    index = "AR",
                                )
                            }
                        }
                    }
                }
            }
        }

        deletingCampaign?.let { campaign ->
            AlertDialog(
                onDismissRequest = { deletingCampaign = null },
                title = { Text("Excluir campanha?") },
                text = { Text("Excluir “${campaign.name}”? Esta ação não pode ser desfeita. As fichas serão preservadas, sem campanha. É necessário estar online.") },
                confirmButton = { SdoTextButton(onClick = {
                    deletingCampaign = null
                    onDeleteCampaign(campaign)
                }) { Text("Excluir", color = MaterialTheme.colorScheme.error) } },
                dismissButton = { SdoTextButton(onClick = { deletingCampaign = null }) { Text("Cancelar") } },
            )
        }
        ownerTarget?.let { character ->
            OwnerPickerDialog(
                character = character,
                owners = owners,
                onDismiss = { ownerTarget = null },
                onSelect = { owner ->
                    ownerTarget = null
                    onOwnerTransfer(character, owner)
                },
            )
        }
        if (createCampaign) {
            CreateCampaignDialog(
                onDismiss = { createCampaign = false },
                onCreate = { name, description ->
                    createCampaign = false
                    onCreateCampaign(name, description)
                },
            )
        }
        if (joinCampaign) {
            JoinCampaignDialog(
                onDismiss = { joinCampaign = false },
                onPreview = { code ->
                    joinCampaign = false
                    onPreviewInvite(code)
                },
            )
        }
        invitePreview?.let { preview ->
            InvitePreviewDialog(
                preview = preview,
                characters = characters.filter { it.ownerId == uid && normalizeCampaignId(it.campaignId).isBlank() },
                onDismiss = onDismissInvitePreview,
                onAccept = onAcceptInvite,
            )
        }
        if (showingAdminFilters) {
            val pendingOwnerLabel = pendingOwnerFilter?.let { ownersById[it]?.firstName ?: it.take(8) } ?: ALL_OWNERS_LABEL
            val pendingCampaignLabel = when (pendingCampaignFilter) {
                null -> ALL_CAMPAIGNS_LABEL
                STANDALONE_FILTER -> NO_CAMPAIGN_LABEL
                else -> campaigns.firstOrNull { it.id == pendingCampaignFilter }?.name ?: "Campanha"
            }
            AdminFilterDialog(
                ownerLabel = pendingOwnerLabel,
                campaignLabel = pendingCampaignLabel,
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
                onDismiss = { showingAdminFilters = false },
                onApply = {
                    ownerFilter = pendingOwnerFilter
                    campaignFilter = pendingCampaignFilter
                    statusFilter = pendingStatusFilter
                    if (clearPendingSearch) searchQuery = ""
                    showingAdminFilters = false
                },
            )
        }
        if (showingAdminFilters && choosingOwner) {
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
        if (showingAdminFilters && choosingCampaign) FilterSelectionDialog(
            title = "FILTRAR POR CAMPANHA",
            options = listOf(
                null to ALL_CAMPAIGNS_LABEL,
                STANDALONE_FILTER to NO_CAMPAIGN_LABEL,
            ) + campaigns.sortedBy(Campaign::name).map { it.id to it.name },
            selectedValue = pendingCampaignFilter,
            onDismiss = { choosingCampaign = false },
            onSelect = { pendingCampaignFilter = it; choosingCampaign = false },
        )
        if (showingAdminFilters && choosingStatus) FilterSelectionDialog(
            title = "FILTRAR POR STATUS",
            options = AdminCharacterStatus.entries.map { it.name to it.label },
            selectedValue = pendingStatusFilter.name,
            onDismiss = { choosingStatus = false },
            onSelect = { value ->
                pendingStatusFilter = AdminCharacterStatus.entries.firstOrNull { it.name == value } ?: AdminCharacterStatus.ALL
                choosingStatus = false
            },
        )
        assigningCampaign?.let { campaign ->
            val activePlayers = campaignMembers.filter {
                it.campaignId == campaign.id && it.isActive && it.userId != campaign.ownerId
            }
            AssignCharacterDialog(
                campaign = campaign,
                ownerId = campaign.ownerId,
                players = activePlayers,
                onDismiss = { assigningCampaign = null },
                onSelect = { ownerId ->
                    assigningCampaign = null
                    onAddToCampaign(campaign, ownerId)
                },
            )
        }
        linkingCampaign?.let { campaign ->
            LinkCharacterDialog(
                campaign = campaign,
                characters = linkableCharacters.filter { normalizeCampaignId(it.campaignId) != campaign.id },
                administrator = admin,
                onDismiss = { linkingCampaign = null },
                onSelect = { character ->
                    linkingCampaign = null
                    onLinkCharacter(character, campaign)
                },
            )
        }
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
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .sdoClickable { expanded = !expanded },
                horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 7.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        TelemetryTag("CMP.$index", accent)
                        TelemetryTag(
                            if (archived) "ARCHIVED" else "ACTIVE",
                            if (archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.secondary,
                        )
                        TelemetryTag(
                            when {
                                administrator -> "ADMIN"
                                owner -> "MESTRE"
                                else -> role?.name ?: "PLAYER"
                            },
                        )
                    }
                    Text(
                        campaign.name.ifBlank { "CAMPANHA SEM NOME" }.uppercase(),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    )
                }
                Box(
                    Modifier
                        .size(48.dp)
                        .border(1.dp, accent, CutCornerShape(topEnd = 12.dp, bottomStart = 8.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        if (expanded) "Recolher campanha" else "Expandir campanha",
                        tint = accent,
                    )
                }
            }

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

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = tween(150), expandFrom = Alignment.Top) +
                    fadeIn(animationSpec = tween(90)),
                exit = shrinkVertically(animationSpec = tween(130), shrinkTowards = Alignment.Top) +
                    fadeOut(animationSpec = tween(80)),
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
                    } else characters.sortedBy { it.name }.forEach { character ->
                        val canOpen = administrator || owner || character.ownerId == viewerId
                        CampaignCharacterRow(
                            character = character,
                            canOpen = canOpen,
                            canUnlink = administrator || owner || character.ownerId == viewerId,
                            administrator = administrator,
                            campaignOwner = owner,
                            viewerId = viewerId,
                            compact = compact,
                            onOpen = { onOpenCharacter(character) },
                            onUnlink = { onUnlinkCharacter(character) },
                        )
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
                        Text("AÇÕES DA CAMPANHA", color = accent, style = MaterialTheme.typography.labelSmall)
                        AddButton("Nova ficha", true, onAdd)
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
                    Text("ID ${campaign.id.take(12).uppercase()} // REG.$index", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                }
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
    val isDeity = character.isConceptualDeity()
    val pendingAscension = character.divineAscension.pendingPromotionTier
    val deityMagenta = Color(0xFFD81B8A)
    val deityGold = Color(0xFFD4AF37)
    val deityContainer = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) {
        Color(0xFF280A20)
    } else {
        Color(0xFFFCE8F3)
    }
    val cardAccent = when {
        character.isLocked -> MaterialTheme.colorScheme.error
        isDeity -> deityGold
        pendingAscension != null -> deityMagenta
        character.dirty -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }
    SdoCard(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = CutCornerShape(topEnd = 24.dp, bottomStart = 12.dp),
        border = BorderStroke(if (isDeity) 1.5.dp else 1.dp, cardAccent.copy(alpha = if (isDeity) 0.92f else 0.72f)),
        accent = cardAccent,
        colors = CardDefaults.cardColors(
            containerColor = if (isDeity) deityContainer else MaterialTheme.colorScheme.surface.copy(alpha = .96f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Column(
            Modifier.padding(if (compact) 10.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 9.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (isDeity) {
                    TelemetryTag(
                        "${character.divineAscension.tier.label.uppercase()} · ${character.destiny.current}/${character.destinyMaximum} PD",
                        deityGold,
                    )
                } else if (pendingAscension != null) {
                    TelemetryTag("ASCENSÃO LIBERADA · ${pendingAscension.label.uppercase()}", deityMagenta)
                } else {
                    TelemetryTag("NV.${character.level}", MaterialTheme.colorScheme.secondary)
                }
                TelemetryTag(
                    when {
                        character.lockType == CharacterLock.HISTORIAN -> "LOCK.H"
                        character.lockType == CharacterLock.PLAYER -> "LOCK.P"
                        character.dirty -> "LOCAL_DELTA"
                        else -> "SYNC_OK"
                    },
                    if (isDeity && !character.isLocked) deityMagenta else cardAccent,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                com.kinderman.sdo.ui.SdoCharacterAvatar(
                    photoUri = character.photoUri,
                    name = character.name,
                    size = if (compact) 44.dp else 52.dp,
                    accent = if (isDeity) deityGold else cardAccent,
                )
                Spacer(Modifier.size(if (compact) 9.dp else 12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
                    val featuredAchievement = (com.kinderman.sdo.domain.catalog.AchievementCatalog.entries + character.achievements.custom)
                        .firstOrNull { entry -> entry.id == character.achievements.featuredId &&
                            character.achievements.awards.any { award -> award.achievementId == entry.id } }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f)) {
                            SdoCardTitle(
                                character.name.uppercase(),
                                color = if (isDeity) deityGold else MaterialTheme.colorScheme.primary,
                                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                            )
                        }
                        if (featuredAchievement != null) {
                            com.kinderman.sdo.ui.AchievementEmblemBadge(
                                icon = featuredAchievement.icon,
                                label = featuredAchievement.name,
                                accent = cardAccent,
                                iconSize = if (compact) 20.dp else 24.dp,
                                selected = true,
                            )
                        }
                    }
                    Text(
                        if (isDeity) {
                            listOf(
                                character.divineAscension.dominio.takeIf(String::isNotBlank),
                                character.divineAscension.postura.takeIf(String::isNotBlank),
                            ).filterNotNull().joinToString(" · ")
                                .ifBlank { character.divineAscension.tier.label }
                        } else {
                            listOf(character.race, character.occupation)
                                .filter(String::isNotBlank)
                                .joinToString(" · ")
                                .ifBlank { "Sem raça ou ocupação" }
                        },
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        campaignName?.uppercase() ?: NO_CAMPAIGN_LABEL,
                        color = if (campaignName != null) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    if (master) {
                        val ownerFirstName = owner?.firstName
                            ?.trim()
                            ?.takeIf(String::isNotBlank)
                            ?: "SEM PERFIL"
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
                }
                Spacer(Modifier.size(if (compact) 6.dp else 10.dp))
                Icon(
                    when { character.isLocked -> Icons.Default.Lock; master -> Icons.Default.AdminPanelSettings; else -> Icons.Default.ChevronRight },
                    null,
                    tint = cardAccent,
                )
            }
            if (!compact) Barcode(character.id)
        }
    }
}
