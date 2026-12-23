package com.kinderman.sdo.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.kinderman.sdo.data.local.AccountSheetRecord
import com.kinderman.sdo.data.local.CampaignMemberRecord
import com.kinderman.sdo.data.local.CampaignRecord
import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.data.local.SessionOperationRecord
import com.kinderman.sdo.data.local.SheetConflictRecord
import com.kinderman.sdo.data.local.SheetIntentRecord
import com.kinderman.sdo.data.local.SheetOutboxRecord
import com.kinderman.sdo.data.local.SheetRouteRecord
import com.kinderman.sdo.domain.repository.RemoteSyncEvent
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow

interface SparkClock {
    fun nowMillis(): Long
}

object SystemSparkClock : SparkClock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}

interface SparkWorkScheduler {
    fun schedule(accountId: String)
    fun cancel(accountId: String)
}

class WorkManagerSparkScheduler(private val context: Context) : SparkWorkScheduler {
    override fun cancel(accountId: String) {
        runCatching { WorkManager.getInstance(context).cancelUniqueWork("spark-sheet-sync-$accountId") }
    }

    override fun schedule(accountId: String) {
        if (accountId.isBlank() || accountId == DEMO_ACCOUNT_ID) return
        runCatching {
            val request = OneTimeWorkRequestBuilder<SparkSheetSyncWorker>()
                .setInitialDelay(15, TimeUnit.SECONDS)
                .setInputData(androidx.work.workDataOf("accountId" to accountId))
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                "spark-sheet-sync-$accountId",
                ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }
}

interface SparkTransactionContext {
    fun getRoot(sheetId: String): Map<String, Any?>?
    fun getField(sheetId: String, fieldKey: String): Map<String, Any?>?
    fun getItem(sheetId: String, itemId: String): Map<String, Any?>?
    fun getItemField(sheetId: String, itemId: String, fieldKey: String): Map<String, Any?>?
    fun getOperation(sheetId: String, operationId: String): Map<String, Any?>?
    fun getCampaign(campaignId: String): Map<String, Any?>?
    fun getMember(campaignId: String, uid: String): Map<String, Any?>?
    fun getDelivery(deliveryId: String): Map<String, Any?>?

    fun setRoot(sheetId: String, data: Map<String, Any?>)
    fun setField(sheetId: String, fieldKey: String, data: Map<String, Any?>)
    fun setItem(sheetId: String, itemId: String, data: Map<String, Any?>)
    fun setItemField(sheetId: String, itemId: String, fieldKey: String, data: Map<String, Any?>)
    fun setOperation(sheetId: String, operationId: String, data: Map<String, Any?>)
    fun setMember(campaignId: String, uid: String, data: Map<String, Any?>)
    fun setDelivery(deliveryId: String, data: Map<String, Any?>)

    fun serverTimestampToken(): Any
    fun currentTimestampMillis(): Long
}

/** Cheap change-detector for a sheet: root revision plus the creation time of the latest receipt. */
data class SparkSheetHead(
    val rootRevision: Long,
    val deleted: Boolean,
    val latestOperationAtMs: Long,
    val latestOperationId: String = "",
    val compatible: Boolean = false,
)

internal const val RECEIPT_PREFIX = "@receipt:"
internal const val ROOT_QUERY_LIMIT = 100L
internal const val LAST_OPERATION_MARKER = "@lastOperationAt"

interface SparkRemoteGateway {
    suspend fun <T> runTransaction(sheetId: String, block: (SparkTransactionContext) -> T): T
    suspend fun fetchSheetDocuments(sheetId: String): SparkSheetDocuments?

