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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

internal class AppSyncCoordinator(
    scope: CoroutineScope,
    private val repository: CharacterRepository,
    private val ownerRepository: OwnerRepository,
    private val campaignRepository: CampaignRepository,
    private val operationsRepository: OperationsRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val currentSession: StateFlow<UserSession?>,
    private val accessibleCampaignIds: StateFlow<Set<String>>,
    private val manageableCampaignIds: StateFlow<Set<String>>,
    private val conflicts: MutableStateFlow<List<CharacterSyncConflict>>,
    private val syncFailure: MutableStateFlow<String?>,
    private val saveErrors: MutableStateFlow<Map<String, String>>,
    private val message: MutableStateFlow<String?>,
    autosaveDebounceMs: Long,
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
        onReadyToSync = { id, immediate -> if (automaticSync) startCharacterSync(id, immediate) },
    )
    private val sessionScope = CoroutineScope(scope.coroutineContext + SupervisorJob(scope.coroutineContext[Job]))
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
    }

    fun flushPendingAutosaveAsync(characterId: String, scheduleRemote: Boolean) {
        localSaves.flushAsync(characterId, scheduleRemote)
    }

    fun saveImmediate(character: Character) {
        localSaves.queue(character, immediate = true)
    }

    fun queueAutosave(character: Character, hasFocusedFields: Boolean) {
        localSaves.queue(character, hold = hasFocusedFields)
    }

    fun cancelCharacterWork(characterId: String) {
        localSaves.discard(characterId)
    }

    fun closeCharacter(character: Character) {
        val session = currentSession.value ?: return
        localSaves.pause(character.id)
        if (!localSaves.hasPending(character.id)) return
        sessionScope.launch {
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
        android.util.Log.d("SDO_SYNC", "trigger=$trigger")
        sessionScope.launch {
            if (trigger == RemoteSyncTrigger.MANUAL && connectivityMonitor.isOnline.value) {
                runCatching { repository.resumeStalled(session) }.onFailure {
                    if (it is CancellationException) throw it
                    syncFailure.value = "Falha ao retomar sincronização."
                    return@launch
                }
            }
            val saved = localSaves.flush(session)
            if (saved && session == currentSession.value && shouldRunRemoteSync(automaticSync, trigger)) {
                startSync(flushDrafts = true)
            }
        }
    }

    fun resetAll() {
        sessionScope.coroutineContext.cancelChildren()
        localSaves.reset()
        lastSyncFailure = null
    }

    fun handleConnectivityChange(wasOnline: Boolean, online: Boolean) {
        if (!online || !automaticSync) return
        val session = currentSession.value
        if (!wasOnline && session != null && session.uid != AppViewModel.DEMO_USER_ID) {
            syncFailure.value = null
            lastSyncFailure = null
            startSync()
        }
    }

    fun handleRemoteSyncEvent(session: UserSession, event: RemoteSyncEvent) {
        if (!event.fromCloud || session != currentSession.value || !connectivityMonitor.isOnline.value) return
        if (event.fullSync) {
            if (automaticSync) startSync()
        } else {
            event.characterIds.forEach { id -> refreshCharacter(session, id) }
        }
    }

    private fun refreshCharacter(session: UserSession, id: String) {
        sessionScope.launch {
            runCatching { repository.refreshCharacter(session, id) }.onFailure { error ->
                if (error is CancellationException) throw error
                if (session == currentSession.value) {
                    syncFailure.value = formatAppUserMessage(error, "Falha ao sincronizar ficha")
                }
            }
        }
    }

    fun startCharacterSync(characterId: String, immediate: Boolean = true) {
        val session = currentSession.value ?: return
        repository.scheduleUpload(session, characterId, immediate)
    }

    fun startSync(flushDrafts: Boolean = false) {
        val session = currentSession.value ?: return
        if (session.uid == AppViewModel.DEMO_USER_ID || !connectivityMonitor.isOnline.value) return
        sessionScope.launch {
            val failures = mutableListOf<Pair<String, Throwable>>()
            val result = runCatching {
                repository.sync(session) {
                    refreshCampaignData(session, failures)
                    session == currentSession.value && (!flushDrafts || localSaves.flush(session))
                }
            }.onFailure { recordSyncFailure(failures, "fichas pessoais", "characterRepository.sync", it) }
            if (session != currentSession.value || result.getOrNull() == null && result.isSuccess) return@launch
            result.getOrNull()?.let { conflicts.value = it }
            reportSyncFailures(failures)
        }
    }

    private suspend fun refreshCampaignData(
        session: UserSession,
        failures: MutableList<Pair<String, Throwable>>,
    ) {
        coroutineScope {
            val campaignJob = async { runCatching { campaignRepository.sync(session) } }
            val ownerJob = async { runCatching { ownerRepository.sync(session) } }
            campaignJob.await().onFailure { recordSyncFailure(failures, "campanhas", "campaignRepository.sync", it) }
            ownerJob.await().onFailure { recordSyncFailure(failures, "administração", "ownerRepository.sync", it) }
        }
        runCatching {
            operationsRepository.sync(session, accessibleCampaignIds.value, manageableCampaignIds.value)
        }.onFailure { recordSyncFailure(failures, "operações", "operationsRepository.sync", it) }
    }

    private fun recordSyncFailure(
        failures: MutableList<Pair<String, Throwable>>,
        area: String,
        tag: String,
        error: Throwable,
    ) {
        if (error is CancellationException) throw error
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
}
