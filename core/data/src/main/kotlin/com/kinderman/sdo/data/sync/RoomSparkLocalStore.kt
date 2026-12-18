package com.kinderman.sdo.data.sync

import androidx.room.withTransaction
import com.kinderman.sdo.data.local.AccountSheetRecord
import com.kinderman.sdo.data.local.AppDatabase
import com.kinderman.sdo.data.local.CampaignMemberRecord
import com.kinderman.sdo.data.local.CampaignRecord
import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.data.local.SessionOperationRecord
import com.kinderman.sdo.data.local.SheetConflictRecord
import com.kinderman.sdo.data.local.SheetIntentRecord
import com.kinderman.sdo.data.local.SheetOutboxRecord
import com.kinderman.sdo.data.local.SheetRouteRecord
import com.kinderman.sdo.domain.model.CampaignState
import kotlinx.coroutines.flow.Flow

internal class RoomSparkSnapshotStore(private val db: AppDatabase) : SparkSnapshotLocalStore {
    private val accountSheetDao = db.accountSheetDao()
    private val characterDao = db.characterDao()
    private val campaignDao = db.campaignDao()

    override suspend fun <T> withTransaction(block: suspend () -> T): T = db.withTransaction(block)

    override suspend fun getAccountSheet(accountId: String, sheetId: String): AccountSheetRecord? =
        accountSheetDao.get(accountId, sheetId)

    override suspend fun listAccountSheets(accountId: String): List<AccountSheetRecord> =
        db.openHelper.readableDatabase.query(
            "SELECT accountId, sheetId, sheetRevision, fieldRevisionsJson, confirmedJson, localPhotoUri, updatedAt " +
                "FROM account_sheets WHERE accountId = ?",
            arrayOf(accountId),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        AccountSheetRecord(
                            accountId = cursor.getString(0),
                            sheetId = cursor.getString(1),
                            sheetRevision = cursor.getLong(2),
                            fieldRevisionsJson = cursor.getString(3),
                            confirmedJson = cursor.getString(4),
                            localPhotoUri = cursor.getString(5),
                            updatedAt = cursor.getLong(6),
                        ),
                    )
                }
            }
        }

    override fun observeAccountSheets(accountId: String): Flow<List<AccountSheetRecord>> =
        accountSheetDao.observeAll(accountId)

    override suspend fun upsertAccountSheet(record: AccountSheetRecord) = accountSheetDao.upsert(record)

    override suspend fun deleteAccountSheet(accountId: String, sheetId: String) =
        accountSheetDao.delete(accountId, sheetId)

    override suspend fun getCharacter(sheetId: String): CharacterRecord? = characterDao.get(sheetId)

    override suspend fun allCharacters(): List<CharacterRecord> = characterDao.all()

    override suspend fun upsertCharacter(record: CharacterRecord) = characterDao.upsert(record)

    override suspend fun purgeCharacter(sheetId: String) = characterDao.purge(sheetId)

    override suspend fun getCampaign(campaignId: String): CampaignRecord? = campaignDao.campaign(campaignId)

    override suspend fun listOwnedActiveCampaignIds(uid: String): Set<String> =
        campaignDao.ownedCampaigns(uid)
            .filter { it.state == CampaignState.ACTIVE.name }
            .mapTo(linkedSetOf(), CampaignRecord::id)

    override suspend fun getMember(campaignId: String, uid: String): CampaignMemberRecord? =
        campaignDao.member(campaignId, uid)

    override suspend fun upsertMember(member: CampaignMemberRecord) = campaignDao.upsertMember(member)
}

internal class RoomSparkIntentStore(db: AppDatabase) : SparkIntentLocalStore {
    private val intentDao = db.sheetIntentDao()
    private val operationsDao = db.operationsDao()

    override suspend fun listIntentsForSheet(accountId: String, sheetId: String): List<SheetIntentRecord> =
        intentDao.listForSheet(accountId, sheetId)

    override suspend fun listActiveIntents(accountId: String): List<SheetIntentRecord> =
        intentDao.listActive(accountId)

    override fun observeIntents(accountId: String): Flow<List<SheetIntentRecord>> =
        intentDao.observeForAccount(accountId)

    override suspend fun getIntent(accountId: String, operationId: String): SheetIntentRecord? =
        intentDao.get(accountId, operationId)

    override suspend fun upsertIntent(intent: SheetIntentRecord) = intentDao.upsert(intent)

    override suspend fun upsertIntents(intents: List<SheetIntentRecord>) {
        if (intents.isNotEmpty()) intentDao.upsertAll(intents)
    }

    override suspend fun deleteIntent(accountId: String, operationId: String) =
        intentDao.delete(accountId, operationId)

    override suspend fun getOperationByIdempotencyKey(key: String): SessionOperationRecord? =
        operationsDao.operationByIdempotencyKey(key)

    override suspend fun upsertOperation(operation: SessionOperationRecord) = operationsDao.upsertOperation(operation)
}

internal class RoomSparkConflictStore(private val db: AppDatabase) : SparkConflictLocalStore {
    private val conflictDao = db.sheetConflictDao()
    private val legacyDao = db.sheetSyncDao()

    override fun observeOpenConflicts(accountId: String): Flow<List<SheetConflictRecord>> =
        conflictDao.observeOpen(accountId)

    override suspend fun getConflict(accountId: String, id: String): SheetConflictRecord? =
        conflictDao.get(accountId, id)

    override suspend fun upsertConflict(conflict: SheetConflictRecord) = conflictDao.upsert(conflict)

    override suspend fun upsertConflicts(conflicts: List<SheetConflictRecord>) {
        if (conflicts.isNotEmpty()) conflictDao.upsertAll(conflicts)
    }

    override suspend fun deleteConflict(accountId: String, id: String) = conflictDao.delete(accountId, id)

    override suspend fun listLegacyOutbox(accountId: String): List<SheetOutboxRecord> =
        legacyDao.pending(accountId)

    override suspend fun markLegacyOutboxStatus(operationId: String, status: String) {
        val existing = legacyDao.operation(operationId) ?: return
        legacyDao.upsertOperation(existing.copy(status = status))
    }

    override suspend fun listLegacyRoutes(accountId: String): List<SheetRouteRecord> =
        db.openHelper.readableDatabase.query(
            "SELECT accountId, sheetId, status, accessEpoch, revision, confirmedJson FROM sheet_routes WHERE accountId = ?",
            arrayOf(accountId),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        SheetRouteRecord(
                            accountId = cursor.getString(0),
                            sheetId = cursor.getString(1),
                            status = cursor.getString(2),
                            accessEpoch = cursor.getLong(3),
                            revision = cursor.getLong(4),
                            confirmedJson = cursor.getString(5),
                        ),
                    )
                }
            }
        }

    override suspend fun removeLegacyRoute(accountId: String, sheetId: String) =
        legacyDao.removeRoute(accountId, sheetId)
}

class RoomSparkLocalStore private constructor(
    private val snapshotStore: SparkSnapshotLocalStore,
    private val intentStore: SparkIntentLocalStore,
    private val conflictStore: SparkConflictLocalStore,
) : SparkLocalStore,
    SparkSnapshotLocalStore by snapshotStore,
    SparkIntentLocalStore by intentStore,
    SparkConflictLocalStore by conflictStore {

    constructor(db: AppDatabase) : this(
        snapshotStore = RoomSparkSnapshotStore(db),
        intentStore = RoomSparkIntentStore(db),
        conflictStore = RoomSparkConflictStore(db),
    )
}
