package com.kinderman.sdo.domain.model

import java.security.MessageDigest
import java.text.Normalizer
import java.util.Base64
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

enum class SheetIntentStatus {
    DRAFT,
    PENDING,
    SENDING,
    CONFIRMED,
    CONFLICT,
    REJECTED,
    ACCESS_DENIED,
    PAUSED_DEPENDENCY,
}

enum class TargetKind {
    SHEET,
    FIELD,
    ITEM,
    ITEM_FIELD,
}

enum class TargetOp {
    CREATE,
    SET,
    DELTA,
    TOMBSTONE,
    RESTORE,
    LOCK,
    TRANSFER,
    LINK,
    UNLINK,
    DELIVERY,
}

enum class OperationType {
    CREATE_SHEET,
    PATCH_FIELDS,
    UPSERT_ITEM,
    DELETE_ITEM,
    RESTORE_ITEM,
    ADJUST_RESOURCE,
    ITEM_CONSUME,
    SESSION_ACTION,
    SET_LOCK,
    DELETE_SHEET,
    RESTORE_SHEET,
    TRANSFER_OWNERSHIP,
    LINK_CAMPAIGN,
    UNLINK_CAMPAIGN,
    ACCEPT_DELIVERY,
    MIGRATE_V2,
}

enum class ConflictResolutionStatus {
    OPEN,
    RESOLVED_REMOTE,
    RESOLVED_LOCAL,
    RESOLVED_CUSTOM,
    DISCARDED,
}

enum class IdempotencyMatchResult {
    MATCHED_COMMITTED,
    HASH_MISMATCH,
    OUTCOME_NOT_COMMITTED,
}

@Serializable
data class SparkTargetSpec(
    val kind: TargetKind,
    val itemId: String = "",
    val key: String = "",
    val op: TargetOp,
    val expectedRevision: Long = 0L,
    val nextRevision: Long = expectedRevision + 1L,
    val delta: Int? = null,
    val baseValueJson: String? = null,
    val valueJson: String? = null,
    val minValue: Int? = null,
    val maxValue: Int? = null,
) {
    fun canonicalTargetKey(): String = when (kind) {
        TargetKind.SHEET -> if (key.isBlank()) "sheet" else "sheet:$key"
        TargetKind.FIELD -> "field:$key"
        TargetKind.ITEM -> "item:$itemId"
        TargetKind.ITEM_FIELD -> "item:$itemId/field:$key"
    }
}

@Serializable
data class SheetIntent(
    val operationId: String,
    val accountId: String,
    val sheetId: String,
    val type: OperationType,
    val targetKey: String,
    val targets: List<SparkTargetSpec> = emptyList(),
    val dependsOnOperationId: String? = null,
    val baseRevision: Long = 0L,
    val baseValueJson: String = "",
    val desiredPayloadJson: String = "",
    val payloadHash: String = computeCanonicalPayloadHash(
        sheetId = sheetId,
        type = type,
        targetKey = targetKey,
        targets = targets,
        desiredPayloadJson = desiredPayloadJson,
    ),
    val status: SheetIntentStatus = SheetIntentStatus.PENDING,
    val error: String = "",
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
) {
    fun effectiveTargets(): List<SparkTargetSpec> {
        if (targets.isNotEmpty()) return targets
        return listOf(parseFallbackTarget(targetKey, type, baseRevision, desiredPayloadJson))
    }
}

@Serializable
data class OperationReceipt(
    val id: String,
    val actorUid: String,
    val type: OperationType,
    val outcome: String = "COMMITTED",
    val schemaVersion: Int = 2,
    val createdAt: Long = 0L,
    val targets: List<SparkTargetSpec> = emptyList(),
    val payloadHash: String = "",
    val campaignId: String? = null,
    val lockType: String? = null,
) {
    fun verifyAgainst(intent: SheetIntent): IdempotencyMatchResult {
        if (outcome != "COMMITTED") return IdempotencyMatchResult.OUTCOME_NOT_COMMITTED
        val expectedHash = payloadHash.ifBlank {
            computeCanonicalPayloadHash(
                sheetId = intent.sheetId,
                type = type,
                targetKey = intent.targetKey,
                targets = targets,
                desiredPayloadJson = intent.desiredPayloadJson,
            )
        }
        return if (type == intent.type && expectedHash == intent.payloadHash) {
            IdempotencyMatchResult.MATCHED_COMMITTED
        } else {
            IdempotencyMatchResult.HASH_MISMATCH
        }
    }
}

@Serializable
data class SheetConflictItem(
    val id: String,
    val accountId: String,
    val sheetId: String,
    val operationId: String,
    val targetKey: String,
    val label: String,
    val baseRevision: Long,
    val remoteRevision: Long,
    val baseSummary: String,
    val localSummary: String,
    val remoteSummary: String,
    val basePayloadJson: String,
    val localPayloadJson: String,
    val remotePayloadJson: String,
    val resolutionStatus: ConflictResolutionStatus = ConflictResolutionStatus.OPEN,
    val createdAt: Long = 0L,
)

data class AccountSheetSnapshot(
    val accountId: String,
    val sheetId: String,
    val sheetRevision: Long = 0L,
    val fieldRevisions: Map<String, Long> = emptyMap(),
    val confirmedCharacter: Character = Character(id = sheetId, dirty = false),
    val tombstonedItemIds: Set<String> = emptySet(),
    val sheetDeleted: Boolean = false,
    val localPhotoUri: String = "",
    val updatedAt: Long = 0L,
) {
    fun revisionFor(target: SparkTargetSpec): Long = when (target.kind) {
        TargetKind.SHEET -> sheetRevision
        TargetKind.FIELD -> fieldRevisions[target.canonicalTargetKey()]
            ?: fieldRevisions[target.key]
            ?: 0L
        TargetKind.ITEM -> fieldRevisions[target.canonicalTargetKey()]
            ?: fieldRevisions[target.itemId]
            ?: 0L
        TargetKind.ITEM_FIELD -> fieldRevisions[target.canonicalTargetKey()] ?: 0L
    }
}

data class OptimisticReplayResult(
    val projectedCharacter: Character,
    val intents: List<SheetIntent>,
    val conflicts: List<SheetConflictItem>,
)

const val MAX_SPARK_TARGETS_PER_OPERATION = 7
const val MAX_SPARK_ITEM_FIELD_TARGETS_PER_OPERATION = 5

fun isWithinSparkTransactionBudget(targets: List<SparkTargetSpec>): Boolean {
    if (targets.isEmpty() || targets.size > MAX_SPARK_TARGETS_PER_OPERATION) return false
    val hasItemField = targets.any { it.kind == TargetKind.ITEM_FIELD }
    return !hasItemField || targets.size <= MAX_SPARK_ITEM_FIELD_TARGETS_PER_OPERATION
}

/**
 * Rejects indivisible multi-effect actions exceeding Spark's Rules access budget before any
 * optimistic mutation rather than splitting them into partial commits.
 */
fun validateAtomicSparkActionBudget(targets: List<SparkTargetSpec>, actionLabel: String = "Ação") {
    if (!isWithinSparkTransactionBudget(targets)) {
        throw DomainError.ValidationError(
            "$actionLabel excede o orçamento atômico do Spark (${targets.size} alvos; " +
                "máximo $MAX_SPARK_TARGETS_PER_OPERATION campos ou $MAX_SPARK_ITEM_FIELD_TARGETS_PER_OPERATION subcampos de item). " +
                "Solicite ajuste direto do Mestre.",
        )
    }
}

private val sparkJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Computes a deterministic SHA-256 hex digest over canonicalized operation targets and payload.
 * Wall-clock timestamps and mutable client status fields are excluded so retries match exactly
 * while reusing an operationId for different content produces a distinct digest.
 */
fun computeCanonicalPayloadHash(
    sheetId: String,
    type: OperationType,
    targetKey: String,
    targets: List<SparkTargetSpec>,
    desiredPayloadJson: String = "",
): String {
    val canonicalTargets = targets
        .sortedWith(compareBy({ it.kind.name }, { it.itemId }, { it.key }, { it.op.name }))
        .map { target ->
            JsonObject(
                linkedMapOf(
                    "baseValue" to canonicalizeJsonOrString(target.baseValueJson.orEmpty()),
                    "delta" to (target.delta?.let(::JsonPrimitive) ?: JsonNull),
                    "itemId" to JsonPrimitive(target.itemId),
                    "key" to JsonPrimitive(target.key),
                    "kind" to JsonPrimitive(target.kind.name),
                    "op" to JsonPrimitive(target.op.name),
                    "value" to canonicalizeJsonOrString(target.valueJson.orEmpty()),
                ),
            )
        }
    val envelope = JsonObject(
        linkedMapOf(
            "desiredPayload" to canonicalizeJsonOrString(desiredPayloadJson),
            "sheetId" to JsonPrimitive(sheetId),
            "targetKey" to JsonPrimitive(targetKey),
            "targets" to JsonArray(canonicalTargets),
            "type" to JsonPrimitive(type.name),
        ),
    )
    val bytes = canonicalJsonString(envelope).toByteArray(Charsets.UTF_8)
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { byte -> "%02x".format(byte) }
}

private fun canonicalizeJsonOrString(raw: String): JsonElement {
    if (raw.isBlank()) return JsonPrimitive("")
    val parsed = runCatching { sparkJson.parseToJsonElement(raw) }.getOrNull() ?: return JsonPrimitive(raw)
    return sortJsonElement(parsed)
}

private fun sortJsonElement(element: JsonElement): JsonElement = when (element) {
    is JsonObject -> JsonObject(
        element.entries.sortedBy { it.key }.associate { (k, v) -> k to sortJsonElement(v) },
    )
    is JsonArray -> JsonArray(element.map(::sortJsonElement))
    else -> element
}

