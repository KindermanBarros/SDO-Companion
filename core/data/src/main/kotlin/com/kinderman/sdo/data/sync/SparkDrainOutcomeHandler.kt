package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.IdempotencyMatchResult
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SheetConflictItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import kotlinx.coroutines.CancellationException

internal data class WaveItemOutcome(
    val sessionInvalidated: Boolean = false,
    val madeProgress: Boolean = false,
    val transientFailure: Boolean = false,
    val sheetToRefresh: String? = null,
)

internal class SparkDrainOutcomeHandler(
    private val state: SparkSyncEngineState,
    private val dependencyRebaser: SparkDependencyRebaser,
    private val remotePullCoordinator: SparkRemotePullCoordinator,
) {
    private val localStore get() = state.localStore

    suspend fun dispatchTxOutcome(
        uid: String,
        intent: SheetIntent,
        outcome: DrainTxOutcome,
        blockedOps: MutableSet<String>,
    ): WaveItemOutcome = when (outcome) {
        is DrainTxOutcome.Committed -> {
            handleCommittedOutcome(uid, intent, outcome)
            WaveItemOutcome(madeProgress = true)
        }
        is DrainTxOutcome.AlreadyCommitted -> {
            val (progressed, transientFailure) = handleAlreadyCommittedOutcome(uid, intent, outcome, blockedOps)
            WaveItemOutcome(madeProgress = progressed, transientFailure = transientFailure)
        }
        is DrainTxOutcome.IdempotencyMismatch -> {
            markIntentRejectedLocked(uid, intent, outcome.reason, blockedOps)
            WaveItemOutcome()
        }
        is DrainTxOutcome.Rejected -> {
            markIntentRejectedLocked(uid, intent, outcome.reason, blockedOps)
            WaveItemOutcome()
        }
        is DrainTxOutcome.Tombstoned -> {
            handleTombstonedOutcome(uid, intent, outcome, blockedOps)
            WaveItemOutcome()
        }
        is DrainTxOutcome.RevisionConflict -> {
            handleRevisionConflictOutcome(uid, intent, outcome, blockedOps)
            WaveItemOutcome(sheetToRefresh = intent.sheetId)
        }
    }

    private suspend fun handleCommittedOutcome(
        uid: String,
        intent: SheetIntent,
        outcome: DrainTxOutcome.Committed,
    ) {
        localStore.withTransaction {
            localStore.upsertIntent(
                intent.copy(
                    status = SheetIntentStatus.CONFIRMED,
                    error = "",
                    updatedAt = outcome.serverTimestamp,
                ).toRecord(),
            )
            state.applyCommittedTargetsToAccountSheetLocked(
                accountId = uid,
                intent = intent,
                resolvedTargets = outcome.resolvedTargets,
                serverTimestamp = outcome.serverTimestamp,
            )
            dependencyRebaser.rebindDependentsLocked(intent, outcome.resolvedTargets)
            state.reprojectSheetLocked(uid, intent.sheetId)
        }
        if (intent.type != OperationType.CREATE_SHEET) return
        val createdSnap = localStore.getAccountSheet(uid, intent.sheetId) ?: return
        if (createdSnap.localPhotoUri.isBlank()) return
        val docs = SparkWireCodec.toSparkDocuments(
            record = createdSnap.toSnapshot().confirmedCharacter.toRecord()
                .copy(photoUri = createdSnap.localPhotoUri),
            updatedBy = uid,
            updatedAt = outcome.serverTimestamp,
        )
        docs.mediaAvatar?.let { state.uploadAvatarIfChanged(intent.sheetId, it) }
    }

    private suspend fun handleAlreadyCommittedOutcome(
        uid: String,
        intent: SheetIntent,
        outcome: DrainTxOutcome.AlreadyCommitted,
        blockedOps: MutableSet<String>,
    ): Pair<Boolean, Boolean> = when (outcome.receipt.verifyAgainst(intent)) {
        IdempotencyMatchResult.MATCHED_COMMITTED -> {
            val fetched = runCatching { remotePullCoordinator.fetchRemoteSnapshot(uid, intent.sheetId) }
                .onFailure { if (it is CancellationException) throw it }
                .getOrNull()
            if (fetched == null) {
                val pending = if (state.online()) {
                    SheetRetry.failure(intent, state.clock.nowMillis(), transient = true)
                } else {
                    intent.copy(status = SheetIntentStatus.PENDING)
                }
                localStore.upsertIntent(pending.toRecord())
                false to !SheetRetry.paused(pending.error)
            } else {
                localStore.withTransaction {
                    val current = localStore.getAccountSheet(uid, intent.sheetId)?.toSnapshot()
                    mergeRemoteSnapshotMonotonically(current, fetched)?.let {
                        localStore.upsertAccountSheet(it.toRecord())
                    }
                    localStore.upsertIntent(
                        intent.copy(
                            status = SheetIntentStatus.CONFIRMED,
                            error = "",
                            updatedAt = state.clock.nowMillis(),
                        ).toRecord(),
                    )
                    dependencyRebaser.rebindDependentsLocked(intent, outcome.receipt.targets)
                    state.reprojectSheetLocked(uid, intent.sheetId)
                }
                true to false
            }
        }
        IdempotencyMatchResult.HASH_MISMATCH,
        IdempotencyMatchResult.OUTCOME_NOT_COMMITTED,
        -> {
            markIntentRejectedLocked(
                uid = uid,
                intent = intent,
                reason = "Idempotency mismatch: operationId reused with different payload.",
                blockedOps = blockedOps,
            )
            false to false
        }
    }

    private suspend fun markIntentRejectedLocked(
        uid: String,
        intent: SheetIntent,
        reason: String,
        blockedOps: MutableSet<String>,
    ) {
        blockedOps += intent.operationId
        localStore.withTransaction {
            localStore.upsertIntent(
                intent.copy(
                    status = SheetIntentStatus.REJECTED,
                    error = reason,
                    updatedAt = state.clock.nowMillis(),
                ).toRecord(),
            )
            dependencyRebaser.pauseDependentsLocked(uid, intent.sheetId, intent.operationId, blockedOps)
            state.reprojectSheetLocked(uid, intent.sheetId)
        }
    }

    private suspend fun handleTombstonedOutcome(
        uid: String,
        intent: SheetIntent,
        outcome: DrainTxOutcome.Tombstoned,
        blockedOps: MutableSet<String>,
    ) {
        blockedOps += intent.operationId
        localStore.withTransaction {
            localStore.upsertIntent(
                intent.copy(
                    status = SheetIntentStatus.REJECTED,
                    error = outcome.reason,
                    updatedAt = state.clock.nowMillis(),
                ).toRecord(),
            )
            val snap = localStore.getAccountSheet(uid, intent.sheetId)?.toSnapshot()
            if (snap != null) {
                val updatedSnap = if (outcome.isSheet) {
                    snap.copy(
                        sheetDeleted = true,
                        confirmedCharacter = snap.confirmedCharacter.copy(deleted = true),
                        updatedAt = state.clock.nowMillis(),
                    )
                } else {
                    snap.copy(
                        tombstonedItemIds = snap.tombstonedItemIds + outcome.itemId,
                        updatedAt = state.clock.nowMillis(),
                    )
                }
                localStore.upsertAccountSheet(updatedSnap.toRecord())
            }
            dependencyRebaser.pauseDependentsLocked(uid, intent.sheetId, intent.operationId, blockedOps)
            state.reprojectSheetLocked(uid, intent.sheetId)
        }
    }

    private suspend fun handleRevisionConflictOutcome(
        uid: String,
        intent: SheetIntent,
        outcome: DrainTxOutcome.RevisionConflict,
        blockedOps: MutableSet<String>,
    ) {
        blockedOps += intent.operationId
        localStore.withTransaction {
            localStore.upsertConflicts(outcome.conflicts.map(SheetConflictItem::toRecord))
            localStore.upsertIntent(
                intent.copy(
                    status = SheetIntentStatus.CONFLICT,
                    error = outcome.conflicts.firstOrNull()?.let {
                        "Conflito de revisão em ${it.targetKey} (base ${it.baseRevision}, remota ${it.remoteRevision})."
                    } ?: "Conflito de revisão.",
                    updatedAt = state.clock.nowMillis(),
                ).toRecord(),
            )
            dependencyRebaser.pauseDependentsLocked(uid, intent.sheetId, intent.operationId, blockedOps)
            state.reprojectSheetLocked(uid, intent.sheetId)
        }
    }
}
