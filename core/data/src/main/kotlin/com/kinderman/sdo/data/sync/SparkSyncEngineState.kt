package com.kinderman.sdo.data.sync

import com.google.firebase.Timestamp
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.kinderman.sdo.data.local.AccountSheetRecord
import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.data.local.SheetConflictRecord
import com.kinderman.sdo.data.local.SheetIntentRecord
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.AccountSheetSnapshot
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.OptimisticReplayResult
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.SheetSyncStatus
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.applyPendingIntentsOnConfirmed
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.domain.model.toSyncStatus
import com.kinderman.sdo.domain.repository.RemoteSyncEvent
import java.util.Collections
import java.util.Date
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex

interface SparkSyncObserver {
    fun observeStatus(session: UserSession): Flow<SheetSyncStatus>
    fun observeIntents(session: UserSession): Flow<List<SheetIntent>>
    fun observeConflicts(session: UserSession): Flow<List<SheetConflictItem>>
    fun observeOfflineEditableIds(session: UserSession): Flow<Set<String>>
    suspend fun supportsOffline(accountId: String, sheetId: String): Boolean
    fun observeRemoteChanges(session: UserSession, campaignIds: Set<String>): Flow<RemoteSyncEvent>
    suspend fun setFieldPresence(
        session: UserSession,
        characterId: String,
        fieldKey: String?,
        active: Boolean,
    )
    fun observeFieldPresence(session: UserSession, characterId: String): Flow<Map<String, String>>
}

internal data class SparkSyncEngineConfig(
    val clock: SparkClock,
    val currentUidProvider: () -> String?,
    val drainDebounceMs: Long,
    val online: () -> Boolean,
)

internal class SparkEngineHooks {
    lateinit var ensureAccountProjected: suspend (String) -> Unit
    lateinit var scheduleDrain: (accountId: String, targetSheetId: String?, immediate: Boolean) -> Unit
    lateinit var refreshSheetFromRemote: suspend (accountId: String, sheetId: String) -> Boolean
    lateinit var drainAccount: suspend (accountId: String, targetSheetId: String?) -> Boolean
}

