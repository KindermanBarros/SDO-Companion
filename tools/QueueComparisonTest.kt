package com.kinderman.sdo.data.sync

import com.kinderman.sdo.domain.model.OperationType
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import org.junit.Assert.assertEquals
import org.junit.Test

/** Counts pending operations before any network transfer. */
class QueueComparisonTest {
    @Test
    fun fiveThenTwoIndependentFields() {
        val fields = listOf("name", "race", "subRace", "occupation", "height", "age", "sex")
        val targets = fields.map { SparkTargetSpec(TargetKind.FIELD, key = it, op = TargetOp.SET, valueJson = "\"edited\"") }
        compare(targets, 1)
    }

    @Test
    fun itemFieldRetainsSmallerBudget() {
        val fields = listOf("name", "race", "subRace", "occupation", "height")
        val targets = fields.map { SparkTargetSpec(TargetKind.FIELD, key = it, op = TargetOp.SET, valueJson = "\"edited\"") }
        compare(targets + SparkTargetSpec(TargetKind.ITEM_FIELD, itemId = "item", key = "quantity", op = TargetOp.SET, valueJson = "2"), 2)
    }

    private fun compare(targets: List<SparkTargetSpec>, expected: Int) {
        val pending = SheetIntent("first", "owner", "hero", OperationType.PATCH_FIELDS, "field:name", targets.take(5))
        val batch = SparkOperationBatch("second", pending.type, targets.drop(5), emptyList(), "")
        val plan = coalesceOrChainBatches(
            batches = listOf(batch),
            existingIntents = listOf(pending),
            accountId = "owner",
            sheetId = "hero",
            workingHeads = pending.targets.associate { it.canonicalTargetKey() to pending.operationId },
            unsentEdits = setOf(pending.operationId),
            createOpId = null,
            now = 1L,
        )
        val queue = (listOf(pending) + plan.upserts).associateBy { it.operationId } - plan.deletedIds
        println("Queue comparison: targets=${targets.size}, operations=${queue.size}")
        assertEquals(targets, queue.values.flatMap { it.targets })
        assertEquals(expected, queue.size)
    }
}
