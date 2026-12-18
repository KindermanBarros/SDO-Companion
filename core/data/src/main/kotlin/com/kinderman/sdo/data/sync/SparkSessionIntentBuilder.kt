package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.EffectOperation
import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SessionCommand
import com.kinderman.sdo.domain.model.SessionOperationType
import com.kinderman.sdo.domain.model.SessionResource
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SheetIntentStatus
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.resourceMaximum
import com.kinderman.sdo.domain.model.resourceValue
import com.kinderman.sdo.domain.model.validateAtomicSparkActionBudget

internal data class SessionIntentBuildRequest(
    val accountId: String,
    val before: Character,
    val after: Character,
    val command: SessionCommand,
    val working: WorkingRevisionState,
    val createdAt: Long,
)

internal class SparkSessionIntentBuilder {
    private val plainGson get() = SparkSyncEngineState.plainGson

    fun buildSessionIntent(request: SessionIntentBuildRequest): SheetIntent? {
        if (request.command.type in DELTA_FAST_PATH_TYPES) {
            buildSingleDeltaIntent(request)?.let { return it }
        }
        val batches = SparkWireCodec.buildOperationBatches(
            before = request.before.toRecord(),
            after = request.after.toRecord(),
            operationIdPrefix = request.command.idempotencyKey,
            actorUid = request.accountId,
            existingRevisions = request.working.fieldRevisions,
            sheetRevision = request.working.sheetRevision,
            updatedAt = request.createdAt,
        )
        if (batches.isEmpty()) return null
        val allTargets = batches.flatMap { it.targets }
        if (request.command.type in PATCH_FIELD_SESSION_TYPES && allTargets.all { it.kind == TargetKind.FIELD }) {
            return buildFieldPatchSessionIntent(request, allTargets)
        }
        return buildMultiEffectSessionIntent(request, allTargets)
    }

    private fun buildSingleDeltaIntent(request: SessionIntentBuildRequest): SheetIntent? {
        val deltaTarget = buildSingleDeltaTarget(request.before, request.after, request.command, request.working)
            ?: return null
        val key = deltaTarget.canonicalTargetKey()
        return SheetIntent(
            operationId = request.command.idempotencyKey,
            accountId = request.accountId,
            sheetId = request.before.id,
            type = OperationType.ADJUST_RESOURCE,
            targetKey = key,
            targets = listOf(deltaTarget),
            dependsOnOperationId = request.working.targetHeads[key] ?: request.working.pendingCreateOpId,
            baseRevision = deltaTarget.expectedRevision,
            baseValueJson = deltaTarget.baseValueJson.orEmpty(),
            desiredPayloadJson = "",
            status = SheetIntentStatus.PENDING,
            createdAt = request.createdAt,
            updatedAt = request.createdAt,
        )
    }

    private fun buildFieldPatchSessionIntent(
        request: SessionIntentBuildRequest,
        allTargets: List<SparkTargetSpec>,
    ): SheetIntent {
        val first = allTargets.first()
        return SheetIntent(
            operationId = request.command.idempotencyKey,
            accountId = request.accountId,
            sheetId = request.before.id,
            type = OperationType.PATCH_FIELDS,
            targetKey = first.canonicalTargetKey(),
            targets = allTargets,
            dependsOnOperationId = request.working.targetHeads[first.canonicalTargetKey()]
                ?: request.working.pendingCreateOpId,
            baseRevision = first.expectedRevision,
            baseValueJson = first.baseValueJson.orEmpty(),
            desiredPayloadJson = "",
            status = SheetIntentStatus.PENDING,
            createdAt = request.createdAt,
            updatedAt = request.createdAt,
        )
    }