private fun canonicalJsonString(element: JsonElement): String =
    sparkJson.encodeToString(JsonElement.serializer(), sortJsonElement(element))

fun List<SheetIntent>.toSyncStatus(
    isSyncing: Boolean = false,
    lastError: String? = null,
): SheetSyncStatus = SheetSyncStatus(
    pendingCount = count { it.status == SheetIntentStatus.PENDING },
    rejectedCount = count { it.status == SheetIntentStatus.REJECTED },
    isSyncing = isSyncing,
    lastError = lastError ?: firstOrNull {
        it.status in setOf(SheetIntentStatus.REJECTED, SheetIntentStatus.ACCESS_DENIED, SheetIntentStatus.CONFLICT) &&
            it.error.isNotBlank()
    }?.error,
    draftCount = count { it.status == SheetIntentStatus.DRAFT },
    sendingCount = count { it.status == SheetIntentStatus.SENDING },
    confirmedCount = count { it.status == SheetIntentStatus.CONFIRMED },
    conflictCount = count { it.status == SheetIntentStatus.CONFLICT },
    accessDeniedCount = count { it.status == SheetIntentStatus.ACCESS_DENIED },
    pausedCount = count { it.status == SheetIntentStatus.PAUSED_DEPENDENCY },
)

/**
 * Replays pending intents on top of the latest confirmed remote snapshot.
 * - Independent fields, items, and skills merge cleanly without clock-based arbitration.
 * - Absolute edits require expectedRevision == currentTargetRevision; mismatches yield conflicts.
 * - Remote tombstones prevent stale edits or silent resurrection.
 * - Resource/quantity DELTAs run against current remote balance and reject if out of bounds.
 * - Intents whose dependsOnOperationId is blocked transition to PAUSED_DEPENDENCY while
 *   independent intents continue normally.
 */
private class ReplayState(confirmed: AccountSheetSnapshot, intentCount: Int) {
    var character: Character = confirmed.confirmedCharacter.copy(id = confirmed.sheetId, dirty = false)
    val revisions: MutableMap<String, Long> = confirmed.fieldRevisions.toMutableMap()
    var sheetRevision: Long = confirmed.sheetRevision
    val tombstones: MutableSet<String> = confirmed.tombstonedItemIds.toMutableSet()
    var sheetDeleted: Boolean = confirmed.sheetDeleted
    val blockedOpIds: MutableSet<String> = mutableSetOf()
    val updatedIntents: MutableList<SheetIntent> = ArrayList(intentCount)
    val conflicts: MutableList<SheetConflictItem> = mutableListOf()

    fun copyForStep(): StepState = StepState(this)

    fun commitStep(step: StepState) {
        character = step.character
        revisions.clear()
        revisions.putAll(step.revisions)
        sheetRevision = step.sheetRevision
        tombstones.clear()
        tombstones.addAll(step.tombstones)
        sheetDeleted = step.sheetDeleted
    }
}

private class StepState(state: ReplayState) {
    var character: Character = state.character
    val revisions: MutableMap<String, Long> = state.revisions.toMutableMap()
    var sheetRevision: Long = state.sheetRevision
    val tombstones: MutableSet<String> = state.tombstones.toMutableSet()
    var sheetDeleted: Boolean = state.sheetDeleted
    var failureStatus: SheetIntentStatus? = null
    var failureMessage: String = ""
    val conflicts: MutableList<SheetConflictItem> = mutableListOf()
    var halted: Boolean = false

    fun recordConflict(message: String, conflict: SheetConflictItem) {
        failureStatus = SheetIntentStatus.CONFLICT
        if (failureMessage.isBlank()) failureMessage = message
        conflicts += conflict
    }

    fun recordRejection(message: String) {
        failureStatus = SheetIntentStatus.REJECTED
        failureMessage = message
        halted = true
    }

    fun currentRevision(target: SparkTargetSpec, confirmed: AccountSheetSnapshot): Long =
        if (target.kind == TargetKind.SHEET) {
            sheetRevision
        } else {
            revisions[target.canonicalTargetKey()] ?: confirmed.revisionFor(target)
        }
}

fun applyPendingIntentsOnConfirmed(
    confirmed: AccountSheetSnapshot,
    intents: List<SheetIntent>,
    receiptsByOperationId: Map<String, OperationReceipt> = emptyMap(),
): OptimisticReplayResult {
    val state = ReplayState(confirmed, intents.size)
    intents.forEach { intent ->
        replaySingleIntent(confirmed, state, intent, receiptsByOperationId[intent.operationId])
    }
    return OptimisticReplayResult(
        projectedCharacter = state.character,
        intents = state.updatedIntents,
        conflicts = state.conflicts,
    )
}

private fun replaySingleIntent(
    confirmed: AccountSheetSnapshot,
    state: ReplayState,
    intent: SheetIntent,
    receipt: OperationReceipt?,
) {
    if (receipt != null && resolveIntentReceipt(state, intent, receipt)) return
    if (resolveShortCircuitStatus(state, intent)) return
    val depId = intent.dependsOnOperationId
    if (!depId.isNullOrBlank() && depId in state.blockedOpIds) {
        state.blockedOpIds += intent.operationId
        state.updatedIntents += intent.copy(status = SheetIntentStatus.PAUSED_DEPENDENCY)
        return
    }
    val activeStatus = if (intent.status == SheetIntentStatus.PAUSED_DEPENDENCY) {
        SheetIntentStatus.PENDING
    } else {
        intent.status
    }
    val step = state.copyForStep()
    intent.effectiveTargets().forEach { target ->
        if (!step.halted) applyReplayTarget(confirmed, intent, target, step)
    }
    finalizeReplayStep(state, intent, activeStatus, step)
}

private fun resolveIntentReceipt(
    state: ReplayState,
    intent: SheetIntent,
    receipt: OperationReceipt,
): Boolean = when (receipt.verifyAgainst(intent)) {
    IdempotencyMatchResult.MATCHED_COMMITTED -> {
        state.updatedIntents += intent.copy(status = SheetIntentStatus.CONFIRMED, error = "")
        true
    }
    IdempotencyMatchResult.HASH_MISMATCH -> {
        state.blockedOpIds += intent.operationId
        state.updatedIntents += intent.copy(
            status = SheetIntentStatus.REJECTED,
            error = "Idempotency mismatch: operationId reused with different payload.",
        )
        true
    }
    IdempotencyMatchResult.OUTCOME_NOT_COMMITTED -> false
}

private fun resolveShortCircuitStatus(state: ReplayState, intent: SheetIntent): Boolean = when (intent.status) {
    SheetIntentStatus.CONFIRMED,
    SheetIntentStatus.DRAFT -> {
        state.updatedIntents += intent
        true
    }
    SheetIntentStatus.CONFLICT,
    SheetIntentStatus.REJECTED,
    SheetIntentStatus.ACCESS_DENIED -> {
        state.blockedOpIds += intent.operationId
        state.updatedIntents += intent
        true
    }
    SheetIntentStatus.PENDING,
    SheetIntentStatus.SENDING,
    SheetIntentStatus.PAUSED_DEPENDENCY -> false
}

private fun finalizeReplayStep(
    state: ReplayState,
    intent: SheetIntent,
    activeStatus: SheetIntentStatus,
    step: StepState,
) {
    val failure = step.failureStatus
    if (failure != null) {
        state.blockedOpIds += intent.operationId
        state.conflicts += step.conflicts
        state.updatedIntents += intent.copy(status = failure, error = step.failureMessage)
    } else {
        state.commitStep(step)
        state.updatedIntents += intent.copy(status = activeStatus, error = "")
    }
}

private fun applyReplayTarget(
    confirmed: AccountSheetSnapshot,
    intent: SheetIntent,
    target: SparkTargetSpec,
    step: StepState,
) {
    val currentRev = step.currentRevision(target, confirmed)
    if (step.sheetDeleted && target.op != TargetOp.RESTORE) {
        handleDeletedSheetTarget(intent, target, currentRev, step)
        return
    }
    if (isTombstonedItemTarget(target, step.tombstones)) {
        handleTombstonedItemTarget(intent, target, currentRev, step)
        return
    }
    when (target.op) {
        TargetOp.DELTA -> applyReplayDeltaTarget(target, currentRev, step)
        TargetOp.TOMBSTONE -> applyReplayTombstoneTarget(intent, target, currentRev, step)
        TargetOp.RESTORE -> applyReplayRestoreTarget(intent, target, currentRev, step)
        TargetOp.CREATE,
        TargetOp.SET,
        TargetOp.LOCK,
        TargetOp.TRANSFER,
        TargetOp.LINK,
        TargetOp.UNLINK,
        TargetOp.DELIVERY -> applyReplayMutationTarget(intent, target, currentRev, step)
    }
}

private fun isTombstonedItemTarget(target: SparkTargetSpec, tombstones: Set<String>): Boolean {
    val isItemTarget = target.kind == TargetKind.ITEM || target.kind == TargetKind.ITEM_FIELD
    return isItemTarget && target.itemId in tombstones && target.op != TargetOp.RESTORE
}

private fun handleDeletedSheetTarget(
    intent: SheetIntent,
    target: SparkTargetSpec,
    currentRev: Long,
    step: StepState,
) {
    if (target.op == TargetOp.TOMBSTONE) {
        step.character = step.character.copy(deleted = true)
        return
    }
    step.recordConflict(
        message = "A ficha foi excluída remotamente.",
        conflict = buildConflictItem(
            intent = intent,
            target = target,
            baseRev = target.expectedRevision,
            remoteRev = currentRev,
            remoteSummary = "Ficha excluída",
            remoteJson = "{\"deleted\":true}",
            localJson = target.valueJson ?: intent.desiredPayloadJson,
        ),
    )
}

