package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.SheetIntentRecord
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.CURRENT_CHARACTER_SCHEMA_VERSION
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.DomainError
import com.kinderman.sdo.domain.model.EffectOperation
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SessionCommand
import com.kinderman.sdo.domain.model.SessionOperationType
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.domain.model.allCanonicalAbilitiesSafely
import com.kinderman.sdo.domain.model.applySessionCommand
import com.kinderman.sdo.domain.model.validateAtomicSparkActionBudget
import java.util.UUID

internal class SparkSessionCommandCoordinator(
    private val state: SparkSyncEngineState,
    private val hooks: SparkEngineHooks,
    private val sessionIntentBuilder: SparkSessionIntentBuilder,
) {
    private val localStore get() = state.localStore
    private val plainGson get() = SparkSyncEngineState.plainGson

    /**
     * Validates Spark's single-transaction budget BEFORE any optimistic mutation on multi-effect
     * actions (`ITEM_CONSUME`, `ABILITY_USE`, `EFFECT_OPERATION`, etc.).
     */
    suspend fun applySessionCommand(
        session: UserSession,
        character: Character,
        command: SessionCommand,
    ): Boolean {
        val accountId = session.uid
        hooks.ensureAccountProjected(accountId)
        require(command.idempotencyKey.isNotBlank()) { "A aÃ§Ã£o precisa de uma chave de operaÃ§Ã£o." }
        if (localStore.getIntent(accountId, command.idempotencyKey) != null ||
            localStore.getOperationByIdempotencyKey(command.idempotencyKey) != null
        ) {
            return false
        }

        val now = state.clock.nowMillis()
        localStore.withTransaction {
            applySessionCommandTransactionLocked(session, character, command, now)
        }
        if (accountId != DEMO_ACCOUNT_ID) {
            hooks.scheduleDrain(accountId, null, true)
        }
        return true
    }

    private suspend fun applySessionCommandTransactionLocked(
        session: UserSession,
        character: Character,
        command: SessionCommand,
        now: Long,
    ) {
        val accountId = session.uid
        val snapshot = state.ensureAccountSheetSnapshotLocked(accountId, character, now)
        val existingIntents = localStore.listIntentsForSheet(accountId, character.id).map(SheetIntentRecord::toDomain)
        val currentProjected = projectReplay(snapshot, existingIntents).projectedCharacter
        validateSessionCommandRulesLocked(session, currentProjected, command)

        val mutation = currentProjected.applySessionCommand(command, accountId)
        val working = computeWorkingRevisionsAndHeads(snapshot, existingIntents)
        val builtIntent = sessionIntentBuilder.buildSessionIntent(
            SessionIntentBuildRequest(
                accountId = accountId,
                before = currentProjected,
                after = mutation.character,
                command = command,
                working = working,
                createdAt = now,
            ),
        )
        if (builtIntent != null) {
            validateSessionDeltaTargets(builtIntent.targets)
            validateAtomicSparkActionBudget(builtIntent.targets, command.label.ifBlank { command.type.name })
            localStore.upsertIntent(builtIntent.toRecord())
        }
        val opRecord = mutation.operation.copy(createdAt = now).toRecord().copy(
            dirty = mutation.operation.campaignId.isNotBlank(),
            lastSyncedAt = 0L,
        )
        localStore.upsertOperation(opRecord)
        state.reprojectSheetLocked(accountId, character.id)
    }

    private suspend fun validateSessionCommandRulesLocked(
        session: UserSession,
        currentProjected: Character,
        command: SessionCommand,
    ) {
        check(!currentProjected.deleted) { "Esta ficha foi excluÃ­da." }
        if (currentProjected.canonicalSchemaVersion != CURRENT_CHARACTER_SCHEMA_VERSION) {
            throw DomainError.LegacyWriteRejected()
        }
        val consume = command.effectOperation as? EffectOperation.ConsumeItemState
        if (consume != null) {
            val itemEffects = currentProjected.inventory.firstOrNull { it.id == consume.itemInstanceId.value }
                ?.mechanicalEffects.orEmpty()
            require(itemEffects.isEmpty()) { "Efeitos de consumo exigem um ajuste explÃ­cito da Mestre." }
        }
        if (command.type == SessionOperationType.ABILITY_USE && command.payCost) {
            val cost = currentProjected.allCanonicalAbilitiesSafely().firstOrNull { it.id == command.targetId }?.cost
            require(cost !is AbilityCost.AshCost) { "Este custo exige um ajuste explÃ­cito da Mestre." }
        }
        val activeGm = session.isAdmin || currentProjected.campaignId.takeIf(String::isNotBlank)?.let {
            localStore.getCampaign(it)?.ownerId == session.uid
        } == true
        require(activeGm || command.type in PLAYER_ALLOWED_SESSION_OPS || consume != null) {
            "Esta aÃ§Ã£o exige um ajuste explÃ­cito da Mestre."
        }
    }

    private fun validateSessionDeltaTargets(targets: List<SparkTargetSpec>) {
        targets
            .filter { it.kind == TargetKind.FIELD && it.op == TargetOp.DELTA && it.key != "money" }
            .forEach { target ->
                val beforeValue = jsonToPlainValue(target.baseValueJson)
                val deltaResult = computeFieldDelta(
                    target.key,
                    beforeValue,
                    target.delta ?: 0,
                    target.minValue,
                    target.maxValue,
                )
                require(deltaResult.isSuccess) { "Este recurso exige um ajuste explÃ­cito da Mestre." }
            }
    }

    suspend fun enqueueDeliveryAcceptance(
        session: UserSession,
        character: Character,
        deliveryId: String,
        appliedCharacter: Character,
    ) {
        val accountId = session.uid
        hooks.ensureAccountProjected(accountId)
        val now = state.clock.nowMillis()
        localStore.withTransaction {
            enqueueDeliveryTransactionLocked(accountId, character, deliveryId, appliedCharacter, now)
        }
        if (accountId != DEMO_ACCOUNT_ID) {
            hooks.scheduleDrain(accountId, character.id, true)
        }
    }

    private suspend fun enqueueDeliveryTransactionLocked(
        accountId: String,
        character: Character,
        deliveryId: String,
        appliedCharacter: Character,
        now: Long,
    ) {
        val snapshot = state.ensureAccountSheetSnapshotLocked(accountId, character, now)
        val existingIntents = localStore.listIntentsForSheet(accountId, character.id).map(SheetIntentRecord::toDomain)
        val working = computeWorkingRevisionsAndHeads(snapshot, existingIntents)
        val currentProjected = projectReplay(snapshot, existingIntents).projectedCharacter
        val after = appliedCharacter.copy(
            appliedDeliveryIds = (currentProjected.appliedDeliveryIds + deliveryId).distinct(),
            updatedAt = now,
            lastEditedBy = accountId,
            dirty = false,
        )
        val batches = SparkWireCodec.buildOperationBatches(
            before = currentProjected.toRecord(),
            after = after.toRecord(),
            operationIdPrefix = "delivery_${deliveryId}_${UUID.randomUUID().toString().take(8)}",
            actorUid = accountId,
            existingRevisions = working.fieldRevisions,
            sheetRevision = working.sheetRevision,
            updatedAt = now,
        )
        val allTargets = batches.flatMap { it.targets }
        require(allTargets.size <= MAX_DELIVERY_TARGETS) {
            "Entrega excede o limite atÃ´mico. Solicite um ajuste explÃ­cito Ã  Mestre."
        }
        validateAtomicSparkActionBudget(allTargets, "Entrega")
        val root = allTargets.singleOrNull { it.kind == TargetKind.SHEET }
            ?: error("Entrega exige a confirmaÃ§Ã£o da ficha na mesma transaÃ§Ã£o.")
        val targets = listOf(
            root.copy(op = TargetOp.DELIVERY, valueJson = plainGson.toJson(mapOf("deliveryId" to deliveryId))),
        ) + allTargets.filter { it.kind != TargetKind.SHEET }
        localStore.upsertIntent(
            SheetIntent(
                operationId = UUID.randomUUID().toString(),
                accountId = accountId,
                sheetId = character.id,
                type = OperationType.ACCEPT_DELIVERY,
                targetKey = "sheet",
                targets = targets,
                dependsOnOperationId = working.targetHeads["sheet"] ?: working.pendingCreateOpId,
                baseRevision = working.sheetRevision,
                baseValueJson = deliveryId,
                desiredPayloadJson = "",
                status = SheetIntentStatus.PENDING,
                createdAt = now,
                updatedAt = now,
            ).toRecord(),
        )
        state.reprojectSheetLocked(accountId, character.id)
    }

    companion object {
        private const val MAX_DELIVERY_TARGETS = 5
        private val PLAYER_ALLOWED_SESSION_OPS = setOf(
            SessionOperationType.MONEY,
            SessionOperationType.RESOURCE,
            SessionOperationType.DESTINY,
            SessionOperationType.HEAL,
            SessionOperationType.DAMAGE,
            SessionOperationType.NOTE,
            SessionOperationType.CONDITION_ADD,
            SessionOperationType.CONDITION_REMOVE,
            SessionOperationType.ABILITY_USE,
        )
    }
}
