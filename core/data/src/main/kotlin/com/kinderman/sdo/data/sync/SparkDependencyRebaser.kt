package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.SheetIntentRecord
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.computeCanonicalPayloadHash

internal class SparkDependencyRebaser(
    private val state: SparkSyncEngineState,
) {
    private val localStore get() = state.localStore

    // Called with drainMutex held so an in-flight creation settles before checking remote absence.
    suspend fun cancelUnpublishedSheet(accountId: String, sheetId: String): Boolean {
        val snapshot = localStore.getAccountSheet(accountId, sheetId)?.toSnapshot() ?: return false
        if (snapshot.sheetRevision != 0L) return false
        val intents = localStore.listIntentsForSheet(accountId, sheetId)
        if (intents.any { it.status == SheetIntentStatus.CONFIRMED.name }) return false
        if (!isRemoteSheetAbsent(accountId, sheetId) || !state.isAccountCurrent(accountId)) return false
        return localStore.withTransaction {
            purgeUnpublishedSheetLocked(accountId, sheetId)
        }
    }

    private suspend fun isRemoteSheetAbsent(accountId: String, sheetId: String): Boolean {
        if (accountId == DEMO_ACCOUNT_ID) return true
        return try {
            state.transfers.track(accountId, sheetId, "check-root") {
                state.remoteGateway.runTransaction(sheetId) { it.getRoot(sheetId) == null }
            }
        } catch (_: SparkPermissionDeniedException) {
            false
        } catch (_: SparkTransientNetworkException) {
            false
        }
    }

    private suspend fun purgeUnpublishedSheetLocked(accountId: String, sheetId: String): Boolean {
        val current = localStore.getAccountSheet(accountId, sheetId)?.toSnapshot() ?: return true
        val currentIntents = localStore.listIntentsForSheet(accountId, sheetId)
        val hasConfirmed = currentIntents.any { it.status == SheetIntentStatus.CONFIRMED.name }
        if (!state.isAccountCurrent(accountId) || current.sheetRevision != 0L || hasConfirmed) {
            return false
        }
        currentIntents.forEach { record ->
            deleteIntentConflictsLocked(localStore, accountId, record.toDomain())
            localStore.deleteIntent(accountId, record.operationId)
        }
        val character = current.confirmedCharacter
        localStore.getMember(character.campaignId, character.ownerId)?.let { member ->
            localStore.upsertMember(member.copy(characterIds = member.characterIds - sheetId))
        }
        localStore.listLegacyOutbox(accountId)
            .filter { it.sheetId == sheetId }
            .forEach { localStore.markLegacyOutboxStatus(it.operationId, "MIGRATED_V33") }
        localStore.removeLegacyRoute(accountId, sheetId)
        localStore.deleteAccountSheet(accountId, sheetId)
        if (state.activeAccountId == accountId) localStore.purgeCharacter(sheetId)
        return true
    }

    suspend fun pauseDependentsLocked(
        accountId: String,
        sheetId: String,
        failedOpId: String,
        blockedOps: MutableSet<String>,
    ) {
        val all = localStore.listIntentsForSheet(accountId, sheetId).map(SheetIntentRecord::toDomain)
        var changed = true
        while (changed) {
            changed = false
            for (item in all) {
                if (isDirectDependentToPause(item, failedOpId, blockedOps)) {
                    blockedOps += item.operationId
                    localStore.upsertIntent(
                        item.copy(
                            status = SheetIntentStatus.PAUSED_DEPENDENCY,
                            updatedAt = state.clock.nowMillis(),
                        ).toRecord(),
                    )
                    changed = true
                }
            }
        }
    }

    private fun isDirectDependentToPause(
        item: SheetIntent,
        failedOpId: String,
        blockedOps: Set<String>,
    ): Boolean {
        val depId = item.dependsOnOperationId ?: return false
        val isActive = item.status in ACTIVE_PAUSABLE_STATUSES
        val isBlockedDep = depId == failedOpId || depId in blockedOps
        return item.operationId !in blockedOps && isActive && isBlockedDep
    }

    suspend fun rebindDependentsLocked(parent: SheetIntent, committed: List<SparkTargetSpec>) {
        val ordered = orderIntentsTopologically(
            localStore.listIntentsForSheet(parent.accountId, parent.sheetId).map(SheetIntentRecord::toDomain),
        )
        val working = WorkingHeadMaps()
        committed.forEach { spec ->
            val key = spec.canonicalTargetKey()
            working.revByKey[key] = spec.nextRevision
            working.valueByKey[key] = spec.valueJson
        }
        val activeChain = mutableSetOf(parent.operationId)
        ordered.forEach { dependent ->
            rebindSingleDependentLocked(dependent, activeChain, working)
        }
    }

    private suspend fun rebindSingleDependentLocked(
        dependent: SheetIntent,
        activeChain: MutableSet<String>,
        working: WorkingHeadMaps,
    ) {
        if (dependent.dependsOnOperationId !in activeChain) return
        if (dependent.status !in REBINDABLE_STATUSES) return
        activeChain += dependent.operationId
        val (targets, changed) = rebaseTargetsWithWorkingValues(dependent.effectiveTargets(), working)
        if (!changed && dependent.status == SheetIntentStatus.PENDING) return
        localStore.upsertIntent(
            dependent.copy(
                targets = targets,
                baseRevision = targets.firstOrNull()?.expectedRevision ?: dependent.baseRevision,
                baseValueJson = targets.firstOrNull()?.baseValueJson ?: dependent.baseValueJson,
                payloadHash = computeCanonicalPayloadHash(
                    dependent.sheetId,
                    dependent.type,
                    dependent.targetKey,
                    targets,
                    dependent.desiredPayloadJson,
                ),
                status = SheetIntentStatus.PENDING,
                error = "",
            ).toRecord(),
        )
    }

    suspend fun rebaseAndUnpauseConflictDependentsLocked(
        sheetIntents: List<SheetIntent>,
        conflict: SheetConflictItem,
        useRemote: Boolean,
        resolutionIntent: SheetIntent?,
        now: Long,
    ): Boolean {
        val ctx = buildConflictRebaseContext(sheetIntents, conflict, useRemote, resolutionIntent, now)
        var unpausedAny = false
        sheetIntents
            .filter { it.operationId != conflict.operationId }
            .forEach { candidate ->
                if (rebaseSingleConflictDependentLocked(candidate, ctx)) {
                    unpausedAny = true
                }
            }
        return unpausedAny
    }

    private fun buildConflictRebaseContext(
        sheetIntents: List<SheetIntent>,
        conflict: SheetConflictItem,
        useRemote: Boolean,
        resolutionIntent: SheetIntent?,
        now: Long,
    ): ConflictRebaseContext {
        val working = WorkingHeadMaps()
        if (useRemote) {
            working.revByKey[conflict.targetKey] = conflict.remoteRevision
            working.valueByKey[conflict.targetKey] = conflict.remotePayloadJson
        }
        resolutionIntent?.effectiveTargets()?.forEach { target ->
            val key = target.canonicalTargetKey()
            working.revByKey[key] = target.nextRevision
            working.valueByKey[key] = target.valueJson
        }
        val blockedIds = sheetIntents
            .filter { it.operationId != conflict.operationId && it.status in BLOCKING_INTENT_STATUSES }
            .mapTo(mutableSetOf()) { it.operationId }
        return ConflictRebaseContext(
            conflictOperationId = conflict.operationId,
            resolutionOperationId = resolutionIntent?.operationId,
            working = working,
            blockedIds = blockedIds,
            affectedChain = mutableSetOf(conflict.operationId),
            now = now,
        )
    }

    private suspend fun rebaseSingleConflictDependentLocked(
        candidate: SheetIntent,
        ctx: ConflictRebaseContext,
    ): Boolean {
        val newDepId = resolveRebasedDependencyId(candidate, ctx)
        if (!newDepId.isNullOrBlank() && newDepId in ctx.blockedIds) {
            ctx.blockedIds += candidate.operationId
            return false
        }
        if (candidate.dependsOnOperationId !in ctx.affectedChain) return false
        ctx.affectedChain += candidate.operationId

        val (updatedTargets, targetChanged) = rebaseTargetsWithWorkingValues(candidate.effectiveTargets(), ctx.working)
        val unpaused = candidate.status == SheetIntentStatus.PAUSED_DEPENDENCY
        val nextStatus = if (unpaused) SheetIntentStatus.PENDING else candidate.status
        if (newDepId != candidate.dependsOnOperationId || targetChanged || nextStatus != candidate.status) {
            persistRebasedDependentLocked(candidate, newDepId, updatedTargets, targetChanged, nextStatus, ctx.now)
        }
        return unpaused
    }

    private fun resolveRebasedDependencyId(candidate: SheetIntent, ctx: ConflictRebaseContext): String? =
        if (candidate.dependsOnOperationId == ctx.conflictOperationId) ctx.resolutionOperationId else candidate.dependsOnOperationId

    private suspend fun persistRebasedDependentLocked(
        candidate: SheetIntent,
        newDepId: String?,
        updatedTargets: List<SparkTargetSpec>,
        targetChanged: Boolean,
        nextStatus: SheetIntentStatus,
        now: Long,
    ) {
        val finalTargets = if (targetChanged || candidate.targets.isNotEmpty()) updatedTargets else candidate.targets
        val nextHash = if (targetChanged) {
            computeCanonicalPayloadHash(
                candidate.sheetId,
                candidate.type,
                candidate.targetKey,
                finalTargets,
                candidate.desiredPayloadJson,
            )
        } else {
            candidate.payloadHash
        }
        localStore.upsertIntent(
            candidate.copy(
                dependsOnOperationId = newDepId,
                targets = finalTargets,
                baseRevision = finalTargets.firstOrNull()?.expectedRevision ?: candidate.baseRevision,
                baseValueJson = finalTargets.firstOrNull()?.baseValueJson ?: candidate.baseValueJson,
                payloadHash = nextHash,
                status = nextStatus,
                error = "",
                updatedAt = now,
            ).toRecord(),
        )
    }

    private fun rebaseTargetsWithWorkingValues(
        targets: List<SparkTargetSpec>,
        working: WorkingHeadMaps,
    ): Pair<List<SparkTargetSpec>, Boolean> {
        var changed = false
        val updated = targets.map { target ->
            val (rebased, wasModified) = rebaseSingleTargetWithWorkingValues(target, working)
            if (wasModified) changed = true
            rebased
        }
        return updated to changed
    }

    private fun rebaseSingleTargetWithWorkingValues(
        target: SparkTargetSpec,
        working: WorkingHeadMaps,
    ): Pair<SparkTargetSpec, Boolean> {
        val key = target.canonicalTargetKey()
        val headRev = working.revByKey[key] ?: return target to false
        if (target.op == TargetOp.DELTA) {
            working.revByKey[key] = headRev + 1L
            return target to false
        }
        val nextRev = if (target.op == TargetOp.TOMBSTONE && target.kind == TargetKind.SHEET) headRev else headRev + 1L
        val nextBase = working.valueByKey[key] ?: target.baseValueJson
        working.revByKey[key] = nextRev
        working.valueByKey[key] = target.valueJson
        val needsUpdate = target.expectedRevision != headRev ||
            target.nextRevision != nextRev ||
            target.baseValueJson != nextBase
        return if (needsUpdate) {
            target.copy(expectedRevision = headRev, nextRevision = nextRev, baseValueJson = nextBase) to true
        } else {
            target to false
        }
    }

    private class WorkingHeadMaps {
        val revByKey = LinkedHashMap<String, Long>()
        val valueByKey = LinkedHashMap<String, String?>()
    }

    private class ConflictRebaseContext(
        val conflictOperationId: String,
        val resolutionOperationId: String?,
        val working: WorkingHeadMaps,
        val blockedIds: MutableSet<String>,
        val affectedChain: MutableSet<String>,
        val now: Long,
    )

    companion object {
        private val ACTIVE_PAUSABLE_STATUSES = setOf(
            SheetIntentStatus.PENDING,
            SheetIntentStatus.SENDING,
        )
        private val REBINDABLE_STATUSES = setOf(
            SheetIntentStatus.PENDING,
            SheetIntentStatus.PAUSED_DEPENDENCY,
        )
        private val BLOCKING_INTENT_STATUSES = setOf(
            SheetIntentStatus.CONFLICT,
            SheetIntentStatus.REJECTED,
            SheetIntentStatus.ACCESS_DENIED,
            SheetIntentStatus.DRAFT,
        )
    }
}