private fun handleTombstonedItemTarget(
    intent: SheetIntent,
    target: SparkTargetSpec,
    currentRev: Long,
    step: StepState,
) {
    if (target.kind == TargetKind.ITEM && target.op == TargetOp.TOMBSTONE) {
        step.character = removeItemByWireId(step.character, target.itemId)
        return
    }
    step.recordConflict(
        message = "Item ${target.itemId} foi excluído remotamente.",
        conflict = buildConflictItem(
            intent = intent,
            target = target,
            baseRev = target.expectedRevision,
            remoteRev = currentRev,
            remoteSummary = "Excluído",
            remoteJson = "{\"deleted\":true}",
            localJson = target.valueJson ?: intent.desiredPayloadJson,
        ),
    )
}

private fun applyReplayDeltaTarget(
    target: SparkTargetSpec,
    currentRev: Long,
    step: StepState,
) {
    val deltaResult = applyDeltaTarget(step.character, target)
    if (deltaResult.isFailure) {
        step.recordRejection(
            deltaResult.exceptionOrNull()?.message ?: "Saldo insuficiente para aplicar alteração.",
        )
        return
    }
    step.character = deltaResult.getOrThrow()
    step.revisions[target.canonicalTargetKey()] = currentRev + 1L
}

private fun applyReplayTombstoneTarget(
    intent: SheetIntent,
    target: SparkTargetSpec,
    currentRev: Long,
    step: StepState,
) {
    val targetKey = target.canonicalTargetKey()
    if (target.kind != TargetKind.SHEET && currentRev != target.expectedRevision) {
        step.recordConflict(
            message = "Revisão divergente ao excluir $targetKey.",
            conflict = buildConflictItem(
                intent = intent,
                target = target,
                baseRev = target.expectedRevision,
                remoteRev = currentRev,
                remoteSummary = summarizeTarget(step.character, target),
                remoteJson = readTargetJson(step.character, target),
                localJson = "{\"deleted\":true}",
            ),
        )
        return
    }
    if (target.kind == TargetKind.SHEET) {
        step.sheetDeleted = true
        step.sheetRevision = maxOf(step.sheetRevision + 1L, target.nextRevision)
        step.character = step.character.copy(deleted = true)
    } else if (target.kind == TargetKind.ITEM) {
        step.tombstones += target.itemId
        step.revisions[targetKey] = target.nextRevision
        step.character = removeItemByWireId(step.character, target.itemId)
    }
}

private fun applyReplayRestoreTarget(
    intent: SheetIntent,
    target: SparkTargetSpec,
    currentRev: Long,
    step: StepState,
) {
    val targetKey = target.canonicalTargetKey()
    if (currentRev != target.expectedRevision) {
        step.recordConflict(
            message = "Revisão divergente ao restaurar $targetKey.",
            conflict = buildConflictItem(
                intent = intent,
                target = target,
                baseRev = target.expectedRevision,
                remoteRev = currentRev,
                remoteSummary = "Excluído",
                remoteJson = "{\"deleted\":true}",
                localJson = target.valueJson ?: intent.desiredPayloadJson,
            ),
        )
        return
    }
    if (target.kind == TargetKind.SHEET) {
        step.sheetDeleted = false
        step.sheetRevision = target.nextRevision
        step.character = step.character.copy(deleted = false)
    } else if (target.kind == TargetKind.ITEM) {
        step.tombstones -= target.itemId
        step.revisions[targetKey] = target.nextRevision
        step.character = applyTargetToCharacter(step.character, target, intent.desiredPayloadJson)
    }
}

private fun applyReplayMutationTarget(
    intent: SheetIntent,
    target: SparkTargetSpec,
    currentRev: Long,
    step: StepState,
) {
    if (currentRev != target.expectedRevision) {
        handleMutationRevisionMismatch(intent, target, currentRev, step)
        return
    }
    step.character = applyTargetToCharacter(step.character, target, intent.desiredPayloadJson)
    if (target.kind == TargetKind.SHEET) {
        step.sheetRevision = target.nextRevision
    } else {
        step.revisions[target.canonicalTargetKey()] = target.nextRevision
    }
}

private fun handleMutationRevisionMismatch(
    intent: SheetIntent,
    target: SparkTargetSpec,
    currentRev: Long,
    step: StepState,
) {
    val targetKey = target.canonicalTargetKey()
    if (isIdempotentItemCreate(target, currentRev, step.tombstones)) {
        step.revisions[targetKey] = currentRev
        return
    }
    val localJson = target.valueJson ?: intent.desiredPayloadJson
    val remoteJson = readTargetJson(step.character, target)
    val alreadyConverged = target.kind != TargetKind.SHEET &&
        canonicalizeJsonOrString(remoteJson) == canonicalizeJsonOrString(localJson)
    if (alreadyConverged) {
        // Identical value already committed remotely: converge without conflict.
        step.revisions[targetKey] = currentRev
        return
    }
    step.recordConflict(
        message = "Conflito de revisão em $targetKey (esperada ${target.expectedRevision}, remota $currentRev).",
        conflict = buildConflictItem(
            intent = intent,
            target = target,
            baseRev = target.expectedRevision,
            remoteRev = currentRev,
            remoteSummary = summarizeTarget(step.character, target),
            remoteJson = remoteJson,
            localJson = localJson,
        ),
    )
}

private fun isIdempotentItemCreate(
    target: SparkTargetSpec,
    currentRev: Long,
    tombstones: Set<String>,
): Boolean {
    val isFreshCreate = target.kind == TargetKind.ITEM && target.op == TargetOp.CREATE
    val alreadyExists = target.expectedRevision == 0L && currentRev > 0L
    return isFreshCreate && alreadyExists && target.itemId !in tombstones
}

/**
 * Builds a new resolution intent anchored on [SheetConflictItem.remoteRevision], or returns null
 * when [useRemote] is true (accepting the remote value requires no new write).
 */
fun buildConflictResolutionIntent(
    conflict: SheetConflictItem,
    newOperationId: String,
    useRemote: Boolean,
    customValueJson: String? = null,
    createdAt: Long = 0L,
    originalIntent: SheetIntent? = null,
): SheetIntent? {
    if (useRemote) return null
    val chosenPayload = customValueJson ?: conflict.localPayloadJson
    val originalTarget = originalIntent?.effectiveTargets()
        ?.firstOrNull { it.canonicalTargetKey() == conflict.targetKey }
    val target = parseTargetFromConflict(conflict, chosenPayload, originalTarget)
    val type = when (target.kind) {
        TargetKind.SHEET -> originalIntent?.type ?: inferRootOperationType(target.op)
        TargetKind.FIELD -> OperationType.PATCH_FIELDS
        TargetKind.ITEM -> when (target.op) {
            TargetOp.TOMBSTONE -> OperationType.DELETE_ITEM
            TargetOp.RESTORE -> OperationType.RESTORE_ITEM
            else -> OperationType.UPSERT_ITEM
        }
        TargetKind.ITEM_FIELD -> OperationType.PATCH_FIELDS
    }
    return SheetIntent(
        operationId = newOperationId,
        accountId = conflict.accountId,
        sheetId = conflict.sheetId,
        type = type,
        targetKey = conflict.targetKey,
        targets = listOf(target),
        dependsOnOperationId = null,
        baseRevision = conflict.remoteRevision,
        baseValueJson = conflict.remotePayloadJson,
        desiredPayloadJson = chosenPayload,
        status = SheetIntentStatus.PENDING,
        error = "",
        createdAt = createdAt,
        updatedAt = createdAt,
    )
}

private fun parseTargetFromConflict(
    conflict: SheetConflictItem,
    chosenPayload: String,
    originalTarget: SparkTargetSpec? = null,
): SparkTargetSpec {
    val parsed = parseFallbackTarget(
        targetKey = conflict.targetKey,
        type = OperationType.PATCH_FIELDS,
        baseRevision = conflict.remoteRevision,
        desiredPayloadJson = chosenPayload,
    )
    val resolvedOp = when {
        originalTarget != null && originalTarget.op != TargetOp.CREATE && originalTarget.op != TargetOp.DELTA ->
            originalTarget.op
        parsed.kind == TargetKind.SHEET -> inferSheetTargetOp(chosenPayload)
        parsed.kind == TargetKind.ITEM && chosenPayload.contains("\"deleted\":true") -> TargetOp.TOMBSTONE
        else -> TargetOp.SET
    }
    return parsed.copy(
        op = resolvedOp,
        expectedRevision = conflict.remoteRevision,
        nextRevision = conflict.remoteRevision + 1L,
        baseValueJson = conflict.remotePayloadJson,
        valueJson = chosenPayload,
    )
}

private fun inferSheetTargetOp(payload: String): TargetOp = when {
    payload.contains("\"deliveryId\"") -> TargetOp.DELIVERY
    payload.contains("\"ownerId\"") -> TargetOp.TRANSFER
    payload.contains("\"campaignId\"") -> {
        if (payload.contains("\"campaignId\":\"\"")) TargetOp.UNLINK else TargetOp.LINK
    }
    payload.contains("\"deleted\":true") -> TargetOp.TOMBSTONE
    payload.contains("\"deleted\":false") -> TargetOp.RESTORE
    else -> TargetOp.LOCK
}

private fun inferRootOperationType(op: TargetOp): OperationType = when (op) {
    TargetOp.TRANSFER -> OperationType.TRANSFER_OWNERSHIP
    TargetOp.LINK -> OperationType.LINK_CAMPAIGN
    TargetOp.UNLINK -> OperationType.UNLINK_CAMPAIGN
    TargetOp.DELIVERY -> OperationType.ACCEPT_DELIVERY
    TargetOp.TOMBSTONE -> OperationType.DELETE_SHEET
    TargetOp.RESTORE -> OperationType.RESTORE_SHEET
    else -> OperationType.SET_LOCK
}

