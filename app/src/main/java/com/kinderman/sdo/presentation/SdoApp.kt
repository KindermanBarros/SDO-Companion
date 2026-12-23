package com.kinderman.sdo.presentation

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.Alignment
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.SaveableStateHolder
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kinderman.sdo.BuildConfig
import com.kinderman.sdo.MainActivity
import com.kinderman.sdo.domain.model.AchievementIcon
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.domain.model.CampaignAlertSettings
import com.kinderman.sdo.domain.model.CampaignDelivery
import com.kinderman.sdo.domain.model.CampaignInvite
import com.kinderman.sdo.domain.model.CampaignInvitePreview
import com.kinderman.sdo.domain.model.CampaignJournalEntry
import com.kinderman.sdo.domain.model.CampaignLibraryEntry
import com.kinderman.sdo.domain.model.CampaignMember
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterSyncConflict
import com.kinderman.sdo.domain.policy.CharacterAccessPolicy
import com.kinderman.sdo.domain.model.ConflictResolutionStatus
import com.kinderman.sdo.domain.model.DeityDetailView
import com.kinderman.sdo.domain.model.InventoryState
import com.kinderman.sdo.domain.model.SessionOperation
import com.kinderman.sdo.domain.model.SessionCommand
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.SheetSyncStatus
import com.kinderman.sdo.domain.model.UserProfile
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.domain.model.withCanonicalAbilityFavoriteToggled
import com.kinderman.sdo.presentation.character.CharacterSheetScreen
import com.kinderman.sdo.presentation.character.sheetAccessSubtitle
import com.kinderman.sdo.ui.TelemetryTag
import com.kinderman.sdo.presentation.dashboard.DashboardScreen
import com.kinderman.sdo.presentation.historian.HistorianDashboardScreen
import com.kinderman.sdo.presentation.journal.JournalScreen
import com.kinderman.sdo.presentation.journal.JournalUiState
import com.kinderman.sdo.presentation.journal.JournalViewModel
import com.kinderman.sdo.presentation.library.LibraryScreen
import com.kinderman.sdo.presentation.library.LibraryUiState
import com.kinderman.sdo.presentation.library.LibraryViewModel
import com.kinderman.sdo.presentation.login.LoginScreen
import com.kinderman.sdo.presentation.session.SessionModeScreen
import com.kinderman.sdo.presentation.settings.SettingsScreen
import com.kinderman.sdo.presentation.sync.AccessDeniedDraftDialog
import com.kinderman.sdo.presentation.sync.CharacterConflictDialog
import com.kinderman.sdo.ui.CyberLoadingMode
import com.kinderman.sdo.ui.CyberLoadingScreen
import com.kinderman.sdo.ui.LocalSdoUseNavigationRail
import com.kinderman.sdo.ui.SdoContentDensity
import com.kinderman.sdo.ui.SdoContentFrame
import com.kinderman.sdo.ui.SdoGlobalSyncStatusPill
import com.kinderman.sdo.ui.SyncIndicator
import com.kinderman.sdo.ui.SdoNavigationBar
import com.kinderman.sdo.ui.SdoNavigationItem
import com.kinderman.sdo.ui.SdoNavigationRail
import com.kinderman.sdo.ui.SdoPreferences

private enum class AppSurface { DASHBOARD, CAMPAIGNS, SHEET, SESSION, HISTORIAN, JOURNAL, LIBRARY, SETTINGS }

private data class SdoNavigationState(
    val surface: AppSurface,
    val selectedId: String?,
    val selectedCampaignId: String?,
    val backStack: List<String>,
) {
    fun screenKey(uid: String): String = when (surface) {
        AppSurface.HISTORIAN, AppSurface.JOURNAL -> "$uid:${surface.name}:${selectedCampaignId.orEmpty()}"
        else -> "$uid:${surface.name}"
    }
}

private data class SdoShellData(
    val session: UserSession,
    val preferences: SdoPreferences,
    val characters: List<Character>,
    val campaigns: List<Campaign>,
    val memberships: List<CampaignMember>,
    val campaignInvites: List<CampaignInvite>,
    val campaignMembers: List<CampaignMember>,
    val owners: List<UserProfile>,
    val offlineReadOnly: Boolean,
    val syncFailure: String?,
    val sheetSyncStatus: SheetSyncStatus,
    val offlineEditableIds: Set<String>,
    val invitePreview: CampaignInvitePreview?,
    val saveErrors: Map<String, String>,
    val catalog: List<CatalogEntry>,
    val deliveries: List<CampaignDelivery>,
    val audit: List<SessionOperation>,
    val campaignLibrary: List<CampaignLibraryEntry>,
    val alertSettings: List<CampaignAlertSettings>,
    val journalState: JournalUiState,
    val libraryState: LibraryUiState,
    val fieldPresence: Map<String, String>,
    val hasAccessDeniedDraft: Boolean,
)