internal class SparkSyncEngineState(
    val localStore: SparkLocalStore,
    val remoteGateway: SparkRemoteGateway,
    val scope: CoroutineScope,
    val workScheduler: SparkWorkScheduler,
    config: SparkSyncEngineConfig,
) {
    val online = config.online
    val clock: SparkClock = config.clock
    val currentUidProvider: () -> String? = config.currentUidProvider
    val drainDebounceMs: Long = config.drainDebounceMs

    val drainMutex = Mutex()
    val accountMutex = Mutex()
    val transfers = SheetTransfers()
    val errors = MutableStateFlow<String?>(null)
    val connectionId: String = UUID.randomUUID().toString()
    val lastPresenceState = ConcurrentHashMap<String, Pair<String?, Long>>()
    val lastUploadedAvatarHash = ConcurrentHashMap<String, String>()
    // Only ordinary edits created here and never claimed for upload may change payload.
    // Eviction or process death conservatively seals the original operation for replay.
    val unsentEdits = boundedOperationIds()
    val recentLocalOperationIds = boundedOperationIds()

    private fun boundedOperationIds(): MutableSet<String> = Collections.synchronizedSet(
        object : LinkedHashMap<String, Boolean>(256, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
                size > MAX_RECENT_LOCAL_OPS
        }.let(Collections::newSetFromMap),
    )
    val reconciledAccounts: MutableSet<String> = Collections.newSetFromMap(ConcurrentHashMap<String, Boolean>())
    val sessionGeneration = AtomicLong(0L)

    @Volatile
    var activeAccountId: String? = null

    fun recordLocalOperation(operationId: String) {
        if (operationId.isBlank()) return
        recentLocalOperationIds += operationId
    }

    /**
     * True only when [accountId] is the signed-in account (demo sessions never use Firestore auth).
     * Every shared-state touch (projection into `characters`, transactions, post-transaction
     * writes of acknowledgements) is gated on this so account A's queue is never driven with
     * account B's credentials.
     */
    fun isAccountCurrent(accountId: String): Boolean =
        accountId == DEMO_ACCOUNT_ID || currentUidProvider() == accountId

    fun isStillCurrent(accountId: String, generation: Long): Boolean =
        sessionGeneration.get() == generation && isAccountCurrent(accountId)

    suspend fun projectAccountToCharactersLocked(accountId: String) {
        localStore.withTransaction {
            val accountSheets = localStore.listAccountSheets(accountId)
            val sheetIds = accountSheets.mapTo(linkedSetOf(), AccountSheetRecord::sheetId)
            reconcileUnindexedCharactersLocked(accountId, sheetIds)
            accountSheets.forEach { sheet ->
                reprojectSheetLocked(accountId, sheet.sheetId)
            }
        }
    }

    private suspend fun reconcileUnindexedCharactersLocked(
        accountId: String,
        sheetIds: Set<String>,
    ) {
        val now = clock.nowMillis()
        localStore.allCharacters()
            .filter { it.id !in sheetIds }
            .forEach { record ->
                if (record.ownerId == accountId) {
                    val snap = AccountSheetSnapshot(
                        accountId = accountId,
                        sheetId = record.id,
                        sheetRevision = 0L,
                        confirmedCharacter = record.copy(dirty = false).toDomain(),
                        localPhotoUri = if (SparkWireCodec.isLocalOnlyPhotoUri(record.photoUri)) record.photoUri else "",
                        updatedAt = now,
                    )
                    localStore.upsertAccountSheet(snap.toRecord())
                } else {
                    localStore.purgeCharacter(record.id)
                }
            }
    }

    suspend fun reprojectSheetLocked(accountId: String, sheetId: String) {
        val record = localStore.getAccountSheet(accountId, sheetId) ?: return
        if (!isAccountCurrent(accountId) || activeAccountId != accountId) return
        val snapshot = record.toSnapshot()
        val intents = orderIntentsTopologically(
            localStore.listIntentsForSheet(accountId, sheetId).map(SheetIntentRecord::toDomain),
        )
        val replay = projectReplay(snapshot, intents)
        persistReplaySideEffectsLocked(intents, replay)
        if (activeAccountId != accountId || !isAccountCurrent(accountId)) return

        val projected = replay.projectedCharacter
        if (projected.deleted) {
            intents.forEach { deleteIntentConflictsLocked(localStore, accountId, it) }
        }
        localStore.upsertCharacter(projected.copy(dirty = false).toRecord())
    }

    private suspend fun persistReplaySideEffectsLocked(
        intents: List<SheetIntent>,
        replay: OptimisticReplayResult,
    ) {
        if (replay.conflicts.isNotEmpty()) {
            localStore.upsertConflicts(replay.conflicts.map(SheetConflictItem::toRecord))
        }
        replay.intents.forEachIndexed { idx, updated ->
            val original = intents.getOrNull(idx)
            if (original != null && original.status != updated.status) {
                localStore.upsertIntent(updated.toRecord())
            }
        }
    }

    suspend fun applyCommittedTargetsToAccountSheetLocked(
        accountId: String,
        intent: SheetIntent,
        resolvedTargets: List<SparkTargetSpec>,
        serverTimestamp: Long,
    ) {
        val existing = localStore.getAccountSheet(accountId, intent.sheetId)?.toSnapshot()
            ?: AccountSheetSnapshot(accountId = accountId, sheetId = intent.sheetId)
        // A pull may already include this receipt or a newer write to the same target.
        val unprojected = resolvedTargets.filter { target ->
            val currentRevision = if (target.kind == TargetKind.SHEET) existing.sheetRevision
            else existing.fieldRevisions[target.canonicalTargetKey()] ?: 0L
            target.nextRevision > currentRevision
        }
        if (unprojected.isEmpty()) return
        val preSnapshot = buildPreCommitSnapshot(existing, unprojected)
        var updatedChar = applyPendingIntentsOnConfirmed(
            confirmed = preSnapshot,
            intents = listOf(intent.copy(targets = unprojected, status = SheetIntentStatus.PENDING)),
        ).projectedCharacter

        var sheetRev = existing.sheetRevision
        val fieldRevs = existing.fieldRevisions.toMutableMap()
        val tombstones = existing.tombstonedItemIds.toMutableSet()
        var sheetDeleted = existing.sheetDeleted

        unprojected.forEach { target ->
            updatedChar = applyExtendedTargetProjection(updatedChar, target)
            when (target.kind) {
                TargetKind.SHEET -> {
                    sheetRev = maxOf(sheetRev, target.nextRevision)
                    sheetDeleted = updateSheetDeletionState(sheetDeleted, target.op)
                    updatedChar = updatedChar.copy(deleted = sheetDeleted)
                }
                TargetKind.FIELD, TargetKind.ITEM_FIELD -> {
                    fieldRevs[target.canonicalTargetKey()] = target.nextRevision
                }
                TargetKind.ITEM -> {
                    fieldRevs[target.canonicalTargetKey()] = target.nextRevision
                    updateItemTombstones(tombstones, target)
                }
            }
        }

        val nextSnap = existing.copy(
            sheetRevision = sheetRev,
            fieldRevisions = fieldRevs,
            confirmedCharacter = projectItemStates(updatedChar, unprojected).copy(dirty = false),
            tombstonedItemIds = tombstones,
            sheetDeleted = sheetDeleted,
            updatedAt = serverTimestamp,
        )
        localStore.upsertAccountSheet(nextSnap.toRecord())
    }

    private fun buildPreCommitSnapshot(
        existing: AccountSheetSnapshot,
        resolvedTargets: List<SparkTargetSpec>,
    ): AccountSheetSnapshot {
        val preRevs = existing.fieldRevisions.toMutableMap()
        var preSheetRev = existing.sheetRevision
        resolvedTargets.forEach { target ->
            if (target.kind == TargetKind.SHEET) {
                preSheetRev = target.expectedRevision
            } else {
                preRevs[target.canonicalTargetKey()] = target.expectedRevision
            }
        }
        return existing.copy(sheetRevision = preSheetRev, fieldRevisions = preRevs)
    }

    private fun updateSheetDeletionState(currentDeleted: Boolean, op: TargetOp): Boolean = when (op) {
        TargetOp.TOMBSTONE -> true
        TargetOp.RESTORE -> false
        else -> currentDeleted
    }

    suspend fun ensureAccountSheetSnapshotLocked(
        accountId: String,
        character: Character,
        now: Long,
    ): AccountSheetSnapshot {
        localStore.getAccountSheet(accountId, character.id)?.let { return it.toSnapshot() }
        val existingChar = localStore.getCharacter(character.id)?.toDomain() ?: character.copy(dirty = false)
        val snap = AccountSheetSnapshot(
            accountId = accountId,
            sheetId = character.id,
            sheetRevision = 0L,
            confirmedCharacter = existingChar.copy(dirty = false),
            localPhotoUri = if (SparkWireCodec.isLocalOnlyPhotoUri(existingChar.photoUri)) existingChar.photoUri else "",
            updatedAt = now,
        )
        localStore.upsertAccountSheet(snap.toRecord())
        return snap
    }

    suspend fun isCampaignHistorian(session: UserSession, character: Character): Boolean {
        if (session.isAdmin) return true
        val cid = normalizeCampaignId(character.campaignId)
        if (cid.isBlank()) return false
        return localStore.getCampaign(cid)?.ownerId == session.uid
    }

    suspend fun isCampaignResponsible(session: UserSession, character: Character): Boolean =
        isCampaignHistorian(session, character)

    suspend fun uploadAvatarIfChanged(sheetId: String, mediaDoc: Map<String, Any?>) {
        val payloadFingerprint = mediaDoc["dataUri"]?.toString() ?: mediaDoc["bytesBase64"]?.toString() ?: return
        val byteLen = payloadFingerprint.toByteArray(Charsets.UTF_8).size
        if (byteLen > SparkWireCodec.MAX_AVATAR_THUMBNAIL_BYTES) return
        if (lastUploadedAvatarHash[sheetId] == payloadFingerprint) return
        runCatching {
            val uid = activeAccountId ?: return
            transfers.track(uid, sheetId, "avatar") { remoteGateway.writeMediaAvatar(sheetId, mediaDoc) }
            lastUploadedAvatarHash[sheetId] = payloadFingerprint
        }
    }

    companion object {
        private const val MAX_RECENT_LOCAL_OPS = 512
        const val PRESENCE_HEARTBEAT_THROTTLE_MS = 25_000L
        const val PRESENCE_TTL_MS = 90_000L

        val plainGson: Gson = GsonBuilder().create()
        val wireGson: Gson = GsonBuilder().serializeNulls().create()
        val revMapType = object : TypeToken<Map<String, Long>>() {}.type
    }
}

