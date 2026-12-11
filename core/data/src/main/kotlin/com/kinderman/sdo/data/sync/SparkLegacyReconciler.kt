package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.AccountSheetRecord
import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.data.local.SheetIntentRecord
import com.kinderman.sdo.data.local.SheetOutboxRecord
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.AccountSheetSnapshot
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.computeCanonicalPayloadHash
import com.kinderman.sdo.domain.model.normalizeCampaignId
import java.util.UUID

internal class SparkLegacyReconciler(
    private val state: SparkSyncEngineState,
) {
    private val localStore get() = state.localStore
    private val plainGson get() = SparkSyncEngineState.plainGson

    suspend fun reconcileLegacyData(accountId: String) {
        val snapshotBySheet = localStore.listAccountSheets(accountId).associateBy { it.sheetId }
        reconcileLegacyMigratedIntents(accountId, snapshotBySheet)
        reconcileLegacyOutboxRows(accountId, snapshotBySheet)
        reconcileLegacyDirtyCharacters(accountId, snapshotBySheet)
    }

    private suspend fun reconcileLegacyMigratedIntents(
        accountId: String,
        snapshotBySheet: Map<String, AccountSheetRecord>,
    ) {
        val candidateSheetIds = (snapshotBySheet.keys + localStore.listActiveIntents(accountId).map { it.sheetId })
            .distinct()
        for (sheetId in candidateSheetIds) {
            val intents = localStore.listIntentsForSheet(accountId, sheetId).map(SheetIntentRecord::toDomain)
            val snapshot = snapshotBySheet[sheetId]?.toSnapshot()
            intents.filter(::isLegacyMigratedIntent).forEach { intent ->
                reconcileSingleMigratedIntent(accountId, sheetId, intent, snapshot)
            }
        }
    }

    private suspend fun reconcileSingleMigratedIntent(
        accountId: String,
        sheetId: String,
        intent: SheetIntent,
        snapshot: AccountSheetSnapshot?,
    ) {
        val reconciled = reconcileLegacyIntent(intent, snapshot)
        localStore.withTransaction {
            if (reconciled.isEmpty()) {
                localStore.upsertIntent(
                    intent.copy(
                        status = SheetIntentStatus.REJECTED,
                        error = "Envelope legado v32 invÃ¡lido para reconciliaÃ§Ã£o automÃ¡tica.",
                        updatedAt = state.clock.nowMillis(),
                    ).toRecord(),
                )
            } else {
                localStore.upsertIntents(reconciled.map(SheetIntent::toRecord))
            }
            state.reprojectSheetLocked(accountId, sheetId)
        }
    }

    private suspend fun reconcileLegacyOutboxRows(
        accountId: String,
        snapshotBySheet: Map<String, AccountSheetRecord>,
    ) {
        localStore.listLegacyOutbox(accountId).forEach { row ->
            if (localStore.getIntent(accountId, row.operationId) == null) {
                reconcileSingleLegacyOutboxRow(accountId, row, snapshotBySheet[row.sheetId]?.toSnapshot())
            }
        }
    }

    private suspend fun reconcileSingleLegacyOutboxRow(
        accountId: String,
        row: SheetOutboxRecord,
        snapshot: AccountSheetSnapshot?,
    ) {
        val type = if (row.envelopeJson.contains("\"SESSION\"")) {
            OperationType.SESSION_ACTION
        } else {
            OperationType.PATCH_FIELDS
        }
        val syntheticIntent = SheetIntent(
            operationId = row.operationId,
            accountId = row.accountId,
            sheetId = row.sheetId,
            type = type,
            targetKey = "sheet",
            baseValueJson = row.envelopeJson,
            desiredPayloadJson = row.optimisticJson.ifBlank { row.envelopeJson },
            status = SheetIntentStatus.PENDING,
            error = row.error,
            createdAt = row.sequence,
            updatedAt = row.sequence,
        )
        val reconciled = reconcileLegacyIntent(syntheticIntent, snapshot)
        localStore.withTransaction {
            if (reconciled.isNotEmpty()) {
                localStore.upsertIntents(reconciled.map(SheetIntent::toRecord))
            } else {
                localStore.upsertIntent(
                    syntheticIntent.copy(
                        status = SheetIntentStatus.REJECTED,
                        error = "Envelope legado v32 invÃ¡lido.",
                    ).toRecord(),
                )
            }
            localStore.markLegacyOutboxStatus(row.operationId, "MIGRATED_V33")
            state.reprojectSheetLocked(accountId, row.sheetId)
        }
    }

    private suspend fun reconcileLegacyDirtyCharacters(
        accountId: String,
        snapshotBySheet: Map<String, AccountSheetRecord>,
    ) {
        localStore.allCharacters()
            .filter { it.dirty && it.ownerId == accountId }
            .forEach { charRecord ->
                reconcileSingleDirtyCharacter(accountId, charRecord, snapshotBySheet[charRecord.id]?.toSnapshot())
            }
    }

    private suspend fun reconcileSingleDirtyCharacter(
        accountId: String,
        charRecord: CharacterRecord,
        snapshot: AccountSheetSnapshot?,
    ) {
        if (localStore.listIntentsForSheet(accountId, charRecord.id).isNotEmpty()) return
        val now = state.clock.nowMillis()
        val batches = SparkWireCodec.buildOperationBatches(
            before = snapshot?.confirmedCharacter?.toRecord(),
            after = charRecord.copy(dirty = false),
            operationIdPrefix = UUID.randomUUID().toString(),
            actorUid = accountId,
            existingRevisions = snapshot?.fieldRevisions.orEmpty(),
            sheetRevision = snapshot?.sheetRevision ?: 0L,
            updatedAt = now,
        )
        if (batches.isEmpty()) return
        val intents = batchesToIntents(batches, accountId, charRecord.id, null, now)
        localStore.withTransaction {
            if (snapshot == null) {
                localStore.upsertAccountSheet(
                    AccountSheetSnapshot(
                        accountId = accountId,
                        sheetId = charRecord.id,
                        sheetRevision = 0L,
                        confirmedCharacter = Character(
                            id = charRecord.id,
                            ownerId = charRecord.ownerId,
                            campaignId = normalizeCampaignId(charRecord.campaignId),
                            dirty = false,
                        ),
                        updatedAt = now,
                    ).toRecord(),
                )
            }
            localStore.upsertIntents(intents.map(SheetIntent::toRecord))
            state.reprojectSheetLocked(accountId, charRecord.id)
        }
    }

    private fun isLegacyMigratedIntent(intent: SheetIntent): Boolean {
        if (intent.targets.isNotEmpty()) return false
        val trimmed = intent.desiredPayloadJson.trimStart()
        val hasEnvelope = intent.baseValueJson.contains("\"protocolVersion\":1") ||
            intent.baseValueJson.contains("\"command\"")
        return (intent.targetKey == "sheet" && !trimmed.startsWith("[")) || hasEnvelope
    }

    private fun reconcileLegacyIntent(
        intent: SheetIntent,
        snapshot: AccountSheetSnapshot?,
    ): List<SheetIntent> {
        val envelope = runCatching { plainGson.fromJson(intent.baseValueJson, Map::class.java) }.getOrNull()
        val commandMap = envelope?.get("command") as? Map<*, *>
        val commandType = commandMap?.get("type")?.toString() ?: ""
        val payload = commandMap?.get("payload") as? Map<*, *>
        val rev = snapshot?.sheetRevision ?: asLong(envelope?.get("baseRevision")) ?: 0L
        val now = state.clock.nowMillis()

        return when (commandType) {
            "DELETE" -> listOf(buildLegacyDeleteIntent(intent, rev, now))
            "SET_LOCK" -> listOf(buildLegacyLockIntent(intent, payload, rev, now))
            "TRANSFER_OWNERSHIP" -> listOf(buildLegacyTransferIntent(intent, payload, rev, now))
            else -> reconcileLegacyCharacterPayload(intent, snapshot, payload, rev, now)
        }
    }

    private fun buildLegacyDeleteIntent(intent: SheetIntent, rev: Long, now: Long): SheetIntent {
        val target = SparkTargetSpec(
            kind = TargetKind.SHEET,
            op = TargetOp.TOMBSTONE,
            expectedRevision = rev,
            nextRevision = rev + 1L,
            baseValueJson = "{\"deleted\":false}",
            valueJson = "{\"deleted\":true}",
        )
        return intent.copy(
            type = OperationType.DELETE_SHEET,
            targetKey = target.canonicalTargetKey(),
            targets = listOf(target),
            baseRevision = rev,
            baseValueJson = "{\"deleted\":false}",
            desiredPayloadJson = "{\"deleted\":true}",
            payloadHash = computeCanonicalPayloadHash(
                sheetId = intent.sheetId,
                type = OperationType.DELETE_SHEET,
                targetKey = target.canonicalTargetKey(),
                targets = listOf(target),
            ),
            updatedAt = now,
        )
    }

    private fun buildLegacyLockIntent(
        intent: SheetIntent,
        payload: Map<*, *>?,
        rev: Long,
        now: Long,
    ): SheetIntent {
        val lockType = payload?.get("lockType")?.toString() ?: "NONE"
        val locked = lockType != "NONE"
        val desiredJson = plainGson.toJson(
            linkedMapOf(
                "lockType" to lockType,
                "isLocked" to locked,
                "lockedBy" to if (locked) intent.accountId else "",
                "lockedAt" to if (locked) now else null,
            ),
        )
        val target = SparkTargetSpec(
            kind = TargetKind.SHEET,
            op = TargetOp.LOCK,
            expectedRevision = rev,
            nextRevision = rev + 1L,
            valueJson = desiredJson,
        )
        return intent.copy(
            type = OperationType.SET_LOCK,
            targetKey = target.canonicalTargetKey(),
            targets = listOf(target),
            baseRevision = rev,
            desiredPayloadJson = desiredJson,
            payloadHash = computeCanonicalPayloadHash(
                sheetId = intent.sheetId,
                type = OperationType.SET_LOCK,
                targetKey = target.canonicalTargetKey(),
                targets = listOf(target),
                desiredPayloadJson = desiredJson,
            ),
            updatedAt = now,
        )
    }

    private fun buildLegacyTransferIntent(
        intent: SheetIntent,
        payload: Map<*, *>?,
        rev: Long,
        now: Long,
    ): SheetIntent {
        val desiredJson = plainGson.toJson(mapOf("ownerId" to payload?.get("ownerId")?.toString().orEmpty()))
        val target = SparkTargetSpec(
            kind = TargetKind.SHEET,
            op = TargetOp.TRANSFER,
            expectedRevision = rev,
            nextRevision = rev + 1L,
            valueJson = desiredJson,
        )
        return intent.copy(
            type = OperationType.TRANSFER_OWNERSHIP,
            targetKey = target.canonicalTargetKey(),
            targets = listOf(target),
            baseRevision = rev,
            desiredPayloadJson = desiredJson,
            payloadHash = computeCanonicalPayloadHash(
                sheetId = intent.sheetId,
                type = OperationType.TRANSFER_OWNERSHIP,
                targetKey = target.canonicalTargetKey(),
                targets = listOf(target),
                desiredPayloadJson = desiredJson,
            ),
            updatedAt = now,
        )
    }

    private fun reconcileLegacyCharacterPayload(
        intent: SheetIntent,
        snapshot: AccountSheetSnapshot?,
        payload: Map<*, *>?,
        baseRev: Long,
        now: Long,
    ): List<SheetIntent> {
        val afterRecord = decodeLegacyCharacterRecord(intent.desiredPayloadJson) ?: return emptyList()
        val beforeRecord = (payload?.get("base")?.let { decodeLegacyCharacterRecord(plainGson.toJson(it)) })
            ?: snapshot?.confirmedCharacter?.toRecord()
        val batches = SparkWireCodec.buildOperationBatches(
            before = beforeRecord,
            after = afterRecord.copy(id = intent.sheetId, dirty = false),
            operationIdPrefix = intent.operationId,
            actorUid = intent.accountId,
            existingRevisions = snapshot?.fieldRevisions.orEmpty(),
            sheetRevision = baseRev,
            updatedAt = now,
        )
        if (batches.isEmpty()) return emptyList()
        return batches.mapIndexed { idx, batch ->
            val targets = batch.targets
            val opType = if (intent.type == OperationType.SESSION_ACTION && idx == 0) {
                OperationType.SESSION_ACTION
            } else {
                batch.type
            }
            SheetIntent(
                operationId = batch.operationId,
                accountId = intent.accountId,
                sheetId = intent.sheetId,
                type = opType,
                targetKey = targets.first().canonicalTargetKey(),
                targets = targets,
                dependsOnOperationId = if (idx == 0) intent.dependsOnOperationId else batches[idx - 1].operationId,
                baseRevision = baseRev,
                baseValueJson = "",
                desiredPayloadJson = "",
                status = intent.status,
                error = intent.error,
                createdAt = intent.createdAt,
                updatedAt = now,
            )
        }
    }
}