private data class SdoShellCallbacks(
    val loadDeityDetail: suspend (String, String?) -> DeityDetailView?,
    val onSync: () -> Unit,
    val onPreferencesChange: (SdoPreferences) -> Unit,
    val onNavigate: (AppSurface, String?, String?) -> Unit,
    val onGoBack: () -> Unit,
    val onReviewDeniedDraft: () -> Unit,
    val onLogout: () -> Unit,
    val onAdd: () -> Unit,
    val onAddToCampaign: (Campaign, String) -> Unit,
    val onLinkCharacter: (Character, Campaign) -> Unit,
    val onUnlinkCharacter: (Character) -> Unit,
    val onTransferOwner: (Character, UserProfile) -> Unit,
    val onCreateCampaign: (String, String) -> Unit,
    val onArchiveCampaign: (Campaign, Boolean) -> Unit,
    val onDeleteCampaign: (Campaign) -> Unit,
    val onLeaveCampaign: (Campaign) -> Unit,
    val onPreviewInvite: (String) -> Unit,
    val onAcceptInvite: (String, Character?, Boolean) -> Unit,
    val onDismissInvitePreview: () -> Unit,
    val onRespondDelivery: (CampaignDelivery, Boolean) -> Unit,
    val onFieldFocus: (String, String?, Boolean) -> Unit,
    val onCloseCharacter: (Character) -> Unit,
    val onSave: (Character) -> Unit,
    val onAutosave: (Character) -> Unit,
    val onImportAchievementIcon: (Context, Uri, (AchievementIcon) -> Unit) -> Unit,
    val onPlayerLock: (Character, Boolean) -> Unit,
    val onHistorianLock: (Character, Boolean) -> Unit,
    val onDeleteCharacter: (Character) -> Unit,
    val onApplySessionCommand: (Character, SessionCommand) -> Unit,
    val onChangeItemState: (Character, String, InventoryState) -> Unit,
    val onSaveLibrary: (CampaignLibraryEntry) -> Unit,
    val onDuplicateLibrary: (CampaignLibraryEntry) -> Unit,
    val onArchiveLibrary: (CampaignLibraryEntry, Boolean) -> Unit,
    val onDeliverLibrary: (CampaignLibraryEntry, List<Character>, Map<String, String>) -> Unit,
    val onSaveAlertSettings: (CampaignAlertSettings) -> Unit,
    val onJournalRetry: () -> Unit,
    val onJournalOpenEntry: (String) -> Unit,
    val onJournalNewEntry: () -> Unit,
    val onJournalEditEntry: (CampaignJournalEntry) -> Unit,
    val onJournalUpdateDraft: (String, String) -> Unit,
    val onJournalSaveDraft: () -> Unit,
    val onJournalReloadConflict: () -> Unit,
    val onJournalRequestReplaceConflict: () -> Unit,
    val onJournalDismissReplaceConflict: () -> Unit,
    val onJournalConfirmReplaceConflict: () -> Unit,
    val onJournalRequestDelete: (CampaignJournalEntry) -> Unit,
    val onJournalDismissDelete: () -> Unit,
    val onJournalConfirmDelete: () -> Unit,
    val onJournalBack: () -> Unit,
    val onJournalDismissDiscard: () -> Unit,
    val onJournalConfirmDiscard: () -> Unit,
)

