package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.AccountSheetRecord
import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.data.local.SheetIntentRecord
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.AccountSheetSnapshot
import com.kinderman.sdo.domain.model.CURRENT_CHARACTER_SCHEMA_VERSION
import com.kinderman.sdo.domain.model.CampaignMemberState
import com.kinderman.sdo.domain.model.CampaignRole
import com.kinderman.sdo.domain.model.CampaignState
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterLock
import com.kinderman.sdo.domain.model.DomainError
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.UserProfile
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.applyCharacterEditKeys
import com.kinderman.sdo.domain.model.characterEditKeys
import com.kinderman.sdo.domain.model.normalizeCampaignId
import com.kinderman.sdo.domain.policy.CharacterAccessPolicy
import java.util.UUID
import kotlinx.coroutines.sync.withLock

internal class SparkSheetMutationCoordinator(
    private val state: SparkSyncEngineState,
    private val hooks: SparkEngineHooks,
    private val dependencyRebaser: SparkDependencyRebaser,
) {
    private val localStore get() = state.localStore
    private val plainGson get() = SparkSyncEngineState.plainGson

    suspend fun create(session: UserSession, ownerId: String = session.uid, campaignId: String = ""): Character {
        val accountId = session.uid
        hooks.ensureAccountProjected(accountId)
        val normalizedCampaignId = normalizeCampaignId(campaignId)
        validateCreatePermissions(session, ownerId, normalizedCampaignId)
        val now = state.clock.nowMillis()
        val character = Character(
            ownerId = ownerId,
            campaignId = normalizedCampaignId,
            canonicalSchemaVersion = CURRENT_CHARACTER_SCHEMA_VERSION,
            updatedAt = now,
            lastEditedBy = accountId,
            dirty = false,
        )
        val batches = SparkWireCodec.buildOperationBatches(
            before = null,
            after = character.toRecord(),
            operationIdPrefix = UUID.randomUUID().toString(),
            actorUid = accountId,
            existingRevisions = emptyMap(),
            sheetRevision = 0L,
            updatedAt = now,
            skipDefaultFieldsOnCreate = true,
        )
        val intents = batchesToIntents(batches, accountId, character.id, null, now)
        val initialSnapshot = AccountSheetSnapshot(
            accountId = accountId,
            sheetId = character.id,
            sheetRevision = 0L,
            fieldRevisions = emptyMap(),
            confirmedCharacter = Character(
                id = character.id,
                ownerId = ownerId,
                campaignId = normalizedCampaignId,
                dirty = false,
            ),
            localPhotoUri = SparkWireCodec.toSparkDocuments(character.toRecord()).localPhotoUri,
            updatedAt = now,
        )
        localStore.withTransaction {
            persistCreatedSheetLocked(initialSnapshot, intents, normalizedCampaignId, now)
        }
        if (accountId != DEMO_ACCOUNT_ID) {
            hooks.scheduleDrain(accountId, character.id, true)
        }
        return (localStore.getCharacter(character.id)?.toDomain() ?: character).let { it.copy(editingBase = it) }
    }

    private suspend fun validateCreatePermissions(
        session: UserSession,
        ownerId: String,
        normalizedCampaignId: String,
    ) {
        if (ownerId == session.uid) return
        check(normalizedCampaignId.isNotBlank()) { "A Mestre sÃ³ pode atribuir uma ficha dentro da campanha." }
        check(localStore.getCampaign(normalizedCampaignId)?.ownerId == session.uid || session.isAdmin) {
            "Somente a Mestre da campanha pode atribuir fichas."
        }
        check(localStore.getMember(normalizedCampaignId, ownerId)?.state == CampaignMemberState.ACTIVE.name) {
            "A ficha sÃ³ pode ser atribuÃ­da a um jogador ativo da campanha."
        }
    }

    private suspend fun persistCreatedSheetLocked(
        initialSnapshot: AccountSheetSnapshot,
        intents: List<SheetIntent>,
        normalizedCampaignId: String,
        now: Long,
    ) {
        localStore.upsertAccountSheet(initialSnapshot.toRecord())
        localStore.upsertIntents(intents.map(SheetIntent::toRecord))
        if (normalizedCampaignId.isNotBlank()) {
            val ownerId = initialSnapshot.confirmedCharacter.ownerId
            localStore.getMember(normalizedCampaignId, ownerId)?.let { membership ->
                localStore.upsertMember(
                    membership.copy(
                        role = CampaignRole.PLAYER.name,
                        characterIds = (membership.characterIds + initialSnapshot.sheetId).distinct(),
                        updatedAt = now,
                        dirty = true,
                    ),
                )
            }
        }
        state.reprojectSheetLocked(initialSnapshot.accountId, initialSnapshot.sheetId)
    }

    suspend fun save(session: UserSession, candidate: Character, scheduleDrain: Boolean) {
        val accountId = session.uid
        hooks.ensureAccountProjected(accountId)
        if (candidate.canonicalSchemaVersion != CURRENT_CHARACTER_SCHEMA_VERSION) {
            throw DomainError.LegacyWriteRejected()
        }
        val now = state.clock.nowMillis()
        val outcome = localStore.withTransaction {
            saveSheetTransactionLocked(session, candidate, now)
        }
        if (accountId != DEMO_ACCOUNT_ID) {
            outcome.mediaToUpload?.let { state.uploadAvatarIfChanged(candidate.id, it) }
            if (scheduleDrain && outcome.shouldSchedule) hooks.scheduleDrain(accountId, candidate.id, false)
        }
    }

    private suspend fun saveSheetTransactionLocked(
        session: UserSession,
        candidate: Character,
        now: Long,
    ): SaveOutcome {
        val accountId = session.uid
        val existingAccountSheet = localStore.getAccountSheet(accountId, candidate.id)
        val snapshot = resolveSaveSnapshotLocked(accountId, candidate.id, existingAccountSheet, now)
        val existingIntents = localStore.listIntentsForSheet(accountId, candidate.id).map(SheetIntentRecord::toDomain)
        val currentProjected = snapshot?.let { projectReplay(it, existingIntents).projectedCharacter }
            ?: candidate.copy(dirty = false)
        check(CharacterAccessPolicy.canEdit(session, currentProjected, state.isCampaignHistorian(session, currentProjected))) {
            "VocÃª nÃ£o pode editar esta ficha."
        }

        val base = candidate.editingBase ?: currentProjected
        val projected = applyCharacterEditKeys(currentProjected, candidate, characterEditKeys(base, candidate))
            .copy(
                campaignId = normalizeCampaignId(currentProjected.campaignId),
                updatedAt = now,
                lastEditedBy = accountId,
                dirty = false,
            )
        validateAscensionChangeLocked(session, currentProjected, projected)

        val workingState = computeWorkingRevisionsAndHeads(snapshot, existingIntents)
        val afterRecord = projected.toRecord()
        val afterDocs = SparkWireCodec.toSparkDocuments(afterRecord, updatedBy = accountId, updatedAt = now)
        upsertSaveAccountSheetLocked(
            SaveSnapshotUpsert(
                accountId = accountId,
                existingAccountSheet = existingAccountSheet,
                snapshot = snapshot,
                currentProjected = currentProjected,
                updatedLocalPhotoUri = resolveUpdatedLocalPhotoUri(projected, afterDocs),
                now = now,
            ),
        )
        val shouldSchedule = buildAndEnqueueSaveBatchesLocked(
            SaveBatchBuildInput(
                accountId = accountId,
                sheetId = candidate.id,
                before = snapshot?.let { currentProjected.toRecord() },
                afterRecord = afterRecord,
                existingIntents = existingIntents,
                workingState = workingState,
            ),
            now = now,
        )
        state.reprojectSheetLocked(accountId, candidate.id)
        return SaveOutcome(shouldSchedule = shouldSchedule, mediaToUpload = afterDocs.mediaAvatar)
    }

    private suspend fun buildAndEnqueueSaveBatchesLocked(
        input: SaveBatchBuildInput,
        now: Long,
    ): Boolean {
        val batches = SparkWireCodec.buildOperationBatches(
            before = input.before,
            after = input.afterRecord,
            operationIdPrefix = UUID.randomUUID().toString(),
            actorUid = input.accountId,
            existingRevisions = input.workingState.fieldRevisions,
            tombstonedItemIds = input.workingState.tombstonedItemIds,
            sheetRevision = input.workingState.sheetRevision,
            updatedAt = now,
            skipDefaultFieldsOnCreate = true,
        )
        if (batches.isEmpty()) return false
        val coalescedPlan = coalesceOrChainBatches(
            batches = batches,
            existingIntents = input.existingIntents,
            accountId = input.accountId,
            sheetId = input.sheetId,
            workingHeads = input.workingState.targetHeads,
            unsentEdits = state.unsentEdits,
            createOpId = input.workingState.pendingCreateOpId,
            now = now,
        )
        coalescedPlan.deletedIds.forEach { localStore.deleteIntent(input.accountId, it) }
        if (coalescedPlan.upserts.isNotEmpty()) {
            localStore.upsertIntents(coalescedPlan.upserts.map(SheetIntent::toRecord))
        }
        coalescedPlan.deletedIds.forEach { state.unsentEdits.remove(it) }
        coalescedPlan.upserts.forEach { state.unsentEdits.add(it.operationId) }
        return coalescedPlan.upserts.isNotEmpty()
    }

    private suspend fun resolveSaveSnapshotLocked(
        accountId: String,
        sheetId: String,
        existingAccountSheet: AccountSheetRecord?,
        now: Long,
    ): AccountSheetSnapshot? = existingAccountSheet?.toSnapshot()
        ?: localStore.getCharacter(sheetId)?.toDomain()?.let {
            AccountSheetSnapshot(
                accountId = accountId,
                sheetId = sheetId,
                sheetRevision = 0L,
                confirmedCharacter = it.copy(dirty = false),
                localPhotoUri = if (SparkWireCodec.isLocalOnlyPhotoUri(it.photoUri)) it.photoUri else "",
                updatedAt = now,
            )
        }

    private suspend fun validateAscensionChangeLocked(
        session: UserSession,
        currentProjected: Character,
        projected: Character,
    ) {
        val before = currentProjected.divineAscension.copy(passiveCapabilities = emptyList())
        val after = projected.divineAscension.copy(passiveCapabilities = emptyList())
        if (after == before) return
        val campaignId = normalizeCampaignId(currentProjected.campaignId)
        val campaign = campaignId.takeIf(String::isNotBlank)?.let { localStore.getCampaign(it) }
        val ownsCampaign = campaign?.state == CampaignState.ACTIVE.name && campaign.ownerId == session.uid
        val gmOrAdmin = CharacterAccessPolicy.canChangeAscension(session, ownsCampaign)
        val playerCompletingUnlockedPromotion = currentProjected.ownerId == session.uid &&
            DivineAscensionCreation.isAuthorizedPlayerPromotionCompletion(
                before = currentProjected.divineAscension,
                after = projected.divineAscension,
            )
        check(gmOrAdmin || playerCompletingUnlockedPromotion) {
            "Somente o Mestre da campanha ou Administrador pode alterar ou liberar a ascensão divina."
        }
    }

    private fun resolveUpdatedLocalPhotoUri(projected: Character, afterDocs: SparkSheetDocuments): String = when {
        projected.photoUri.isBlank() || SparkWireCodec.isPresetAvatar(projected.photoUri) -> ""
        else -> afterDocs.localPhotoUri
    }

    private suspend fun upsertSaveAccountSheetLocked(input: SaveSnapshotUpsert) {
        if (input.snapshot != null && input.snapshot.localPhotoUri != input.updatedLocalPhotoUri) {
            localStore.upsertAccountSheet(
                input.snapshot.copy(localPhotoUri = input.updatedLocalPhotoUri, updatedAt = input.now).toRecord(),
            )
        } else if (input.existingAccountSheet == null) {
            localStore.upsertAccountSheet(
                AccountSheetSnapshot(
                    accountId = input.accountId,
                    sheetId = input.currentProjected.id,
                    sheetRevision = 0L,
                    confirmedCharacter = input.currentProjected,
                    localPhotoUri = input.updatedLocalPhotoUri,
                    updatedAt = input.now,
                ).toRecord(),
            )
        }
    }

    suspend fun setPlayerLocked(session: UserSession, character: Character, locked: Boolean) {
        hooks.ensureAccountProjected(session.uid)
        check(CharacterAccessPolicy.canChangePlayerLock(session, character, state.isCampaignHistorian(session, character))) {
            "O bloqueio do jogador sÃ³ pode ser alterado pelo dono e nÃ£o substitui o bloqueio do historiador."
        }
        enqueueLockChange(session.uid, character, if (locked) CharacterLock.PLAYER else CharacterLock.NONE)
    }

    suspend fun setHistorianLocked(session: UserSession, character: Character, locked: Boolean) {
        hooks.ensureAccountProjected(session.uid)
        check(CharacterAccessPolicy.canChangeHistorianLock(session, state.isCampaignHistorian(session, character))) {
            "Somente o historiador pode alterar o bloqueio real."
        }
        enqueueLockChange(session.uid, character, if (locked) CharacterLock.HISTORIAN else CharacterLock.NONE)
    }

    private suspend fun enqueueLockChange(accountId: String, character: Character, lockType: CharacterLock) {
        if (character.canonicalSchemaVersion != CURRENT_CHARACTER_SCHEMA_VERSION) {
            throw DomainError.LegacyWriteRejected()
        }
        val now = state.clock.nowMillis()
        val locked = lockType != CharacterLock.NONE
        val desiredJson = plainGson.toJson(
            linkedMapOf(
                "lockType" to lockType.name,
                "isLocked" to locked,
                "lockedBy" to if (locked) accountId else "",
                "lockedAt" to if (locked) now else null,
            ),
        )
        val baseJson = plainGson.toJson(
            linkedMapOf(
                "lockType" to character.lockType.name,
                "isLocked" to character.isLocked,
                "lockedBy" to character.lockedBy,
            ),
        )
        enqueueSheetRootIntent(
            SheetRootIntentSpec(
                accountId = accountId,
                character = character,
                opType = OperationType.SET_LOCK,
                targetOp = TargetOp.LOCK,
                baseJson = baseJson,
                desiredJson = desiredJson,
            ),
            now,
        )
    }

    suspend fun transferOwnership(session: UserSession, character: Character, owner: UserProfile) {
        val accountId = session.uid
        hooks.ensureAccountProjected(accountId)
        check(CharacterAccessPolicy.canManageSharing(session, state.isCampaignResponsible(session, character))) {
            "Somente a responsÃ¡vel principal pode transferir uma ficha."
        }
        check(owner.uid.isNotBlank()) { "O novo owner Ã© invÃ¡lido." }
        if (character.canonicalSchemaVersion != CURRENT_CHARACTER_SCHEMA_VERSION) {
            throw DomainError.LegacyWriteRejected()
        }
        val now = state.clock.nowMillis()
        enqueueSheetRootIntent(
            SheetRootIntentSpec(
                accountId = accountId,
                character = character,
                opType = OperationType.TRANSFER_OWNERSHIP,
                targetOp = TargetOp.TRANSFER,
                baseJson = plainGson.toJson(mapOf("ownerId" to character.ownerId)),
                desiredJson = plainGson.toJson(mapOf("ownerId" to owner.uid)),
            ),
            now,
        )
    }

    private suspend fun enqueueSheetRootIntent(spec: SheetRootIntentSpec, now: Long) {
        localStore.withTransaction {
            val snapshot = state.ensureAccountSheetSnapshotLocked(spec.accountId, spec.character, now)
            val existing = localStore.listIntentsForSheet(spec.accountId, spec.character.id)
                .map(SheetIntentRecord::toDomain)
            val working = computeWorkingRevisionsAndHeads(snapshot, existing)
            val target = SparkTargetSpec(
                kind = TargetKind.SHEET,
                op = spec.targetOp,
                expectedRevision = working.sheetRevision,
                nextRevision = working.sheetRevision + 1L,
                baseValueJson = spec.baseJson,
                valueJson = spec.desiredJson,
            )
            localStore.upsertIntent(
                SheetIntent(
                    operationId = UUID.randomUUID().toString(),
                    accountId = spec.accountId,
                    sheetId = spec.character.id,
                    type = spec.opType,
                    targetKey = target.canonicalTargetKey(),
                    targets = listOf(target),
                    dependsOnOperationId = working.targetHeads["sheet"] ?: working.pendingCreateOpId,
                    baseRevision = working.sheetRevision,
                    baseValueJson = spec.baseJson,
                    desiredPayloadJson = spec.desiredJson,
                    status = SheetIntentStatus.PENDING,
                    createdAt = now,
                    updatedAt = now,
                ).toRecord(),
            )
            state.reprojectSheetLocked(spec.accountId, spec.character.id)
        }
        if (spec.accountId != DEMO_ACCOUNT_ID) hooks.scheduleDrain(spec.accountId, null, true)
    }

    suspend fun delete(session: UserSession, character: Character) {
        val accountId = session.uid
        hooks.ensureAccountProjected(accountId)
        check(CharacterAccessPolicy.canDelete(session, character, state.isCampaignHistorian(session, character))) {
            "Esta ficha nÃ£o pode ser removida."
        }
        // Optimistically hide the character in the local UI projection immediately (<5ms) before
        // acquiring drainMutex or probing Firestore in cancelUnpublishedSheet.
        if (state.activeAccountId == accountId && state.isAccountCurrent(accountId)) {
            localStore.upsertCharacter(character.copy(deleted = true, dirty = false).toRecord())
        }
        if (state.drainMutex.withLock { dependencyRebaser.cancelUnpublishedSheet(accountId, character.id) }) return
        if (!state.isAccountCurrent(accountId)) return
        val now = state.clock.nowMillis()
        localStore.withTransaction {
            val snapshot = state.ensureAccountSheetSnapshotLocked(accountId, character, now)
            purgeSupersededIntentsForDeleteLocked(accountId, character.id)
            val existing = localStore.listIntentsForSheet(accountId, character.id).map(SheetIntentRecord::toDomain)
            val working = computeWorkingRevisionsAndHeads(snapshot, existing)
            val target = SparkTargetSpec(
                kind = TargetKind.SHEET,
                op = TargetOp.TOMBSTONE,
                expectedRevision = working.sheetRevision,
                nextRevision = working.sheetRevision + 1L,
                baseValueJson = "{\"deleted\":false}",
                valueJson = "{\"deleted\":true}",
            )
            localStore.upsertIntent(
                SheetIntent(
                    operationId = UUID.randomUUID().toString(),
                    accountId = accountId,
                    sheetId = character.id,
                    type = OperationType.DELETE_SHEET,
                    targetKey = target.canonicalTargetKey(),
                    targets = listOf(target),
                    dependsOnOperationId = working.targetHeads["sheet"] ?: working.pendingCreateOpId,
                    baseRevision = working.sheetRevision,
                    baseValueJson = "{\"deleted\":false}",
                    desiredPayloadJson = "{\"deleted\":true}",
                    status = SheetIntentStatus.PENDING,
                    createdAt = now,
                    updatedAt = now,
                ).toRecord(),
            )
            state.reprojectSheetLocked(accountId, character.id)
        }
        if (accountId != DEMO_ACCOUNT_ID) hooks.scheduleDrain(accountId, null, true)
    }

    private suspend fun purgeSupersededIntentsForDeleteLocked(accountId: String, sheetId: String) {
        localStore.listIntentsForSheet(accountId, sheetId)
            .filter { it.status != SheetIntentStatus.CONFIRMED.name && it.type != OperationType.CREATE_SHEET.name }
            .forEach { record ->
                deleteIntentConflictsLocked(localStore, accountId, record.toDomain())
                localStore.deleteIntent(accountId, record.operationId)
            }
    }

    suspend fun recordConfirmedSheetLinkUpdate(
        accountId: String,
        sheetId: String,
        campaignId: String,
        newRevision: Long,
        updatedCharacter: Character? = null,
    ) {
        val now = state.clock.nowMillis()
        localStore.withTransaction {
            val existing = localStore.getAccountSheet(accountId, sheetId)?.toSnapshot()
            val baseChar = updatedCharacter ?: existing?.confirmedCharacter ?: localStore.getCharacter(sheetId)?.toDomain()
            if (baseChar != null) {
                val updatedSnap = (existing ?: AccountSheetSnapshot(accountId = accountId, sheetId = sheetId)).copy(
                    sheetRevision = newRevision,
                    confirmedCharacter = baseChar.copy(campaignId = normalizeCampaignId(campaignId), dirty = false),
                    updatedAt = now,
                )
                localStore.upsertAccountSheet(updatedSnap.toRecord())
                state.reprojectSheetLocked(accountId, sheetId)
            }
        }
    }

    suspend fun purgeSheetForNonOwner(accountId: String, sheetId: String) {
        localStore.withTransaction {
            localStore.deleteAccountSheet(accountId, sheetId)
            if (state.activeAccountId == accountId) {
                localStore.purgeCharacter(sheetId)
            }
        }
    }

    private data class SaveOutcome(
        val shouldSchedule: Boolean,
        val mediaToUpload: Map<String, Any?>?,
    )

    private class SaveSnapshotUpsert(
        val accountId: String,
        val existingAccountSheet: AccountSheetRecord?,
        val snapshot: AccountSheetSnapshot?,
        val currentProjected: Character,
        val updatedLocalPhotoUri: String,
        val now: Long,
    )

    private class SaveBatchBuildInput(
        val accountId: String,
        val sheetId: String,
        val before: CharacterRecord?,
        val afterRecord: CharacterRecord,
        val existingIntents: List<SheetIntent>,
        val workingState: WorkingRevisionState,
    )

    private class SheetRootIntentSpec(
        val accountId: String,
        val character: Character,
        val opType: OperationType,
        val targetOp: TargetOp,
        val baseJson: String,
        val desiredJson: String,
    )
}
