package com.kinderman.sdo.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.kinderman.sdo.data.local.CharacterDao
import com.kinderman.sdo.data.local.CharacterMigrationManager
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.sync.SparkFirestoreSyncEngine
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetSyncStatus
import com.kinderman.sdo.domain.model.AppDispatchers
import com.kinderman.sdo.domain.model.UserProfile
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.repository.CharacterRepository
import com.kinderman.sdo.domain.repository.RemoteSyncEvent
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class SyncedCharacterRepository(
    private val dao: CharacterDao,
    private val migrationManager: CharacterMigrationManager,
    private val syncEngine: SparkFirestoreSyncEngine,
    private val dispatchers: AppDispatchers,
) : CharacterRepository {

    private fun <T> Flow<T>.applyDefaultDispatcher(): Flow<T> =
        flowOn(dispatchers.default)

    override fun observeSyncStatus(session: UserSession): Flow<SheetSyncStatus> =
        syncEngine.observeStatus(session)

    override fun observeIntents(session: UserSession): Flow<List<SheetIntent>> =
        syncEngine.observeIntents(session)

    override fun observeConflicts(session: UserSession): Flow<List<SheetConflictItem>> =
        syncEngine.observeConflicts(session)

    override suspend fun resolveIntentConflict(
        session: UserSession,
        conflictId: String,
        useRemote: Boolean,
        customValueJson: String?,
    ) {
        syncEngine.resolveIntentConflict(session, conflictId, useRemote, customValueJson)
    }

    override suspend fun resumeStalled(session: UserSession) {
        syncEngine.resumeStalled(session)
    }

    override suspend fun retryAccessDeniedDraft(session: UserSession, intentId: String) {
        syncEngine.retryAccessDeniedDraft(session, intentId)
    }

    override suspend fun discardDraft(session: UserSession, intentId: String) {
        syncEngine.discardDraft(session, intentId)
    }

    override fun observeOfflineEditableIds(session: UserSession): Flow<Set<String>> =
        syncEngine.observeOfflineEditableIds(session)

    override suspend fun supportsOfflineEditing(characterId: String): Boolean {
        val uid = runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty()
        return if (uid.isNotBlank()) {
            syncEngine.supportsOffline(uid, characterId)
        } else {
            dao.get(characterId) != null
        }
    }

    override suspend fun setFieldPresence(
        session: UserSession,
        characterId: String,
        fieldKey: String?,
        active: Boolean,
    ) {
        syncEngine.setFieldPresence(session, characterId, fieldKey, active)
    }

    override fun observeFieldPresence(session: UserSession, characterId: String): Flow<Map<String, String>> =
        syncEngine.observeFieldPresence(session, characterId)

    override fun observe(session: UserSession): Flow<List<Character>> = flow {
        syncEngine.ensureAccountProjected(session.uid)
        emitAll(
            (if (session.isAdmin) dao.observeAll() else dao.observe(session.uid))
                .map { records ->
                    records.map { record ->
                        val migrated = migrationManager.migrate(record, markDirty = false)
                        migrated.toDomain().let { value -> value.copy(editingBase = value) }
                    }
                }
                .distinctUntilChanged()
                .applyDefaultDispatcher(),
        )
    }

    override fun observeOne(id: String): Flow<Character?> = flow {
        coroutineScope {
            val listener = launch { syncEngine.observeOpenSheet(id).collect {} }
            try {
                emitAll(dao.observeOne(id).map { record ->
                    record?.let {
                        val migrated = migrationManager.migrate(it, markDirty = false)
                        migrated.toDomain().let { value -> value.copy(editingBase = value) }
                    }
                }.distinctUntilChanged())
            } finally {
                listener.cancel()
            }
        }
    }.applyDefaultDispatcher()

    override fun observeRemoteChanges(session: UserSession, campaignIds: Set<String>): Flow<RemoteSyncEvent> =
        syncEngine.observeRemoteChanges(session, campaignIds)

    override suspend fun create(session: UserSession, ownerId: String, campaignId: String): Character {
        return syncEngine.create(session, ownerId, campaignId)
    }

    override suspend fun save(session: UserSession, character: Character) {
        // The caller schedules the outbox after the latest draft commits.
        syncEngine.save(session, character, scheduleDrain = false)
    }

    override suspend fun setPlayerLocked(session: UserSession, character: Character, locked: Boolean) {
        syncEngine.setPlayerLocked(session, character, locked)
    }

    override suspend fun setHistorianLocked(session: UserSession, character: Character, locked: Boolean) {
        syncEngine.setHistorianLocked(session, character, locked)
    }

    override suspend fun transferOwnership(session: UserSession, character: Character, owner: UserProfile) {
        syncEngine.transferOwnership(session, character, owner)
    }

    override suspend fun delete(session: UserSession, character: Character) {
        syncEngine.delete(session, character)
    }

    override suspend fun sync(session: UserSession, beforeSheets: suspend () -> Boolean): Boolean =
        syncEngine.sync(session, beforeSheets)

    override fun endSession(session: UserSession) {
        syncEngine.onLogout(session.uid)
    }

    override fun scheduleUpload(session: UserSession, characterId: String, immediate: Boolean) {
        if (characterId.isNotBlank()) syncEngine.schedule(session.uid, characterId, immediate)
    }

    override suspend fun refreshCharacter(session: UserSession, characterId: String) {
        syncEngine.refreshCharacter(session.uid, characterId)
    }
}