@Composable
fun SdoApp(
    activity: MainActivity,
    preferences: SdoPreferences,
    onPreferencesChange: (SdoPreferences) -> Unit,
    modifier: Modifier = Modifier,
    appViewModel: AppViewModel = viewModel(),
    authViewModel: AuthViewModel = viewModel(),
    journalViewModel: JournalViewModel = viewModel(),
    libraryViewModel: LibraryViewModel = viewModel(),
) {
    val authenticatedSession by authViewModel.session.collectAsStateWithLifecycle()
    val authState by authViewModel.state.collectAsStateWithLifecycle()
    val appSession by appViewModel.session.collectAsStateWithLifecycle()
    val characters by appViewModel.characters.collectAsStateWithLifecycle()
    val campaigns by appViewModel.campaigns.collectAsStateWithLifecycle()
    val memberships by appViewModel.memberships.collectAsStateWithLifecycle()
    val campaignInvites by appViewModel.campaignInvites.collectAsStateWithLifecycle()
    val campaignMembers by appViewModel.campaignMembers.collectAsStateWithLifecycle()
    val owners by appViewModel.owners.collectAsStateWithLifecycle()
    val offlineReadOnly by appViewModel.isOfflineReadOnly.collectAsStateWithLifecycle()
    val syncFailure by appViewModel.syncFailure.collectAsStateWithLifecycle()
    val sheetSyncStatus by appViewModel.sheetSyncStatus.collectAsStateWithLifecycle()
    val sheetIntents by appViewModel.sheetIntents.collectAsStateWithLifecycle()
    val sheetConflicts by appViewModel.sheetConflicts.collectAsStateWithLifecycle()
    val offlineEditableIds by appViewModel.offlineEditableIds.collectAsStateWithLifecycle()
    val conflicts by appViewModel.conflicts.collectAsStateWithLifecycle()
    val invitePreview by appViewModel.invitePreview.collectAsStateWithLifecycle()
    val message by appViewModel.message.collectAsStateWithLifecycle()
    val saveErrors by appViewModel.saveErrors.collectAsStateWithLifecycle()
    val catalog by appViewModel.catalog.collectAsStateWithLifecycle()
    val deliveries by appViewModel.deliveries.collectAsStateWithLifecycle()
    val audit by appViewModel.audit.collectAsStateWithLifecycle()
    val campaignLibrary by appViewModel.library.collectAsStateWithLifecycle()
    val alertSettings by appViewModel.alertSettings.collectAsStateWithLifecycle()
    val journalState by journalViewModel.state.collectAsStateWithLifecycle()
    val libraryState by libraryViewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var demo by rememberSaveable { mutableStateOf(false) }
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCampaignId by rememberSaveable { mutableStateOf<String?>(null) }
    var surface by rememberSaveable { mutableStateOf(AppSurface.DASHBOARD) }
    var reviewingDeniedDraft by rememberSaveable { mutableStateOf(false) }
    var backStack by rememberSaveable(stateSaver = listSaver(save = { it }, restore = { it })) {
        mutableStateOf(emptyList<String>())
    }
    val screenState = rememberSaveableStateHolder()

    val activeSheetIds = remember(characters) { activeCharacterIds(characters) }
    val activeSheetConflict = remember(sheetConflicts, activeSheetIds) { findActiveSheetConflict(sheetConflicts, activeSheetIds) }
    val activeLegacyConflict = conflicts.firstOrNull { it.local.id in activeSheetIds }
    val activeDeniedIntent = remember(sheetIntents, activeSheetIds) { findActiveDeniedIntent(sheetIntents, activeSheetIds) }

    SdoSelectionEffects(
        activeDeniedIntent = activeDeniedIntent,
        activeSheetIds = activeSheetIds,
        selectedId = selectedId,
        campaigns = campaigns,
        activeSheetId = selectedId?.takeIf { surface == AppSurface.SHEET }.orEmpty(),
        sessionUid = appSession?.uid,
        onClearDeniedReview = { reviewingDeniedDraft = false },
        onClearSelectedId = { selectedId = null },
        onSetLibraryCampaignIds = libraryViewModel::setAccessibleCampaignIds,
        onClearFieldPresence = { id -> appViewModel.setFieldPresence(id, null, false) },
    )

    SdoAppLifecycleEffects(
        surface = surface,
        selectedId = selectedId,
        selectedCampaignId = selectedCampaignId,
        authenticatedSession = authenticatedSession,
        appSession = appSession,
        demo = demo,
        autoSync = preferences.autoSync,
        campaigns = campaigns,
        memberships = memberships,
        message = message,
        snackbar = snackbar,
        isChangingConfigurations = { activity.isChangingConfigurations },
        onClearJournal = journalViewModel::clearContext,
        onBindJournal = journalViewModel::bind,
        onSyncSession = { session, isDemo, auto -> syncAppSession(appViewModel, session, isDemo, auto) },
        onSetSheetPresence = appViewModel::setSheetPresenceActive,
        onClearFieldPresence = { id -> appViewModel.setFieldPresence(id, null, false) },
        onForeground = appViewModel::onAppForegrounded,
        onBackground = appViewModel::onAppBackgrounded,
        onDismissMessage = appViewModel::dismissMessage,
    )

    val activeSheetId = selectedId?.takeIf { surface == AppSurface.SHEET }.orEmpty()
    LaunchedEffect(activeSheetId, appSession?.uid) {
        if (activeSheetId.isNotBlank() && appSession != null) {
            appViewModel.observeOpenSheet(activeSheetId).collect {}
        }
    }
    val presenceFlow = remember(activeSheetId, appSession?.uid) { appViewModel.observeFieldPresence(activeSheetId) }
    val fieldPresence by presenceFlow.collectAsStateWithLifecycle(initialValue = emptyMap())

    val navigate: (AppSurface, String?, String?) -> Unit = { target, characterId, campaignId ->
        computeNextNavigation(
            current = SdoNavigationState(surface, selectedId, selectedCampaignId, backStack),
            target = target,
            characterId = characterId,
            campaignId = campaignId,
        )?.let { next ->
            backStack = next.backStack
            selectedId = next.selectedId
            selectedCampaignId = next.selectedCampaignId
            surface = next.surface
        }
    }
    val goBack: () -> Unit = {
        val next = popNavigationBackStack(backStack)
        backStack = next.backStack
        surface = next.surface
        selectedId = next.selectedId
        selectedCampaignId = next.selectedCampaignId
    }

    SdoRootGate(
        authState = authState,
        authenticatedSession = authenticatedSession,
        appSession = appSession,
        demo = demo,
        allowDemo = !authViewModel.configured,
        onGoogleLogin = { authViewModel.login(activity) },
        onDemo = { demo = true },
        onDevEmailLogin = authViewModel::loginWithEmailPassword,
        modifier = modifier,
    ) { session, rootModifier ->
        val visibleCharacters = remember(session, campaigns, characters) {
            val managedIds = campaigns.filter { !it.isArchived && it.ownerId == session.uid }.mapTo(hashSetOf(), Campaign::id)
            characters.filter { CharacterAccessPolicy.canView(session, it, normalizeCampaignId(it.campaignId) in managedIds) }
        }
        val shellData = SdoShellData(
            session = session,
            preferences = preferences,
            characters = visibleCharacters,
            campaigns = campaigns,
            memberships = memberships,
            campaignInvites = campaignInvites,
            campaignMembers = campaignMembers,
            owners = owners,
            offlineReadOnly = offlineReadOnly,
            syncFailure = syncFailure,
            sheetSyncStatus = sheetSyncStatus,
            offlineEditableIds = offlineEditableIds,
            invitePreview = invitePreview,
            saveErrors = saveErrors,
            catalog = catalog,
            deliveries = deliveries,
            audit = audit,
            campaignLibrary = campaignLibrary,
            alertSettings = alertSettings,
            journalState = journalState,
            libraryState = libraryState,
            fieldPresence = fieldPresence,
            hasAccessDeniedDraft = activeDeniedIntent != null,
        )
        val callbacks = buildSdoShellCallbacks(
            appViewModel = appViewModel,
            journalViewModel = journalViewModel,
            onPreferencesChange = onPreferencesChange,
            onNavigate = navigate,
            onGoBack = goBack,
            onReviewDeniedDraft = { reviewingDeniedDraft = true },
            onLogout = {
                selectedId = null
                selectedCampaignId = null
                surface = AppSurface.DASHBOARD
                backStack = emptyList()
                demo = false
                journalViewModel.clearContext()
                authViewModel.logout()
                appViewModel.clearSession()
            },
            onDeleteCharacter = { deletedChar ->
                appViewModel.delete(deletedChar)
                backStack = purgeDeletedCharacterFromBackStack(backStack, deletedChar.id)
                goBack()
                if (selectedId == deletedChar.id) selectedId = null
            },
        )
        SdoAuthenticatedShell(
            nav = SdoNavigationState(surface, selectedId, selectedCampaignId, backStack),
            data = shellData,
            callbacks = callbacks,
            appContext = activity.applicationContext,
            snackbar = snackbar,
            screenState = screenState,
            modifier = rootModifier,
        )
    }

    SdoSyncModalDialogs(
        characters = characters,
        activeSheetConflict = activeSheetConflict,
        activeLegacyConflict = activeLegacyConflict,
        activeDeniedIntent = activeDeniedIntent,
        reviewingDeniedDraft = reviewingDeniedDraft,
        onResolveSheetConflict = { conflict, useRemote, custom ->
            appViewModel.resolveIntentConflict(conflict.id, useRemote, custom)
        },
        onDiscardDraft = appViewModel::discardDraft,
        onResolveLegacyConflict = appViewModel.ops::resolveConflict,
        onRetryDeniedDraft = { intent ->
            appViewModel.retryAccessDeniedDraft(intent.operationId)
            reviewingDeniedDraft = false
        },
        onDiscardDeniedDraft = { intent ->
            appViewModel.discardDraft(intent.operationId)
            reviewingDeniedDraft = false
        },
        onDismissDeniedDialog = { reviewingDeniedDraft = false },
    )
}

private fun activeCharacterIds(characters: List<Character>): Set<String> =
    characters.asSequence().filterNot { it.deleted }.map { it.id }.toSet()

private fun activeCampaignIds(campaigns: List<Campaign>): Set<String> =
    campaigns.filterNot { it.isDeleted }.mapTo(linkedSetOf()) { it.id }

private fun findActiveSheetConflict(
    conflicts: List<SheetConflictItem>,
    activeSheetIds: Set<String>,
): SheetConflictItem? = conflicts.firstOrNull {
    it.resolutionStatus == ConflictResolutionStatus.OPEN && it.sheetId in activeSheetIds
}

