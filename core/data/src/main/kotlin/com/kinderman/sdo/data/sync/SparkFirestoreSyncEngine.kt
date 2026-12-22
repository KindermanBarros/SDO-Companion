package com.kinderman.sdo.data.sync

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.kinderman.sdo.data.local.AppDatabase
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterSyncConflict
import com.kinderman.sdo.domain.model.SessionCommand
import com.kinderman.sdo.domain.model.UserProfile
import com.kinderman.sdo.domain.model.UserSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.withLock

internal const val DEMO_ACCOUNT_ID = "demo-player"

internal class SparkEngineCollaborators(
    val state: SparkSyncEngineState,
    val hooks: SparkEngineHooks,
    val observer: SparkSyncObserver,
    val conflictCoordinator: SparkConflictRebaseCoordinator,
    val dependencyRebaser: SparkDependencyRebaser,
) {
    val legacyReconciler = SparkLegacyReconciler(state)
    val txExecutor = SparkIntentTransactionExecutor(state)
    val sessionIntentBuilder = SparkSessionIntentBuilder()
    val remotePullCoordinator = SparkRemotePullCoordinator(state, hooks)
    val mutationCoordinator = SparkSheetMutationCoordinator(state, hooks, dependencyRebaser)
    val sessionCommandCoordinator = SparkSessionCommandCoordinator(state, hooks, sessionIntentBuilder)
    val drainCoordinator = SparkDrainCoordinator(
        state = state,
        hooks = hooks,
        txExecutor = txExecutor,
        dependencyRebaser = dependencyRebaser,
        legacyReconciler = legacyReconciler,
        remotePullCoordinator = remotePullCoordinator,
    )

    companion object {
        fun create(state: SparkSyncEngineState): SparkEngineCollaborators {
            val hooks = SparkEngineHooks()
            val observer = DefaultSparkSyncObserver(state)
            val dependencyRebaser = SparkDependencyRebaser(state)
            val conflictCoordinator = SparkConflictRebaseCoordinator(state, hooks, dependencyRebaser)
            return SparkEngineCollaborators(
                state = state,
                hooks = hooks,
                observer = observer,
                conflictCoordinator = conflictCoordinator,
                dependencyRebaser = dependencyRebaser,
            )
        }
    }
}