    private fun buildMultiEffectSessionIntent(
        request: SessionIntentBuildRequest,
        allTargets: List<SparkTargetSpec>,
    ): SheetIntent {
        // Atomic multi-effect session actions must fit within a single Spark transaction budget!
        validateAtomicSparkActionBudget(allTargets, request.command.label.ifBlank { request.command.type.name })
        val isItemConsume = request.command.type == SessionOperationType.ITEM_CONSUME ||
            request.command.effectOperation is EffectOperation.ConsumeItemState
        val upgraded = allTargets.map { target ->
            upgradeSessionTarget(target, isItemConsume, request.before, request.after)
        }
        val orderedTargets = if (isItemConsume) prioritizeConsumedItemTargets(upgraded) else upgraded
        val dep = orderedTargets.firstNotNullOfOrNull { request.working.targetHeads[it.canonicalTargetKey()] }
            ?: request.working.pendingCreateOpId
        val opType = if (isItemConsume) OperationType.ITEM_CONSUME else OperationType.SESSION_ACTION
        return SheetIntent(
            operationId = request.command.idempotencyKey,
            accountId = request.accountId,
            sheetId = request.before.id,
            type = opType,
            targetKey = orderedTargets.first().canonicalTargetKey(),
            targets = orderedTargets,
            dependsOnOperationId = dep,
            baseRevision = orderedTargets.first().expectedRevision,
            baseValueJson = orderedTargets.first().baseValueJson.orEmpty(),
            desiredPayloadJson = buildSessionActionPayload(request.before, request.command),
            status = SheetIntentStatus.PENDING,
            createdAt = request.createdAt,
            updatedAt = request.createdAt,
        )
    }

    private fun upgradeSessionTarget(
        target: SparkTargetSpec,
        isItemConsume: Boolean,
        before: Character,
        after: Character,
    ): SparkTargetSpec = when {
        isItemConsume && target.kind == TargetKind.ITEM_FIELD && target.key in QUANTITY_FIELD_KEYS ->
            upgradeItemConsumeTarget(target)
        target.kind == TargetKind.FIELD && target.key == "money" ->
            upgradeMoneyDeltaTarget(target)
        target.kind == TargetKind.FIELD && target.key in RESOURCE_DELTA_FIELD_KEYS ->
            upgradeResourceDeltaTarget(target, before, after)
        else -> target
    }

    private fun upgradeItemConsumeTarget(target: SparkTargetSpec): SparkTargetSpec {
        val prevMap = jsonToPlainValue(target.baseValueJson) as? Map<*, *>
        val nextMap = jsonToPlainValue(target.valueJson) as? Map<*, *>
        val prevQty = if (prevMap != null) asInt(prevMap["quantity"]) else asInt(jsonToPlainValue(target.baseValueJson))
        val nextQty = if (nextMap != null) asInt(nextMap["quantity"]) else asInt(jsonToPlainValue(target.valueJson))
        return if (prevQty != null && nextQty != null && nextQty < prevQty) {
            target.copy(op = TargetOp.DELTA, delta = nextQty - prevQty, minValue = 0)
        } else {
            target
        }
    }

    private fun upgradeMoneyDeltaTarget(target: SparkTargetSpec): SparkTargetSpec {
        val prevVal = asInt(jsonToPlainValue(target.baseValueJson))
        val nextVal = asInt(jsonToPlainValue(target.valueJson))
        return if (prevVal != null && nextVal != null) {
            target.copy(op = TargetOp.DELTA, delta = nextVal - prevVal, minValue = 0, maxValue = Int.MAX_VALUE)
        } else {
            target
        }
    }

    private fun upgradeResourceDeltaTarget(
        target: SparkTargetSpec,
        before: Character,
        after: Character,
    ): SparkTargetSpec {
        val prevMap = jsonToPlainValue(target.baseValueJson) as? Map<*, *>
        val nextMap = jsonToPlainValue(target.valueJson) as? Map<*, *>
        val prevCur = asInt(prevMap?.get("current"))
        val nextCur = asInt(nextMap?.get("current"))
        val prevMax = asInt(prevMap?.get("maximum"))
        val nextMax = asInt(nextMap?.get("maximum"))
        if (prevCur == null || nextCur == null || prevMax != nextMax) return target
        val sessionRes = SessionResource.entries.firstOrNull { it.name.equals(target.key, ignoreCase = true) }
        val computedMax = when {
            target.key == "corruption" -> 100
            sessionRes != null -> maxOf(before.resourceMaximum(sessionRes), after.resourceMaximum(sessionRes), nextMax ?: 0)
            else -> nextMax ?: Int.MAX_VALUE
        }
        return target.copy(
            op = TargetOp.DELTA,
            delta = nextCur - prevCur,
            minValue = 0,
            maxValue = computedMax,
        )
    }