private fun inferFallbackTargetOp(type: OperationType): TargetOp = when (type) {
    OperationType.DELETE_ITEM, OperationType.DELETE_SHEET -> TargetOp.TOMBSTONE
    OperationType.RESTORE_ITEM, OperationType.RESTORE_SHEET -> TargetOp.RESTORE
    OperationType.ADJUST_RESOURCE, OperationType.ITEM_CONSUME -> TargetOp.DELTA
    OperationType.SET_LOCK -> TargetOp.LOCK
    OperationType.TRANSFER_OWNERSHIP -> TargetOp.TRANSFER
    OperationType.LINK_CAMPAIGN -> TargetOp.LINK
    OperationType.UNLINK_CAMPAIGN -> TargetOp.UNLINK
    OperationType.ACCEPT_DELIVERY -> TargetOp.DELIVERY
    OperationType.CREATE_SHEET -> TargetOp.CREATE
    else -> TargetOp.SET
}

private fun parseFallbackTarget(
    targetKey: String,
    type: OperationType,
    baseRevision: Long,
    desiredPayloadJson: String,
): SparkTargetSpec {
    val op = inferFallbackTargetOp(type)
    return when {
        targetKey.startsWith("item:") && "/field:" in targetKey -> SparkTargetSpec(
            kind = TargetKind.ITEM_FIELD,
            itemId = targetKey.substringAfter("item:").substringBefore("/field:"),
            key = targetKey.substringAfter("/field:"),
            op = op,
            expectedRevision = baseRevision,
            nextRevision = baseRevision + 1L,
            valueJson = desiredPayloadJson,
        )
        targetKey.startsWith("item:") -> SparkTargetSpec(
            kind = TargetKind.ITEM,
            itemId = targetKey.removePrefix("item:"),
            op = op,
            expectedRevision = baseRevision,
            nextRevision = baseRevision + 1L,
            valueJson = desiredPayloadJson,
        )
        targetKey.startsWith("field:") -> SparkTargetSpec(
            kind = TargetKind.FIELD,
            key = targetKey.removePrefix("field:"),
            op = op,
            expectedRevision = baseRevision,
            nextRevision = baseRevision + 1L,
            valueJson = desiredPayloadJson,
        )
        else -> SparkTargetSpec(
            kind = TargetKind.SHEET,
            key = targetKey.removePrefix("sheet:").takeUnless { it == "sheet" }.orEmpty(),
            op = op,
            expectedRevision = baseRevision,
            nextRevision = baseRevision + 1L,
            valueJson = desiredPayloadJson,
        )
    }
}

private fun buildConflictItem(
    intent: SheetIntent,
    target: SparkTargetSpec,
    baseRev: Long,
    remoteRev: Long,
    remoteSummary: String,
    remoteJson: String,
    localJson: String,
): SheetConflictItem {
    val targetKey = target.canonicalTargetKey()
    return SheetConflictItem(
        id = "${intent.operationId}::$targetKey",
        accountId = intent.accountId,
        sheetId = intent.sheetId,
        operationId = intent.operationId,
        targetKey = targetKey,
        label = target.key.ifBlank { target.itemId.ifBlank { "Ficha" } },
        baseRevision = baseRev,
        remoteRevision = remoteRev,
        baseSummary = intent.baseValueJson,
        localSummary = localJson,
        remoteSummary = remoteSummary,
        basePayloadJson = intent.baseValueJson,
        localPayloadJson = localJson,
        remotePayloadJson = remoteJson,
        resolutionStatus = ConflictResolutionStatus.OPEN,
        createdAt = intent.createdAt,
    )
}

private val RESOURCE_KEYS = setOf("life", "sanity", "arcane", "energy", "destiny", "exhaustion", "corruption")

private fun applyDeltaTarget(character: Character, target: SparkTargetSpec): Result<Character> {
    val delta = target.delta ?: 0
    return when (target.kind) {
        TargetKind.FIELD -> when {
            target.key == "money" -> applyMoneyDelta(character, target, delta)
            target.key in RESOURCE_KEYS -> applyResourceDelta(character, target, delta)
            else -> Result.success(character)
        }
        TargetKind.ITEM_FIELD -> applyInventoryQuantityDelta(character, target, delta)
        else -> Result.success(character)
    }
}

private fun isOutOfDeltaBounds(nextValue: Int, minValue: Int, maxValue: Int?): Boolean =
    nextValue < minValue || (maxValue != null && nextValue > maxValue)

private fun applyMoneyDelta(character: Character, target: SparkTargetSpec, delta: Int): Result<Character> {
    val nextVal = character.money + delta
    if (isOutOfDeltaBounds(nextVal, target.minValue ?: 0, target.maxValue)) {
        return Result.failure(DomainError.InsufficientResource("Dinheiro insuficiente (atual=${character.money}, delta=$delta)."))
    }
    return Result.success(character.copy(money = nextVal))
}

private fun applyResourceDelta(character: Character, target: SparkTargetSpec, delta: Int): Result<Character> {
    val currentRes = character.resourceByKey(target.key)
    val maxBound = target.maxValue ?: if (target.key == "corruption") 100 else null
    val nextCurrent = currentRes.current + delta
    if (isOutOfDeltaBounds(nextCurrent, target.minValue ?: 0, maxBound)) {
        return Result.failure(
            DomainError.InsufficientResource("Recurso ${target.key} insuficiente (atual=${currentRes.current}, delta=$delta)."),
        )
    }
    return Result.success(character.withResourceByKey(target.key, currentRes.copy(current = nextCurrent)))
}

private fun applyInventoryQuantityDelta(character: Character, target: SparkTargetSpec, delta: Int): Result<Character> {
    val isQuantityKey = target.key == "quantity" || target.key == "stack"
    if (!isQuantityKey || !target.itemId.startsWith("inv_")) return Result.success(character)
    val rawId = decodeWireElementId("inv", target.itemId)
    val item = character.inventory.firstOrNull { it.id == rawId }
        ?: return Result.failure(DomainError.InvalidReference("Item $rawId não encontrado."))
    val nextQty = item.quantity + delta
    if (isOutOfDeltaBounds(nextQty, target.minValue ?: 0, target.maxValue)) {
        return Result.failure(
            DomainError.InsufficientResource("Quantidade insuficiente para ${item.name} (atual=${item.quantity}, delta=$delta)."),
        )
    }
    return Result.success(
        character.copy(
            inventory = character.inventory.map { if (it.id == rawId) it.copy(quantity = nextQty) else it },
        ),
    )
}

private fun Character.resourceByKey(key: String): ResourceValue = when (key) {
    "life" -> life
    "sanity" -> sanity
    "arcane" -> arcane
    "energy" -> energy
    "destiny" -> destiny
    "exhaustion" -> exhaustion
    "corruption" -> corruption
    else -> ResourceValue()
}

private fun Character.withResourceByKey(key: String, value: ResourceValue): Character = when (key) {
    "life" -> copy(life = value)
    "sanity" -> copy(sanity = value)
    "arcane" -> copy(arcane = value)
    "energy" -> copy(energy = value)
    "destiny" -> copy(destiny = value)
    "exhaustion" -> copy(exhaustion = value)
    "corruption" -> copy(corruption = value)
    else -> this
}

private fun removeItemByWireId(character: Character, wireItemId: String): Character = when {
    wireItemId.startsWith("inv_") -> {
        val id = decodeWireElementId("inv", wireItemId)
        character.copy(inventory = character.inventory.filterNot { it.id == id })
    }
    wireItemId.startsWith("note_") -> {
        val id = decodeWireElementId("note", wireItemId)
        character.copy(personalNotes = character.personalNotes.filterNot { it.id == id })
    }
    wireItemId.startsWith("pow_") -> {
        val id = decodeWireElementId("pow", wireItemId)
        character.copy(powers = character.powers.filterNot { it.id == id })
    }
    wireItemId.startsWith("mys_") -> {
        val id = decodeWireElementId("mys", wireItemId)
        character.copy(mysticAbilities = character.mysticAbilities.filterNot { it.id == id })
    }
    wireItemId.startsWith("abil_") -> {
        val id = decodeWireElementId("abil", wireItemId)
        character.copy(abilities = character.abilities.filterNot { it.id == id })
    }
    wireItemId.startsWith("lcond_") -> {
        val id = decodeWireElementId("lcond", wireItemId)
        character.copy(conditions = character.conditions.filterNot { it.id == id })
    }
    wireItemId.startsWith("cond_") -> {
        val id = decodeWireElementId("cond", wireItemId)
        character.copy(
            conditionInstances = character.conditionInstances.filterNot { it.instanceId.value == id },
            conditions = character.conditions.filterNot { it.id == id },
        )
    }
    wireItemId.startsWith("istate_") -> {
        val id = decodeWireElementId("istate", wireItemId)
        character.copy(itemStates = character.itemStates.filterNot { it.id.value == id })
    }
    else -> character
}

private fun applyTargetToCharacter(
    character: Character,
    target: SparkTargetSpec,
    fallbackPayloadJson: String,
): Character {
    val raw = target.valueJson ?: fallbackPayloadJson
    val jsonElem = runCatching { sparkJson.parseToJsonElement(raw) }.getOrNull()
    return when (target.kind) {
        TargetKind.SHEET -> applySheetTarget(character, target, jsonElem)
        TargetKind.FIELD -> applyFieldTarget(character, target.key, raw, jsonElem)
        TargetKind.ITEM -> applyItemRootTarget(character, target.itemId, jsonElem)
        TargetKind.ITEM_FIELD -> applyItemFieldTarget(character, target.itemId, target.key, raw, jsonElem)
    }
}