    /** Root document + latest receipt only (two small reads) so unchanged sheets are never re-downloaded. */
    suspend fun fetchSheetHead(sheetId: String): SparkSheetHead?
    suspend fun fetchSheetChanges(
        sheetId: String,
        previous: SparkSheetHead,
        head: SparkSheetHead,
        base: SparkSheetDocuments,
    ): SparkSheetDocuments?
    suspend fun fetchAccessibleSheetIds(
        uid: String,
        ownedActiveCampaignIds: Set<String>,
        isAdmin: Boolean = false,
    ): Set<String>
    suspend fun writeMediaAvatar(sheetId: String, mediaDoc: Map<String, Any?>)
    suspend fun deleteMediaAvatar(sheetId: String)
    suspend fun writePresence(sheetId: String, presenceId: String, data: Map<String, Any?>)
    suspend fun deletePresence(sheetId: String, presenceId: String)
    fun observePresence(sheetId: String, ownPresenceId: String, ownUid: String): Flow<Map<String, String>>

    /** Bounded root-level listeners only (own sheets + owned active campaigns); never per-sheet. */
    fun observeRemoteChanges(
        uid: String,
        ownedActiveCampaignIds: Set<String>,
        isAdmin: Boolean = false,
        isLocalOperation: (String) -> Boolean = { false },
    ): Flow<RemoteSyncEvent>

    /** Receipt listener for exactly one OPEN sheet. */
    fun observeSheetReceipts(
        sheetId: String,
        ownUid: String,
        isLocalOperation: (String) -> Boolean,
    ): Flow<RemoteSyncEvent>
}

interface SparkSnapshotLocalStore {
    suspend fun <T> withTransaction(block: suspend () -> T): T
    suspend fun getAccountSheet(accountId: String, sheetId: String): AccountSheetRecord?
    suspend fun listAccountSheets(accountId: String): List<AccountSheetRecord>
    fun observeAccountSheets(accountId: String): Flow<List<AccountSheetRecord>>
    suspend fun upsertAccountSheet(record: AccountSheetRecord)
    suspend fun deleteAccountSheet(accountId: String, sheetId: String)

    suspend fun getCharacter(sheetId: String): CharacterRecord?
    suspend fun allCharacters(): List<CharacterRecord>
    suspend fun upsertCharacter(record: CharacterRecord)
    suspend fun purgeCharacter(sheetId: String)

    suspend fun getCampaign(campaignId: String): CampaignRecord?
    suspend fun listOwnedActiveCampaignIds(uid: String): Set<String>
    suspend fun getMember(campaignId: String, uid: String): CampaignMemberRecord?
    suspend fun upsertMember(member: CampaignMemberRecord)
}

interface SparkIntentLocalStore {
    suspend fun listIntentsForSheet(accountId: String, sheetId: String): List<SheetIntentRecord>
    suspend fun listActiveIntents(accountId: String): List<SheetIntentRecord>
    fun observeIntents(accountId: String): Flow<List<SheetIntentRecord>>
    suspend fun getIntent(accountId: String, operationId: String): SheetIntentRecord?
    suspend fun upsertIntent(intent: SheetIntentRecord)
    suspend fun upsertIntents(intents: List<SheetIntentRecord>)
    suspend fun deleteIntent(accountId: String, operationId: String)

    suspend fun getOperationByIdempotencyKey(key: String): SessionOperationRecord?
    suspend fun upsertOperation(operation: SessionOperationRecord)
}

interface SparkConflictLocalStore {
    fun observeOpenConflicts(accountId: String): Flow<List<SheetConflictRecord>>
    suspend fun getConflict(accountId: String, id: String): SheetConflictRecord?
    suspend fun upsertConflict(conflict: SheetConflictRecord)
    suspend fun upsertConflicts(conflicts: List<SheetConflictRecord>)
    suspend fun deleteConflict(accountId: String, id: String)

    suspend fun listLegacyOutbox(accountId: String): List<SheetOutboxRecord>
    suspend fun markLegacyOutboxStatus(operationId: String, status: String)
    suspend fun listLegacyRoutes(accountId: String): List<SheetRouteRecord>
    suspend fun removeLegacyRoute(accountId: String, sheetId: String)
}

interface SparkLocalStore :
    SparkSnapshotLocalStore,
    SparkIntentLocalStore,
    SparkConflictLocalStore

class SparkPermissionDeniedException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

class SparkTransientNetworkException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)