class SparkFirestoreSyncEngine private constructor(
    private val bundle: SparkEngineCollaborators,
) : SparkSyncObserver by bundle.observer,
    SparkConflictOperations by bundle.conflictCoordinator {

    constructor(
        localStore: SparkLocalStore,
        remoteGateway: SparkRemoteGateway,
        scope: CoroutineScope,
        workScheduler: SparkWorkScheduler,
        clock: SparkClock = SystemSparkClock,
        currentUidProvider: () -> String? = { runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull() },
        drainDebounceMs: Long = 0L,
        online: () -> Boolean = { true },
    ) : this(
        SparkEngineCollaborators.create(
            SparkSyncEngineState(
                localStore = localStore,
                remoteGateway = remoteGateway,
                scope = scope,
                workScheduler = workScheduler,
                config = SparkSyncEngineConfig(
                    clock = clock,
                    currentUidProvider = currentUidProvider,
                    drainDebounceMs = drainDebounceMs,
                    online = online,
                ),
            ),
        ),
    )

    constructor(
        context: Context,
        db: AppDatabase,
        connectivity: com.kinderman.sdo.domain.repository.ConnectivityMonitor,
        scope: CoroutineScope,
        clock: SparkClock = SystemSparkClock,
    ) : this(
        localStore = RoomSparkLocalStore(db),
        remoteGateway = FirestoreSparkRemoteGateway(clock = clock),
        scope = scope,
        workScheduler = WorkManagerSparkScheduler(context),
        clock = clock,
        drainDebounceMs = 800L,
        online = { connectivity.isOnline.value },
    )

    private val state get() = bundle.state
    private val localStore get() = state.localStore

    init {
        bundle.hooks.ensureAccountProjected = ::ensureAccountProjected
        bundle.hooks.scheduleDrain = { accountId, targetSheetId, immediate ->
            schedule(accountId = accountId, targetSheetId = targetSheetId, immediate = immediate)
        }
        bundle.hooks.refreshSheetFromRemote = { accountId, sheetId ->
            refreshSheetFromRemote(accountId = accountId, sheetId = sheetId)
        }
        bundle.hooks.drainAccount = { accountId, targetSheetId ->
            drain(accountIdOverride = accountId, targetSheetId = targetSheetId)
        }
    }

    suspend fun activateAccount(accountId: String) {
        if (accountId.isBlank() || !state.isAccountCurrent(accountId)) return
        state.accountMutex.withLock {
            if (!state.isAccountCurrent(accountId)) return@withLock
            state.sessionGeneration.incrementAndGet()
            state.activeAccountId = accountId
            bundle.legacyReconciler.reconcileLegacyData(accountId)
            state.projectAccountToCharactersLocked(accountId)
        }
    }

    /**
     * Leaves durable `account_sheets`, `sheet_intents`, and `sheet_conflicts` untouched on logout
     * while clearing active session state and the `characters` table projection.
     */
    suspend fun onLogout() {
        state.accountMutex.withLock {
            state.sessionGeneration.incrementAndGet()
            state.activeAccountId = null
            state.lastPresenceState.clear()
            localStore.withTransaction {
                localStore.allCharacters().forEach { localStore.purgeCharacter(it.id) }
            }
        }
        state.errors.value = null
    }

    suspend fun ensureAccountProjected(accountId: String) {
        if (accountId.isBlank() || state.activeAccountId == accountId) return
        activateAccount(accountId)
    }

    suspend fun create(session: UserSession, ownerId: String = session.uid, campaignId: String = ""): Character =
        bundle.mutationCoordinator.create(session, ownerId, campaignId)

    suspend fun save(session: UserSession, candidate: Character, scheduleDrain: Boolean = true) =
        bundle.mutationCoordinator.save(session, candidate, scheduleDrain)

    suspend fun setPlayerLocked(session: UserSession, character: Character, locked: Boolean) =
        bundle.mutationCoordinator.setPlayerLocked(session, character, locked)

    suspend fun setHistorianLocked(session: UserSession, character: Character, locked: Boolean) =
        bundle.mutationCoordinator.setHistorianLocked(session, character, locked)

    suspend fun transferOwnership(session: UserSession, character: Character, owner: UserProfile) =
        bundle.mutationCoordinator.transferOwnership(session, character, owner)

    suspend fun delete(session: UserSession, character: Character) =
        bundle.mutationCoordinator.delete(session, character)

    /**
     * Validates Spark's single-transaction budget BEFORE any optimistic mutation on multi-effect
     * actions (`ITEM_CONSUME`, `ABILITY_USE`, `EFFECT_OPERATION`, etc.).
     */
    suspend fun applySessionCommand(
        session: UserSession,
        character: Character,
        command: SessionCommand,
    ): Boolean = bundle.sessionCommandCoordinator.applySessionCommand(session, character, command)

    suspend fun enqueueDeliveryAcceptance(
        session: UserSession,
        character: Character,
        deliveryId: String,
        appliedCharacter: Character,
    ) = bundle.sessionCommandCoordinator.enqueueDeliveryAcceptance(session, character, deliveryId, appliedCharacter)

    suspend fun recordConfirmedSheetLinkUpdate(
        accountId: String,
        sheetId: String,
        campaignId: String,
        newRevision: Long,
        updatedCharacter: Character? = null,
    ) = bundle.mutationCoordinator.recordConfirmedSheetLinkUpdate(
        accountId,
        sheetId,
        campaignId,
        newRevision,
        updatedCharacter,
    )

    suspend fun purgeSheetForNonOwner(accountId: String, sheetId: String) =
        bundle.mutationCoordinator.purgeSheetForNonOwner(accountId, sheetId)

    fun schedule(
        accountId: String? = state.activeAccountId ?: state.currentUidProvider(),
        targetSheetId: String? = null,
        immediate: Boolean = true,
    ) = bundle.drainCoordinator.schedule(accountId, targetSheetId, immediate)

    suspend fun resumeStalled(session: UserSession) = bundle.drainCoordinator.resumeStalled(session.uid)

    suspend fun drain(accountIdOverride: String? = null, targetSheetId: String? = null): Boolean =
        bundle.drainCoordinator.drain(accountIdOverride, targetSheetId)

    suspend fun sync(session: UserSession): List<CharacterSyncConflict> =
        bundle.remotePullCoordinator.sync(session)

    suspend fun syncCharacter(
        session: UserSession,
        characterId: String,
        pullRemote: Boolean = true,
    ): List<CharacterSyncConflict> = bundle.remotePullCoordinator.syncCharacter(session, characterId, pullRemote)

    suspend fun refreshSheetFromRemote(
        accountId: String,
        sheetId: String,
        prefetchedHead: SparkSheetHead? = null,
    ): Boolean = bundle.remotePullCoordinator.refreshSheetFromRemote(accountId, sheetId, prefetchedHead)

    fun observeOpenSheet(sheetId: String): Flow<Unit> = bundle.remotePullCoordinator.observeOpenSheet(sheetId)

    companion object {
        const val DEMO_ACCOUNT_ID = "demo-player"
    }
}