private class FieldValueParser(val raw: String, val jsonElem: JsonElement?) {
    val obj: JsonObject? = jsonElem as? JsonObject
    private val prim: JsonPrimitive? = jsonElem as? JsonPrimitive

    fun str(): String = prim?.content ?: raw
    fun int(default: Int): Int = prim?.intOrNull ?: raw.toIntOrNull() ?: default
    fun bool(default: Boolean): Boolean = prim?.booleanOrNull ?: raw.toBooleanStrictOrNull() ?: default
    fun strList(): List<String> = (jsonElem as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content }.orEmpty()
    fun isNullLiteral(): Boolean = jsonElem is JsonNull || raw == "null"
}

private fun JsonObject.stringOr(key: String, fallback: String): String =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content ?: fallback

private fun JsonObject.intOr(key: String, fallback: Int): Int =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.intOrNull ?: fallback

private fun JsonObject.nonNegIntOr(key: String, fallback: Int): Int =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.intOrNull?.coerceAtLeast(0) ?: fallback

private fun JsonObject.nullableIntOr(key: String, fallback: Int?): Int? =
    if (key in this) this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.intOrNull else fallback

private fun JsonObject.longOr(key: String, fallback: Long): Long =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull ?: fallback

private fun JsonObject.boolOr(key: String, fallback: Boolean): Boolean =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.booleanOrNull ?: fallback

private inline fun <reified E : Enum<E>> JsonObject.enumOr(key: String, fallback: E): E =
    this[key]?.takeUnless { it is JsonNull }?.jsonPrimitive?.content
        ?.let { raw -> runCatching { enumValueOf<E>(raw) }.getOrNull() }
        ?: fallback

private fun JsonObject.stringListOr(key: String, fallback: List<String>): List<String> =
    (this[key] as? JsonArray)
        ?.mapNotNull { it.takeUnless { el -> el is JsonNull }?.jsonPrimitive?.content }
        ?: fallback

private inline fun <T> List<T>.upsertBy(updated: T, predicate: (T) -> Boolean): List<T> =
    if (any(predicate)) map { if (predicate(it)) updated else it } else this + updated

private fun applySheetTarget(character: Character, target: SparkTargetSpec, jsonElem: JsonElement?): Character {
    val obj = jsonElem as? JsonObject ?: return character
    return when (target.op) {
        TargetOp.LOCK -> applySheetLockTarget(character, obj)
        TargetOp.TRANSFER -> character.copy(ownerId = obj.stringOr("ownerId", character.ownerId))
        TargetOp.LINK, TargetOp.UNLINK -> character.copy(campaignId = obj.stringOr("campaignId", character.campaignId))
        TargetOp.DELIVERY -> applySheetDeliveryTarget(character, obj)
        else -> character
    }
}

private fun applySheetLockTarget(character: Character, obj: JsonObject): Character = character.copy(
    lockType = obj.enumOr("lockType", character.lockType),
    lockedBy = obj.stringOr("lockedBy", character.lockedBy),
    lockedAt = obj["lockedAt"]?.takeUnless { it is JsonNull }?.jsonPrimitive?.longOrNull ?: character.lockedAt,
)

private fun applySheetDeliveryTarget(character: Character, obj: JsonObject): Character {
    val deliveryId = obj.stringOr("deliveryId", "")
    if (deliveryId.isBlank() || deliveryId in character.appliedDeliveryIds) return character
    return character.copy(appliedDeliveryIds = character.appliedDeliveryIds + deliveryId)
}

private val stringFieldSetters: Map<String, (Character, String) -> Character> = mapOf(
    "name" to { c, v -> c.copy(name = v) },
    "race" to { c, v -> c.copy(race = v) },
    "subRace" to { c, v -> c.copy(subRace = v) },
    "raceAttribute" to { c, v -> c.copy(raceAttribute = v) },
    "occupation" to { c, v -> c.copy(occupation = v) },
    "height" to { c, v -> c.copy(height = v) },
    "age" to { c, v -> c.copy(age = v) },
    "sex" to { c, v -> c.copy(sex = v) },
    "size" to { c, v -> c.copy(size = v) },
    "avatarPreset" to { c, v -> c.copy(photoUri = v) },
    "pathName" to { c, v -> c.copy(pathName = v) },
    "pathMotto" to { c, v -> c.copy(pathMotto = v) },
    "story" to { c, v -> c.copy(story = v) },
    "agilityLimit" to { c, v -> c.copy(agilityLimit = v) },
)

private val stringListFieldSetters: Map<String, (Character, List<String>) -> Character> = mapOf(
    "positiveTraits" to { c, v -> c.copy(positiveTraits = v) },
    "negativeTraits" to { c, v -> c.copy(negativeTraits = v) },
    "pathKeywords" to { c, v -> c.copy(pathKeywords = v) },
    "pathPillars" to { c, v -> c.copy(pathPillars = v) },
)

private fun applyFieldTarget(
    character: Character,
    key: String,
    raw: String,
    jsonElem: JsonElement?,
): Character {
    val parser = FieldValueParser(raw, jsonElem)
    stringFieldSetters[key]?.let { return it(character, parser.str()) }
    stringListFieldSetters[key]?.let { return it(character, parser.strList()) }
    if (key in RESOURCE_KEYS) {
        return character.withResourceByKey(key, decodeResourceValue(character.resourceByKey(key), parser.obj))
    }
    return applySpecialFieldTarget(character, key, parser)
}

private fun decodeResourceValue(existing: ResourceValue, obj: JsonObject?): ResourceValue {
    if (obj == null) return existing
    return existing.copy(
        current = obj.intOr("current", existing.current),
        maximum = obj.intOr("maximum", existing.maximum),
        adjustment = obj.intOr("adjustment", existing.adjustment),
    )
}

private fun applySpecialFieldTarget(character: Character, key: String, parser: FieldValueParser): Character =
    when (key) {
        "level" -> character.copy(level = parser.int(character.level).coerceIn(1, 20))
        "money" -> character.copy(money = parser.int(character.money).coerceAtLeast(0))
        "creationStep" -> character.copy(creationStep = parser.int(character.creationStep).coerceIn(1, 20))
        "protectionAdjustments" -> {
            val map = parser.obj?.mapValues { (_, v) -> v.jsonPrimitive.intOrNull ?: 0 } ?: return character
            character.copy(protectionAdjustments = map)
        }
        "transports" -> character.copy(
            transports = runCatching {
                sparkJson.decodeFromString<List<CharacterTransport>>(parser.str())
            }.getOrDefault(emptyList()),
        )
        "familiars" -> character.copy(
            familiars = runCatching {
                sparkJson.decodeFromString<List<CharacterFamiliar>>(parser.str())
            }.getOrDefault(emptyList()),
        )
        "divineAscensionPayload" -> character.copy(
            divineAscension = DivineSheetPayloads.applyAscension(parser.str(), character.divineAscension),
        )
        DivineSheetPayloads.PASSIVES_FIELD -> applyDivinePassivesPayload(character, parser.str())
        "divineRuntimePayload" -> character.copy(
            divineRuntime = decodeJsonPayloadOrDefault(parser.str(), CharacterDivineRuntime()),
        )
        else -> character
    }

private fun applyDivinePassivesPayload(character: Character, payload: String): Character {
    val passives = DivineSheetPayloads.decodePassives(payload) ?: return character
    return character.copy(divineAscension = character.divineAscension.copy(passiveCapabilities = passives))
}

private inline fun <reified T> decodeJsonPayloadOrDefault(content: String, default: T): T =
    if (content.isBlank()) {
        default
    } else {
        runCatching { sparkJson.decodeFromString<T>(content) }.getOrDefault(default)
    }

private fun applyItemRootTarget(character: Character, wireItemId: String, jsonElem: JsonElement?): Character {
    val obj = jsonElem as? JsonObject
    return when {
        wireItemId.startsWith("inv_") -> applyInventoryRootTarget(character, wireItemId, obj)
        wireItemId.startsWith("note_") -> applyNoteRootTarget(character, wireItemId, obj)
        else -> character
    }
}

private fun applyInventoryRootTarget(character: Character, wireItemId: String, obj: JsonObject?): Character {
    val id = decodeWireElementId("inv", wireItemId)
    val name = obj?.stringOr("name", "").orEmpty()
    val qty = obj?.intOr("quantity", 1) ?: 1
    val existing = character.inventory.firstOrNull { it.id == id }
    val updated = existing?.copy(name = name.ifBlank { existing.name }, quantity = qty)
        ?: InventoryItem(id = id, name = name, quantity = qty)
    return character.copy(inventory = character.inventory.upsertBy(updated) { it.id == id })
}

private fun applyNoteRootTarget(character: Character, wireItemId: String, obj: JsonObject?): Character {
    val id = decodeWireElementId("note", wireItemId)
    val title = obj?.stringOr("title", "").orEmpty()
    val text = obj?.stringOr("text", "").orEmpty()
    val existing = character.personalNotes.firstOrNull { it.id == id }
    val updated = existing?.copy(title = title, text = text) ?: PersonalNote(id = id, title = title, text = text)
    return character.copy(personalNotes = character.personalNotes.upsertBy(updated) { it.id == id })
}