private fun findActiveDeniedIntent(
    intents: List<SheetIntent>,
    activeSheetIds: Set<String>,
): SheetIntent? = intents.firstOrNull {
    it.status == SheetIntentStatus.ACCESS_DENIED && it.sheetId in activeSheetIds
}

private fun syncAppSession(
    appViewModel: AppViewModel,
    session: UserSession?,
    isDemo: Boolean,
    autoSync: Boolean,
) {
    appViewModel.setAutomaticSync(autoSync)
    when {
        isDemo -> appViewModel.setDemoSession()
        session != null -> appViewModel.setSession(session)
        else -> appViewModel.clearSession()
    }
}

private fun computeNextNavigation(
    current: SdoNavigationState,
    target: AppSurface,
    characterId: String?,
    campaignId: String?,
): SdoNavigationState? {
    if (target == current.surface && characterId == current.selectedId && campaignId == current.selectedCampaignId) {
        return null
    }
    val entry = "${current.surface.name}|${current.selectedId.orEmpty()}|${current.selectedCampaignId.orEmpty()}"
    return SdoNavigationState(
        surface = target,
        selectedId = characterId,
        selectedCampaignId = campaignId,
        backStack = current.backStack + entry,
    )
}

private fun popNavigationBackStack(backStack: List<String>): SdoNavigationState {
    val parts = backStack.lastOrNull()?.split('|').orEmpty()
    return SdoNavigationState(
        surface = parts.getOrNull(0)?.takeIf(String::isNotBlank)?.let(AppSurface::valueOf) ?: AppSurface.DASHBOARD,
        selectedId = parts.getOrNull(1)?.takeIf(String::isNotBlank),
        selectedCampaignId = parts.getOrNull(2)?.takeIf(String::isNotBlank),
        backStack = backStack.dropLast(1),
    )
}

private fun buildSdoShellCallbacks(
    appViewModel: AppViewModel,
    journalViewModel: JournalViewModel,
    onPreferencesChange: (SdoPreferences) -> Unit,
    onNavigate: (AppSurface, String?, String?) -> Unit,
    onGoBack: () -> Unit,
    onReviewDeniedDraft: () -> Unit,
    onLogout: () -> Unit,
    onDeleteCharacter: (Character) -> Unit,
): SdoShellCallbacks = SdoShellCallbacks(
    loadDeityDetail = appViewModel.deityDetailLoader,
    onSync = appViewModel::sync,
    onPreferencesChange = onPreferencesChange,
    onNavigate = onNavigate,
    onGoBack = onGoBack,
    onReviewDeniedDraft = onReviewDeniedDraft,
    onLogout = onLogout,
    onAdd = appViewModel.ops::add,
    onAddToCampaign = appViewModel.ops::addToCampaign,
    onLinkCharacter = appViewModel::linkCharacter,
    onUnlinkCharacter = appViewModel::unlinkCharacter,
    onTransferOwner = appViewModel.ops::transferOwner,
    onCreateCampaign = appViewModel::createCampaign,
    onArchiveCampaign = appViewModel.ops::archiveCampaign,
    onDeleteCampaign = appViewModel.ops::deleteCampaign,
    onLeaveCampaign = appViewModel.ops::leaveCampaign,
    onPreviewInvite = appViewModel.ops::previewCampaignInvite,
    onAcceptInvite = appViewModel::acceptCampaignInvite,
    onDismissInvitePreview = appViewModel.ops::dismissInvitePreview,
    onRespondDelivery = appViewModel.ops::respondDelivery,
    onFieldFocus = appViewModel::setFieldPresence,
    onCloseCharacter = appViewModel::closeCharacter,
    onSave = appViewModel::save,
    onAutosave = appViewModel::autosave,
    onImportAchievementIcon = appViewModel.ops::importAchievementIcon,
    onPlayerLock = appViewModel.ops::setPlayerLocked,
    onHistorianLock = appViewModel.ops::setHistorianLocked,
    onDeleteCharacter = onDeleteCharacter,
    onApplySessionCommand = appViewModel::applySessionCommand,
    onChangeItemState = appViewModel.ops::changeItemState,
    onSaveLibrary = appViewModel.ops::saveLibrary,
    onDuplicateLibrary = appViewModel.ops::duplicateLibrary,
    onArchiveLibrary = appViewModel.ops::archiveLibrary,
    onDeliverLibrary = appViewModel.ops::deliverLibrary,
    onSaveAlertSettings = appViewModel.ops::saveAlertSettings,
    onJournalRetry = journalViewModel::retryObserve,
    onJournalOpenEntry = journalViewModel::openEntry,
    onJournalNewEntry = journalViewModel::startNewEntry,
    onJournalEditEntry = journalViewModel::startEditEntry,
    onJournalUpdateDraft = journalViewModel::updateDraft,
    onJournalSaveDraft = journalViewModel::saveDraft,
    onJournalReloadConflict = journalViewModel::reloadConflict,
    onJournalRequestReplaceConflict = journalViewModel::requestReplaceConflict,
    onJournalDismissReplaceConflict = journalViewModel::dismissReplaceConflict,
    onJournalConfirmReplaceConflict = journalViewModel::confirmReplaceConflict,
    onJournalRequestDelete = journalViewModel::requestDelete,
    onJournalDismissDelete = journalViewModel::dismissDelete,
    onJournalConfirmDelete = journalViewModel::confirmDelete,
    onJournalBack = {
        journalViewModel.handleBack {
            journalViewModel.clearContext()
            onGoBack()
        }
    },
    onJournalDismissDiscard = journalViewModel::dismissDiscard,
    onJournalConfirmDiscard = journalViewModel::confirmDiscard,
)

