package com.kinderman.sdo.presentation

import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterSyncConflict
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.repository.CampaignRepository
import com.kinderman.sdo.domain.repository.CharacterRepository
import com.kinderman.sdo.domain.repository.ConnectivityMonitor
import com.kinderman.sdo.domain.repository.OperationsRepository
import com.kinderman.sdo.domain.repository.OwnerRepository
import com.kinderman.sdo.domain.repository.RemoteSyncEvent
import com.kinderman.sdo.domain.usecase.SaveCharacter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class AppSyncCoordinator(
    private val scope: CoroutineScope,
    private val repository: CharacterRepository,
    private val ownerRepository: OwnerRepository,
    private val campaignRepository: CampaignRepository,
    private val operationsRepository: OperationsRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val currentSession: StateFlow<UserSession?>,
    private val accessibleCampaignIds: StateFlow<Set<String>>,
    private val manageableCampaignIds: StateFlow<Set<String>>,
    private val loadState: MutableStateFlow<CharacterLoadState>,
    private val conflicts: MutableStateFlow<List<CharacterSyncConflict>>,
    private val syncFailure: MutableStateFlow<String?>,
    private val saveErrors: MutableStateFlow<Map<String, String>>,
    private val message: MutableStateFlow<String?>,
    private val cloudSyncPulseMs: Long,
    private val autosaveDebounceMs: Long,
    private val editingIdleSyncDelayMs: Long,
) {
    private val saveCharacter = SaveCharacter(repository)
    private val localSaveMutex = Mutex()
    private val autosaveJobs = mutableMapOf<String, Job>()
    private val pendingAutosaves = mutableMapOf<String, Character>()
    private val remoteSyncDebounceJobs = mutableMapOf<String, Job>()
    private val characterSyncJobs = mutableMapOf<String, Job>()
    private val characterSyncRerunPullRemote = mutableMapOf<String, Boolean>()
    private var cloudSyncPulseJob: Job? = null
    private var syncJob: Job? = null
    private var syncRequested = false
    private var lastSyncFailure: String? = null
    var automaticSync: Boolean = true
        private set

    fun setAutomaticSync(enabled: Boolean) {
        val shouldSyncPendingChanges = enabled && !automaticSync
        automaticSync = enabled
        if (shouldSyncPendingChanges) {
            scope.launch {
                flushAllPendingAutosaves()
                startSync(initial = false)
            }
        }
    }

    fun hasPendingAutosave(characterId: String): Boolean = characterId in pendingAutosaves

    fun cancelDebouncesForFocusedField(characterId: String) {
        autosaveJobs.remove(characterId)?.cancel()
        remoteSyncDebounceJobs.remove(characterId)?.cancel()
    }

    fun flushPendingAutosaveAsync(characterId: String, scheduleRemote: Boolean) {
        if (characterId !in pendingAutosaves) return
        autosaveJobs.remove(characterId)?.cancel()
        scope.launch { flushPendingAutosave(characterId, scheduleRemote = scheduleRemote) }
    }

    fun saveImmediate(character: Character) {
        autosaveJobs.remove(character.id)?.cancel()
        pendingAutosaves.remove(character.id)
        remoteSyncDebounceJobs.remove(character.id)?.cancel()
        saveLocally(character, immediateRemote = true)
    }

    fun queueAutosave(character: Character, hasFocusedFields: Boolean) {
        pendingAutosaves[character.id] = character
        autosaveJobs.remove(character.id)?.cancel()
        remoteSyncDebounceJobs.remove(character.id)?.cancel()
        if (hasFocusedFields) return
        if (autosaveDebounceMs <= 0L) {
            val pending = pendingAutosaves.remove(character.id) ?: character
            saveLocally(pending, immediateRemote = false)
        } else {
            autosaveJobs[character.id] = scope.launch {
                delay(autosaveDebounceMs)
                flushPendingAutosave(character.id, scheduleRemote = true)
            }
        }
    }

    fun cancelCharacterWork(characterId: String) {
        autosaveJobs.remove(characterId)?.cancel()
        pendingAutosaves.remove(characterId)
        remoteSyncDebounceJobs.remove(characterId)?.cancel()
        characterSyncJobs.remove(characterId)?.cancel()
        characterSyncRerunPullRemote.remove(characterId)
    }

    fun clearPendingOfflineClose(characterId: String) {
        autosaveJobs.remove(characterId)?.cancel()
        pendingAutosaves.remove(characterId)
        remoteSyncDebounceJobs.remove(characterId)?.cancel()
    }

    fun closeCharacter(character: Character) {
        autosaveJobs.remove(character.id)?.cancel()
        val queuedRemoteSync = remoteSyncDebounceJobs.remove(character.id)
        queuedRemoteSync?.cancel()
        if (character.id !in pendingAutosaves && queuedRemoteSync == null) return
        scope.launch {
            flushPendingAutosave(character.id, scheduleRemote = false)
            if (shouldRunRemoteSync(automaticSync, RemoteSyncTrigger.SHEET_CLOSED)) {
                startCharacterSync(character.id)
            }
        }
    }

    fun flushAndSync(trigger: RemoteSyncTrigger) {
        scope.launch {
            flushAllPendingAutosaves()
            if (shouldRunRemoteSync(automaticSync, trigger)) startSync(initial = false)
        }
    }

    fun resetAll() {
        autosaveJobs.values.forEach(Job::cancel)
        autosaveJobs.clear()
        pendingAutosaves.clear()
        cancelRemoteSyncDebounces()
        characterSyncJobs.values.forEach(Job::cancel)
        characterSyncJobs.clear()
        characterSyncRerunPullRemote.clear()
        cloudSyncPulseJob?.cancel()
        cloudSyncPulseJob = null
        syncJob?.cancel()
        syncJob = null
        syncRequested = false
        lastSyncFailure = null
    }

    fun handleConnectivityChange(wasOnline: Boolean, online: Boolean) {
        if (!online) {
            cancelRemoteSyncDebounces()
            return
        }
        val session = currentSession.value
        if (!wasOnline && session != null && session.uid != AppViewModel.DEMO_USER_ID) {
            syncFailure.value = null
            lastSyncFailure = null
            startSync(initial = false)
        }
    }

    fun handleRemoteSyncEvent(event: RemoteSyncEvent) {
        if (!event.fromCloud) return
        val session = currentSession.value ?: return
        if (session.uid == AppViewModel.DEMO_USER_ID || !connectivityMonitor.isOnline.value) return
        if (cloudSyncPulseMs > 0L) {
            cloudSyncPulseJob?.cancel()
            loadState.value = loadState.value.copy(cloudSyncing = true)
            cloudSyncPulseJob = scope.launch {
                delay(cloudSyncPulseMs)
                if (!hasActiveSyncWork()) {
                    loadState.value = loadState.value.copy(cloudSyncing = false)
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

    fun startCharacterSync(characterId: String, fromCloud: Boolean = false) {
        val session = currentSession.value ?: return
        if (session.uid == AppViewModel.DEMO_USER_ID || characterId.isBlank()) return
        if (!connectivityMonitor.isOnline.value) {
            loadState.value = CharacterLoadState()
            return
        }
        remoteSyncDebounceJobs.remove(characterId)?.cancel()
        if (deferCharacterSyncIfBusy(characterId, fromCloud)) return
        characterSyncJobs[characterId] = scope.launch {
            runCharacterSyncJob(session, characterId, fromCloud)
        }
    }

    fun startSync(initial: Boolean, fromCloud: Boolean = false) {
        val session = currentSession.value ?: return
        if (session.uid == AppViewModel.DEMO_USER_ID) return
        if (!connectivityMonitor.isOnline.value) {
            loadState.value = CharacterLoadState()
            return
        }
        if (syncJob?.isActive == true) {
            syncRequested = true
            return
        }
        syncJob = scope.launch {
            loadState.value = loadState.value.copy(
                initialLoading = initial,
                syncing = true,
                cloudSyncing = loadState.value.cloudSyncing || fromCloud,
            )
            try {
                runCatching { executeFullSyncCycle(session) }
                    .onSuccess(::reportSyncFailures)
                    .onFailure { error ->
                        if (error is CancellationException) throw error
                        val failure = formatAppUserMessage(error, "Falha ao sincronizar dados")
                        syncFailure.value = failure
                        message.value = failure
                    }
            } finally {
                finishFullSyncJob(currentCoroutineContext()[Job])
            }
        }
    }

    private fun saveLocally(character: Character, immediateRemote: Boolean = false) {
        val session = currentSession.value ?: return
        scope.launch {
            persistLocally(
                character = character,
                capturedSession = session,
                scheduleRemote = true,
                immediateRemote = immediateRemote,
            )
        }
    }

    private suspend fun persistLocally(
        character: Character,
        capturedSession: UserSession? = currentSession.value,
        scheduleRemote: Boolean = true,
        immediateRemote: Boolean = false,
    ) {
        val session = capturedSession ?: return
        runCatching {
            localSaveMutex.withLock { saveCharacter(session, character) }
            saveErrors.value = saveErrors.value - character.id
            if (scheduleRemote && automaticSync) {
                scheduleRemoteSync(character.id, immediate = immediateRemote)
            }
        }.onFailure { error ->
            if (error is CancellationException) throw error
            val failure = formatAppUserMessage(error, "Falha ao salvar ficha localmente")
            saveErrors.value = saveErrors.value + (character.id to failure)
            message.value = failure
        }
    }

    private suspend fun flushPendingAutosave(characterId: String, scheduleRemote: Boolean = true) {
        autosaveJobs.remove(characterId)
        val character = pendingAutosaves.remove(characterId) ?: return
        if (!scheduleRemote) {
            remoteSyncDebounceJobs.remove(characterId)?.cancel()
        }
        persistLocally(character = character, scheduleRemote = scheduleRemote, immediateRemote = false)
    }

    private suspend fun flushAllPendingAutosaves() {
        val pending = pendingAutosaves.values.toList()
        autosaveJobs.values.forEach(Job::cancel)
        autosaveJobs.clear()
        pendingAutosaves.clear()
        cancelRemoteSyncDebounces()
        pending.forEach { persistLocally(character = it, scheduleRemote = false, immediateRemote = false) }
    }

    private fun cancelRemoteSyncDebounces() {
        remoteSyncDebounceJobs.values.forEach(Job::cancel)
        remoteSyncDebounceJobs.clear()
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

    private fun hasActiveSyncWork(excludingJob: Job? = null): Boolean {
        if (syncJob != null && syncJob !== excludingJob && syncJob?.isActive == true) return true
        return characterSyncJobs.values.any { it !== excludingJob && it.isActive }
    }

    private fun deferCharacterSyncIfBusy(characterId: String, fromCloud: Boolean): Boolean {
        if (syncJob?.isActive == true) {
            if (fromCloud) syncRequested = true else recordCharacterSyncRerun(characterId, fromCloud)
            return true
        }
        if (characterSyncJobs[characterId]?.isActive == true) {
            recordCharacterSyncRerun(characterId, fromCloud)
            return true
        }
        return false
    }

    private fun recordCharacterSyncRerun(characterId: String, fromCloud: Boolean) {
        characterSyncRerunPullRemote[characterId] =
            (characterSyncRerunPullRemote[characterId] == true) || fromCloud
    }

    private suspend fun runCharacterSyncJob(session: UserSession, characterId: String, fromCloud: Boolean) {
        loadState.value = loadState.value.copy(
            syncing = true,
            cloudSyncing = loadState.value.cloudSyncing || fromCloud,
        )
        val thisJob = currentCoroutineContext()[Job]
        try {
            runCatching { repository.syncCharacter(session, characterId, pullRemote = fromCloud) }
                .onSuccess { charConflicts ->
                    conflicts.value = conflicts.value.filterNot { it.local.id == characterId } + charConflicts
                }
                .onFailure { error ->
                    if (error is CancellationException) throw error
                    android.util.Log.e("SDO_SYNC", "syncCharacter($characterId) failed", error)
                }
        } finally {
            finishCharacterSyncJob(session, characterId, fromCloud, thisJob)
        }
    }

    private fun finishCharacterSyncJob(
        session: UserSession,
        characterId: String,
        fromCloud: Boolean,
        thisJob: Job?,
    ) {
        if (characterSyncJobs[characterId] === thisJob) characterSyncJobs.remove(characterId)
        val rerunPull = characterSyncRerunPullRemote.remove(characterId)
        val otherActive = hasActiveSyncWork(excludingJob = thisJob)
        val keepCloudSyncing = cloudSyncPulseMs > 0L && cloudSyncPulseJob?.isActive == true
        val clearCloudSyncing = fromCloud && !keepCloudSyncing && !otherActive
        loadState.value = loadState.value.copy(
            syncing = otherActive,
            cloudSyncing = if (clearCloudSyncing) false else loadState.value.cloudSyncing,
        )
        if (rerunPull != null && currentSession.value == session) {
            startCharacterSync(characterId, fromCloud = rerunPull)
        }
    }

    private suspend fun executeFullSyncCycle(session: UserSession): List<Pair<String, Throwable>> {
        val failures = mutableListOf<Pair<String, Throwable>>()
        coroutineScope {
            val campaignJob = async { runCatching { campaignRepository.sync(session) } }
            val ownerJob = async { runCatching { ownerRepository.sync(session) } }
            campaignJob.await().onFailure { recordSyncFailure(failures, "campanhas", "campaignRepository.sync", it) }
            ownerJob.await().onFailure { recordSyncFailure(failures, "administração", "ownerRepository.sync", it) }
        }
        runCatching {
            operationsRepository.sync(session, accessibleCampaignIds.value, manageableCampaignIds.value)
        }.onFailure { recordSyncFailure(failures, "operações", "operationsRepository.sync", it) }
        runCatching { conflicts.value = repository.sync(session) }
            .onFailure { recordSyncFailure(failures, "fichas pessoais", "characterRepository.sync", it) }
        return failures
    }

    private fun recordSyncFailure(
        failures: MutableList<Pair<String, Throwable>>,
        area: String,
        tag: String,
        error: Throwable,
    ) {
        android.util.Log.e("SDO_SYNC", "$tag failed", error)
        failures += area to error
    }

    private fun reportSyncFailures(failures: List<Pair<String, Throwable>>) {
        if (failures.isEmpty()) {
            lastSyncFailure = null
            syncFailure.value = null
            return
        }
        val failureMessage = formatSyncFailureMessage(failures)
        syncFailure.value = failureMessage
        if (failureMessage != lastSyncFailure) message.value = failureMessage
        lastSyncFailure = failureMessage
    }

    private fun finishFullSyncJob(thisJob: Job?) {
        if (syncJob !== thisJob) return
        syncJob = null
        val otherActive = hasActiveSyncWork(excludingJob = thisJob)
        val keepCloudSyncing = cloudSyncPulseJob?.isActive == true
        loadState.value = CharacterLoadState(syncing = otherActive, cloudSyncing = keepCloudSyncing)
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