private fun applyItemFieldTarget(
    character: Character,
    wireItemId: String,
    fieldKey: String,
    raw: String,
    jsonElem: JsonElement?,
): Character {
    val parser = FieldValueParser(raw, jsonElem)
    return when {
        wireItemId.startsWith("inv_") -> applyInventoryFieldTarget(character, wireItemId, fieldKey, parser)
        wireItemId.startsWith("note_") -> applyNoteFieldTarget(character, wireItemId, fieldKey, parser)
        wireItemId.startsWith("pow_") -> applyPowerFieldTarget(character, wireItemId, fieldKey, parser)
        wireItemId.startsWith("mys_") -> applyMysticFieldTarget(character, wireItemId, fieldKey, parser)
        wireItemId.startsWith("attr_") -> applyAttributeFieldTarget(character, wireItemId, fieldKey, parser)
        wireItemId.startsWith("cond_") -> applyConditionFieldTarget(character, wireItemId, fieldKey, parser)
        wireItemId.startsWith("lcond_") -> applyLegacyConditionFieldTarget(character, wireItemId, fieldKey, parser)
        else -> character
    }
}

private val inventoryFieldSetters: Map<String, (InventoryItem, FieldValueParser) -> InventoryItem> = mapOf(
    "name" to { item, p -> item.copy(name = p.str()) },
    "state" to { item, p -> item.copy(state = p.str()) },
    "quantity" to { item, p -> item.copy(quantity = p.int(item.quantity).coerceAtLeast(0)) },
    "durabilityCurrent" to { item, p -> item.copy(durabilityCurrent = p.int(item.durabilityCurrent).coerceAtLeast(0)) },
    "durabilityMax" to { item, p -> item.copy(durabilityMax = p.int(item.durabilityMax).coerceAtLeast(0)) },
    "itemCondition" to { item, p ->
        item.copy(itemCondition = runCatching { ItemCondition.valueOf(p.str()) }.getOrDefault(item.itemCondition))
    },
    "region" to { item, p -> item.copy(region = p.str()) },
    "effect" to { item, p -> item.copy(effect = p.str()) },
    "load" to { item, p -> item.copy(load = p.int(item.load).coerceAtLeast(0)) },
    "backpackCapacity" to { item, p -> item.copy(backpackCapacity = p.int(item.backpackCapacity).coerceAtLeast(0)) },
    "agilityLimit" to { item, p ->
        item.copy(agilityLimit = if (p.isNullLiteral()) null else p.int(item.agilityLimit ?: 0))
    },
    "quality" to { item, p ->
        item.copy(quality = runCatching { ItemQuality.valueOf(p.str()) }.getOrDefault(item.quality))
    },
    "pg" to { item, p -> item.copy(pg = p.int(item.pg)) },
    "pl" to { item, p -> item.copy(pl = p.int(item.pl)) },
    "category" to { item, p -> item.copy(category = p.str()) },
    "linkedAshId" to { item, p -> item.copy(linkedAshId = p.str()) },
    "ashPurity" to { item, p ->
        item.copy(ashPurity = runCatching { AshPurity.valueOf(p.str()) }.getOrDefault(item.ashPurity))
    },
    "enhancements" to { item, p -> p.obj?.let { mergeInventoryEnhancements(item, it) } ?: item },
    "meta" to { item, p -> p.obj?.let { mergeInventoryItemMeta(item, it) } ?: item },
)

private fun applyInventoryFieldTarget(
    character: Character,
    wireItemId: String,
    fieldKey: String,
    parser: FieldValueParser,
): Character {
    val id = decodeWireElementId("inv", wireItemId)
    val existing = character.inventory.firstOrNull { it.id == id } ?: InventoryItem(id = id)
    val updated = inventoryFieldSetters[fieldKey]?.invoke(existing, parser) ?: existing
    return character.copy(inventory = character.inventory.upsertBy(updated) { it.id == id })
}

private fun mergeInventoryEnhancements(existing: InventoryItem, obj: JsonObject): InventoryItem = existing.copy(
    enhancementSlots = obj.intOr("enhancementSlots", existing.enhancementSlots),
    enhancementChargesCurrent = obj.intOr("enhancementChargesCurrent", existing.enhancementChargesCurrent),
    enhancementChargesMax = obj.intOr("enhancementChargesMax", existing.enhancementChargesMax),
)

private fun mergeInventoryItemMeta(existing: InventoryItem, obj: JsonObject): InventoryItem = existing.copy(
    name = obj.stringOr("name", existing.name),
    state = obj.stringOr("state", existing.state),
    quantity = obj.nonNegIntOr("quantity", existing.quantity),
    durabilityCurrent = obj.nonNegIntOr("durabilityCurrent", existing.durabilityCurrent),
    durabilityMax = obj.nonNegIntOr("durabilityMax", existing.durabilityMax),
    itemCondition = obj.enumOr("itemCondition", existing.itemCondition),
    region = obj.stringOr("region", existing.region),
    effect = obj.stringOr("effect", existing.effect),
    load = obj.nonNegIntOr("load", existing.load),
    backpackCapacity = obj.nonNegIntOr("backpackCapacity", existing.backpackCapacity),
    agilityLimit = obj.nullableIntOr("agilityLimit", existing.agilityLimit),
    quality = obj.enumOr("quality", existing.quality),
    pg = obj.intOr("pg", existing.pg),
    pl = obj.intOr("pl", existing.pl),
    category = obj.stringOr("category", existing.category),
    linkedAshId = obj.stringOr("linkedAshId", existing.linkedAshId),
    ashPurity = obj.enumOr("ashPurity", existing.ashPurity),
    enhancementSlots = obj.intOr("enhancementSlots", existing.enhancementSlots),
    enhancementChargesCurrent = obj.intOr("enhancementChargesCurrent", existing.enhancementChargesCurrent),
    enhancementChargesMax = obj.intOr("enhancementChargesMax", existing.enhancementChargesMax),
    catalogEntryId = obj.stringOr("catalogEntryId", existing.catalogEntryId),
    catalogVersion = obj.intOr("catalogVersion", existing.catalogVersion),
    baseId = obj.stringOr("baseId", existing.baseId),
    materialId = obj.stringOr("materialId", existing.materialId),
    secondaryMaterialId = obj.stringOr("secondaryMaterialId", existing.secondaryMaterialId),
    modificationIds = obj.stringListOr("modificationIds", existing.modificationIds),
    gemSlots = obj.intOr("gemSlots", existing.gemSlots),
    technologySlots = obj.intOr("technologySlots", existing.technologySlots),
    acquisitionSource = obj.enumOr("acquisitionSource", existing.acquisitionSource),
    heritageCost = obj.nullableIntOr("heritageCost", existing.heritageCost),
    purchasePrice = obj.nullableIntOr("purchasePrice", existing.purchasePrice),
    acquiredAt = obj.longOr("acquiredAt", existing.acquiredAt),
    canonical = obj.boolOr("canonical", existing.canonical),
    dataVersion = obj.intOr("dataVersion", existing.dataVersion),
)

private fun applyNoteFieldTarget(
    character: Character,
    wireItemId: String,
    fieldKey: String,
    parser: FieldValueParser,
): Character {
    val id = decodeWireElementId("note", wireItemId)
    val existing = character.personalNotes.firstOrNull { it.id == id } ?: PersonalNote(id = id)
    val updated = when (fieldKey) {
        "title" -> existing.copy(title = parser.str())
        "text" -> existing.copy(text = parser.str())
        else -> existing
    }
    return character.copy(personalNotes = character.personalNotes.upsertBy(updated) { it.id == id })
}

private val powerFieldSetters: Map<String, (Power, FieldValueParser) -> Power> = mapOf(
    "name" to { pow, p -> pow.copy(name = p.str()) },
    "cost" to { pow, p -> pow.copy(cost = p.str()) },
    "costType" to { pow, p ->
        pow.copy(costType = runCatching { AbilityCostType.valueOf(p.str()) }.getOrDefault(pow.costType))
    },
    "costValue" to { pow, p -> pow.copy(costValue = p.int(pow.costValue).coerceAtLeast(0)) },
    "action" to { pow, p -> pow.copy(action = p.str()) },
    "range" to { pow, p -> pow.copy(range = p.str()) },
    "duration" to { pow, p -> pow.copy(duration = p.str()) },
    "effect" to { pow, p -> pow.copy(effect = p.str()) },
    "active" to { pow, p -> pow.copy(active = p.bool(pow.active)) },
    "favorite" to { pow, p -> pow.copy(favorite = p.bool(pow.favorite)) },
    "available" to { pow, p -> pow.copy(available = p.bool(pow.available)) },
    "linkedItemId" to { pow, p -> pow.copy(linkedItemId = p.str()) },
    "meta" to { pow, p -> p.obj?.let { mergePowerMeta(pow, it) } ?: pow },
)

private fun applyPowerFieldTarget(
    character: Character,
    wireItemId: String,
    fieldKey: String,
    parser: FieldValueParser,
): Character {
    val id = decodeWireElementId("pow", wireItemId)
    val existing = character.powers.firstOrNull { it.id == id } ?: Power(id = id)
    val updated = powerFieldSetters[fieldKey]?.invoke(existing, parser) ?: existing
    return character.copy(powers = character.powers.upsertBy(updated) { it.id == id })
}

private fun mergePowerMeta(existing: Power, obj: JsonObject): Power = existing.copy(
    name = obj.stringOr("name", existing.name),
    cost = obj.stringOr("cost", existing.cost),
    costType = obj.enumOr("costType", existing.costType),
    costValue = obj.nonNegIntOr("costValue", existing.costValue),
    action = obj.stringOr("action", existing.action),
    range = obj.stringOr("range", existing.range),
    duration = obj.stringOr("duration", existing.duration),
    effect = obj.stringOr("effect", existing.effect),
    active = obj.boolOr("active", existing.active),
    favorite = obj.boolOr("favorite", existing.favorite),
    available = obj.boolOr("available", existing.available),
    linkedItemId = obj.stringOr("linkedItemId", existing.linkedItemId),
    origin = obj.stringOr("origin", existing.origin),
    category = obj.stringOr("category", existing.category),
    limit = obj.stringOr("limit", existing.limit),
    sourceType = obj.enumOr("sourceType", existing.sourceType),
    sourceId = obj.stringOr("sourceId", existing.sourceId),
    catalogEntryId = obj.stringOr("catalogEntryId", existing.catalogEntryId),
    catalogVersion = obj.intOr("catalogVersion", existing.catalogVersion),
    canonicalSource = obj.enumOr("canonicalSource", existing.canonicalSource),
    knowledgeId = obj.stringOr("knowledgeId", existing.knowledgeId),
    knowledgeLevel = obj.nullableIntOr("knowledgeLevel", existing.knowledgeLevel),
)

