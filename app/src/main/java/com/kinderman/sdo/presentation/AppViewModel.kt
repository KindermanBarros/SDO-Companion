package com.kinderman.sdo.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.domain.model.CampaignAlertSettings
import com.kinderman.sdo.domain.model.CampaignDelivery
import com.kinderman.sdo.domain.model.CampaignLibraryEntry
import com.kinderman.sdo.domain.model.CampaignInvitePreview
import com.kinderman.sdo.domain.model.CampaignMember
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetSyncStatus
import com.kinderman.sdo.domain.model.CharacterSyncConflict
import com.kinderman.sdo.domain.model.UserProfile
import com.kinderman.sdo.domain.model.UserRole
import com.kinderman.sdo.domain.repository.DeityRepository
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.SessionCommand
import com.kinderman.sdo.domain.model.InventoryState
import com.kinderman.sdo.domain.model.validInventoryStates
import com.kinderman.sdo.domain.model.withItemInventoryState
import com.kinderman.sdo.domain.repository.AlwaysOnlineConnectivityMonitor
import com.kinderman.sdo.domain.repository.CampaignRepository
import com.kinderman.sdo.domain.repository.CatalogRepository
import com.kinderman.sdo.domain.repository.CharacterRepository
import com.kinderman.sdo.domain.repository.ConnectivityMonitor
import com.kinderman.sdo.domain.repository.OwnerRepository
import com.kinderman.sdo.domain.repository.OperationsRepository
import com.kinderman.sdo.domain.repository.RemoteSyncEvent
import com.kinderman.sdo.domain.usecase.DeleteCharacter
import com.kinderman.sdo.domain.usecase.SaveCharacter
import com.kinderman.sdo.domain.usecase.SetHistorianLock
import com.kinderman.sdo.domain.usecase.SetPlayerLock
import com.kinderman.sdo.domain.usecase.TransferCharacterOwner
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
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
    private val ownerRepository: OwnerRepository,
    catalogRepository: CatalogRepository,
    private val campaignRepository: CampaignRepository,
    private val operationsRepository: OperationsRepository,
    private val connectivityMonitor: ConnectivityMonitor = AlwaysOnlineConnectivityMonitor,
    private val externalScope: CoroutineScope? = null,
    private val cloudSyncPulseMs: Long = 800L,
    private val autosaveDebounceMs: Long = 0L,
    private val editingIdleSyncDelayMs: Long = 1_200L,
    private val deityRepository: DeityRepository? = null,
    private val dispatchers: com.kinderman.sdo.domain.model.AppDispatchers? = null,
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
        dispatchers: com.kinderman.sdo.domain.model.AppDispatchers,
    ) : this(
        repository = repository,
        ownerRepository = ownerRepository,
        catalogRepository = catalogRepository,
        campaignRepository = campaignRepository,
        operationsRepository = operationsRepository,
        connectivityMonitor = connectivityMonitor,
        externalScope = null,
        deityRepository = deityRepository,
        dispatchers = dispatchers,
        cloudSyncPulseMs = 800L,
        autosaveDebounceMs = 0L,
        editingIdleSyncDelayMs = 1_200L,
    )
    private val scope: CoroutineScope
        get() = externalScope ?: viewModelScope
    private val saveCharacter = SaveCharacter(repository)
    private val deleteCharacter = DeleteCharacter(repository)
    private val setPlayerLock = SetPlayerLock(repository)
    private val setHistorianLock = SetHistorianLock(repository)
    private val transferCharacterOwner = TransferCharacterOwner(repository)
    private val currentSession = MutableStateFlow<UserSession?>(null)
    private val _message = MutableStateFlow<String?>(null)
    private val _loadState = MutableStateFlow(CharacterLoadState())
    private val _conflicts = MutableStateFlow<List<CharacterSyncConflict>>(emptyList())
    private val _invitePreview = MutableStateFlow<CampaignInvitePreview?>(null)
    private var syncJob: Job? = null
    private var syncRequested = false
    private var automaticSync = true
    private val appVisibility = AppVisibility()
    private var lastSyncFailure: String? = null
    private val localSaveMutex = Mutex()
    private val autosaveJobs = mutableMapOf<String, Job>()
    private val pendingAutosaves = mutableMapOf<String, Character>()
    private val remoteSyncDebounceJobs = mutableMapOf<String, Job>()
    private val characterSyncJobs = mutableMapOf<String, Job>()
    private val characterSyncRerunPullRemote = mutableMapOf<String, Boolean>()
    private val focusedSheetFields = mutableMapOf<String, MutableSet<String>>()
    private var cloudSyncPulseJob: Job? = null
    private var isSheetSurfaceActive = false
    private var activePresenceCharacterId: String? = null

    val session = currentSession.asStateFlow()
    val isOnline = connectivityMonitor.isOnline
    val isOfflineReadOnly = combine(currentSession, connectivityMonitor.isOnline) { session, online ->
        session != null && session.uid != DEMO_USER_ID && !online
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), false)
    private val _syncFailure = MutableStateFlow<String?>(null)
    val syncFailure = _syncFailure.asStateFlow()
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

    fun observeFieldPresence(characterId: String) =
        if (characterId.isBlank()) {
            flowOf(emptyMap())
        } else {
            currentSession.flatMapLatest { session ->
                session?.let { repository.observeFieldPresence(it, characterId) } ?: flowOf(emptyMap())
            }.catch { emit(emptyMap()) }
        }

    fun setSheetPresenceActive(active: Boolean, characterId: String? = null) {
        val nextId = if (active) characterId?.takeIf(String::isNotBlank) else null
        val previousId = activePresenceCharacterId
        if (previousId != null && (!active || previousId != nextId)) {
            focusedSheetFields.remove(previousId)
            clearFieldPresenceInternal(previousId)
            if (previousId in pendingAutosaves) {
                autosaveJobs.remove(previousId)?.cancel()
                scope.launch { flushPendingAutosave(previousId, scheduleRemote = true) }
            }
        }
        isSheetSurfaceActive = active
        activePresenceCharacterId = nextId
    }

    fun setFieldPresence(characterId: String, fieldKey: String?, active: Boolean) {
        if (characterId.isBlank()) return
        if (active && (!isSheetSurfaceActive || (activePresenceCharacterId != null && activePresenceCharacterId != characterId))) {
            return
        }
        if (active && !fieldKey.isNullOrBlank()) {
            focusedSheetFields.getOrPut(characterId) { linkedSetOf() }.add(fieldKey)
            autosaveJobs.remove(characterId)?.cancel()
            remoteSyncDebounceJobs.remove(characterId)?.cancel()
        } else if (!active) {
            if (fieldKey.isNullOrBlank()) {
                focusedSheetFields.remove(characterId)
            } else {
                focusedSheetFields[characterId]?.let { fields ->
                    fields.remove(fieldKey)
                    if (fields.isEmpty()) focusedSheetFields.remove(characterId)
                }
            }
            if (characterId in pendingAutosaves) {
                autosaveJobs.remove(characterId)?.cancel()
                scope.launch { flushPendingAutosave(characterId, scheduleRemote = true) }
            }
        }
        val session = currentSession.value ?: return
        if (active) {
            activePresenceCharacterId = characterId
        } else if (activePresenceCharacterId == characterId && fieldKey == null) {
            activePresenceCharacterId = null
        }
        scope.launch {
            try {
                repository.setFieldPresence(session, characterId, fieldKey, active)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Presence is advisory; a disconnected editor still retains its durable edits.
            }
        }
    }

    private fun clearFieldPresenceInternal(characterId: String) {
        val session = currentSession.value ?: return
        if (characterId.isBlank()) return
        scope.launch {
            try {
                repository.setFieldPresence(session, characterId, null, false)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Presence is advisory; a disconnected editor still retains its durable edits.
            }
        }
    }
    private val _saveErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val saveErrors = _saveErrors.asStateFlow()
    val message = _message.asStateFlow()
    val loadState = _loadState.asStateFlow()
    val conflicts = _conflicts.asStateFlow()
    val invitePreview = _invitePreview.asStateFlow()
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

    init {
        var wasOnline = connectivityMonitor.isOnline.value
        connectivityMonitor.isOnline
            .onEach { online ->
                if (!wasOnline && online && currentSession.value != null && currentSession.value?.uid != DEMO_USER_ID) {
                    _syncFailure.value = null
                    lastSyncFailure = null
                    startSync(initial = false)
                } else if (!online) {
                    cancelRemoteSyncDebounces()
                }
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
            .onEach { event -> handleRemoteSyncEvent(event) }
            .launchIn(scope)
    }

    private val deityCacheMutex = Mutex()

    val deityDetailLoader: suspend (String, String?) -> com.kinderman.sdo.domain.model.DeityDetailView? =
        ::fetchDeityDetail

    private suspend fun fetchDeityDetail(deityId: String, campaignId: String?) = deityCacheMutex.withLock {
        val viewer = currentSession.value
        val detail = deityRepository?.getDeityDetail(viewer, deityId, campaignId)
        detail.takeIf { currentSession.value == viewer }
    }

    private fun refreshDeityCacheOwner() {
        val deities = deityRepository ?: return
        scope.launch {
            deityCacheMutex.withLock {
                deities.clearUnauthorizedCaches(currentSession.value?.uid)
            }
        }
    }

    fun setSession(session: UserSession) {
        if (currentSession.value == session) return
        resetTransientSyncJobs()
        isSheetSurfaceActive = false
        activePresenceCharacterId = null
        _conflicts.value = emptyList()
        _invitePreview.value = null
        lastSyncFailure = null
        _syncFailure.value = null
        _saveErrors.value = emptyMap()
        currentSession.value = session
        refreshDeityCacheOwner()
        if (shouldRunRemoteSync(automaticSync, RemoteSyncTrigger.APP_FOREGROUND)) startSync(initial = true)
    }

    fun setDemoSession() = setSession(UserSession(DEMO_USER_ID, "", "Modo local", UserRole.USER))

    fun setAutomaticSync(enabled: Boolean) {
        val shouldSyncPendingChanges = enabled && !automaticSync
        automaticSync = enabled
        if (shouldSyncPendingChanges) scope.launch {
            flushAllPendingAutosaves()
            startSync(initial = false)
        }
    }

    fun clearSession() {
        resetTransientSyncJobs()
        isSheetSurfaceActive = false
        activePresenceCharacterId = null
        currentSession.value = null
        refreshDeityCacheOwner()
        _message.value = null
        _conflicts.value = emptyList()
        _invitePreview.value = null
        lastSyncFailure = null
        _syncFailure.value = null
        _saveErrors.value = emptyMap()
        _loadState.value = CharacterLoadState()
    }

    private fun cancelRemoteSyncDebounces() {
        remoteSyncDebounceJobs.values.forEach(Job::cancel)
        remoteSyncDebounceJobs.clear()
    }

    private fun resetTransientSyncJobs() {
        autosaveJobs.values.forEach(Job::cancel)
        autosaveJobs.clear()
        pendingAutosaves.clear()
        focusedSheetFields.clear()
        cancelRemoteSyncDebounces()
        characterSyncJobs.values.forEach(Job::cancel)
        characterSyncJobs.clear()
        characterSyncRerunPullRemote.clear()
        cloudSyncPulseJob?.cancel()
        cloudSyncPulseJob = null
        syncJob?.cancel()
        syncJob = null
        syncRequested = false
    }

    fun add() = runCharacterAction { session -> repository.create(session).id }

    fun addToCampaign(campaign: Campaign, ownerId: String) = runCharacterAction("Ficha criada na campanha") { session ->
        repository.create(session, ownerId = ownerId, campaignId = campaign.id).id
    }

    fun save(character: Character) {
        if (!ensureSheetMutation(character)) return
        focusedSheetFields.remove(character.id)
        autosaveJobs.remove(character.id)?.cancel()
        pendingAutosaves.remove(character.id)
        remoteSyncDebounceJobs.remove(character.id)?.cancel()
        saveLocally(character, notify = true, immediateRemote = true)
    }

    fun autosave(character: Character) {
        if (!ensureSheetMutation(character)) return
        pendingAutosaves[character.id] = character
        autosaveJobs.remove(character.id)?.cancel()
        remoteSyncDebounceJobs.remove(character.id)?.cancel()
        if (focusedSheetFields[character.id]?.isNotEmpty() == true) {
            return
        }
        if (autosaveDebounceMs <= 0L) {
            val pending = pendingAutosaves.remove(character.id) ?: character
            saveLocally(pending, notify = false, immediateRemote = false)
        } else {
            autosaveJobs[character.id] = scope.launch {
                delay(autosaveDebounceMs)
                flushPendingAutosave(character.id, scheduleRemote = true)
            }
        }
    }
    fun changeItemState(character: Character, itemId: String, state: InventoryState) {
        if (!ensureSheetMutation(character)) return
        val item = character.inventory.firstOrNull { it.id == itemId } ?: return
        if (state !in character.validInventoryStates(item)) return
        save(character.withItemInventoryState(itemId, state))
    }

    fun awardAchievement(character: Character, id: String) = updateAchievements(character) { state, actor ->
        require(com.kinderman.sdo.domain.catalog.AchievementCatalog.find(id) != null ||
            state.custom.any { it.id == id })
        state.award(id, actor, System.currentTimeMillis())
    }

    fun featureAchievement(character: Character, id: String?) = updateAchievements(character) { state, _ ->
        state.feature(id)
    }

    fun createAchievement(character: Character, name: String, description: String,
        icon: com.kinderman.sdo.domain.model.AchievementIcon) = updateAchievements(character) { state, _ ->
        state.create(com.kinderman.sdo.domain.model.Achievement(
            id = "custom-${java.util.UUID.randomUUID()}", name = name.trim(),
            description = description.trim(), icon = icon,
            credit = com.kinderman.sdo.domain.catalog.AchievementCatalog.entries.firstOrNull { it.icon == icon }?.credit.orEmpty()))
    }

    private fun updateAchievements(character: Character,
        update: (com.kinderman.sdo.domain.model.CharacterAchievements, String) -> com.kinderman.sdo.domain.model.CharacterAchievements) {
        val session = currentSession.value ?: return
        val latest = characters.value.firstOrNull { it.id == character.id } ?: return
        runCatching {
            val gm = campaigns.value.any { it.id == latest.campaignId && it.ownerId == session.uid }
            require(com.kinderman.sdo.domain.policy.CharacterAccessPolicy.canEdit(session, latest, gm))
            val next = update(latest.achievements, session.uid)
            com.kinderman.sdo.domain.model.AchievementCodec.encode(next)
            latest.copy(achievements = next)
        }.onSuccess(::save).onFailure { _message.value = userMessage(it, "Falha ao salvar conquista") }
    }

    fun importAchievementIcon(context: android.content.Context, uri: android.net.Uri,
        onImported: (com.kinderman.sdo.domain.model.AchievementIcon) -> Unit) {
        scope.launch {
            try {
                val ioContext = dispatchers?.io ?: kotlin.coroutines.EmptyCoroutineContext
                val icon = kotlinx.coroutines.withContext(ioContext) {
                    require(uri.scheme == "content")
                    val bytes = requireNotNull(context.contentResolver.openInputStream(uri)).use {
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(4096)
                        while (output.size() <= com.kinderman.sdo.data.media.AchievementSvgParser.MAX_BYTES) {
                            val count = it.read(buffer, 0, minOf(buffer.size,
                                com.kinderman.sdo.data.media.AchievementSvgParser.MAX_BYTES + 1 - output.size()))
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    }
                    com.kinderman.sdo.data.media.AchievementSvgParser.parse(bytes)
                }
                onImported(icon)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _message.value = context.getString(com.kinderman.sdo.R.string.achievement_svg_error)
            }
        }
    }

    fun applySessionCommand(character: Character, command: SessionCommand) {
        if (!ensureSheetMutation(character)) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { operationsRepository.apply(session, character, command) }
                .onSuccess { if (it && automaticSync) startSync(initial = false) }
                .onFailure { _message.value = userMessage(it, "Falha ao aplicar ação") }
        }
    }

    fun saveLibrary(entry: CampaignLibraryEntry) = runAction("Biblioteca atualizada") { operationsRepository.saveLibrary(it, entry) }
    fun duplicateLibrary(entry: CampaignLibraryEntry) = runAction("Modelo duplicado") { operationsRepository.duplicateLibrary(it, entry) }
    fun archiveLibrary(entry: CampaignLibraryEntry, archived: Boolean) = runAction(if (archived) "Modelo arquivado" else "Modelo restaurado") { operationsRepository.archiveLibrary(it, entry, archived) }
    fun deliverLibrary(entry: CampaignLibraryEntry, recipients: List<Character>, mappings: Map<String, String>) = runAction("Entrega enviada") { operationsRepository.deliver(it, entry, recipients, mappings) }
    fun respondDelivery(delivery: CampaignDelivery, accept: Boolean) = runAction(if (accept) "Conteúdo aceito" else "Conteúdo recusado") { operationsRepository.respondToDelivery(it, delivery, accept) }
    fun saveAlertSettings(settings: CampaignAlertSettings) {
        if (!ensureOnlineForMutation()) return
        scope.launch { operationsRepository.saveAlertSettings(settings) }
    }

    fun createCampaign(name: String, description: String) = runAction("Campanha criada") { session ->
        campaignRepository.create(session, name, description)
    }

    fun archiveCampaign(campaign: Campaign, archived: Boolean) = runAction(
        if (archived) "Campanha arquivada" else "Campanha restaurada",
    ) { session -> campaignRepository.archive(session, campaign, archived) }

    fun deleteCampaign(campaign: Campaign) = runAction("Campanha excluída; fichas preservadas") { session ->
        campaignRepository.delete(session, campaign)
    }

    fun leaveCampaign(campaign: Campaign) = runAction("Você saiu da campanha; suas fichas foram preservadas") { session ->
        campaignRepository.leave(session, campaign)
    }

    fun removeCampaignMember(campaign: Campaign, userId: String) = runAction("Participante removido; fichas preservadas") { session ->
        campaignRepository.removeMember(session, campaign, userId)
    }

    fun createCampaignInvite(campaign: Campaign) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { campaignRepository.createInvite(session, campaign) }
                .onSuccess { invite ->
                    _message.value = "Código de convite: ${invite.code}"
                    if (automaticSync) startSync(initial = false)
                }
                .onFailure { _message.value = userMessage(it, "Falha ao criar convite") }
        }
    }

    fun previewCampaignInvite(code: String) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { campaignRepository.previewInvite(session, code) }
                .onSuccess { preview ->
                    _invitePreview.value = preview
                    if (preview == null) _message.value = "Convite inválido, revogado ou expirado"
                }
                .onFailure { _message.value = userMessage(it, "Falha ao consultar convite") }
        }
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
                if (selectedCharacter != null) {
                    campaignRepository.linkCharacter(session, selectedCharacter, campaign)
                }
            }.onSuccess {
                _invitePreview.value = null
                _message.value = "Entrada na campanha concluída"
                if (automaticSync) startSync(initial = false)
            }.onFailure { error ->
                _message.value = userMessage(error, "Falha ao entrar na campanha")
            }
        }
    }

    fun dismissInvitePreview() { _invitePreview.value = null }

    fun linkCharacter(character: Character, campaign: Campaign) = runAction("Ficha vinculada à campanha") { session ->
        campaignRepository.linkCharacter(session, character, campaign)
    }

    fun unlinkCharacter(character: Character) = runAction("Ficha removida da campanha") { session ->
        campaignRepository.unlinkCharacter(session, character)
    }

    fun setPlayerLocked(character: Character, locked: Boolean) = runCharacterAction(
        if (locked) "Bloqueio pessoal ativado" else "Bloqueio pessoal removido",
    ) { session ->
        setPlayerLock(session, character, locked)
        character.id
    }

    fun setHistorianLocked(character: Character, locked: Boolean) = runCharacterAction(
        if (locked) "Bloqueio do historiador ativado" else "Bloqueio do historiador removido",
    ) { session ->
        setHistorianLock(session, character, locked)
        character.id
    }

    fun transferOwner(character: Character, owner: UserProfile) = runCharacterAction(
        "Owner transferido para ${owner.firstName}",
    ) { session ->
        transferCharacterOwner(session, character, owner)
        character.id
    }

    fun delete(character: Character) {
        focusedSheetFields.remove(character.id)
        autosaveJobs.remove(character.id)?.cancel()
        pendingAutosaves.remove(character.id)
        remoteSyncDebounceJobs.remove(character.id)?.cancel()
        characterSyncJobs.remove(character.id)?.cancel()
        characterSyncRerunPullRemote.remove(character.id)
        _conflicts.value = _conflicts.value.filterNot { it.local.id == character.id }
        _saveErrors.value = _saveErrors.value - character.id
        runCharacterAction("Personagem removido") { session ->
            deleteCharacter(session, character)
            character.id
        }
    }

    fun dismissMessage() { _message.value = null }
    fun sync() {
        scope.launch {
            flushAllPendingAutosaves()
            startSync(initial = false)
        }
    }

    fun onAppForegrounded() {
        if (!appVisibility.started()) return
        if (shouldRunRemoteSync(automaticSync, RemoteSyncTrigger.APP_FOREGROUND)) startSync(initial = false)
    }

    fun onAppBackgrounded(changingConfiguration: Boolean = false) {
        if (!appVisibility.stopped(changingConfiguration)) return
        focusedSheetFields.clear()
        activePresenceCharacterId?.let { characterId ->
            clearFieldPresenceInternal(characterId)
            activePresenceCharacterId = null
        }
        scope.launch {
            flushAllPendingAutosaves()
            if (shouldRunRemoteSync(automaticSync, RemoteSyncTrigger.APP_BACKGROUND)) startSync(initial = false)
        }
    }

    fun closeCharacter(character: Character) {
        focusedSheetFields.remove(character.id)
        if (isMutationBlockedOffline(currentSession.value) && character.id !in offlineEditableIds.value) {
            autosaveJobs.remove(character.id)?.cancel()
            pendingAutosaves.remove(character.id)
            remoteSyncDebounceJobs.remove(character.id)?.cancel()
            return
        }
        pendingAutosaves[character.id] = character
        autosaveJobs.remove(character.id)?.cancel()
        remoteSyncDebounceJobs.remove(character.id)?.cancel()
        scope.launch {
            flushPendingAutosave(character.id, scheduleRemote = false)
            if (shouldRunRemoteSync(automaticSync, RemoteSyncTrigger.SHEET_CLOSED)) startCharacterSync(character.id)
        }
    }

    private fun saveLocally(character: Character, notify: Boolean, immediateRemote: Boolean = false) {
        val session = currentSession.value ?: return
        scope.launch {
            persistLocally(
                character = character,
                notify = notify,
                capturedSession = session,
                scheduleRemote = true,
                immediateRemote = immediateRemote,
            )
        }
    }

    private suspend fun persistLocally(
        character: Character,
        notify: Boolean,
        capturedSession: UserSession? = currentSession.value,
        scheduleRemote: Boolean = true,
        immediateRemote: Boolean = false,
    ) {
        val session = capturedSession ?: return
        try {
            localSaveMutex.withLock { saveCharacter(session, character) }
            _saveErrors.value = _saveErrors.value - character.id
            if (scheduleRemote && automaticSync) {
                scheduleRemoteSync(character.id, immediate = immediateRemote)
            }
        } catch (cancelled: CancellationException) {
            // Superseding an autosave is normal while the player is editing.
            throw cancelled
        } catch (error: Throwable) {
            val message = userMessage(error, "Falha ao salvar ficha localmente")
            _saveErrors.value = _saveErrors.value + (character.id to message)
            _message.value = message
        }
    }

    private suspend fun flushPendingAutosave(characterId: String, scheduleRemote: Boolean = true) {
        // This function is normally called by the autosave job itself. Removing its
        // reference is enough; cancelling it here interrupts the save and surfaces a
        // misleading "was canceled" snackbar to the user.
        autosaveJobs.remove(characterId)
        val character = pendingAutosaves.remove(characterId) ?: return
        if (!scheduleRemote) {
            remoteSyncDebounceJobs.remove(characterId)?.cancel()
        }
        persistLocally(
            character = character,
            notify = false,
            scheduleRemote = scheduleRemote,
            immediateRemote = false,
        )
    }

    private suspend fun flushAllPendingAutosaves() {
        val pending = pendingAutosaves.values.toList()
        autosaveJobs.values.forEach(Job::cancel)
        autosaveJobs.clear()
        pendingAutosaves.clear()
        focusedSheetFields.clear()
        cancelRemoteSyncDebounces()
        pending.forEach {
            persistLocally(
                character = it,
                notify = false,
                scheduleRemote = false,
                immediateRemote = false,
            )
        }
    }

    private fun scheduleRemoteSync(characterId: String, immediate: Boolean = false) {
        if (!shouldRunRemoteSync(automaticSync, RemoteSyncTrigger.EDITING_IDLE)) return
        remoteSyncDebounceJobs.remove(characterId)?.cancel()
        if (immediate || editingIdleSyncDelayMs <= 0L) {
            startCharacterSync(characterId)
            return
        }
        remoteSyncDebounceJobs[characterId] = scope.launch {
            try {
                delay(editingIdleSyncDelayMs)
                startCharacterSync(characterId)
            } finally {
                if (remoteSyncDebounceJobs[characterId] === currentCoroutineContext()[Job]) {
                    remoteSyncDebounceJobs.remove(characterId)
                }
            }
        }
    }

    fun resolveIntentConflict(
        conflictId: String,
        useRemote: Boolean,
        customValueJson: String? = null,
    ) {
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
                if (automaticSync) startSync(initial = false)
            }.onFailure { error ->
                if (error is CancellationException) throw error
                _message.value = userMessage(error, "Falha ao resolver conflito")
            }
        }
    }

    fun retryAccessDeniedDraft(intentId: String) {
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { repository.retryAccessDeniedDraft(session, intentId) }
                .onSuccess {
                    _message.value = "Reenvio do rascunho agendado"
                    if (automaticSync) startSync(initial = false)
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    _message.value = userMessage(error, "Falha ao reenviar rascunho")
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
                    _message.value = userMessage(error, "Falha ao descartar rascunho")
                }
        }
    }

    fun resolveConflict(conflict: CharacterSyncConflict, remoteFieldIds: Set<String>) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { repository.resolveConflict(session, conflict, remoteFieldIds) }
                .onSuccess {
                    _conflicts.value = _conflicts.value.filterNot {
                        it.local.id == conflict.local.id && it.remoteUpdatedAt == conflict.remoteUpdatedAt
                    }
                    _message.value = "Conflito resolvido"
                    if (_conflicts.value.isEmpty() && automaticSync) startCharacterSync(conflict.local.id)
                }
                .onFailure { _message.value = userMessage(it, "Falha ao resolver conflito") }
        }
    }

    private fun runCharacterAction(success: String? = null, action: suspend (UserSession) -> String) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { action(session) }
                .onSuccess { characterId ->
                    if (success != null) _message.value = success
                    if (automaticSync) startCharacterSync(characterId)
                }
                .onFailure { _message.value = userMessage(it, "Falha na operação") }
        }
    }

    private fun runAction(success: String? = null, action: suspend (UserSession) -> Unit) {
        if (!ensureOnlineForMutation()) return
        val session = currentSession.value ?: return
        scope.launch {
            runCatching { action(session) }
                .onSuccess {
                    if (success != null) _message.value = success
                    if (automaticSync) startSync(initial = false)
                }
                .onFailure { _message.value = userMessage(it, "Falha na operação") }
        }
    }

    private fun hasActiveSyncWork(excludingJob: Job? = null): Boolean {
        if (syncJob != null && syncJob !== excludingJob && syncJob?.isActive == true) return true
        return characterSyncJobs.values.any { it !== excludingJob && it.isActive }
    }

    private fun handleRemoteSyncEvent(event: RemoteSyncEvent) {
        if (!event.fromCloud) return
        val session = currentSession.value ?: return
        if (session.uid == DEMO_USER_ID || !connectivityMonitor.isOnline.value) return
        if (cloudSyncPulseMs > 0L) {
            cloudSyncPulseJob?.cancel()
            _loadState.value = _loadState.value.copy(cloudSyncing = true)
            cloudSyncPulseJob = scope.launch {
                delay(cloudSyncPulseMs)
                if (!hasActiveSyncWork()) {
                    _loadState.value = _loadState.value.copy(cloudSyncing = false)
                }
            }
        }
        if (event.fullSync) {
            startSync(initial = false, fromCloud = true)
        } else {
            event.characterIds.forEach { characterId ->
                startCharacterSync(characterId, fromCloud = true)
            }
        }
    }

    private fun startCharacterSync(characterId: String, fromCloud: Boolean = false) {
        val session = currentSession.value ?: return
        if (session.uid == DEMO_USER_ID || characterId.isBlank()) return
        if (!connectivityMonitor.isOnline.value) {
            _loadState.value = CharacterLoadState()
            return
        }
        remoteSyncDebounceJobs.remove(characterId)?.cancel()
        if (syncJob?.isActive == true) {
            if (fromCloud) {
                syncRequested = true
            } else {
                characterSyncRerunPullRemote[characterId] =
                    (characterSyncRerunPullRemote[characterId] == true) || fromCloud
            }
            return
        }
        if (characterSyncJobs[characterId]?.isActive == true) {
            characterSyncRerunPullRemote[characterId] =
                (characterSyncRerunPullRemote[characterId] == true) || fromCloud
            return
        }
        val job = scope.launch {
            _loadState.value = _loadState.value.copy(
                syncing = true,
                cloudSyncing = _loadState.value.cloudSyncing || fromCloud,
            )
            val thisJob = currentCoroutineContext()[Job]
            try {
                runCatching { repository.syncCharacter(session, characterId, pullRemote = fromCloud) }
                    .onSuccess { charConflicts ->
                        _conflicts.value = _conflicts.value.filterNot { it.local.id == characterId } + charConflicts
                    }
                    .onFailure { error ->
                        if (error is CancellationException) throw error
                        android.util.Log.e("SDO_SYNC", "syncCharacter($characterId) failed", error)
                    }
            } finally {
                if (characterSyncJobs[characterId] === thisJob) {
                    characterSyncJobs.remove(characterId)
                }
                val rerunPull = characterSyncRerunPullRemote.remove(characterId)
                val otherActive = hasActiveSyncWork(excludingJob = thisJob)
                val keepCloudSyncing = cloudSyncPulseMs > 0L && cloudSyncPulseJob?.isActive == true
                _loadState.value = _loadState.value.copy(
                    syncing = otherActive,
                    cloudSyncing = if (fromCloud && !keepCloudSyncing && !otherActive) {
                        false
                    } else {
                        _loadState.value.cloudSyncing
                    },
                )
                if (rerunPull != null && currentSession.value == session) {
                    startCharacterSync(characterId, fromCloud = rerunPull)
                }
            }
        }
        characterSyncJobs[characterId] = job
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

    private fun startSync(initial: Boolean, fromCloud: Boolean = false) {
        val session = currentSession.value ?: return
        if (session.uid == DEMO_USER_ID) return
        if (!connectivityMonitor.isOnline.value) {
            _loadState.value = CharacterLoadState()
            return
        }
        if (syncJob?.isActive == true) {
            syncRequested = true
            return
        }
        syncJob = scope.launch {
            _loadState.value = _loadState.value.copy(
                initialLoading = initial,
                syncing = true,
                cloudSyncing = _loadState.value.cloudSyncing || fromCloud,
            )
            try {
                val failures = mutableListOf<Pair<String, Throwable>>()
                coroutineScope {
                    val campaignJob = async {
                        runCatching { campaignRepository.sync(session) }
                    }
                    val ownerJob = async {
                        runCatching { ownerRepository.sync(session) }
                    }
                    campaignJob.await().onFailure {
                        android.util.Log.e("SDO_SYNC", "campaignRepository.sync failed", it)
                        failures += "campanhas" to it
                    }
                    ownerJob.await().onFailure {
                        android.util.Log.e("SDO_SYNC", "ownerRepository.sync failed", it)
                        failures += "administração" to it
                    }
                }
                // Delivery acceptance claims and applies remote content atomically before the
                // general character sync can upload an offline draft of the same sheet.
                runCatching {
                    operationsRepository.sync(
                        session = session,
                        readableCampaignIds = accessibleCampaignIds.value,
                        writableCampaignIds = manageableCampaignIds.value,
                    )
                }
                    .onFailure {
                        android.util.Log.e("SDO_SYNC", "operationsRepository.sync failed", it)
                        failures += "operações" to it
                    }
                // Personal sync always runs, even if campaign authorization or queries fail.
                // Keeping it after campaigns also lets a freshly accepted invite create its
                // membership before the selected character is linked remotely.
                runCatching { _conflicts.value = repository.sync(session) }
                    .onFailure {
                        android.util.Log.e("SDO_SYNC", "characterRepository.sync failed", it)
                        failures += "fichas pessoais" to it
                    }
                if (failures.isEmpty()) {
                    lastSyncFailure = null
                    _syncFailure.value = null
                } else {
                    val failureMessage = syncFailureMessage(failures)
                    _syncFailure.value = failureMessage
                    // Automatic saves can trigger several sync cycles while the user moves
                    // through the sheet. Report one persistent failure once, instead of
                    // showing the same global snackbar on every screen.
                    if (failureMessage != lastSyncFailure) _message.value = failureMessage
                    lastSyncFailure = failureMessage
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                val failure = userMessage(error, "Falha ao sincronizar dados")
                _syncFailure.value = failure
                _message.value = failure
            } finally {
                val thisJob = currentCoroutineContext()[Job]
                if (syncJob === thisJob) {
                    syncJob = null
                    val otherActive = hasActiveSyncWork(excludingJob = thisJob)
                    val keepCloudSyncing = cloudSyncPulseJob?.isActive == true
                    _loadState.value = CharacterLoadState(
                        syncing = otherActive,
                        cloudSyncing = keepCloudSyncing,
                    )
                    if (syncRequested) {
                        syncRequested = false
                        startSync(initial = false)
                    } else if (characterSyncRerunPullRemote.isNotEmpty()) {
                        val reruns = characterSyncRerunPullRemote.toMap()
                        characterSyncRerunPullRemote.clear()
                        reruns.forEach { (id, pull) -> startCharacterSync(id, fromCloud = pull) }
                    }
                }
            }
        }
    }

    private fun userMessage(error: Throwable, fallback: String): String {
        val detail = error.localizedMessage.orEmpty()
        return if (detail.contains("PERMISSION_DENIED", ignoreCase = true)) {
            "A sessão não pôde acessar o Firebase. Entre novamente se o problema continuar."
        } else {
            detail.ifBlank { fallback }
        }
    }

    private fun syncFailureMessage(failures: List<Pair<String, Throwable>>): String {
        val areas = failures.joinToString { it.first }
        val details = failures.joinToString(" ") { it.second.message.orEmpty() }
        return when {
            details.contains("UNAUTHENTICATED", ignoreCase = true) ->
                "Sua autenticação expirou. Entre novamente. Alterações locais foram preservadas."
            details.contains("UNAVAILABLE", ignoreCase = true) ||
                details.contains("network", ignoreCase = true) ||
                details.contains("offline", ignoreCase = true) ->
                "Sem conexão para sincronizar $areas. Alterações locais foram preservadas."
            details.contains("PERMISSION_DENIED", ignoreCase = true) ->
                "Sem permissão para sincronizar $areas. As demais áreas continuam disponíveis e as alterações locais foram preservadas."
            else -> "Sincronização parcial em $areas. Alterações locais foram preservadas."
        }
    }

    companion object {
        const val DEMO_USER_ID = "demo-player"
        const val OFFLINE_READ_ONLY_MESSAGE =
            "Sem conexão. O aplicativo está em modo somente leitura; reconecte-se para editar."
    }
}
