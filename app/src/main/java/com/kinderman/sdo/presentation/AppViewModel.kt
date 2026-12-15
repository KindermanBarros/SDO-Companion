package com.kinderman.sdo.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinderman.sdo.domain.model.AppDispatchers
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.domain.model.CampaignInvitePreview
import com.kinderman.sdo.domain.model.CampaignMember
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterSyncConflict
import com.kinderman.sdo.domain.model.DeityDetailView
import com.kinderman.sdo.domain.model.SessionCommand
import com.kinderman.sdo.domain.model.SheetSyncStatus
import com.kinderman.sdo.domain.model.UserRole
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.repository.AlwaysOnlineConnectivityMonitor
import com.kinderman.sdo.domain.repository.CampaignRepository
import com.kinderman.sdo.domain.repository.CatalogRepository
import com.kinderman.sdo.domain.repository.CharacterRepository
import com.kinderman.sdo.domain.repository.ConnectivityMonitor
import com.kinderman.sdo.domain.repository.DeityRepository
import com.kinderman.sdo.domain.repository.OperationsRepository
import com.kinderman.sdo.domain.repository.OwnerRepository
import com.kinderman.sdo.domain.usecase.DeleteCharacter
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class CharacterLoadState(
    val initialLoading: Boolean = false,
    val syncing: Boolean = false,
    val cloudSyncing: Boolean = false,
)

internal enum class RemoteSyncTrigger { MANUAL, EDITING_IDLE, APP_FOREGROUND, APP_BACKGROUND, SHEET_CLOSED }