private val mysticFieldSetters: Map<String, (MysticAbility, FieldValueParser) -> MysticAbility> = mapOf(
    "name" to { mys, p -> mys.copy(name = p.str()) },
    "cost" to { mys, p -> mys.copy(cost = p.str()) },
    "costType" to { mys, p ->
        mys.copy(costType = runCatching { AbilityCostType.valueOf(p.str()) }.getOrDefault(mys.costType))
    },
    "costValue" to { mys, p -> mys.copy(costValue = p.int(mys.costValue).coerceAtLeast(0)) },
    "action" to { mys, p -> mys.copy(action = p.str()) },
    "range" to { mys, p -> mys.copy(range = p.str()) },
    "duration" to { mys, p -> mys.copy(duration = p.str()) },
    "effect" to { mys, p -> mys.copy(effect = p.str()) },
    "favorite" to { mys, p -> mys.copy(favorite = p.bool(mys.favorite)) },
    "available" to { mys, p -> mys.copy(available = p.bool(mys.available)) },
    "linkedItemId" to { mys, p -> mys.copy(linkedInventoryItemId = p.str()) },
    "meta" to { mys, p -> p.obj?.let { mergeMysticMeta(mys, it) } ?: mys },
)

private fun applyMysticFieldTarget(
    character: Character,
    wireItemId: String,
    fieldKey: String,
    parser: FieldValueParser,
): Character {
    val id = decodeWireElementId("mys", wireItemId)
    val existing = character.mysticAbilities.firstOrNull { it.id == id } ?: MysticAbility(id = id)
    val updated = mysticFieldSetters[fieldKey]?.invoke(existing, parser) ?: existing
    return character.copy(mysticAbilities = character.mysticAbilities.upsertBy(updated) { it.id == id })
}

private fun mergeMysticMeta(existing: MysticAbility, obj: JsonObject): MysticAbility = existing.copy(
    name = obj.stringOr("name", existing.name),
    cost = obj.stringOr("cost", existing.cost),
    costType = obj.enumOr("costType", existing.costType),
    costValue = obj.nonNegIntOr("costValue", existing.costValue),
    action = obj.stringOr("action", existing.action),
    range = obj.stringOr("range", existing.range),
    duration = obj.stringOr("duration", existing.duration),
    effect = obj.stringOr("effect", existing.effect),
    favorite = obj.boolOr("favorite", existing.favorite),
    available = obj.boolOr("available", existing.available),
    linkedInventoryItemId = obj.stringOr(
        "linkedInventoryItemId",
        obj.stringOr("linkedItemId", existing.linkedInventoryItemId),
    ),
    catalogEntryId = obj.stringOr("catalogEntryId", existing.catalogEntryId),
    catalogVersion = obj.intOr("catalogVersion", existing.catalogVersion),
)

private fun isSkillFieldKey(fieldKey: String): Boolean {
    if (!fieldKey.startsWith("skill_")) return false
    return fieldKey.endsWith("_value") || fieldKey.endsWith("_modifier") || fieldKey.endsWith("_name")
}

private fun applyAttributeFieldTarget(
    character: Character,
    wireItemId: String,
    fieldKey: String,
    parser: FieldValueParser,
): Character {
    val acronym = decodeWireElementId("attr", wireItemId)
    return character.copy(
        attributes = character.attributes.map { attr ->
            if (!attr.acronym.equals(acronym, ignoreCase = true)) {
                attr
            } else {
                updateAttributeField(attr, fieldKey, parser)
            }
        },
    )
}

private fun updateAttributeField(attr: AttributeValue, fieldKey: String, parser: FieldValueParser): AttributeValue =
    when {
        fieldKey == "name" -> attr.copy(name = parser.str())
        fieldKey == "acronym" -> attr.copy(acronym = parser.str())
        fieldKey == "value" -> attr.copy(value = parser.int(attr.value))
        fieldKey == "modifier" -> attr.copy(modifier = parser.int(attr.modifier))
        isSkillFieldKey(fieldKey) -> updateAttributeSkillField(attr, fieldKey, parser)
        else -> attr
    }

private fun updateAttributeSkillField(
    attr: AttributeValue,
    fieldKey: String,
    parser: FieldValueParser,
): AttributeValue {
    val prop = fieldKey.substringAfterLast('_')
    val slug = fieldKey.removePrefix("skill_").substringBeforeLast('_')
    val existingSkill = attr.skills.firstOrNull { encodeSkillSlug(it.name) == slug }
    if (existingSkill == null) {
        val newSkill = when (prop) {
            "value" -> SkillValue(name = slug, value = parser.int(0))
            "modifier" -> SkillValue(name = slug, modifier = parser.int(0))
            else -> SkillValue(name = parser.str())
        }
        return attr.copy(skills = attr.skills + newSkill)
    }
    return attr.copy(
        skills = attr.skills.map { skill ->
            if (encodeSkillSlug(skill.name) != slug) skill else updateSkillProperty(skill, prop, parser)
        },
    )
}

private fun updateSkillProperty(skill: SkillValue, prop: String, parser: FieldValueParser): SkillValue = when (prop) {
    "value" -> skill.copy(value = parser.int(skill.value))
    "modifier" -> skill.copy(modifier = parser.int(skill.modifier))
    "name" -> skill.copy(name = parser.str())
    else -> skill
}

private fun applyConditionFieldTarget(
    character: Character,
    wireItemId: String,
    fieldKey: String,
    parser: FieldValueParser,
): Character = when (fieldKey) {
    "summary" -> applyConditionSummaryField(character, decodeWireElementId("cond", wireItemId), parser.str())
    "payload" -> applyConditionPayloadField(character, parser.raw)
    else -> character
}

private fun applyConditionSummaryField(character: Character, id: String, nextSummary: String): Character {
    val exists = character.conditions.any { it.id == id }
    val updatedConditions = if (exists) {
        character.conditions.map { if (it.id == id) it.copy(summary = nextSummary) else it }
    } else {
        val base = character.conditionInstances.firstOrNull { it.instanceId.value == id }?.toLegacyEffect()
            ?: ConditionEffect(id = id)
        character.conditions + base.copy(summary = nextSummary)
    }
    return character.copy(conditions = updatedConditions)
}

private fun applyConditionPayloadField(character: Character, raw: String): Character {
    val instance = runCatching {
        sparkJson.decodeFromString(ConditionInstance.serializer(), raw)
    }.getOrNull() ?: return character
    val nextInstances = character.conditionInstances.upsertBy(instance) { it.instanceId == instance.instanceId }
    val summaries = character.conditions.associate { it.id to it.summary }
    val syncedLegacy = nextInstances.map { inst ->
        val baseEffect = inst.toLegacyEffect()
        val existingSummary = summaries[inst.instanceId.value]
        if (!existingSummary.isNullOrBlank()) baseEffect.copy(summary = existingSummary) else baseEffect
    }
    return character.copy(conditionInstances = nextInstances, conditions = syncedLegacy)
}

private fun applyLegacyConditionFieldTarget(
    character: Character,
    wireItemId: String,
    fieldKey: String,
    parser: FieldValueParser,
): Character {
    val id = decodeWireElementId("lcond", wireItemId)
    val existing = character.conditions.firstOrNull { it.id == id } ?: ConditionEffect(id = id)
    val updated = when (fieldKey) {
        "name" -> existing.copy(name = parser.str())
        "intensity" -> existing.copy(intensity = parser.str())
        "duration" -> existing.copy(duration = parser.str())
        "summary" -> existing.copy(summary = parser.str())
        "origin" -> existing.copy(origin = parser.str())
        else -> existing
    }
    return character.copy(conditions = character.conditions.upsertBy(updated) { it.id == id })
}

private fun readTargetJson(character: Character, target: SparkTargetSpec): String = when (target.kind) {
    TargetKind.SHEET -> readSheetTargetJson(character)
    TargetKind.FIELD -> readFieldTargetJson(character, target.key)
    TargetKind.ITEM, TargetKind.ITEM_FIELD -> readItemTargetJson(character, target)
}

private fun readSheetTargetJson(character: Character): String = JsonObject(
    linkedMapOf(
        "ownerId" to JsonPrimitive(character.ownerId),
        "campaignId" to JsonPrimitive(character.campaignId),
        "lockType" to JsonPrimitive(character.lockType.name),
        "deleted" to JsonPrimitive(character.deleted),
    ),
).toString()

private val fieldTargetJsonReaders: Map<String, (Character) -> String> = mapOf(
    "name" to { JsonPrimitive(it.name).toString() },
    "race" to { JsonPrimitive(it.race).toString() },
    "subRace" to { JsonPrimitive(it.subRace).toString() },
    "occupation" to { JsonPrimitive(it.occupation).toString() },
    "story" to { JsonPrimitive(it.story).toString() },
    "money" to { JsonPrimitive(it.money).toString() },
    "level" to { JsonPrimitive(it.level).toString() },
    "divineAscensionPayload" to { c ->
        JsonPrimitive(DivineSheetPayloads.encodeAscension(c.divineAscension)).toString()
    },
    DivineSheetPayloads.PASSIVES_FIELD to { c ->
        JsonPrimitive(DivineSheetPayloads.encodePassives(c.divineAscension.passiveCapabilities)).toString()
    },
    "divineRuntimePayload" to { c ->
        JsonPrimitive(
            if (c.divineRuntime == CharacterDivineRuntime()) ""
            else sparkJson.encodeToString(CharacterDivineRuntime.serializer(), c.divineRuntime),
        ).toString()
    },
)

