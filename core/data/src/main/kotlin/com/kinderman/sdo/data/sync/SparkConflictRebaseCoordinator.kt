package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.SheetIntentRecord
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.AccountSheetSnapshot
import com.kinderman.sdo.domain.model.CharacterSyncConflict
import com.kinderman.sdo.domain.model.ConflictResolutionStatus
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.buildConflictResolutionIntent
import com.kinderman.sdo.domain.model.computeCanonicalPayloadHash
import java.util.UUID
import kotlinx.coroutines.launch

interface SparkConflictOperations {
    suspend fun resolveIntentConflict(
        session: UserSession,
        conflictId: String,
        useRemote: Boolean,
        customValueJson: String? = null,
    )

    suspend fun resolveLegacyConflict(
        session: UserSession,
        conflict: CharacterSyncConflict,
        remoteFieldIds: Set<String>,
    )

    suspend fun retryAccessDeniedDraft(session: UserSession, intentId: String)

    suspend fun discardDraft(session: UserSession, intentId: String)
}

internal class SparkConflictRebaseCoordinator(
    private val state: SparkSyncEngineState,
    private val hooks: SparkEngineHooks,
    private val dependencyRebaser: SparkDependencyRebaser,
) : SparkConflictOperations {

    private val localStore get() = state.localStore

    override suspend fun resolveIntentConflict(
        session: UserSession,
        conflictId: String,
        useRemote: Boolean,
        customValueJson: String?,
    ) {
        val accountId = session.uid
        hooks.ensureAccountProjected(accountId)
        val now = state.clock.nowMillis()
        val outcome = localStore.withTransaction {
            resolveConflictTransactionLocked(accountId, conflictId, useRemote, customValueJson, now)
        }
        if (accountId != DEMO_ACCOUNT_ID) {
            outcome.refreshRemoteSheetId?.let { sheetId ->
                state.scope.launch { runCatching { hooks.refreshSheetFromRemote(accountId, sheetId) } }
            }
            if (outcome.shouldSchedule) {
                hooks.scheduleDrain(accountId, null, true)
            }
        }
    }

    private suspend fun resolveConflictTransactionLocked(
        accountId: String,
        conflictId: String,
        useRemote: Boolean,
        customValueJson: String?,
        now: Long,
    ): ConflictResolutionOutcome {
        val conflictRecord = localStore.getConflict(accountId, conflictId) ?: return ConflictResolutionOutcome()
        val conflict = conflictRecord.toDomain()
        val resolutionStatus = when {
            useRemote -> ConflictResolutionStatus.RESOLVED_REMOTE
            customValueJson != null -> ConflictResolutionStatus.RESOLVED_CUSTOM
            else -> ConflictResolutionStatus.RESOLVED_LOCAL
        }
        localStore.upsertConflict(conflictRecord.copy(resolutionStatus = resolutionStatus.name))

        val sheetIntents = orderIntentsTopologically(
            localStore.listIntentsForSheet(accountId, conflict.sheetId).map(SheetIntentRecord::toDomain),
        )
        val original = sheetIntents.firstOrNull { it.operationId == conflict.operationId }
        val newOpId = UUID.randomUUID().toString()
        val fieldResolution = buildConflictResolutionIntent(
            conflict = conflict,
            newOperationId = newOpId,
            useRemote = useRemote,
            customValueJson = customValueJson,
            createdAt = now,
            originalIntent = original,
        )
        val remaining = original?.effectiveTargets().orEmpty()
            .filterNot { it.canonicalTargetKey() == conflict.targetKey }
        val (snap, refreshSheetId) = applyRemoteFallbackIfNeededLocked(accountId, conflict, useRemote, now)

        val shouldSchedule = if (original != null && hasOpenOtherConflictsLocked(accountId, conflict.operationId, remaining)) {
            shrinkMultiTargetConflictIntentLocked(original, remaining, fieldResolution, now)
        } else {
            replaceResolvedConflictIntentLocked(
                input = ReplacementIntentInput(conflict, original, remaining, fieldResolution, snap, newOpId),
                sheetIntents = sheetIntents,
                useRemote = useRemote,
                now = now,
            )
        }
        state.reprojectSheetLocked(accountId, conflict.sheetId)
        return ConflictResolutionOutcome(shouldSchedule = shouldSchedule, refreshRemoteSheetId = refreshSheetId)
    }

    private suspend fun replaceResolvedConflictIntentLocked(
        input: ReplacementIntentInput,
        sheetIntents: List<SheetIntent>,
        useRemote: Boolean,
        now: Long,
    ): Boolean {
        val resolutionIntent = buildReplacementResolutionIntent(input, now)
        localStore.deleteIntent(input.conflict.accountId, input.conflict.operationId)
        val unpausedAny = dependencyRebaser.rebaseAndUnpauseConflictDependentsLocked(
            sheetIntents = sheetIntents,
            conflict = input.conflict,
            useRemote = useRemote,
            resolutionIntent = resolutionIntent,
            now = now,
        )
        if (resolutionIntent != null) {
            localStore.upsertIntent(resolutionIntent.toRecord())
        }
        return resolutionIntent != null || unpausedAny
    }

    private suspend fun applyRemoteFallbackIfNeededLocked(
        accountId: String,
        conflict: SheetConflictItem,
        useRemote: Boolean,
        now: Long,
    ): Pair<AccountSheetSnapshot?, String?> {
        val snap = localStore.getAccountSheet(accountId, conflict.sheetId)?.toSnapshot()
        if (!useRemote || snap == null) return snap to null
        val localSnapRev = if (conflict.targetKey.startsWith("sheet")) {
            snap.sheetRevision
        } else {
            snap.fieldRevisions[conflict.targetKey] ?: 0L
        }
        if (localSnapRev >= conflict.remoteRevision) return snap to null
        val updated = applyRemoteConflictFallbackSnapshot(snap, conflict, now)
        localStore.upsertAccountSheet(updated.toRecord())
        return updated to conflict.sheetId
    }

    private suspend fun hasOpenOtherConflictsLocked(
        accountId: String,
        operationId: String,
        remaining: List<SparkTargetSpec>,
    ): Boolean = remaining.any { remTarget ->
        val otherId = "$operationId::${remTarget.canonicalTargetKey()}"
        localStore.getConflict(accountId, otherId)?.resolutionStatus == ConflictResolutionStatus.OPEN.name
    }

    private suspend fun shrinkMultiTargetConflictIntentLocked(
        original: SheetIntent,
        remaining: List<SparkTargetSpec>,
        fieldResolution: SheetIntent?,
        now: Long,
    ): Boolean {
        val firstKey = remaining.first().canonicalTargetKey()
        val shrunk = original.copy(
            targetKey = firstKey,
            targets = remaining,
            payloadHash = computeCanonicalPayloadHash(
                original.sheetId,
                original.type,
                firstKey,
                remaining,
                original.desiredPayloadJson,
            ),
            status = SheetIntentStatus.CONFLICT,
            updatedAt = now,
        )
        localStore.upsertIntent(shrunk.toRecord())
        if (fieldResolution != null) {
            localStore.upsertIntent(fieldResolution.toRecord())
            return true
        }
        return false
    }

    private fun buildReplacementResolutionIntent(
        input: ReplacementIntentInput,
        now: Long,
    ): SheetIntent? {
        val rebasedRemaining = rebaseRemainingTargets(input.remaining, input.snap)
        val replacementTargets = rebasedRemaining + input.fieldResolution?.effectiveTargets().orEmpty()
        if (replacementTargets.isEmpty()) return null
        val resolvedType = if (rebasedRemaining.isEmpty() && input.fieldResolution != null) {
            input.fieldResolution.type
        } else {
            input.original?.type ?: input.fieldResolution?.type ?: OperationType.PATCH_FIELDS
        }
        val resolvedPayload = if (rebasedRemaining.isEmpty() && input.fieldResolution != null) {
            input.fieldResolution.desiredPayloadJson
        } else {
            input.original?.desiredPayloadJson.orEmpty()
        }
        val firstKey = replacementTargets.first().canonicalTargetKey()
        return (input.fieldResolution ?: requireNotNull(input.original)).copy(
            operationId = input.newOpId,
            targets = replacementTargets,
            type = resolvedType,
            desiredPayloadJson = resolvedPayload,
            payloadHash = computeCanonicalPayloadHash(
                input.conflict.sheetId,
                resolvedType,
                firstKey,
                replacementTargets,
                resolvedPayload,
            ),
            targetKey = firstKey,
            dependsOnOperationId = input.original?.dependsOnOperationId,
            status = SheetIntentStatus.PENDING,
            error = "",
            createdAt = now,
            updatedAt = now,
        )
    }

    override suspend fun resolveLegacyConflict(
        session: UserSession,
        conflict: CharacterSyncConflict,
        remoteFieldIds: Set<String>,
    ) {
        val accountId = session.uid
        hooks.ensureAccountProjected(accountId)
        val openConflicts = localStore.listIntentsForSheet(accountId, conflict.local.id)
            .filter { it.status == SheetIntentStatus.CONFLICT.name }
        if (openConflicts.isEmpty()) return
        openConflicts.forEach { intent ->
            val conflictItemId = "${intent.operationId}::${intent.targetKey}"
            val useRemote = intent.targetKey.removePrefix("field:") in remoteFieldIds ||
                intent.targetKey in remoteFieldIds
            resolveIntentConflict(session, conflictItemId, useRemote = useRemote)
        }
    }

    override suspend fun retryAccessDeniedDraft(session: UserSession, intentId: String) {
        val accountId = session.uid
        hooks.ensureAccountProjected(accountId)
        val now = state.clock.nowMillis()
        val sheetId = localStore.withTransaction {
            retryDraftTransactionLocked(accountId, intentId, now)
        }
        if (sheetId.isNotBlank() && accountId != DEMO_ACCOUNT_ID) {
            hooks.scheduleDrain(accountId, sheetId, true)
        }
    }

    private suspend fun retryDraftTransactionLocked(accountId: String, intentId: String, now: Long): String {
        val record = localStore.getIntent(accountId, intentId) ?: return ""
        if (record.status !in RETRYABLE_DRAFT_STATUSES) return ""
        localStore.upsertIntent(
            record.copy(status = SheetIntentStatus.PENDING.name, error = "", updatedAt = now),
        )
        // Unpause dependents transitively so chained drafts wait cleanly on the retried draft.
        val unpausedIds = mutableSetOf(intentId)
        val allSheetIntents = orderIntentsTopologically(
            localStore.listIntentsForSheet(accountId, record.sheetId).map(SheetIntentRecord::toDomain),
        )
        allSheetIntents.forEach { dep ->
            if (dep.status == SheetIntentStatus.PAUSED_DEPENDENCY && dep.dependsOnOperationId in unpausedIds) {
                unpausedIds += dep.operationId
                localStore.upsertIntent(
                    dep.copy(status = SheetIntentStatus.PENDING, error = "", updatedAt = now).toRecord(),
                )
            }
        }
        state.reprojectSheetLocked(accountId, record.sheetId)
        return record.sheetId
    }

    override suspend fun discardDraft(session: UserSession, intentId: String) {
        val accountId = session.uid
        hooks.ensureAccountProjected(accountId)
        val now = state.clock.nowMillis()
        val sheetIdToSchedule = localStore.withTransaction {
            discardDraftTransactionLocked(accountId, intentId, now)
        }
        if (sheetIdToSchedule != null && accountId != DEMO_ACCOUNT_ID) {
            hooks.scheduleDrain(accountId, sheetIdToSchedule, true)
        }
    }

    private suspend fun discardDraftTransactionLocked(
        accountId: String,
        intentId: String,
        now: Long,
    ): String? {
        val record = localStore.getIntent(accountId, intentId) ?: return null
        val discarded = record.toDomain()
        val sheetId = record.sheetId
        localStore.deleteIntent(accountId, intentId)
        deleteIntentConflictsLocked(localStore, accountId, discarded)

        val snap = localStore.getAccountSheet(accountId, sheetId)?.toSnapshot()
        val workingRevByKey = buildDiscardWorkingRevs(discarded, snap)
        val ordered = orderIntentsTopologically(
            localStore.listIntentsForSheet(accountId, sheetId).map(SheetIntentRecord::toDomain),
        )
        val unpausedChain = mutableSetOf(intentId)
        var sheetIdToSchedule: String? = null
        ordered.forEach { dep ->
            val unpaused = rebaseDiscardedDependentLocked(
                dep = dep,
                discarded = discarded,
                workingRevByKey = workingRevByKey,
                unpausedChain = unpausedChain,
                now = now,
            )
            if (unpaused) sheetIdToSchedule = sheetId
        }
        state.reprojectSheetLocked(accountId, sheetId)
        return sheetIdToSchedule
    }

    private fun buildDiscardWorkingRevs(
        discarded: SheetIntent,
        snap: AccountSheetSnapshot?,
    ): LinkedHashMap<String, Long> {
        val workingRevByKey = linkedMapOf<String, Long>()
        discarded.effectiveTargets().forEach { target ->
            val key = target.canonicalTargetKey()
            workingRevByKey[key] = when {
                snap == null -> target.expectedRevision
                target.kind == TargetKind.SHEET -> snap.sheetRevision
                else -> snap.fieldRevisions[key] ?: target.expectedRevision
            }
        }
        return workingRevByKey
    }

    private suspend fun rebaseDiscardedDependentLocked(
        dep: SheetIntent,
        discarded: SheetIntent,
        workingRevByKey: MutableMap<String, Long>,
        unpausedChain: MutableSet<String>,
        now: Long,
    ): Boolean {
        val directChild = dep.dependsOnOperationId == discarded.operationId
        val nextDepId = if (directChild) discarded.dependsOnOperationId else dep.dependsOnOperationId
        val inUnpausedChain = dep.dependsOnOperationId in unpausedChain
        val (updatedTargets, targetChanged) = rebaseTargetsForDiscard(dep.effectiveTargets(), workingRevByKey)
        val unpaused = inUnpausedChain && dep.status == SheetIntentStatus.PAUSED_DEPENDENCY
        val nextStatus = if (unpaused) {
            unpausedChain += dep.operationId
            SheetIntentStatus.PENDING
        } else {
            dep.status
        }
        if (directChild || targetChanged || nextStatus != dep.status) {
            val finalTargets = if (targetChanged || dep.targets.isNotEmpty()) updatedTargets else dep.targets
            val nextHash = if (targetChanged) {
                computeCanonicalPayloadHash(dep.sheetId, dep.type, dep.targetKey, finalTargets, dep.desiredPayloadJson)
            } else {
                dep.payloadHash
            }
            localStore.upsertIntent(
                dep.copy(
                    dependsOnOperationId = nextDepId,
                    targets = finalTargets,
                    baseRevision = finalTargets.firstOrNull()?.expectedRevision ?: dep.baseRevision,
                    payloadHash = nextHash,
                    status = nextStatus,
                    error = "",
                    updatedAt = now,
                ).toRecord(),
            )
        }
        return unpaused
    }

    private fun rebaseTargetsForDiscard(
        targets: List<SparkTargetSpec>,
        workingRevByKey: MutableMap<String, Long>,
    ): Pair<List<SparkTargetSpec>, Boolean> {
        var targetChanged = false
        val updated = targets.map { target ->
            val key = target.canonicalTargetKey()
            val headRev = workingRevByKey[key]
            if (headRev != null && target.op != TargetOp.DELTA) {
                val nextRev = headRev + 1L
                workingRevByKey[key] = nextRev
                if (target.expectedRevision != headRev || target.nextRevision != nextRev) {
                    targetChanged = true
                    target.copy(expectedRevision = headRev, nextRevision = nextRev)
                } else {
                    target
                }
            } else {
                target
            }
        }
        return updated to targetChanged
    }

    private data class ConflictResolutionOutcome(
        val shouldSchedule: Boolean = false,
        val refreshRemoteSheetId: String? = null,
    )

    private class ReplacementIntentInput(
        val conflict: SheetConflictItem,
        val original: SheetIntent?,
        val remaining: List<SparkTargetSpec>,
        val fieldResolution: SheetIntent?,
        val snap: AccountSheetSnapshot?,
        val newOpId: String,
    )

    companion object {
        private val RETRYABLE_DRAFT_STATUSES = setOf(
            SheetIntentStatus.ACCESS_DENIED.name,
            SheetIntentStatus.REJECTED.name,
            SheetIntentStatus.DRAFT.name,
        )
    }
}
