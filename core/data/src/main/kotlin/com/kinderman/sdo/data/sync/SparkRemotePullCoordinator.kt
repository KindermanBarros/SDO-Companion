package com.kinderman.sdo.data.sync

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

internal class SparkRemotePullCoordinator(
    private val state: SparkSyncEngineState,
    private val hooks: SparkEngineHooks,
) {
    private val localStore get() = state.localStore

    suspend fun sync(session: UserSession): List<CharacterSyncConflict> {
        val uid = session.uid
        if (uid.isBlank() || uid == DEMO_ACCOUNT_ID || !state.isAccountCurrent(uid)) return emptyList()
        hooks.ensureAccountProjected(uid)
        drainWithRetry(uid, null)

        val ownedCampaignIds = localStore.listOwnedActiveCampaignIds(uid)
        val accessibleIds = state.transfers.track(uid, "", "discover") {
            state.remoteGateway.fetchAccessibleSheetIds(uid, ownedCampaignIds, session.isAdmin)
        }

        // Bounded cloud reads: a sheet is only re-downloaded in full when it is new locally or its
        // head (root revision / latest receipt) moved; unchanged sheets cost two small reads.
        val downloads = coroutineScope {
            accessibleIds.map { sheetId ->
                async {
                    runCatching { refreshDiscoveredSheet(uid, sheetId) }
                        .onFailure { if (it is CancellationException) throw it }
                }
            }.awaitAll()
        }

        // Remove clean sheets that are no longer accessible (e.g. unlinked by player).
        if (!state.isAccountCurrent(uid)) return emptyList()
        pruneInaccessibleCleanSheets(uid, accessibleIds)
        downloads.forEach { it.getOrThrow() }
        return emptyList()
    }

    private suspend fun pruneInaccessibleCleanSheets(uid: String, accessibleIds: Set<String>) {
        localStore.listAccountSheets(uid)
            .filter { it.sheetId !in accessibleIds }
            .forEach { deleteMissingRemoteSheetIfClean(uid, it.sheetId) }
    }

    suspend fun syncCharacter(
        session: UserSession,
        characterId: String,
        pullRemote: Boolean = true,
    ): List<CharacterSyncConflict> {
        val uid = session.uid
        if (uid.isBlank() || uid == DEMO_ACCOUNT_ID || characterId.isBlank()) return emptyList()
        if (!state.isAccountCurrent(uid)) return emptyList()
        hooks.ensureAccountProjected(uid)
        drainWithRetry(uid, characterId)
        if (pullRemote) {
            refreshDiscoveredSheet(uid, characterId)
        }
        return emptyList()
    }

    private suspend fun drainWithRetry(accountId: String, sheetId: String?) {
        if (!hooks.drainAccount(accountId, sheetId) && state.isAccountCurrent(accountId)) {
            state.workScheduler.schedule(accountId)
        }
    }

    private suspend fun readHead(accountId: String, sheetId: String) =
        state.transfers.track(accountId, sheetId, "head") { state.remoteGateway.fetchSheetHead(sheetId) }

    suspend fun refreshDiscoveredSheet(accountId: String, sheetId: String) {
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
        if (head == null || existing.sheetRevision != head.rootRevision || existing.sheetDeleted != head.deleted) {
            return false
        }
        return existing.fieldRevisions[LAST_OPERATION_MARKER] == head.latestOperationAtMs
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
        head?.let { fieldRevisions[LAST_OPERATION_MARKER] = it.latestOperationAtMs }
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
        val snapshot = fetchRemoteSnapshot(accountId, sheetId, prefetchedHead)
        if (snapshot == null) {
            deleteMissingRemoteSheetIfClean(accountId, sheetId)
            return false
        }
        if (!state.isAccountCurrent(accountId)) return false
        localStore.withTransaction {
            val existing = localStore.getAccountSheet(accountId, sheetId)?.toSnapshot()
            val merged = mergeRemoteSnapshotMonotonically(existing, snapshot)
            if (merged != null) {
                localStore.upsertAccountSheet(merged.toRecord())
            }
            state.reprojectSheetLocked(accountId, sheetId)
        }
        return true
    }

    private suspend fun deleteMissingRemoteSheetIfClean(accountId: String, sheetId: String) {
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
        state.remoteGateway.observeSheetReceipts(sheetId, ownUid = uid).collect {
            refreshOpenSheetSafely(uid, sheetId)
            emit(Unit)
        }
    }

    private suspend fun refreshOpenSheetSafely(uid: String, sheetId: String) {
        runCatching {
            if (!state.isAccountCurrent(uid)) return@runCatching
            refreshDiscoveredSheet(uid, sheetId)
        }.onFailure { error ->
            if (error is CancellationException) throw error
            state.errors.value = error.message
        }
    }
}