private fun readFieldTargetJson(character: Character, key: String): String {
    fieldTargetJsonReaders[key]?.let { return it(character) }
    if (key !in RESOURCE_KEYS) return ""
    val res = character.resourceByKey(key)
    return JsonObject(
        linkedMapOf(
            "current" to JsonPrimitive(res.current),
            "maximum" to JsonPrimitive(res.maximum),
            "adjustment" to JsonPrimitive(res.adjustment),
        ),
    ).toString()
}

private fun readItemTargetJson(character: Character, target: SparkTargetSpec): String = when {
    target.itemId.startsWith("inv_") -> readInventoryTargetJson(character, target.itemId, target.key)
    target.itemId.startsWith("note_") -> readNoteTargetJson(character, target.itemId, target.key)
    target.itemId.startsWith("pow_") -> readPowerTargetJson(character, target.itemId, target.key)
    target.itemId.startsWith("attr_") -> readAttributeTargetJson(character, target.itemId, target.key)
    target.itemId.startsWith("cond_") -> readConditionTargetJson(character, target.itemId, target.key)
    target.itemId.startsWith("lcond_") -> readLegacyConditionTargetJson(character, target.itemId, target.key)
    else -> "{}"
}

private val inventoryFieldJsonReaders: Map<String, (InventoryItem) -> String> = mapOf(
    "name" to { JsonPrimitive(it.name).toString() },
    "state" to { JsonPrimitive(it.state).toString() },
    "quantity" to { JsonPrimitive(it.quantity).toString() },
    "durabilityCurrent" to { JsonPrimitive(it.durabilityCurrent).toString() },
    "durabilityMax" to { JsonPrimitive(it.durabilityMax).toString() },
    "itemCondition" to { JsonPrimitive(it.itemCondition.name).toString() },
    "region" to { JsonPrimitive(it.region).toString() },
    "effect" to { JsonPrimitive(it.effect).toString() },
    "load" to { JsonPrimitive(it.load).toString() },
    "backpackCapacity" to { JsonPrimitive(it.backpackCapacity).toString() },
    "agilityLimit" to { item -> item.agilityLimit?.let(::JsonPrimitive)?.toString() ?: "null" },
    "quality" to { JsonPrimitive(it.quality.name).toString() },
    "pg" to { JsonPrimitive(it.pg).toString() },
    "pl" to { JsonPrimitive(it.pl).toString() },
    "category" to { JsonPrimitive(it.category).toString() },
    "linkedAshId" to { JsonPrimitive(it.linkedAshId).toString() },
    "ashPurity" to { JsonPrimitive(it.ashPurity.name).toString() },
)

private fun readInventoryTargetJson(character: Character, wireItemId: String, key: String): String {
    val id = decodeWireElementId("inv", wireItemId)
    val item = character.inventory.firstOrNull { it.id == id } ?: return "{}"
    inventoryFieldJsonReaders[key]?.let { return it(item) }
    return JsonObject(
        linkedMapOf(
            "id" to JsonPrimitive(item.id),
            "name" to JsonPrimitive(item.name),
            "quantity" to JsonPrimitive(item.quantity),
        ),
    ).toString()
}

private fun readNoteTargetJson(character: Character, wireItemId: String, key: String): String {
    val id = decodeWireElementId("note", wireItemId)
    val note = character.personalNotes.firstOrNull { it.id == id }
    return when (key) {
        "title" -> JsonPrimitive(note?.title.orEmpty()).toString()
        "text" -> JsonPrimitive(note?.text.orEmpty()).toString()
        else -> JsonObject(
            linkedMapOf(
                "title" to JsonPrimitive(note?.title.orEmpty()),
                "text" to JsonPrimitive(note?.text.orEmpty()),
            ),
        ).toString()
    }
}

private val powerFieldJsonReaders: Map<String, (Power) -> String> = mapOf(
    "name" to { JsonPrimitive(it.name).toString() },
    "cost" to { JsonPrimitive(it.cost).toString() },
    "costType" to { JsonPrimitive(it.costType.name).toString() },
    "costValue" to { JsonPrimitive(it.costValue).toString() },
    "action" to { JsonPrimitive(it.action).toString() },
    "range" to { JsonPrimitive(it.range).toString() },
    "duration" to { JsonPrimitive(it.duration).toString() },
    "effect" to { JsonPrimitive(it.effect).toString() },
    "active" to { JsonPrimitive(it.active).toString() },
    "favorite" to { JsonPrimitive(it.favorite).toString() },
    "available" to { JsonPrimitive(it.available).toString() },
    "linkedItemId" to { JsonPrimitive(it.linkedItemId).toString() },
)

private fun readPowerTargetJson(character: Character, wireItemId: String, key: String): String {
    val id = decodeWireElementId("pow", wireItemId)
    val pow = character.powers.firstOrNull { it.id == id } ?: return "{}"
    return powerFieldJsonReaders[key]?.invoke(pow) ?: JsonPrimitive(pow.name).toString()
}

private fun readAttributeTargetJson(character: Character, wireItemId: String, key: String): String {
    val acronym = decodeWireElementId("attr", wireItemId)
    val attr = character.attributes.firstOrNull { it.acronym.equals(acronym, ignoreCase = true) } ?: return "{}"
    return when {
        key == "name" -> JsonPrimitive(attr.name).toString()
        key == "acronym" -> JsonPrimitive(attr.acronym).toString()
        key == "value" -> JsonPrimitive(attr.value).toString()
        key == "modifier" -> JsonPrimitive(attr.modifier).toString()
        key.startsWith("skill_") && key.contains('_') -> readSkillTargetJson(attr, key)
        else -> "{}"
    }
}

private fun readSkillTargetJson(attr: AttributeValue, key: String): String {
    val prop = key.substringAfterLast('_')
    val slug = key.removePrefix("skill_").substringBeforeLast('_')
    val skill = attr.skills.firstOrNull { encodeSkillSlug(it.name) == slug }
    return when (prop) {
        "value" -> JsonPrimitive(skill?.value ?: 0).toString()
        "modifier" -> JsonPrimitive(skill?.modifier ?: 0).toString()
        "name" -> JsonPrimitive(skill?.name.orEmpty()).toString()
        else -> "{}"
    }
}

private fun readConditionTargetJson(character: Character, wireItemId: String, key: String): String {
    val id = decodeWireElementId("cond", wireItemId)
    val inst = character.conditionInstances.firstOrNull { it.instanceId.value == id } ?: return "{}"
    return when (key) {
        "payload" -> sparkJson.encodeToString(ConditionInstance.serializer(), inst)
        "summary" -> JsonPrimitive(character.conditions.firstOrNull { it.id == id }?.summary.orEmpty()).toString()
        else -> JsonPrimitive(inst.name).toString()
    }
}

private fun readLegacyConditionTargetJson(character: Character, wireItemId: String, key: String): String {
    val id = decodeWireElementId("lcond", wireItemId)
    val cond = character.conditions.firstOrNull { it.id == id } ?: return "{}"
    return when (key) {
        "name" -> JsonPrimitive(cond.name).toString()
        "intensity" -> JsonPrimitive(cond.intensity).toString()
        "duration" -> JsonPrimitive(cond.duration).toString()
        "summary" -> JsonPrimitive(cond.summary).toString()
        "origin" -> JsonPrimitive(cond.origin).toString()
        else -> JsonObject(linkedMapOf("id" to JsonPrimitive(cond.id))).toString()
    }
}

private val skillSlugAllowedRegex = Regex("[^A-Za-z0-9_.-]")

fun encodeSkillSlug(skillName: String): String {
    val decomposed = Normalizer.normalize(skillName, Normalizer.Form.NFD)
        .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    val slug = decomposed.trim().replace(Regex("\\s+"), "_").replace(skillSlugAllowedRegex, "")
    val candidate = if (slug.isNotBlank() && slug.length <= 54) slug else {
        "b64_" + Base64.getUrlEncoder().withoutPadding().encodeToString(skillName.toByteArray(Charsets.UTF_8))
    }
    return candidate.take(54)
}

private fun summarizeTarget(character: Character, target: SparkTargetSpec): String = when (target.kind) {
    TargetKind.FIELD -> when (target.key) {
        "name" -> character.name
        "race" -> character.race
        "occupation" -> character.occupation
        "money" -> character.money.toString()
        "life", "sanity", "arcane", "energy", "destiny", "exhaustion", "corruption" -> {
            val res = character.resourceByKey(target.key)
            "${res.current}/${res.maximum}"
        }
        else -> readTargetJson(character, target)
    }
    else -> readTargetJson(character, target)
}

private val safeWireIdRegex = Regex("^[A-Za-z0-9_.:=-]{1,110}$")

fun encodeWireElementId(prefix: String, rawId: String): String {
    val clean = if (rawId.matches(safeWireIdRegex) && !rawId.startsWith("b64:")) {
        rawId
    } else {
        "b64:" + Base64.getUrlEncoder().withoutPadding().encodeToString(rawId.toByteArray(Charsets.UTF_8))
    }
    return "${prefix}_$clean"
}

fun decodeWireElementId(prefix: String, wireItemId: String): String {
    val suffix = wireItemId.removePrefix("${prefix}_")
    return if (suffix.startsWith("b64:")) {
        runCatching {
            String(Base64.getUrlDecoder().decode(suffix.removePrefix("b64:")), Charsets.UTF_8)
        }.getOrDefault(suffix)
    } else {
        suffix
    }
}
