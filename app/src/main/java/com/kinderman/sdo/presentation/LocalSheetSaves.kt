package com.kinderman.sdo.presentation

import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.usecase.SaveCharacter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Owns in-memory drafts until the repository confirms their local transaction. */
internal class LocalSheetSaves(
    private val scope: CoroutineScope,
    private val session: StateFlow<UserSession?>,
    private val saveCharacter: SaveCharacter,
    private val debounceMs: Long,
    private val onSaved: (String) -> Unit,
    private val onFailed: (String, Throwable) -> Unit,
    private val onReadyToSync: (String, Boolean) -> Unit,
) {
    private class Draft(val session: UserSession, val character: Character, val immediate: Boolean) {
        var committed = false
    }

    private val writeMutex = Mutex()
    private val pending = mutableMapOf<String, Draft>()
    private val debounceJobs = mutableMapOf<String, Job>()

    fun hasPending(characterId: String): Boolean = characterId in pending

    fun queue(character: Character, hold: Boolean = false, immediate: Boolean = false) {
        val account = session.value ?: return
        val id = character.id
        val draft = Draft(account, character, immediate)
        pause(id)
        pending[id] = draft
        if (hold) return
        if (immediate || debounceMs <= 0L) {
            scope.launch { write(draft, scheduleRemote = true) }
        } else {
            debounceJobs[id] = scope.launch {
                delay(debounceMs)
                debounceJobs.remove(id)
                write(draft, scheduleRemote = true)
            }
        }
    }

    fun pause(characterId: String) {
        debounceJobs.remove(characterId)?.cancel()
    }

    fun discard(characterId: String) {
        pause(characterId)
        pending.remove(characterId)
    }

    fun reset() {
        pauseAll()
        pending.clear()
    }

    fun flushAsync(characterId: String, scheduleRemote: Boolean) {
        val draft = pending[characterId] ?: return
        pause(characterId)
        scope.launch { write(draft, scheduleRemote) }
    }

    suspend fun flush(characterId: String): Boolean {
        pause(characterId)
        val draft = pending[characterId] ?: return true
        return write(draft, scheduleRemote = false)
    }

    suspend fun flushAll() {
        pauseAll()
        pending.values.toList().forEach { write(it, scheduleRemote = false) }
    }

    private fun pauseAll() {
        debounceJobs.values.forEach(Job::cancel)
        debounceJobs.clear()
    }

    private suspend fun write(draft: Draft, scheduleRemote: Boolean): Boolean = writeMutex.withLock {
        val id = draft.character.id
        if (!isCurrent(draft)) {
            return@withLock draft.committed && session.value == draft.session && id !in pending
        }
        val failure = runCatching { saveCharacter(draft.session, draft.character) }.exceptionOrNull()
        if (failure is CancellationException) throw failure
        // A newer edit or a session reset may have replaced this draft during the write.
        if (!isCurrent(draft)) return@withLock false
        if (failure != null) {
            onFailed(id, failure)
            return@withLock false
        }
        draft.committed = true
        pending.remove(id)
        onSaved(id)
        if (scheduleRemote) onReadyToSync(id, draft.immediate)
        true
    }

    private fun isCurrent(draft: Draft): Boolean =
        session.value == draft.session && pending[draft.character.id] === draft
}