@Composable
private fun SdoSelectionEffects(
    activeDeniedIntent: SheetIntent?,
    activeSheetIds: Set<String>,
    selectedId: String?,
    campaigns: List<Campaign>,
    activeSheetId: String,
    sessionUid: String?,
    onClearDeniedReview: () -> Unit,
    onClearSelectedId: () -> Unit,
    onSetLibraryCampaignIds: (Set<String>) -> Unit,
    onClearFieldPresence: (String) -> Unit,
) {
    val latestClearReview by rememberUpdatedState(onClearDeniedReview)
    val latestClearSelected by rememberUpdatedState(onClearSelectedId)
    val latestSetLibrary by rememberUpdatedState(onSetLibraryCampaignIds)
    val latestClearPresence by rememberUpdatedState(onClearFieldPresence)
    LaunchedEffect(activeDeniedIntent) {
        if (activeDeniedIntent == null) latestClearReview()
    }
    LaunchedEffect(activeSheetIds, selectedId) {
        if (selectedId != null && selectedId !in activeSheetIds) latestClearSelected()
    }
    val libraryCampaignIds = remember(campaigns) { activeCampaignIds(campaigns) }
    LaunchedEffect(libraryCampaignIds) {
        latestSetLibrary(libraryCampaignIds)
    }
    DisposableEffect(activeSheetId, sessionUid) {
        onDispose {
            if (activeSheetId.isNotBlank()) latestClearPresence(activeSheetId)
        }
    }
}

@Composable
private fun SdoRootGate(
    authState: AuthUiState,
    authenticatedSession: UserSession?,
    appSession: UserSession?,
    demo: Boolean,
    allowDemo: Boolean,
    onGoogleLogin: () -> Unit,
    onDemo: () -> Unit,
    onDevEmailLogin: (String, String) -> Unit,
    modifier: Modifier = Modifier,
    authenticatedContent: @Composable (UserSession, Modifier) -> Unit,
) {
    when {
        authState.initializing -> CyberLoadingScreen(CyberLoadingMode.AUTH_BOOT)
        authState.loading -> CyberLoadingScreen(CyberLoadingMode.GOOGLE_AUTH)
        authenticatedSession == null && !demo -> SdoLoginGate(
            authState = authState,
            allowDemo = allowDemo,
            onGoogleLogin = onGoogleLogin,
            onDemo = onDemo,
            onDevEmailLogin = if (BuildConfig.IS_DEV_ENV) onDevEmailLogin else null,
            modifier = modifier,
        )
        appSession == null -> CyberLoadingScreen(CyberLoadingMode.CHARACTERS)
        else -> authenticatedContent(appSession, modifier)
    }
}

@Composable
private fun SdoLoginGate(
    authState: AuthUiState,
    allowDemo: Boolean,
    onGoogleLogin: () -> Unit,
    onDemo: () -> Unit,
    onDevEmailLogin: ((String, String) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    SdoContentFrame(modifier = modifier, maxContentWidth = 640.dp) {
        LoginScreen(
            state = authState,
            allowDemo = allowDemo,
            onGoogleLogin = onGoogleLogin,
            onDemo = onDemo,
            onDevEmailLogin = onDevEmailLogin,
        )
    }
}

private fun purgeDeletedCharacterFromBackStack(backStack: List<String>, deletedId: String): List<String> =
    ArrayList(
        backStack.map { entry ->
            val parts = entry.split('|')
            if (parts.getOrNull(1) == deletedId) {
                "${parts.getOrNull(0).orEmpty()}||${parts.getOrNull(2).orEmpty()}"
            } else {
                entry
            }
        },
    )

private fun SdoShellData.syncIndicator(sheetId: String? = null): SyncIndicator {
    val status = sheetSyncStatus
    val needsAttention = if (sheetId == null) {
        status.hasActionRequired || syncFailure != null || saveErrors.isNotEmpty()
    } else {
        sheetId in status.stalledSheets || sheetId in status.problemSheets || saveErrors[sheetId] != null
    }
    val active = if (sheetId == null) status.isSyncing else sheetId in status.transferringSheets
    val queued = if (sheetId == null) status.totalQueuedCount > 0 else sheetId in status.queuedSheets
    return when {
        needsAttention -> SyncIndicator.ATTENTION
        offlineReadOnly -> SyncIndicator.OFFLINE
        active -> SyncIndicator.ACTIVE
        queued -> SyncIndicator.LOCAL
        else -> SyncIndicator.SAVED
    }
}

@Composable
private fun SdoAppLifecycleEffects(
    surface: AppSurface,
    selectedId: String?,
    selectedCampaignId: String?,
    authenticatedSession: UserSession?,
    appSession: UserSession?,
    demo: Boolean,
    autoSync: Boolean,
    campaigns: List<Campaign>,
    memberships: List<CampaignMember>,
    message: String?,
    snackbar: SnackbarHostState,
    isChangingConfigurations: () -> Boolean,
    onClearJournal: () -> Unit,
    onBindJournal: (UserSession, Campaign?, Boolean) -> Unit,
    onSyncSession: (UserSession?, Boolean, Boolean) -> Unit,
    onSetSheetPresence: (Boolean, String?) -> Unit,
    onClearFieldPresence: (String) -> Unit,
    onForeground: () -> Unit,
    onBackground: (Boolean) -> Unit,
    onDismissMessage: () -> Unit,
) {
    val latestClearJournal by rememberUpdatedState(onClearJournal)
    val latestBindJournal by rememberUpdatedState(onBindJournal)
    val latestSyncSession by rememberUpdatedState(onSyncSession)
    val latestSetSheetPresence by rememberUpdatedState(onSetSheetPresence)
    val latestClearFieldPresence by rememberUpdatedState(onClearFieldPresence)
    val latestForeground by rememberUpdatedState(onForeground)
    val latestBackground by rememberUpdatedState(onBackground)
    val latestDismissMessage by rememberUpdatedState(onDismissMessage)
    val latestChangingConfigs by rememberUpdatedState(isChangingConfigurations)

    LaunchedEffect(surface, selectedCampaignId, appSession?.uid, campaigns, memberships) {
        if (appSession == null) {
            latestClearJournal()
            return@LaunchedEffect
        }
        if (surface == AppSurface.JOURNAL) {
            val selectedCampaign = campaigns.firstOrNull { it.id == selectedCampaignId }
            val isActiveMember = selectedCampaign != null &&
                memberships.any { it.campaignId == selectedCampaign.id && it.isActive }
            latestBindJournal(appSession, selectedCampaign, isActiveMember)
        }
    }
    LaunchedEffect(authenticatedSession, demo, autoSync) {
        latestSyncSession(authenticatedSession, demo, autoSync)
    }
    LaunchedEffect(surface, selectedId, appSession?.uid) {
        latestSetSheetPresence(surface == AppSurface.SHEET && appSession != null, selectedId)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        latestForeground()
        latestSetSheetPresence(surface == AppSurface.SHEET && appSession != null, selectedId)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        if (surface == AppSurface.SHEET) selectedId?.let(latestClearFieldPresence)
        latestSetSheetPresence(false, null)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        latestBackground(latestChangingConfigs())
    }
    LaunchedEffect(surface) { snackbar.currentSnackbarData?.dismiss() }
    LaunchedEffect(message) {
        message?.let {
            try {
                snackbar.showSnackbar(it)
            } finally {
                latestDismissMessage()
            }
        }
    }
}

@Composable
private fun SdoAuthenticatedShell(
    nav: SdoNavigationState,
    data: SdoShellData,
    callbacks: SdoShellCallbacks,
    appContext: Context,
    snackbar: SnackbarHostState,
    screenState: SaveableStateHolder,
    modifier: Modifier = Modifier,
) {
    val wide = LocalSdoUseNavigationRail.current
    val navItems = buildSdoNavigationItems(nav.surface) { target, charId ->
        callbacks.onNavigate(target, charId, null)
    }

    val showBottomBar = !wide && nav.surface != AppSurface.SHEET

    Row(modifier.fillMaxSize()) {
        if (wide) SdoNavigationRail(navItems)
        Column(Modifier.weight(1f).fillMaxSize()) {
            SdoShellTopStatusRow(
                nav = nav,
                data = data,
                onSyncClick = {
                    if (data.hasAccessDeniedDraft) callbacks.onReviewDeniedDraft() else callbacks.onSync()
                },
            )
            SdoContentFrame(
                Modifier
                    .weight(1f)
                    .consumeShellChromeInsets(showBottomBar),
            ) {
                screenState.SaveableStateProvider(nav.screenKey(data.session.uid)) {
                    SdoSurfaceContent(
                        nav = nav,
                        data = data,
                        callbacks = callbacks,
                        appContext = appContext,
                        snackbar = snackbar,
                    )
                }
            }
            if (showBottomBar) SdoNavigationBar(navItems)
        }
    }
}

@Composable
private fun Modifier.consumeShellChromeInsets(consumeBottomBar: Boolean): Modifier {
    val consumed = consumeWindowInsets(WindowInsets.statusBars)
    return if (consumeBottomBar) consumed.consumeWindowInsets(WindowInsets.navigationBars) else consumed
}

@Composable
private fun SdoShellTopStatusRow(
    nav: SdoNavigationState,
    data: SdoShellData,
    onSyncClick: () -> Unit,
) {
    val sheetAccess = resolveActiveSheetAccessBadge(nav, data)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(androidx.compose.material3.MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 2.dp),
        horizontalArrangement = if (sheetAccess != null) Arrangement.SpaceBetween else Arrangement.End,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (sheetAccess != null) {
            val (label, restricted) = sheetAccess
            TelemetryTag(
                text = label,
                color = if (restricted) androidx.compose.material3.MaterialTheme.colorScheme.error else androidx.compose.material3.MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
            )
        }
        SdoGlobalSyncStatusPill(
            status = data.syncIndicator(),
            onClick = onSyncClick,
        )
    }
}