internal class DefaultSparkSyncObserver(
    private val state: SparkSyncEngineState,
) : SparkSyncObserver {

    private val problemStatuses = setOf(
        SheetIntentStatus.ACCESS_DENIED.name,
        SheetIntentStatus.CONFLICT.name,
        SheetIntentStatus.REJECTED.name,
    )

    override fun observeStatus(session: UserSession): Flow<SheetSyncStatus> = combine(
        state.localStore.observeIntents(session.uid).map { records -> summarizeQueue(records) },
        state.transfers.active,
        state.errors,
    ) { queue, active, lastErr ->
        val sheets = active.values.filter { it.first == session.uid }.map { it.second }.toSet()
        queue.copy(
            isSyncing = sheets.isNotEmpty(),
            transferringSheets = sheets,
            lastError = lastErr ?: queue.lastError,
        )
    }

    private fun summarizeQueue(records: List<SheetIntentRecord>): SheetSyncStatus {
        val stalled = records.filter {
            it.status == SheetIntentStatus.PENDING.name && SheetRetry.paused(it.error)
        }.map { it.sheetId }.toSet()
        return records.map(SheetIntentRecord::toDomain)
            .toSyncStatus()
            .copy(
                stalledSheets = stalled,
                queuedSheets = records.filter { it.status != SheetIntentStatus.CONFIRMED.name }
                    .map { it.sheetId }.toSet(),
                problemSheets = records.filter { it.status in problemStatuses }.map { it.sheetId }.toSet(),
            )
    }

    override fun observeIntents(session: UserSession): Flow<List<SheetIntent>> =
        state.localStore.observeIntents(session.uid).map { rows -> rows.map(SheetIntentRecord::toDomain) }

    override fun observeConflicts(session: UserSession): Flow<List<SheetConflictItem>> =
        state.localStore.observeOpenConflicts(session.uid).map { rows -> rows.map(SheetConflictRecord::toDomain) }

    override fun observeOfflineEditableIds(session: UserSession): Flow<Set<String>> =
        state.localStore.observeAccountSheets(session.uid).map { rows ->
            rows.mapTo(linkedSetOf(), AccountSheetRecord::sheetId)
        }

    override suspend fun supportsOffline(accountId: String, sheetId: String): Boolean {
        if (accountId.isBlank() || sheetId.isBlank()) return false
        return state.localStore.getAccountSheet(accountId, sheetId) != null ||
            state.localStore.getCharacter(sheetId) != null
    }

    override fun observeRemoteChanges(session: UserSession, campaignIds: Set<String>): Flow<RemoteSyncEvent> {
        if (session.uid.isBlank() || session.uid == DEMO_ACCOUNT_ID) return flowOf(RemoteSyncEvent())
        return flow {
            val ownedCampaignIds = state.localStore.listOwnedActiveCampaignIds(session.uid)
                .filter { campaignIds.isEmpty() || it in campaignIds }
                .toSet()
            state.remoteGateway.observeRemoteChanges(
                uid = session.uid,
                ownedActiveCampaignIds = ownedCampaignIds,
                isAdmin = session.isAdmin,
                isLocalOperation = { it in state.recentLocalOperationIds },
            ).collect { emit(it) }
        }
    }

    override suspend fun setFieldPresence(
        session: UserSession,
        characterId: String,
        fieldKey: String?,
        active: Boolean,
    ) {
        val uid = session.uid
        if (characterId.isBlank() || uid.isBlank() || uid == DEMO_ACCOUNT_ID) return
        val presenceId = "${uid}_${state.connectionId}"
        if (!active || fieldKey.isNullOrBlank()) {
            state.lastPresenceState.remove(characterId)
            state.remoteGateway.deletePresence(characterId, presenceId)
            return
        }
        val now = state.clock.nowMillis()
        val previous = state.lastPresenceState[characterId]
        val throttled = previous != null &&
            previous.first == fieldKey &&
            now - previous.second < SparkSyncEngineState.PRESENCE_HEARTBEAT_THROTTLE_MS
        if (throttled) return
        state.lastPresenceState[characterId] = fieldKey to now
        val payload = linkedMapOf<String, Any?>(
            "uid" to uid,
            "connectionId" to state.connectionId,
            "fieldKey" to fieldKey.take(200),
            "label" to fieldKey.take(100),
            "updatedAt" to now,
            "expiresAt" to Timestamp(Date(now + SparkSyncEngineState.PRESENCE_TTL_MS)),
        )
        runCatching { state.remoteGateway.writePresence(characterId, presenceId, payload) }
    }

    override fun observeFieldPresence(session: UserSession, characterId: String): Flow<Map<String, String>> {
        val uid = session.uid
        if (characterId.isBlank() || uid.isBlank() || uid == DEMO_ACCOUNT_ID) return flowOf(emptyMap())
        val ownPresenceId = "${uid}_${state.connectionId}"
        return state.remoteGateway.observePresence(characterId, ownPresenceId, uid)
    }
}