    private fun prioritizeConsumedItemTargets(upgraded: List<SparkTargetSpec>): List<SparkTargetSpec> {
        val consumed = upgraded.filter(::isConsumedItemQuantityDelta)
        val rest = upgraded.filterNot { it in consumed }
        return consumed + rest
    }

    private fun isConsumedItemQuantityDelta(target: SparkTargetSpec): Boolean {
        val isQtyField = target.kind == TargetKind.ITEM_FIELD && target.key in QUANTITY_FIELD_KEYS
        return isQtyField && target.op == TargetOp.DELTA && (target.delta ?: 0) < 0
    }

    private fun buildSessionActionPayload(before: Character, command: SessionCommand): String {
        val abilityItemId = if (command.type == SessionOperationType.ABILITY_USE) {
            val id = command.targetId
            when {
                before.powers.any { it.id == id } -> "pow_$id"
                before.mysticAbilities.any { it.id == id } -> "mys_$id"
                else -> "abil_$id"
            }
        } else {
            ""
        }
        return plainGson.toJson(
            mapOf(
                "actionType" to command.type.name,
                "abilityItemId" to abilityItemId,
                "costResource" to command.resource?.name?.lowercase().orEmpty(),
            ),
        )
    }

    private fun buildSingleDeltaTarget(
        before: Character,
        after: Character,
        command: SessionCommand,
        working: WorkingRevisionState,
    ): SparkTargetSpec? = if (command.type == SessionOperationType.MONEY) {
        buildMoneyDeltaTarget(before, after, working)
    } else {
        buildResourceDeltaTarget(before, after, command, working)
    }

    private fun buildMoneyDeltaTarget(
        before: Character,
        after: Character,
        working: WorkingRevisionState,
    ): SparkTargetSpec? {
        val delta = after.money - before.money
        if (delta == 0) return null
        val rev = working.fieldRevisions["field:money"] ?: 0L
        return SparkTargetSpec(
            kind = TargetKind.FIELD,
            key = "money",
            op = TargetOp.DELTA,
            expectedRevision = rev,
            nextRevision = rev + 1L,
            delta = delta,
            baseValueJson = before.money.toString(),
            minValue = 0,
            maxValue = Int.MAX_VALUE,
        )
    }

    private fun buildResourceDeltaTarget(
        before: Character,
        after: Character,
        command: SessionCommand,
        working: WorkingRevisionState,
    ): SparkTargetSpec? {
        val resource = command.resource
            ?: if (command.type == SessionOperationType.DESTINY) SessionResource.DESTINY else return null
        val key = resource.name.lowercase()
        val beforeRes = before.resourceValue(resource)
        val afterRes = after.resourceValue(resource)
        val delta = afterRes.current - beforeRes.current
        if (beforeRes.maximum != afterRes.maximum || delta == 0) return null
        val rev = working.fieldRevisions["field:$key"] ?: 0L
        return SparkTargetSpec(
            kind = TargetKind.FIELD,
            key = key,
            op = TargetOp.DELTA,
            expectedRevision = rev,
            nextRevision = rev + 1L,
            delta = delta,
            baseValueJson = plainGson.toJson(
                mapOf(
                    "current" to beforeRes.current,
                    "maximum" to beforeRes.maximum,
                    "adjustment" to beforeRes.adjustment,
                ),
            ),
            minValue = 0,
            maxValue = before.resourceMaximum(resource).coerceAtLeast(afterRes.maximum),
        )
    }

    companion object {
        private val QUANTITY_FIELD_KEYS = setOf("quantity", "stack")
        private val RESOURCE_DELTA_FIELD_KEYS = setOf(
            "life",
            "sanity",
            "arcane",
            "energy",
            "destiny",
            "exhaustion",
            "corruption",
        )
        private val DELTA_FAST_PATH_TYPES = setOf(
            SessionOperationType.MONEY,
            SessionOperationType.HEAL,
            SessionOperationType.RESOURCE,
            SessionOperationType.DESTINY,
        )
        private val PATCH_FIELD_SESSION_TYPES = setOf(
            SessionOperationType.RESOURCE,
            SessionOperationType.HEAL,
            SessionOperationType.DESTINY,
        )
    }
}