private fun resolveActiveSheetAccessBadge(
    nav: SdoNavigationState,
    data: SdoShellData,
): Pair<String, Boolean>? {
    if (nav.surface != AppSurface.SHEET) return null
    val character = data.characters.firstOrNull { it.id == nav.selectedId } ?: return null
    val campaign = data.campaigns.firstOrNull { it.id == normalizeCampaignId(character.campaignId) }
    val readOnly = (campaign?.isArchived == true && !data.session.isAdmin) ||
        (data.offlineReadOnly && character.id !in data.offlineEditableIds)
    val isHistorian = data.session.isAdmin || campaign?.ownerId == data.session.uid
    val label = sheetAccessSubtitle(character, data.session, readOnly, isHistorian)
    return label to (readOnly || character.isLocked)
}

private fun buildSdoNavigationItems(
    surface: AppSurface,
    onNavigate: (AppSurface, String?) -> Unit,
): List<SdoNavigationItem> = buildList {
    val sheets = surface in setOf(AppSurface.DASHBOARD, AppSurface.SHEET, AppSurface.SESSION)
    val campaigns = surface in setOf(AppSurface.CAMPAIGNS, AppSurface.HISTORIAN, AppSurface.JOURNAL)
    add(SdoNavigationItem("Fichas", sheets, Icons.Default.Home) { onNavigate(AppSurface.DASHBOARD, null) })
    add(SdoNavigationItem("Campanhas", campaigns, Icons.Default.Groups) { onNavigate(AppSurface.CAMPAIGNS, null) })
    add(SdoNavigationItem("Compêndio", surface == AppSurface.LIBRARY, Icons.AutoMirrored.Filled.MenuBook) { onNavigate(AppSurface.LIBRARY, null) })
    add(SdoNavigationItem("Configurações", surface == AppSurface.SETTINGS, Icons.Default.Settings) { onNavigate(AppSurface.SETTINGS, null) })
}

@Composable
private fun SdoSurfaceContent(
    nav: SdoNavigationState,
    data: SdoShellData,
    callbacks: SdoShellCallbacks,
    appContext: Context,
    snackbar: SnackbarHostState,
) {
    when (nav.surface) {
        AppSurface.DASHBOARD, AppSurface.CAMPAIGNS ->
            SdoDashboardSurface(data, callbacks, snackbar, campaignsOnly = nav.surface == AppSurface.CAMPAIGNS)
        AppSurface.SHEET -> SdoSheetSurface(nav, data, callbacks, appContext, snackbar)
        AppSurface.SESSION -> SdoSessionSurface(nav, data, callbacks)
        AppSurface.HISTORIAN -> SdoHistorianSurface(data, callbacks, nav.selectedCampaignId, snackbar)
        AppSurface.JOURNAL -> SdoJournalSurface(data, callbacks)
        AppSurface.LIBRARY -> LibraryScreen(
            campaigns = data.campaigns,
            characters = data.characters,
            catalog = data.libraryState.catalog,
            campaignLibrary = data.libraryState.campaignLibrary,
            audit = data.libraryState.audit,
            session = data.session,
            memberships = data.memberships,
            loadDeityDetail = callbacks.loadDeityDetail,
            onBack = callbacks.onGoBack,
        )
        AppSurface.SETTINGS -> SettingsScreen(
            preferences = data.preferences,
            onPreferencesChange = callbacks.onPreferencesChange,
            onBack = callbacks.onGoBack,
        )
    }
}