internal fun shouldRunRemoteSync(automaticSync: Boolean, trigger: RemoteSyncTrigger): Boolean =
    trigger == RemoteSyncTrigger.MANUAL || automaticSync

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class AppViewModel(
    private val repository: CharacterRepository,
    ownerRepository: OwnerRepository,
    catalogRepository: CatalogRepository,
    private val campaignRepository: CampaignRepository,
    private val operationsRepository: OperationsRepository,
    private val connectivityMonitor: ConnectivityMonitor = AlwaysOnlineConnectivityMonitor,
    private val externalScope: CoroutineScope? = null,
    cloudSyncPulseMs: Long = 800L,
    autosaveDebounceMs: Long = 0L,
    editingIdleSyncDelayMs: Long = 1_200L,
    private val deityRepository: DeityRepository? = null,
    dispatchers: AppDispatchers? = null,
) : ViewModel() {
    @Inject
    constructor(
        repository: CharacterRepository,
        ownerRepository: OwnerRepository,
        catalogRepository: CatalogRepository,
        campaignRepository: CampaignRepository,
        operationsRepository: OperationsRepository,
        connectivityMonitor: ConnectivityMonitor,
        deityRepository: DeityRepository,
        dispatchers: AppDispatchers,
    ) : this(
        repository = repository,
        ownerRepository = ownerRepository,
        catalogRepository = catalogRepository,
        campaignRepository = campaignRepository,
        operationsRepository = operationsRepository,
        connectivityMonitor = connectivityMonitor,
        externalScope = null,
        cloudSyncPulseMs = 800L,
        autosaveDebounceMs = 0L,
        editingIdleSyncDelayMs = 1_200L,
        deityRepository = deityRepository,
        dispatchers = dispatchers,
    )

    private val scope: CoroutineScope
        get() = externalScope ?: viewModelScope
    private val deleteCharacter = DeleteCharacter(repository)
    private val currentSession = MutableStateFlow<UserSession?>(null)
    private val _message = MutableStateFlow<String?>(null)
    private val _loadState = MutableStateFlow(CharacterLoadState())
    private val _conflicts = MutableStateFlow<List<CharacterSyncConflict>>(emptyList())
    private val _invitePreview = MutableStateFlow<CampaignInvitePreview?>(null)
    private val _syncFailure = MutableStateFlow<String?>(null)
    private val _saveErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    private val appVisibility = AppVisibility()
    private val focusedSheetFields = mutableMapOf<String, MutableSet<String>>()
    private val deityCacheMutex = Mutex()
    private var isSheetSurfaceActive = false
    private var activePresenceCharacterId: String? = null

    val session = currentSession.asStateFlow()
    val isOnline = connectivityMonitor.isOnline
    val isOfflineReadOnly = combine(currentSession, connectivityMonitor.isOnline) { session, online ->
        session != null && session.uid != DEMO_USER_ID && !online
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), false)
    val syncFailure = _syncFailure.asStateFlow()
    val saveErrors = _saveErrors.asStateFlow()
    val message = _message.asStateFlow()
    val loadState = _loadState.asStateFlow()
    val conflicts = _conflicts.asStateFlow()
    val invitePreview = _invitePreview.asStateFlow()

    val sheetSyncStatus = currentSession.flatMapLatest { session ->
        session?.let(repository::observeSyncStatus) ?: flowOf(SheetSyncStatus())
    }.catch { emit(SheetSyncStatus()) }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), SheetSyncStatus())

    val sheetIntents = currentSession.flatMapLatest { session ->
        session?.let(repository::observeIntents) ?: flowOf(emptyList())
    }.catch { emit(emptyList()) }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sheetConflicts = currentSession.flatMapLatest { session ->
        session?.let(repository::observeConflicts) ?: flowOf(emptyList())
    }.catch { emit(emptyList()) }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val offlineEditableIds = currentSession.flatMapLatest { session ->
        session?.let(repository::observeOfflineEditableIds) ?: flowOf(emptySet())
    }.catch { emit(emptySet()) }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val catalog = catalogRepository.observe()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val campaigns = currentSession.flatMapLatest { session ->
        session?.let(campaignRepository::observe) ?: flowOf(emptyList())
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val characters = currentSession.flatMapLatest { session ->
        session?.let(repository::observe) ?: flowOf(emptyList())
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val memberships = currentSession.flatMapLatest { session ->
        session?.let(campaignRepository::observeMemberships) ?: flowOf(emptyList())
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList<CampaignMember>())

    val campaignInvites = campaignRepository.observeAllInvites()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val owners = currentSession.flatMapLatest { session ->
        if (session?.isAdmin == true) ownerRepository.observe() else flowOf(emptyList())
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val campaignMembers = campaigns.flatMapLatest { values ->
        if (values.isEmpty()) flowOf(emptyList())
        else combine(values.map { campaignRepository.observeMembers(it.id) }) { groups -> groups.flatMap { it } }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList<CampaignMember>())

    private val accessibleCampaignIds = campaigns.map { values ->
        values.filterNot(Campaign::isDeleted).mapTo(linkedSetOf(), Campaign::id)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val manageableCampaignIds = combine(currentSession, campaigns) { session, values ->
        if (session == null) emptySet() else values.filter { campaign ->
            session.isAdmin || campaign.ownerId == session.uid
        }.mapTo(linkedSetOf(), Campaign::id)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val audit = accessibleCampaignIds.flatMapLatest(operationsRepository::observeAudit)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val library = accessibleCampaignIds.flatMapLatest(operationsRepository::observeLibrary)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val deliveries = combine(currentSession, manageableCampaignIds) { session, ids -> session to ids }
        .flatMapLatest { (session, ids) -> session?.let { operationsRepository.observeDeliveries(it, ids) } ?: flowOf(emptyList()) }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val alertSettings = manageableCampaignIds.flatMapLatest(operationsRepository::observeAlertSettings)
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val syncCoordinator = AppSyncCoordinator(
        scope = scope,
        repository = repository,
        ownerRepository = ownerRepository,
        campaignRepository = campaignRepository,
        operationsRepository = operationsRepository,
        connectivityMonitor = connectivityMonitor,
        currentSession = currentSession,
        accessibleCampaignIds = accessibleCampaignIds,
        manageableCampaignIds = manageableCampaignIds,
        loadState = _loadState,
        conflicts = _conflicts,
        syncFailure = _syncFailure,
        saveErrors = _saveErrors,
        message = _message,
        cloudSyncPulseMs = cloudSyncPulseMs,
        autosaveDebounceMs = autosaveDebounceMs,
        editingIdleSyncDelayMs = editingIdleSyncDelayMs,
    )

    val ops: AppOperationsCoordinator = AppOperationsCoordinator(
        scope = scope,
        repository = repository,
        campaignRepository = campaignRepository,
        operationsRepository = operationsRepository,
        dispatchers = dispatchers,
        currentSession = currentSession,
        characters = characters,
        campaigns = campaigns,
        conflicts = _conflicts,
        invitePreview = _invitePreview,
        message = _message,
        ensureOnlineForMutation = ::ensureOnlineForMutation,
        ensureSheetMutation = ::ensureSheetMutation,
        onSaveCharacter = ::save,
        runAction = ::runAction,
        runCharacterAction = ::runCharacterAction,
        isAutomaticSync = { syncCoordinator.automaticSync },
        triggerFullSync = { syncCoordinator.startSync(initial = false) },
        triggerCharacterSync = { syncCoordinator.startCharacterSync(it) },
    )

    val deityDetailLoader: suspend (String, String?) -> DeityDetailView? = ::fetchDeityDetail

    init {
        var wasOnline = connectivityMonitor.isOnline.value
        connectivityMonitor.isOnline
            .onEach { online ->
                syncCoordinator.handleConnectivityChange(wasOnline, online)
                wasOnline = online
            }
            .launchIn(scope)

        combine(currentSession, accessibleCampaignIds, connectivityMonitor.isOnline) { session, ids, online ->
            Triple(session, ids, online)
        }
            .flatMapLatest { (session, ids, online) ->
                if (session == null || session.uid == DEMO_USER_ID || !online) emptyFlow()
                else repository.observeRemoteChanges(session, ids).catch { /* Ignore listener errors */ }
            }
            .onEach(syncCoordinator::handleRemoteSyncEvent)
            .launchIn(scope)
    }

    fun observeFieldPresence(characterId: String) =
        if (characterId.isBlank()) {
            flowOf(emptyMap())
        } else {
            currentSession.flatMapLatest { session ->
                session?.let { repository.observeFieldPresence(it, characterId) } ?: flowOf(emptyMap())
            }.catch { emit(emptyMap()) }
        }

    fun observeOpenSheet(characterId: String) = repository.observeOne(characterId)
        .catch { emit(null) }

    fun setSheetPresenceActive(active: Boolean, characterId: String? = null) {
        val nextId = if (active) characterId?.takeIf(String::isNotBlank) else null
        val previousId = activePresenceCharacterId
        if (previousId != null && (!active || previousId != nextId)) {
            focusedSheetFields.remove(previousId)
            clearFieldPresenceInternal(previousId)
            if (syncCoordinator.hasPendingAutosave(previousId)) {
                syncCoordinator.flushPendingAutosaveAsync(previousId, scheduleRemote = true)
            }
        }
        isSheetSurfaceActive = active
        activePresenceCharacterId = nextId
    }

    fun setFieldPresence(characterId: String, fieldKey: String?, active: Boolean) {
        if (characterId.isBlank() || shouldIgnoreActivePresence(active, characterId)) return
        updateFocusedFieldsState(characterId, fieldKey, active)
        val session = currentSession.value ?: return
        updateActivePresenceCharacter(characterId, fieldKey, active)
        publishFieldPresence(session, characterId, fieldKey, active)
    }

    fun setSession(session: UserSession) {
        if (currentSession.value == session) return
        resetTransientState()
        _conflicts.value = emptyList()
        _invitePreview.value = null
        _syncFailure.value = null
        _saveErrors.value = emptyMap()
        currentSession.value = session
        refreshDeityCacheOwner()
        if (shouldRunRemoteSync(syncCoordinator.automaticSync, RemoteSyncTrigger.APP_FOREGROUND)) {
            syncCoordinator.startSync(initial = true)
        }
    }

    fun setDemoSession() = setSession(UserSession(DEMO_USER_ID, "", "Modo local", UserRole.USER))

    fun setAutomaticSync(enabled: Boolean) = syncCoordinator.setAutomaticSync(enabled)

    fun clearSession() {
        resetTransientState()
        currentSession.value = null
        refreshDeityCacheOwner()
        _message.value = null
        _conflicts.value = emptyList()
        _invitePreview.value = null
        _syncFailure.value = null
        _saveErrors.value = emptyMap()
        _loadState.value = CharacterLoadState()
    }

    fun save(character: Character) {
        if (!ensureSheetMutation(character)) return
        focusedSheetFields.remove(character.id)
        syncCoordinator.saveImmediate(character)
    }

    fun autosave(character: Character) {
        if (!ensureSheetMutation(character)) return
        val hasFocused = focusedSheetFields[character.id]?.isNotEmpty() == true
        syncCoordinator.queueAutosave(character, hasFocusedFields = hasFocused)
    }

    fun applySessionCommand(character: Character, command: SessionCommand) {
        if (!ensureSheetMutation(character)) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { operationsRepository.apply(session, character, command) }
                .onSuccess { if (it && syncCoordinator.automaticSync) syncCoordinator.startSync(initial = false) }
                .onFailure { _message.value = formatAppUserMessage(it, "Falha ao aplicar ação") }
        }
    }

    fun createCampaign(name: String, description: String) = runAction("Campanha criada") { session ->
        campaignRepository.create(session, name, description)
    }

    fun acceptCampaignInvite(code: String, character: Character?, createNewCharacter: Boolean) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching {
                val campaign = campaignRepository.joinByCode(session, code)
                val selectedCharacter = when {
                    createNewCharacter -> repository.create(session)
                    character != null -> character
                    else -> null
                }
                if (selectedCharacter != null) campaignRepository.linkCharacter(session, selectedCharacter, campaign)
            }.onSuccess {
                _invitePreview.value = null
                _message.value = "Entrada na campanha concluída"
                if (syncCoordinator.automaticSync) syncCoordinator.startSync(initial = false)
            }.onFailure { error ->
                _message.value = formatAppUserMessage(error, "Falha ao entrar na campanha")
            }
        }
    }

    fun linkCharacter(character: Character, campaign: Campaign) = runAction("Ficha vinculada à campanha") { session ->
        campaignRepository.linkCharacter(session, character, campaign)
    }

    fun unlinkCharacter(character: Character) = runAction("Ficha removida da campanha") { session ->
        campaignRepository.unlinkCharacter(session, character)
    }

    fun delete(character: Character) {
        focusedSheetFields.remove(character.id)
        syncCoordinator.cancelCharacterWork(character.id)
        _conflicts.value = _conflicts.value.filterNot { it.local.id == character.id }
        _saveErrors.value = _saveErrors.value - character.id
        runCharacterAction("Personagem removido") { session ->
            deleteCharacter(session, character)
            character.id
        }
    }

    fun dismissMessage() {
        _message.value = null
    }

    fun sync() {
        focusedSheetFields.clear()
        syncCoordinator.flushAndSync(RemoteSyncTrigger.MANUAL)
    }

    fun onAppForegrounded() {
        if (!appVisibility.started()) return
        if (shouldRunRemoteSync(syncCoordinator.automaticSync, RemoteSyncTrigger.APP_FOREGROUND)) {
            syncCoordinator.startSync(initial = false)
        }
    }

    fun onAppBackgrounded(changingConfiguration: Boolean = false) {
        if (!appVisibility.stopped(changingConfiguration)) return
        focusedSheetFields.clear()
        activePresenceCharacterId?.let { characterId ->
            clearFieldPresenceInternal(characterId)
            activePresenceCharacterId = null
        }
        syncCoordinator.flushAndSync(RemoteSyncTrigger.APP_BACKGROUND)
    }

    fun closeCharacter(character: Character) {
        focusedSheetFields.remove(character.id)
        if (isMutationBlockedOffline(currentSession.value) && character.id !in offlineEditableIds.value) {
            syncCoordinator.clearPendingOfflineClose(character.id)
            return
        }
        syncCoordinator.closeCharacter(character)
    }

    fun resolveIntentConflict(conflictId: String, useRemote: Boolean, customValueJson: String? = null) {
        val session = currentSession.value ?: return
        scope.launch {
            runCatching {
                repository.resolveIntentConflict(
                    session = session,
                    conflictId = conflictId,
                    useRemote = useRemote,
                    customValueJson = customValueJson,
                )
            }.onSuccess {
                _message.value = "Conflito resolvido"
                if (syncCoordinator.automaticSync) syncCoordinator.startSync(initial = false)
            }.onFailure { error ->
                if (error is CancellationException) throw error
                _message.value = formatAppUserMessage(error, "Falha ao resolver conflito")
            }
        }
    }

    fun retryAccessDeniedDraft(intentId: String) {
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { repository.retryAccessDeniedDraft(session, intentId) }
                .onSuccess {
                    _message.value = "Reenvio do rascunho agendado"
                    if (syncCoordinator.automaticSync) syncCoordinator.startSync(initial = false)
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    _message.value = formatAppUserMessage(error, "Falha ao reenviar rascunho")
                }
        }
    }

    fun discardDraft(intentId: String) {
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { repository.discardDraft(session, intentId) }
                .onSuccess { _message.value = "Rascunho descartado" }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    _message.value = formatAppUserMessage(error, "Falha ao descartar rascunho")
                }
        }
    }

    private fun resetTransientState() {
        focusedSheetFields.clear()
        syncCoordinator.resetAll()
        isSheetSurfaceActive = false
        activePresenceCharacterId = null
    }

    private suspend fun fetchDeityDetail(deityId: String, campaignId: String?) = deityCacheMutex.withLock {
        val viewer = currentSession.value
        val detail = deityRepository?.getDeityDetail(viewer, deityId, campaignId)
        detail.takeIf { currentSession.value == viewer }
    }

    private fun refreshDeityCacheOwner() {
        val deities = deityRepository ?: return
        scope.launch {
            deityCacheMutex.withLock { deities.clearUnauthorizedCaches(currentSession.value?.uid) }
        }
    }

    private fun shouldIgnoreActivePresence(active: Boolean, characterId: String): Boolean {
        if (!active) return false
        val switchedCharacter = activePresenceCharacterId != null && activePresenceCharacterId != characterId
        return !isSheetSurfaceActive || switchedCharacter
    }

    private fun updateFocusedFieldsState(characterId: String, fieldKey: String?, active: Boolean) {
        if (active) {
            if (!fieldKey.isNullOrBlank()) {
                focusedSheetFields.getOrPut(characterId) { linkedSetOf() }.add(fieldKey)
                syncCoordinator.cancelDebouncesForFocusedField(characterId)
            }
            return
        }
        clearFocusedFieldEntry(characterId, fieldKey)
        syncCoordinator.flushPendingAutosaveAsync(characterId, scheduleRemote = true)
    }

    private fun clearFocusedFieldEntry(characterId: String, fieldKey: String?) {
        if (fieldKey.isNullOrBlank()) {
            focusedSheetFields.remove(characterId)
            return
        }
        focusedSheetFields[characterId]?.let { fields ->
            fields.remove(fieldKey)
            if (fields.isEmpty()) focusedSheetFields.remove(characterId)
        }
    }

    private fun updateActivePresenceCharacter(characterId: String, fieldKey: String?, active: Boolean) {
        if (active) {
            activePresenceCharacterId = characterId
        } else if (activePresenceCharacterId == characterId && fieldKey == null) {
            activePresenceCharacterId = null
        }
    }

    private fun publishFieldPresence(session: UserSession, characterId: String, fieldKey: String?, active: Boolean) {
        scope.launch {
            runCatching { repository.setFieldPresence(session, characterId, fieldKey, active) }
                .onFailure { if (it is CancellationException) throw it }
        }
    }

    private fun clearFieldPresenceInternal(characterId: String) {
        val session = currentSession.value ?: return
        if (characterId.isBlank()) return
        scope.launch {
            runCatching { repository.setFieldPresence(session, characterId, null, false) }
                .onFailure { if (it is CancellationException) throw it }
        }
    }

    private fun runCharacterAction(success: String? = null, action: suspend (UserSession) -> String) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { action(session) }
                .onSuccess { characterId ->
                    if (success != null) _message.value = success
                    if (syncCoordinator.automaticSync) syncCoordinator.startCharacterSync(characterId)
                }
                .onFailure { _message.value = formatAppUserMessage(it, "Falha na operação") }
        }
    }

    private fun runAction(success: String? = null, action: suspend (UserSession) -> Unit) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { action(session) }
                .onSuccess {
                    if (success != null) _message.value = success
                    if (syncCoordinator.automaticSync) syncCoordinator.startSync(initial = false)
                }
                .onFailure { _message.value = formatAppUserMessage(it, "Falha na operação") }
        }
    }

    private fun isMutationBlockedOffline(session: UserSession?): Boolean =
        session != null && session.uid != DEMO_USER_ID && !connectivityMonitor.isOnline.value

    private fun ensureSheetMutation(character: Character): Boolean {
        val session = currentSession.value ?: return false
        if (!isMutationBlockedOffline(session) || character.id in offlineEditableIds.value) return true
        _message.value = "Conecte uma vez para preparar esta ficha para edição offline."
        return false
    }

    private fun ensureOnlineForMutation(): Boolean {
        val session = currentSession.value ?: return false
        if (isMutationBlockedOffline(session)) {
            _message.value = OFFLINE_READ_ONLY_MESSAGE
            return false
        }
        return true
    }

    companion object {
        const val DEMO_USER_ID = "demo-player"
        const val OFFLINE_READ_ONLY_MESSAGE =
            "Sem conexão. O aplicativo está em modo somente leitura; reconecte-se para editar."
    }
}