internal data class WorkingRevisionState(
    val sheetRevision: Long,
    val fieldRevisions: Map<String, Long>,
    val targetHeads: Map<String, String>,
    val pendingCreateOpId: String?,
    val tombstonedItemIds: Set<String>,
)

internal fun AccountSheetRecord.toSnapshot(): AccountSheetSnapshot {
    val rawRevs: Map<String, Long> = runCatching {
        SparkSyncEngineState.plainGson.fromJson<Map<String, Long>>(fieldRevisionsJson, SparkSyncEngineState.revMapType)
    }.getOrNull().orEmpty()
    val tombstones = linkedSetOf<String>()
    val cleanRevs = linkedMapOf<String, Long>()
    rawRevs.forEach { (k, v) ->
        if (k.startsWith("@tombstone:")) {
            tombstones += k.removePrefix("@tombstone:")
        } else {
            cleanRevs[k] = v
        }
    }
    val confirmedChar = if (confirmedJson.isBlank()) {
        Character(id = sheetId, dirty = false)
    } else {
        runCatching {
            SparkSyncEngineState.plainGson.fromJson(confirmedJson, CharacterRecord::class.java)
                ?.copy(id = sheetId, dirty = false)
                ?.toDomain()
        }.getOrNull() ?: Character(id = sheetId, dirty = false)
    }
    return AccountSheetSnapshot(
        accountId = accountId,
        sheetId = sheetId,
        sheetRevision = sheetRevision,
        fieldRevisions = cleanRevs,
        confirmedCharacter = confirmedChar,
        tombstonedItemIds = tombstones,
        sheetDeleted = confirmedChar.deleted,
        localPhotoUri = localPhotoUri,
        updatedAt = updatedAt,
    )
}