@Composable
private fun SdoDashboardSurface(
    data: SdoShellData,
    callbacks: SdoShellCallbacks,
    snackbar: SnackbarHostState,
    campaignsOnly: Boolean,
) {
    val visibleDeliveries = if (data.preferences.notifications) {
        data.deliveries.filter { it.recipientId == data.session.uid }
    } else {
        emptyList()
    }
    DashboardScreen(
        campaignsOnly = campaignsOnly,
        onManageCampaign = { campaign -> callbacks.onNavigate(AppSurface.HISTORIAN, null, campaign.id) },
        characters = data.characters,
        campaigns = data.campaigns,
        memberships = data.memberships,
        campaignInvites = data.campaignInvites,
        campaignMembers = data.campaignMembers,
        owners = data.owners,
        session = data.session,
        cloudSyncing = data.syncIndicator() == SyncIndicator.ACTIVE,
        compactCards = data.preferences.compactCards,
        collapseCampaignCards = data.preferences.collapseLongSections,
        showArchivedCampaigns = data.preferences.showArchivedCampaigns,
        invitePreview = data.invitePreview,
        snackbarHost = { SnackbarHost(snackbar) },
        onAdd = callbacks.onAdd,
        onAddToCampaign = callbacks.onAddToCampaign,
        onLinkCharacter = callbacks.onLinkCharacter,
        onUnlinkCharacter = callbacks.onUnlinkCharacter,
        onOpen = { callbacks.onNavigate(AppSurface.SHEET, it, null) },
        onOwnerTransfer = callbacks.onTransferOwner,
        onCreateCampaign = callbacks.onCreateCampaign,
        onArchiveCampaign = callbacks.onArchiveCampaign,
        onDeleteCampaign = callbacks.onDeleteCampaign,
        onLeaveCampaign = callbacks.onLeaveCampaign,
        onOpenJournal = { campaign -> callbacks.onNavigate(AppSurface.JOURNAL, null, campaign.id) },
        onPreviewInvite = callbacks.onPreviewInvite,
        onAcceptInvite = callbacks.onAcceptInvite,
        onDismissInvitePreview = callbacks.onDismissInvitePreview,
        onOpenSettings = { callbacks.onNavigate(AppSurface.SETTINGS, null, null) },
        deliveries = visibleDeliveries,
        onRespondDelivery = callbacks.onRespondDelivery,
        onLogout = callbacks.onLogout,
    )
}

@Composable
private fun SdoSheetSurface(
    nav: SdoNavigationState,
    data: SdoShellData,
    callbacks: SdoShellCallbacks,
    appContext: Context,
    snackbar: SnackbarHostState,
) {
    val selectedCharacter = data.characters.firstOrNull { it.id == nav.selectedId }
    val selectedCampaignId = normalizeCampaignId(selectedCharacter?.campaignId.orEmpty())
    val selectedCampaign = data.campaigns.firstOrNull { it.id == selectedCampaignId }
    val sheetReadOnlyOffline = data.offlineReadOnly && nav.selectedId !in data.offlineEditableIds
    val archived = selectedCampaign?.isArchived == true
    val isCampaignHistorian = data.session.isAdmin || selectedCampaign?.ownerId == data.session.uid
    val isCampaignResponsible = data.session.isAdmin ||
        (selectedCampaign?.isDeleted == false && selectedCampaign.ownerId == data.session.uid)
    val openJournalAction: (() -> Unit)? = selectedCharacter?.let { character ->
        val cid = normalizeCampaignId(character.campaignId)
        if (data.campaigns.any { it.id == cid }) {
            { callbacks.onNavigate(AppSurface.JOURNAL, nav.selectedId, cid) }
        } else {
            null
        }
    }

    CharacterSheetScreen(
        loadDeityDetail = callbacks.loadDeityDetail,
        character = selectedCharacter,
        characters = data.characters,
        saveError = data.saveErrors[selectedCharacter?.id],
        syncIndicator = data.syncIndicator(selectedCharacter?.id),
        fieldPresence = data.fieldPresence,
        onFieldFocus = { field, focused ->
            if (nav.surface == AppSurface.SHEET || !focused) {
                nav.selectedId?.let { callbacks.onFieldFocus(it, field, focused) }
            }
        },
        session = data.session,
        catalog = data.catalog,
        readOnly = (archived && !data.session.isAdmin) || sheetReadOnlyOffline,
        accessBadgeHandledByShell = true,
        isCampaignHistorian = isCampaignHistorian,
        isCampaignResponsible = isCampaignResponsible,
        snackbarHost = { SnackbarHost(snackbar) },
        onBack = callbacks.onGoBack,
        onClose = {
            callbacks.onCloseCharacter(it)
            callbacks.onGoBack()
        },
        onOpenSession = {
            callbacks.onNavigate(AppSurface.SESSION, it, null)
        },
        onOpenJournal = openJournalAction,
        onSave = callbacks.onSave,
        onAutosave = callbacks.onAutosave,
        onImportAchievementIcon = { uri, callback -> callbacks.onImportAchievementIcon(appContext, uri, callback) },
        onPlayerLock = callbacks.onPlayerLock,
        onHistorianLock = callbacks.onHistorianLock,
        onDelete = callbacks.onDeleteCharacter,
    )
}

