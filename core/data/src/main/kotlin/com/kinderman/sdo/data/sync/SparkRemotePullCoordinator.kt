package com.kinderman.sdo.data.sync

import android.util.LruCache
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.domain.model.AccountSheetSnapshot
import com.kinderman.sdo.domain.model.CharacterSyncConflict
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.preservePersonalNoteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

internal class SparkRemotePullCoordinator(
    private val state: SparkSyncEngineState,
    private val hooks: SparkEngineHooks,
) {
    // Keep exact remote properties, including unknown keys, separate from Room's editable projection.
    private data class Baseline(val head: SparkSheetHead, val documents: SparkSheetDocuments)
    private val baselines = LruCache<Pair<String, String>, Baseline>(8)

    fun clearBaselines() = baselines.evictAll()

    private val localStore get() = state.localStore

    private val refreshMutex = Mutex()
    private val pending = mutableMapOf<Pair<String, String?>, Any>()
    private val downloads = Semaphore(6)

    // Collapse signals waiting for the same read. Once reading starts a newer signal
    // may represent a later revision, so reserve at most one subsequent read.
    private suspend fun <T> refresh(uid: String, sheetId: String?, action: suspend () -> T): T? {
        val key = uid to sheetId
        val token = Any()
        synchronized(pending) {
            if (key in pending) return null
            pending[key] = token
        }
        try {
            return refreshMutex.withLock {
                synchronized(pending) { pending.remove(key, token) }
                if (state.isAccountCurrent(uid) && state.online()) action() else null
            }
        } finally {
            synchronized(pending) { pending.remove(key, token) }
        }
    }

    suspend fun sync(session: UserSession, beforeSheets: suspend () -> Boolean): List<CharacterSyncConflict>? =
        refresh(session.uid, null) {
            if (beforeSheets()) syncSheets(session) else null
        }

    private suspend fun syncSheets(session: UserSession): List<CharacterSyncConflict> {
        val uid = session.uid
        if (uid.isBlank() || uid == DEMO_ACCOUNT_ID || !state.isAccountCurrent(uid)) return emptyList()
        hooks.ensureAccountProjected(uid)
        drainWithRetry(uid, null)
        if (!state.isAccountCurrent(uid)) return emptyList()

        val ownedCampaignIds = localStore.listOwnedActiveCampaignIds(uid)
        val accessibleIds = state.transfers.track(uid, "", "discover") {
            state.remoteGateway.fetchAccessibleSheetIds(uid, ownedCampaignIds, session.isAdmin)
        }

        // Bounded cloud reads: a sheet is only re-downloaded in full when it is new locally or its
        // head (root revision / latest receipt) moved; unchanged sheets cost two small reads.
        val results = coroutineScope {
            accessibleIds.map { sheetId ->
                async {
                    runCatching { downloads.withPermit { refreshDiscoveredSheet(uid, sheetId) } }
                        .onFailure { if (it is CancellationException) throw it }
                }
            }.awaitAll()
        }

        // Remove clean sheets that are no longer accessible (e.g. unlinked by player).
        if (!state.isAccountCurrent(uid)) return emptyList()
        pruneInaccessibleCleanSheets(uid, accessibleIds)
        results.forEach { it.getOrThrow() }
        return emptyList()
    }

    private suspend fun pruneInaccessibleCleanSheets(uid: String, accessibleIds: Set<String>) {
        localStore.listAccountSheets(uid)
            .filter { it.sheetId !in accessibleIds }
            .forEach { deleteMissingRemoteSheetIfClean(uid, it.sheetId) }
    }

    suspend fun refreshCharacter(uid: String, sheetId: String) {
        if (sheetId.isBlank() || uid.isBlank() || uid == DEMO_ACCOUNT_ID) return
        refresh(uid, sheetId) { refreshDiscoveredSheet(uid, sheetId) }
    }

    private suspend fun drainWithRetry(accountId: String, sheetId: String?) {
        if (!hooks.drainAccount(accountId, sheetId) && state.isAccountCurrent(accountId)) {
            state.workScheduler.schedule(accountId)
        }
    }

    private suspend fun readHead(accountId: String, sheetId: String) =
        state.transfers.track(accountId, sheetId, "head") { state.remoteGateway.fetchSheetHead(sheetId) }

    private suspend fun refreshDiscoveredSheet(accountId: String, sheetId: String) {
        if (!state.isAccountCurrent(accountId)) return
        val existing = localStore.getAccountSheet(accountId, sheetId)?.toSnapshot()
        var prefetchedHead: SparkSheetHead? = null
        if (existing != null && LAST_OPERATION_MARKER in existing.fieldRevisions) {
            prefetchedHead = readHead(accountId, sheetId)
            if (isUnchangedHead(existing, prefetchedHead)) return
        }
        refreshSheetFromRemote(accountId, sheetId, prefetchedHead)
    }

    private fun isUnchangedHead(
        existing: AccountSheetSnapshot,
        head: SparkSheetHead?,
    ): Boolean {
        if (head == null || !head.compatible) return false
        if (existing.sheetRevision != head.rootRevision || existing.sheetDeleted != head.deleted) {
            return false
        }
        return existing.fieldRevisions[RECEIPT_PREFIX + head.latestOperationId] == head.latestOperationAtMs
    }

    suspend fun fetchRemoteSnapshot(
        accountId: String,
        sheetId: String,
        prefetchedHead: SparkSheetHead? = null,
    ): AccountSheetSnapshot? {
        check(state.isAccountCurrent(accountId)) { "A conta ativa mudou durante a sincronizaÃ§Ã£o." }
        val head = prefetchedHead ?: readHead(accountId, sheetId)
        val docs = state.transfers.track(accountId, sheetId, "snapshot") {
            state.remoteGateway.fetchSheetDocuments(sheetId)
        } ?: return null

        return decodeSnapshot(accountId, sheetId, head, docs)
    }

    private suspend fun decodeSnapshot(
        accountId: String,
        sheetId: String,
        head: SparkSheetHead?,
        docs: SparkSheetDocuments,
    ): AccountSheetSnapshot {
        val existingSheet = localStore.getAccountSheet(accountId, sheetId)
        val preservedLocalUri = existingSheet?.localPhotoUri.orEmpty()
        val localNoteOrder = localStore.getCharacter(sheetId)?.personalNotes.orEmpty()
        val rawDecoded = SparkWireCodec.fromSparkDocuments(
            docs.copy(localPhotoUri = preservedLocalUri),
        ).copy(id = sheetId, dirty = false).toDomain()
        val decodedDomain = rawDecoded.copy(
            personalNotes = preservePersonalNoteOrder(
                decoded = rawDecoded.personalNotes,
                localOrder = localNoteOrder,
            ),
        )

        val fieldRevisions = linkedMapOf<String, Long>()
        docs.fields.forEach { (key, doc) ->
            asLong(doc["revision"])?.let { fieldRevisions["field:$key"] = it }
        }
        val tombstones = linkedSetOf<String>()
        docs.items.forEach { (itemId, bundle) ->
            asLong(bundle.document["revision"])?.let { fieldRevisions["item:$itemId"] = it }
            if ((bundle.document["deleted"] as? Boolean) == true) tombstones += itemId
            bundle.fields.forEach { (fieldKey, fDoc) ->
                asLong(fDoc["revision"])?.let { fieldRevisions["item:$itemId/field:$fieldKey"] = it }
            }
        }
        head?.let {
            fieldRevisions[LAST_OPERATION_MARKER] = it.latestOperationAtMs
            fieldRevisions[RECEIPT_PREFIX + it.latestOperationId] = it.latestOperationAtMs
        }
        val sheetRev = asLong(docs.root["revision"]) ?: 1L
        return AccountSheetSnapshot(
            accountId = accountId,
            sheetId = sheetId,
            sheetRevision = sheetRev,
            fieldRevisions = fieldRevisions,
            confirmedCharacter = decodedDomain,
            tombstonedItemIds = tombstones,
            sheetDeleted = decodedDomain.deleted,
            localPhotoUri = preservedLocalUri,
            updatedAt = state.clock.nowMillis(),
        )
    }

    suspend fun refreshSheetFromRemote(
        accountId: String,
        sheetId: String,
        prefetchedHead: SparkSheetHead? = null,
    ): Boolean {
        if (!state.isAccountCurrent(accountId)) return false
        val head = prefetchedHead ?: readHead(accountId, sheetId)
        val docs = incrementalDocuments(accountId, sheetId, prefetchedHead)
            ?: state.transfers.track(accountId, sheetId, "snapshot") {
                state.remoteGateway.fetchSheetDocuments(sheetId)
            }
        if (docs == null) {
            deleteMissingRemoteSheetIfClean(accountId, sheetId)
            return false
        }
        if (!state.isAccountCurrent(accountId)) return false
        val snapshot = decodeSnapshot(accountId, sheetId, head, docs)
        val accepted = persistSnapshot(snapshot)
        if (accepted && head != null && state.isAccountCurrent(accountId)) {
            baselines.put(accountId to sheetId, Baseline(head, docs))
        }
        return accepted
    }

    private suspend fun incrementalDocuments(
        uid: String,
        sheetId: String,
        head: SparkSheetHead?,
    ): SparkSheetDocuments? {
        val base = baselines.get(uid to sheetId) ?: return null
        if (head == null || !head.compatible || !base.head.compatible) return null
        if (head.deleted || base.head.deleted) return null
        if (head.rootRevision != base.head.rootRevision || base.head.latestOperationId.isBlank()) return null
        if (!base.matchesRoot(head.rootRevision)) return null
        return state.transfers.track(uid, sheetId, "changes") {
            state.remoteGateway.fetchSheetChanges(sheetId, base.head, head, base.documents)
        }
    }

    private fun Baseline.matchesRoot(revision: Long): Boolean {
        val root = documents.root
        if (asLong(root["revision"]) != revision || root["deleted"] != false) return false
        return asInt(root["protocolVersion"]) == SparkWireCodec.PROTOCOL_VERSION &&
            asInt(root["schemaVersion"]) == SparkWireCodec.SCHEMA_VERSION
    }

    private suspend fun persistSnapshot(snapshot: AccountSheetSnapshot): Boolean = localStore.withTransaction {
        val uid = snapshot.accountId
        if (!state.isAccountCurrent(uid)) return@withTransaction false
        val existing = localStore.getAccountSheet(uid, snapshot.sheetId)?.toSnapshot()
        val merged = mergeRemoteSnapshotMonotonically(existing, snapshot) ?: return@withTransaction false
        localStore.upsertAccountSheet(merged.toRecord())
        state.reprojectSheetLocked(uid, snapshot.sheetId)
        merged === snapshot
    }

    private suspend fun deleteMissingRemoteSheetIfClean(accountId: String, sheetId: String) {
        baselines.remove(accountId to sheetId)
        localStore.withTransaction {
            if (!state.isAccountCurrent(accountId)) return@withTransaction
            val hasPending = localStore.listIntentsForSheet(accountId, sheetId)
                .any { it.status != SheetIntentStatus.CONFIRMED.name }
            if (!hasPending) {
                localStore.deleteAccountSheet(accountId, sheetId)
                if (state.activeAccountId == accountId) localStore.purgeCharacter(sheetId)
            }
        }
    }

    fun observeOpenSheet(sheetId: String): Flow<Unit> = flow {
        val uid = state.currentUidProvider() ?: return@flow
        if (!state.isAccountCurrent(uid) || uid == DEMO_ACCOUNT_ID) return@flow
        state.remoteGateway.observeSheetReceipts(sheetId, uid) { it in state.recentLocalOperationIds }.collect {
            refreshOpenSheetSafely(uid, sheetId)
            emit(Unit)
        }
    }

    private suspend fun refreshOpenSheetSafely(uid: String, sheetId: String) {
        runCatching {
            if (!state.isAccountCurrent(uid)) return@runCatching
            refreshCharacter(uid, sheetId)
        }.onFailure { error ->
            if (error is CancellationException) throw error
            if (state.isAccountCurrent(uid)) state.errors.value = error.message
        }
    }
}