internal fun AccountSheetSnapshot.toRecord(): AccountSheetRecord {
    val mergedRevs = LinkedHashMap<String, Long>(fieldRevisions)
    tombstonedItemIds.forEach { itemId ->
        mergedRevs["@tombstone:$itemId"] = fieldRevisions["item:$itemId"] ?: 1L
    }
    val charRecord = confirmedCharacter.copy(
        id = sheetId,
        deleted = sheetDeleted || confirmedCharacter.deleted,
        dirty = false,
    ).toRecord()
    return AccountSheetRecord(
        accountId = accountId,
        sheetId = sheetId,
        sheetRevision = sheetRevision,
        fieldRevisionsJson = SparkSyncEngineState.plainGson.toJson(mergedRevs),
        confirmedJson = SparkSyncEngineState.plainGson.toJson(charRecord),
        localPhotoUri = localPhotoUri,
        updatedAt = updatedAt,
    )
}

internal fun orderIntentsTopologically(intents: List<SheetIntent>): List<SheetIntent> {
    if (intents.size <= 1) return intents
    val byId = intents.associateBy { it.operationId }
    val visited = HashSet<String>(intents.size)
    val ordered = ArrayList<SheetIntent>(intents.size)
    fun visit(intent: SheetIntent) {
        if (!visited.add(intent.operationId)) return
        intent.dependsOnOperationId?.let { depId -> byId[depId]?.let(::visit) }
        ordered += intent
    }
    intents.forEach(::visit)
    return ordered
}