@Composable
private fun SdoSessionSurface(
    nav: SdoNavigationState,
    data: SdoShellData,
    callbacks: SdoShellCallbacks,
) {
    val selectedCharacter = data.characters.firstOrNull { it.id == nav.selectedId }
    val selectedCampaign = data.campaigns.firstOrNull {
        it.id == normalizeCampaignId(selectedCharacter?.campaignId.orEmpty())
    }
    val sheetReadOnlyOffline = data.offlineReadOnly && nav.selectedId !in data.offlineEditableIds
    val archived = selectedCampaign?.isArchived == true
    val isCampaignHistorian = selectedCampaign?.isArchived == false &&
        selectedCampaign.ownerId == data.session.uid
    val canEdit = selectedCharacter != null &&
        CharacterAccessPolicy.canEdit(data.session, selectedCharacter, isCampaignHistorian)

    SessionModeScreen(
        characters = data.characters,
        selectedId = nav.selectedId,
        compact = data.preferences.density == SdoContentDensity.COMPACT,
        readOnly = !canEdit || (archived && !data.session.isAdmin) || sheetReadOnlyOffline,
        onSelect = { callbacks.onNavigate(AppSurface.SESSION, it, null) },
        onOpenSheet = { callbacks.onNavigate(AppSurface.SHEET, it, null) },
        canOpenJournal = { character ->
            data.campaigns.any { it.id == normalizeCampaignId(character.campaignId) }
        },
        onOpenJournal = { character ->
            val cid = normalizeCampaignId(character.campaignId)
            if (data.campaigns.any { it.id == cid }) {
                callbacks.onNavigate(AppSurface.JOURNAL, character.id, cid)
            }
        },
        onCommand = callbacks.onApplySessionCommand,
        onInventoryStateChange = callbacks.onChangeItemState,
        onToggleAbilityFavorite = { targetCharacter, abilityId ->
            val updated = targetCharacter.withCanonicalAbilityFavoriteToggled(abilityId)
            if (updated !== targetCharacter) callbacks.onAutosave(updated)
        },
        catalog = data.catalog,
        onUpdateCharacter = callbacks.onAutosave,
        onBack = callbacks.onGoBack,
    )
}

@Composable
private fun SdoHistorianSurface(
    data: SdoShellData,
    callbacks: SdoShellCallbacks,
    campaignId: String?,
    snackbar: SnackbarHostState,
) {
    val campaign = data.campaigns.firstOrNull {
        it.id == campaignId && !it.isDeleted && CharacterAccessPolicy.canManageSharing(data.session, it.ownerId == data.session.uid)
    }
    if (campaign == null) {
        SdoDashboardSurface(data, callbacks, snackbar, campaignsOnly = true)
        return
    }
    HistorianDashboardScreen(
        session = data.session,
        selectedCampaign = campaign,
        characters = data.characters,
        catalog = data.catalog,
        audit = data.audit,
        library = data.campaignLibrary,
        deliveries = data.deliveries,
        alertSettings = data.alertSettings,
        readOnly = data.offlineReadOnly,
        offlineEditableIds = data.offlineEditableIds,
        onApplyCommand = callbacks.onApplySessionCommand,
        onSaveCharacter = callbacks.onSave,
        onSaveLibrary = callbacks.onSaveLibrary,
        onDuplicateLibrary = callbacks.onDuplicateLibrary,
        onArchiveLibrary = callbacks.onArchiveLibrary,
        onDeliverLibrary = callbacks.onDeliverLibrary,
        onSaveAlertSettings = callbacks.onSaveAlertSettings,
        loadDeityDetail = callbacks.loadDeityDetail,
        onOpenSession = { callbacks.onNavigate(AppSurface.SESSION, it, null) },
        onOpenSheet = { callbacks.onNavigate(AppSurface.SHEET, it, null) },
        onBack = callbacks.onGoBack,
    )
}

@Composable
private fun SdoJournalSurface(
    data: SdoShellData,
    callbacks: SdoShellCallbacks,
) {
    JournalScreen(
        state = data.journalState,
        onRetry = callbacks.onJournalRetry,
        onOpenEntry = callbacks.onJournalOpenEntry,
        onNewEntry = callbacks.onJournalNewEntry,
        onEditEntry = callbacks.onJournalEditEntry,
        onUpdateDraft = callbacks.onJournalUpdateDraft,
        onSaveDraft = callbacks.onJournalSaveDraft,
        onReloadConflict = callbacks.onJournalReloadConflict,
        onRequestReplaceConflict = callbacks.onJournalRequestReplaceConflict,
        onDismissReplaceConflict = callbacks.onJournalDismissReplaceConflict,
        onConfirmReplaceConflict = callbacks.onJournalConfirmReplaceConflict,
        onRequestDelete = callbacks.onJournalRequestDelete,
        onDismissDelete = callbacks.onJournalDismissDelete,
        onConfirmDelete = callbacks.onJournalConfirmDelete,
        onBack = callbacks.onJournalBack,
        onDismissDiscard = callbacks.onJournalDismissDiscard,
        onConfirmDiscard = callbacks.onJournalConfirmDiscard,
    )
}

@Composable
private fun SdoSyncModalDialogs(
    characters: List<Character>,
    activeSheetConflict: SheetConflictItem?,
    activeLegacyConflict: CharacterSyncConflict?,
    activeDeniedIntent: SheetIntent?,
    reviewingDeniedDraft: Boolean,
    onResolveSheetConflict: (SheetConflictItem, Boolean, String?) -> Unit,
    onDiscardDraft: (String) -> Unit,
    onResolveLegacyConflict: (CharacterSyncConflict, Set<String>) -> Unit,
    onRetryDeniedDraft: (SheetIntent) -> Unit,
    onDiscardDeniedDraft: (SheetIntent) -> Unit,
    onDismissDeniedDialog: () -> Unit,
) {
    when {
        activeSheetConflict != null -> CharacterConflictDialog(
            conflict = activeSheetConflict,
            characterName = characters.firstOrNull { it.id == activeSheetConflict.sheetId }?.name.orEmpty(),
            onResolve = { useRemote, customValueJson ->
                onResolveSheetConflict(activeSheetConflict, useRemote, customValueJson)
            },
            onDiscard = { onDiscardDraft(activeSheetConflict.operationId) },
        )
        activeLegacyConflict != null -> CharacterConflictDialog(
            conflict = activeLegacyConflict,
            onResolve = { remoteFieldIds -> onResolveLegacyConflict(activeLegacyConflict, remoteFieldIds) },
        )
        reviewingDeniedDraft && activeDeniedIntent != null -> AccessDeniedDraftDialog(
            intent = activeDeniedIntent,
            characterName = characters.firstOrNull { it.id == activeDeniedIntent.sheetId }?.name.orEmpty(),
            onRetry = { onRetryDeniedDraft(activeDeniedIntent) },
            onDiscard = { onDiscardDeniedDraft(activeDeniedIntent) },
            onDismiss = onDismissDeniedDialog,
        )
    }
}
