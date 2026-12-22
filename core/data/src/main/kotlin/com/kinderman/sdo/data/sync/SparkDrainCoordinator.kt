package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.SheetIntentRecord
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.TargetKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

internal class SparkDrainCoordinator(
    private val state: SparkSyncEngineState,
    private val hooks: SparkEngineHooks,
    private val txExecutor: SparkIntentTransactionExecutor,
    private val dependencyRebaser: SparkDependencyRebaser,
    private val legacyReconciler: SparkLegacyReconciler,
    private val remotePullCoordinator: SparkRemotePullCoordinator,
) {
    private val localStore get() = state.localStore
    private val outcomeHandler = SparkDrainOutcomeHandler(state, dependencyRebaser, remotePullCoordinator)

    fun schedule(
        accountId: String? = state.activeAccountId ?: state.currentUidProvider(),
        targetSheetId: String? = null,
        immediate: Boolean = true,
    ) {
        val uid = accountId ?: return
        if (uid.isBlank() || uid == DEMO_ACCOUNT_ID) return
        val effectiveDelay = if (immediate) 0L else state.drainDebounceMs
        synchronized(state.scheduleLock) {
            recordScheduledTargetLocked(targetSheetId)
            state.scheduledDrainJob?.cancel()
            state.scheduledDrainJob = launchScheduledDrain(uid, effectiveDelay)
        }
    }

    private fun recordScheduledTargetLocked(targetSheetId: String?) {
        if (targetSheetId.isNullOrBlank()) {
            state.pendingScheduledSheetIds = null
        } else {
            state.pendingScheduledSheetIds?.add(targetSheetId)
        }
    }

    private fun launchScheduledDrain(uid: String, effectiveDelay: Long): Job = state.scope.launch {
        val thisJob = currentCoroutineContext()[Job]
        if (effectiveDelay > 0L) delay(effectiveDelay)
        val sheetsToDrain = captureScheduledSheets(thisJob)
        state.workScheduler.schedule(uid)
        val drainTarget = if (sheetsToDrain != null && sheetsToDrain.size == 1) sheetsToDrain.single() else null
        runCatching {
            drain(uid, targetSheetId = drainTarget)
        }.onFailure { error ->
            if (error is CancellationException) throw error
            state.errors.value = error.message
        }
    }

    private fun captureScheduledSheets(thisJob: Job?): Set<String>? = synchronized(state.scheduleLock) {
        val captured = state.pendingScheduledSheetIds?.toSet()
        state.pendingScheduledSheetIds = mutableSetOf()
        if (state.scheduledDrainJob === thisJob) {
            state.scheduledDrainJob = null
        }
        captured
    }

    private fun clearScheduledDrain(targetSheetId: String?) {
        synchronized(state.scheduleLock) {
            if (targetSheetId == null) {
                state.scheduledDrainJob?.cancel()
                state.scheduledDrainJob = null
                state.pendingScheduledSheetIds = mutableSetOf()
                return
            }
            val pending = state.pendingScheduledSheetIds ?: return
            pending.remove(targetSheetId)
            if (pending.isEmpty()) {
                state.scheduledDrainJob?.cancel()
                state.scheduledDrainJob = null
            }
        }
    }

    suspend fun resumeStalled(uid: String) = state.drainMutex.withLock {
        if (!state.isAccountCurrent(uid)) return@withLock
        localStore.withTransaction {
            localStore.listActiveIntents(uid).filter { SheetRetry.paused(it.error) }.forEach {
                localStore.upsertIntent(it.copy(error = "", updatedAt = state.clock.nowMillis()))
            }
        }
    }

    suspend fun drain(accountIdOverride: String? = null, targetSheetId: String? = null): Boolean =
        state.drainMutex.withLock {
            clearScheduledDrain(targetSheetId)
            val uid = accountIdOverride ?: state.currentUidProvider() ?: return@withLock true
            if (uid.isBlank() || uid == DEMO_ACCOUNT_ID || !state.isAccountCurrent(uid)) return@withLock true
            if (!state.online()) return@withLock false
            hooks.ensureAccountProjected(uid)
            if (!state.isAccountCurrent(uid)) return@withLock true
            val generation = state.sessionGeneration.get()
            val pending = prepareDrainQueue(uid, targetSheetId)
            if (pending.isEmpty()) return@withLock true
            drainEligible(uid, generation, pending)
        }

    private suspend fun drainEligible(uid: String, generation: Long, pending: List<SheetIntent>): Boolean {
        val now = state.clock.nowMillis()
        val (waiting, ready) = pending.partition { SheetRetry.waiting(it, now) }
        val complete = ready.isEmpty() || drainQueueInWaves(uid, generation, ready)
        return complete && waiting.all { SheetRetry.paused(it.error) }
    }

    private suspend fun prepareDrainQueue(uid: String, targetSheetId: String?): List<SheetIntent> {
        if (targetSheetId == null && state.reconciledAccounts.add(uid)) {
            legacyReconciler.reconcileLegacyData(uid)
        }
        cancelPendingUnpublishedDeletes(uid, targetSheetId)
        val rawIntents = if (targetSheetId != null) {
            localStore.listIntentsForSheet(uid, targetSheetId)
                .filter { it.status == SheetIntentStatus.PENDING.name || it.status == SheetIntentStatus.SENDING.name }
        } else {
            localStore.listActiveIntents(uid)
        }
        return orderIntentsTopologically(rawIntents.map(SheetIntentRecord::toDomain))
    }

    private suspend fun cancelPendingUnpublishedDeletes(uid: String, targetSheetId: String?) {
        localStore.listAccountSheets(uid)
            .filter { it.sheetRevision == 0L && (targetSheetId == null || it.sheetId == targetSheetId) }
            .forEach { sheet ->
                val intents = localStore.listIntentsForSheet(uid, sheet.sheetId)
                val hasUnconfirmedDelete = intents.any {
                    it.type == OperationType.DELETE_SHEET.name && it.status != SheetIntentStatus.CONFIRMED.name
                }
                if (hasUnconfirmedDelete) {
                    dependencyRebaser.cancelUnpublishedSheet(uid, sheet.sheetId)
                }
            }
    }

    private suspend fun drainQueueInWaves(
        uid: String,
        generation: Long,
        pending: List<SheetIntent>,
    ): Boolean {
        var allTransientSucceeded = true
        val blockedOps = seedBlockedOperations(uid, pending)
        val remainingQueue = ArrayDeque(pending)
        var keepDraining = true
        while (keepDraining && remainingQueue.isNotEmpty()) {
            if (!state.isStillCurrent(uid, generation)) return true
            val step = runSingleDrainWave(uid, generation, remainingQueue, blockedOps)
            if (step.sessionInvalidated) return true
            if (!step.allTransientSucceeded) allTransientSucceeded = false
            keepDraining = step.shouldContinue
        }
        if (allTransientSucceeded) state.errors.value = null
        return allTransientSucceeded
    }

    private suspend fun runSingleDrainWave(
        uid: String,
        generation: Long,
        remainingQueue: ArrayDeque<SheetIntent>,
        blockedOps: MutableSet<String>,
    ): WaveLoopStep {
        val prevBlockedCount = blockedOps.size
        val drainWave = collectNextDrainWave(uid, remainingQueue, blockedOps)
        if (drainWave.wave.isEmpty()) return WaveLoopStep(shouldContinue = false)
        val outcome = executeDrainWave(uid, generation, drainWave.wave, blockedOps)
        if (outcome.sessionInvalidated) return WaveLoopStep(sessionInvalidated = true)
        outcome.sheetsToRefresh.forEach { sheetId ->
            runCatching { remotePullCoordinator.refreshSheetFromRemote(uid, sheetId) }
        }
        val canContinue = drainWave.deferred.isNotEmpty() &&
            (outcome.madeProgress || blockedOps.size != prevBlockedCount)
        if (canContinue) {
            drainWave.deferred.forEach { remainingQueue.addLast(it) }
        }
        return WaveLoopStep(
            allTransientSucceeded = outcome.allTransientSucceeded,
            shouldContinue = canContinue,
        )
    }

    private suspend fun seedBlockedOperations(uid: String, pending: List<SheetIntent>): MutableSet<String> {
        val blockedOps = mutableSetOf<String>()
        for (sheetId in pending.map(SheetIntent::sheetId).distinct()) {
            localStore.listIntentsForSheet(uid, sheetId)
                .map(SheetIntentRecord::toDomain)
                .filter { it.status in SEED_BLOCKED_STATUSES }
                .forEach { blockedOps += it.operationId }
        }
        return blockedOps
    }

    private suspend fun collectNextDrainWave(
        uid: String,
        remainingQueue: ArrayDeque<SheetIntent>,
        blockedOps: MutableSet<String>,
    ): DrainWave {
        val collector = WaveCollector()
        while (remainingQueue.isNotEmpty()) {
            val queuedIntent = remainingQueue.removeFirst()
            val intent = localStore.getIntent(uid, queuedIntent.operationId)?.toDomain()
            if (intent != null) {
                classifyQueuedIntent(uid, intent, blockedOps, collector)
            }
        }
        return DrainWave(collector.wave, collector.deferred)
    }

    private suspend fun classifyQueuedIntent(
        uid: String,
        intent: SheetIntent,
        blockedOps: MutableSet<String>,
        collector: WaveCollector,
    ) {
        if (intent.type == OperationType.MIGRATE_V2) {
            rejectMigrateV2Intent(uid, intent, blockedOps)
            return
        }
        val depReady = evaluateIntentDependency(uid, intent, blockedOps, collector)
        if (!depReady) return

        val targetKeys = intent.effectiveTargets().map { "${intent.sheetId}:${it.canonicalTargetKey()}" }
        val touchesSheetRoot = intent.type == OperationType.CREATE_SHEET ||
            intent.effectiveTargets().any { it.kind == TargetKind.SHEET }
        val collides = targetKeys.any { it in collector.waveTargetKeys } ||
            (touchesSheetRoot && intent.sheetId in collector.waveSheetRootIds) ||
            collector.wave.size >= MAX_WAVE_SIZE
        if (collides) {
            collector.deferred += intent
            return
        }
        collector.wave += intent
        collector.waveTargetKeys += targetKeys
        if (touchesSheetRoot) collector.waveSheetRootIds += intent.sheetId
    }

    private suspend fun rejectMigrateV2Intent(
        uid: String,
        intent: SheetIntent,
        blockedOps: MutableSet<String>,
    ) {
        blockedOps += intent.operationId
        localStore.withTransaction {
            localStore.upsertIntent(
                intent.copy(
                    status = SheetIntentStatus.REJECTED,
                    error = "MIGRATE_V2 nÃ£o Ã© enviado pelo aplicativo.",
                    updatedAt = state.clock.nowMillis(),
                ).toRecord(),
            )
            dependencyRebaser.pauseDependentsLocked(uid, intent.sheetId, intent.operationId, blockedOps)
        }
    }

    private suspend fun evaluateIntentDependency(
        uid: String,
        intent: SheetIntent,
        blockedOps: MutableSet<String>,
        collector: WaveCollector,
    ): Boolean {
        val depId = intent.dependsOnOperationId
        if (depId.isNullOrBlank()) return true
        val depStatus = localStore.getIntent(uid, depId)?.status
        val depFailed = depId in blockedOps || depStatus in FAILED_DEPENDENCY_STATUSES
        if (depFailed) {
            blockedOps += intent.operationId
            localStore.withTransaction {
                localStore.upsertIntent(
                    intent.copy(status = SheetIntentStatus.PAUSED_DEPENDENCY, updatedAt = state.clock.nowMillis())
                        .toRecord(),
                )
                state.reprojectSheetLocked(uid, intent.sheetId)
            }
            return false
        }
        if (depStatus != SheetIntentStatus.CONFIRMED.name) {
            collector.deferred += intent
            return false
        }
        return true
    }

    private suspend fun executeDrainWave(
        uid: String,
        generation: Long,
        wave: List<SheetIntent>,
        blockedOps: MutableSet<String>,
    ): WaveExecutionOutcome {
        wave.forEach { intent ->
            localStore.upsertIntent(
                intent.copy(status = SheetIntentStatus.SENDING, updatedAt = state.clock.nowMillis()).toRecord(),
            )
            state.recordLocalOperation(intent.operationId)
        }
        val waveResults = coroutineScope {
            wave.map { intent ->
                async { intent to runCatching { txExecutor.executeIntentTransaction(uid, intent) } }
            }.awaitAll()
        }
        var madeProgress = false
        var allTransientSucceeded = true
        val sheetsToRefresh = mutableSetOf<String>()
        for ((intent, result) in waveResults) {
            val itemOutcome = handleWaveItemResult(uid, generation, intent, result, blockedOps)
            if (itemOutcome.sessionInvalidated) {
                return WaveExecutionOutcome(sessionInvalidated = true)
            }
            if (itemOutcome.madeProgress) madeProgress = true
            if (itemOutcome.transientFailure) allTransientSucceeded = false
            itemOutcome.sheetToRefresh?.let { sheetsToRefresh += it }
        }
        return WaveExecutionOutcome(
            madeProgress = madeProgress,
            allTransientSucceeded = allTransientSucceeded,
            sheetsToRefresh = sheetsToRefresh,
        )
    }

    private suspend fun handleWaveItemResult(
        uid: String,
        generation: Long,
        intent: SheetIntent,
        result: Result<DrainTxOutcome>,
        blockedOps: MutableSet<String>,
    ): WaveItemOutcome {
        val failure = result.exceptionOrNull()
        if (failure != null) {
            return handleWaveItemFailure(uid, generation, intent, failure, blockedOps)
        }
        val outcome = result.getOrThrow()
        val isCommitted = outcome is DrainTxOutcome.Committed || outcome is DrainTxOutcome.AlreadyCommitted
        if (!state.isStillCurrent(uid, generation) && !isCommitted) {
            localStore.upsertIntent(intent.copy(status = SheetIntentStatus.PENDING).toRecord())
            return WaveItemOutcome(sessionInvalidated = true)
        }
        return outcomeHandler.dispatchTxOutcome(uid, intent, outcome, blockedOps)
    }

    private suspend fun handleWaveItemFailure(
        uid: String,
        generation: Long,
        intent: SheetIntent,
        failure: Throwable,
        blockedOps: MutableSet<String>,
    ): WaveItemOutcome = when (failure) {
        is SparkPermissionDeniedException -> handlePermissionDeniedFailure(uid, generation, intent, failure, blockedOps)
        is CancellationException -> throw failure
        else -> {
            state.recentLocalOperationIds.remove(intent.operationId)
            val pending = pendingAfterFailure(intent, failure)
            localStore.upsertIntent(pending.toRecord())
            WaveItemOutcome(transientFailure = !SheetRetry.paused(pending.error))
        }
    }

    private fun pendingAfterFailure(intent: SheetIntent, failure: Throwable): SheetIntent {
        if (!state.online()) return intent.copy(status = SheetIntentStatus.PENDING)
        val transient = failure is SparkTransientNetworkException || failure is java.io.IOException
        val pending = SheetRetry.failure(intent, state.clock.nowMillis(), transient)
        android.util.Log.w(
            "SDO_SYNC",
            "operation=${intent.operationId.hashCode()} failure=${failure.javaClass.simpleName} retry=${pending.error}",
        )
        return pending
    }

    private suspend fun handlePermissionDeniedFailure(
        uid: String,
        generation: Long,
        intent: SheetIntent,
        denied: SparkPermissionDeniedException,
        blockedOps: MutableSet<String>,
    ): WaveItemOutcome {
        state.recentLocalOperationIds.remove(intent.operationId)
        if (!state.isStillCurrent(uid, generation)) {
            localStore.upsertIntent(intent.copy(status = SheetIntentStatus.PENDING).toRecord())
            return WaveItemOutcome(sessionInvalidated = true)
        }
        blockedOps += intent.operationId
        localStore.withTransaction {
            localStore.upsertIntent(
                intent.copy(
                    status = SheetIntentStatus.ACCESS_DENIED,
                    error = denied.message ?: "Sem permissÃ£o para sincronizar esta alteraÃ§Ã£o.",
                    updatedAt = state.clock.nowMillis(),
                ).toRecord(),
            )
            dependencyRebaser.pauseDependentsLocked(uid, intent.sheetId, intent.operationId, blockedOps)
            state.reprojectSheetLocked(uid, intent.sheetId)
        }
        return WaveItemOutcome()
    }

    private data class WaveLoopStep(
        val sessionInvalidated: Boolean = false,
        val allTransientSucceeded: Boolean = true,
        val shouldContinue: Boolean = false,
    )

    private data class DrainWave(
        val wave: List<SheetIntent>,
        val deferred: List<SheetIntent>,
    )

    private class WaveCollector {
        val wave = mutableListOf<SheetIntent>()
        val deferred = mutableListOf<SheetIntent>()
        val waveTargetKeys = mutableSetOf<String>()
        val waveSheetRootIds = mutableSetOf<String>()
    }

    private data class WaveExecutionOutcome(
        val sessionInvalidated: Boolean = false,
        val madeProgress: Boolean = false,
        val allTransientSucceeded: Boolean = true,
        val sheetsToRefresh: Set<String> = emptySet(),
    )

    companion object {
        private const val MAX_WAVE_SIZE = 6
        private val SEED_BLOCKED_STATUSES = setOf(
            SheetIntentStatus.CONFLICT,
            SheetIntentStatus.REJECTED,
            SheetIntentStatus.ACCESS_DENIED,
        )
        private val FAILED_DEPENDENCY_STATUSES = setOf(
            SheetIntentStatus.CONFLICT.name,
            SheetIntentStatus.REJECTED.name,
            SheetIntentStatus.ACCESS_DENIED.name,
            SheetIntentStatus.PAUSED_DEPENDENCY.name,
            SheetIntentStatus.DRAFT.name,
        )
    }
}