internal fun projectReplay(
    snapshot: AccountSheetSnapshot,
    intents: List<SheetIntent>,
): OptimisticReplayResult {
    val replay = applyPendingIntentsOnConfirmed(snapshot, orderIntentsTopologically(intents))
    var projected = replay.projectedCharacter
    replay.intents.filter { it.status == SheetIntentStatus.PENDING || it.status == SheetIntentStatus.SENDING }
        .forEach { intent ->
            val targets = intent.effectiveTargets()
            targets.forEach { target ->
                projected = applyExtendedTargetProjection(projected, target, absoluteForDelta = false)
            }
            projected = projectItemStates(projected, targets)
        }
    if (snapshot.localPhotoUri.isNotBlank() && projected.photoUri.isBlank()) {
        projected = projected.copy(photoUri = snapshot.localPhotoUri)
    }
    return replay.copy(projectedCharacter = projected)
}

internal fun computeWorkingRevisionsAndHeads(
    snapshot: AccountSheetSnapshot?,
    intents: List<SheetIntent>,
): WorkingRevisionState {
    var sheetRev = snapshot?.sheetRevision ?: 0L
    val fieldRevs = snapshot?.fieldRevisions?.toMutableMap() ?: mutableMapOf()
    val tombstones = snapshot?.tombstonedItemIds.orEmpty().toMutableSet()
    val heads = mutableMapOf<String, String>()
    var createOpId: String? = null

    orderIntentsTopologically(intents)
        .filter { it.status in WORKING_HEAD_STATUSES }
        .forEach { intent ->
            if (intent.type == OperationType.CREATE_SHEET) createOpId = intent.operationId
            intent.effectiveTargets().forEach { target ->
                val key = target.canonicalTargetKey()
                heads[key] = intent.operationId
                if (target.kind == TargetKind.SHEET) {
                    sheetRev = maxOf(sheetRev, target.nextRevision)
                } else {
                    fieldRevs[key] = maxOf(fieldRevs[key] ?: 0L, target.nextRevision)
                }
                if (target.kind == TargetKind.ITEM) updateItemTombstones(tombstones, target)
            }
        }
    return WorkingRevisionState(sheetRev, fieldRevs, heads, createOpId, tombstones)
}

private fun updateItemTombstones(tombstones: MutableSet<String>, target: SparkTargetSpec) {
    when (target.op) {
        TargetOp.TOMBSTONE -> tombstones += target.itemId
        TargetOp.RESTORE -> tombstones -= target.itemId
        else -> Unit
    }
}

internal fun batchesToIntents(
    batches: List<SparkOperationBatch>,
    accountId: String,
    sheetId: String,
    initialDependency: String?,
    createdAt: Long,
): List<SheetIntent> = batches.mapIndexed { idx, batch ->
    SheetIntent(
        operationId = batch.operationId,
        accountId = accountId,
        sheetId = sheetId,
        type = batch.type,
        targetKey = batch.targets.first().canonicalTargetKey(),
        targets = batch.targets,
        dependsOnOperationId = if (idx == 0) initialDependency else batches[idx - 1].operationId,
        baseRevision = batch.targets.first().expectedRevision,
        baseValueJson = batch.targets.first().baseValueJson.orEmpty(),
        desiredPayloadJson = "",
        status = SheetIntentStatus.PENDING,
        createdAt = createdAt,
        updatedAt = createdAt,
    )
}

internal suspend fun deleteIntentConflictsLocked(
    localStore: SparkLocalStore,
    accountId: String,
    intent: SheetIntent,
) {
    intent.effectiveTargets().forEach { target ->
        localStore.deleteConflict(accountId, "${intent.operationId}::${target.canonicalTargetKey()}")
    }
    localStore.deleteConflict(accountId, "${intent.operationId}::${intent.targetKey}")
}

private val WORKING_HEAD_STATUSES = setOf(
    SheetIntentStatus.PENDING,
    SheetIntentStatus.SENDING,
    SheetIntentStatus.PAUSED_DEPENDENCY,
    SheetIntentStatus.CONFLICT,
    SheetIntentStatus.ACCESS_DENIED,
    SheetIntentStatus.DRAFT,
)
