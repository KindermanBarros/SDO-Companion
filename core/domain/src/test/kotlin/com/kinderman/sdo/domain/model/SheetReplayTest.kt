package com.kinderman.sdo.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetReplayTest {
    private val sheet = Character(id = "hero", ownerId = "owner", name = "Remote", life = ResourceValue(8, 10))
    private val snapshot = AccountSheetSnapshot("owner", sheet.id, confirmedCharacter = sheet)
    private val rename = SparkTargetSpec(TargetKind.FIELD, key = "name", op = TargetOp.SET, valueJson = "\"Local\"")
    private val damage = SparkTargetSpec(TargetKind.FIELD, key = "life", op = TargetOp.DELTA, delta = -2)

    private fun edit(id: String, vararg changes: SparkTargetSpec) = SheetIntent(
        operationId = id,
        accountId = "owner",
        sheetId = sheet.id,
        type = OperationType.PATCH_FIELDS,
        targetKey = changes.first().canonicalTargetKey(),
        targets = changes.toList(),
    )

    @Test
    fun queuedWorkIsNotATransfer() {
        val queue = listOf(edit("a", rename))
        assertEquals("CI failure probe", 2, queue.toSyncStatus().pendingCount)
        assertFalse(queue.toSyncStatus().isSyncing)
        assertTrue(queue.toSyncStatus(isSyncing = true).isSyncing)
    }

    @Test
    fun deniedDraftRequiresAttentionWithoutReplayingIt() {
        val draft = edit("a", rename).copy(status = SheetIntentStatus.ACCESS_DENIED)
        val result = applyPendingIntentsOnConfirmed(snapshot, listOf(draft))
        assertEquals(sheet.name, result.projectedCharacter.name)
        assertEquals(draft, result.intents.single())
        assertTrue(result.intents.toSyncStatus().hasActionRequired)
    }

    @Test
    fun independentRevisionDoesNotBlockLocalRename() {
        val remote = snapshot.copy(fieldRevisions = mapOf("field:life" to 3L))
        val result = applyPendingIntentsOnConfirmed(remote, listOf(edit("a", rename)))
        assertEquals("Local", result.projectedCharacter.name)
        assertEquals(sheet.life, result.projectedCharacter.life)
        assertTrue(result.conflicts.isEmpty())
    }

    @Test
    fun staleNameRollsBackGroupedDeltaAndPausesDependentEdit() {
        val remote = snapshot.copy(fieldRevisions = mapOf("field:name" to 1L))
        val child = edit("b", damage).copy(dependsOnOperationId = "a")
        val result = applyPendingIntentsOnConfirmed(remote, listOf(edit("a", damage, rename), child))
        assertEquals(1, result.conflicts.size)
        assertEquals(sheet.life, result.projectedCharacter.life)
        assertEquals(sheet.name, result.projectedCharacter.name)
        assertEquals(SheetIntentStatus.CONFLICT, result.intents.first().status)
        assertEquals(SheetIntentStatus.PAUSED_DEPENDENCY, result.intents.last().status)
    }

    @Test
    fun replayFromSameSnapshotCombinesDeltasOnce() {
        val pending = listOf(edit("a", damage), edit("b", damage))
        val first = applyPendingIntentsOnConfirmed(snapshot, pending)
        val second = applyPendingIntentsOnConfirmed(snapshot, first.intents)
        assertEquals(4, first.projectedCharacter.life.current)
        assertEquals(first.projectedCharacter.life, second.projectedCharacter.life)
    }

    @Test
    fun delayedReceiptConfirmsOnlyItsOwnOperation() {
        val sent = edit("a", damage).copy(status = SheetIntentStatus.SENDING)
        val receipt = OperationReceipt("a", "owner", sent.type, payloadHash = sent.payloadHash)
        val result = applyPendingIntentsOnConfirmed(snapshot, listOf(sent, edit("b", damage)), mapOf("a" to receipt))
        assertEquals(6, result.projectedCharacter.life.current)
        assertEquals(SheetIntentStatus.CONFIRMED, result.intents.first().status)
        assertEquals(SheetIntentStatus.PENDING, result.intents.last().status)
    }

    @Test
    fun mismatchedReceiptCannotAcknowledgeAnEdit() {
        val sent = edit("a", damage)
        val receipt = OperationReceipt("a", "owner", sent.type, payloadHash = "other")
        val result = applyPendingIntentsOnConfirmed(snapshot, listOf(sent), mapOf("a" to receipt))
        assertEquals(SheetIntentStatus.REJECTED, result.intents.single().status)
        assertEquals(sheet.life, result.projectedCharacter.life)
    }
}
