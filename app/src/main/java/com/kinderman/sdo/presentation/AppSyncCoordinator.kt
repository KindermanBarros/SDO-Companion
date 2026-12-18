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
    private val localSaves = LocalSheetSaves(
        scope = scope,
        session = currentSession,
        saveCharacter = SaveCharacter(repository),
        debounceMs = autosaveDebounceMs,
        onSaved = { id -> saveErrors.value = saveErrors.value - id },
        onFailed = { id, error ->
            val failure = formatAppUserMessage(error, "Falha ao salvar ficha localmente")
            saveErrors.value = saveErrors.value + (id to failure)
            message.value = failure
        },
        onReadyToSync = { id, immediate -> scheduleRemoteSync(id, immediate) },
    )
    private val remoteSyncDebounceJobs = mutableMapOf<String, Job>()
    private val characterSyncJobs = mutableMapOf<String, Job>()
    private val characterSyncRerunPullRemote = mutableMapOf<String, Boolean>()
    private var cloudSyncPulseJob: Job? = null
    private var syncJob: Job? = null
    private var syncRequested = false
    private var flushDraftsOnRerun = false
    private var lastSyncFailure: String? = null
    var automaticSync: Boolean = true
        private set

    fun setAutomaticSync(enabled: Boolean) {
        val shouldSyncPendingChanges = enabled && !automaticSync
        automaticSync = enabled
        if (shouldSyncPendingChanges) {
            flushAndSync(RemoteSyncTrigger.MANUAL)
        }
    }

    fun hasPendingAutosave(characterId: String): Boolean = localSaves.hasPending(characterId)

    fun cancelDebouncesForFocusedField(characterId: String) {
        localSaves.pause(characterId)
        remoteSyncDebounceJobs.remove(characterId)?.cancel()
    }

    fun flushPendingAutosaveAsync(characterId: String, scheduleRemote: Boolean) {
        localSaves.flushAsync(characterId, scheduleRemote)
    }

    fun saveImmediate(character: Character) {
        remoteSyncDebounceJobs.remove(character.id)?.cancel()
        localSaves.queue(character, immediate = true)
    }

    fun queueAutosave(character: Character, hasFocusedFields: Boolean) {
        remoteSyncDebounceJobs.remove(character.id)?.cancel()
        localSaves.queue(character, hold = hasFocusedFields)
    }

    fun cancelCharacterWork(characterId: String) {
        localSaves.discard(characterId)
        remoteSyncDebounceJobs.remove(characterId)?.cancel()
        characterSyncJobs.remove(characterId)?.cancel()
        characterSyncRerunPullRemote.remove(characterId)
    }

    fun closeCharacter(character: Character) {
        val session = currentSession.value ?: return
        localSaves.pause(character.id)
        val queuedRemoteSync = remoteSyncDebounceJobs.remove(character.id)
        queuedRemoteSync?.cancel()
        if (!localSaves.hasPending(character.id) && queuedRemoteSync == null) return
        scope.launch {
            val saved = localSaves.flush(session, character.id)
            if (saved && session == currentSession.value &&
                shouldRunRemoteSync(automaticSync, RemoteSyncTrigger.SHEET_CLOSED)
            ) {
                startCharacterSync(character.id)
            }
        }
    }

    fun flushAndSync(trigger: RemoteSyncTrigger) {
        val session = currentSession.value ?: return
        cancelRemoteSyncDebounces()
        scope.launch {
            val saved = localSaves.flush(session)
            if (saved && session == currentSession.value && shouldRunRemoteSync(automaticSync, trigger)) {
                startSync(initial = false, flushDrafts = true)
            }
        }
    }

    fun resetAll() {
        localSaves.reset()
        cancelRemoteSyncDebounces()
        characterSyncJobs.values.forEach(Job::cancel)
        characterSyncJobs.clear()
        characterSyncRerunPullRemote.clear()
        cloudSyncPulseJob?.cancel()
        cloudSyncPulseJob = null
        syncJob?.cancel()
        syncJob = null
        syncRequested = false
        flushDraftsOnRerun = false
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

    fun startSync(initial: Boolean, fromCloud: Boolean = false, flushDrafts: Boolean = false) {
        val session = currentSession.value ?: return
        if (session.uid == AppViewModel.DEMO_USER_ID) return
        if (!connectivityMonitor.isOnline.value) {
            loadState.value = CharacterLoadState()
            return
        }
        if (syncJob?.isActive == true) {
            syncRequested = true
            flushDraftsOnRerun = flushDraftsOnRerun || flushDrafts
            return
        }
        syncJob = scope.launch {
            loadState.value = loadState.value.copy(
                initialLoading = initial,
                syncing = true,
                cloudSyncing = loadState.value.cloudSyncing || fromCloud,
            )
            try {
                runCatching { executeFullSyncCycle(session, flushDrafts) }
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

    private suspend fun executeFullSyncCycle(
        session: UserSession,
        flushDrafts: Boolean,
    ): List<Pair<String, Throwable>> {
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
        if (flushDrafts && !localSaves.flush(session)) return failures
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
            val flushDrafts = flushDraftsOnRerun
            flushDraftsOnRerun = false
            startSync(initial = false, flushDrafts = flushDrafts)
        } else if (characterSyncRerunPullRemote.isNotEmpty()) {
            val reruns = characterSyncRerunPullRemote.toMap()
            characterSyncRerunPullRemote.clear()
            reruns.forEach { (id, pull) -> startCharacterSync(id, fromCloud = pull) }
        }
    }
}
