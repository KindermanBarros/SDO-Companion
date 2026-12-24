package com.kinderman.sdo.data.sync

import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.model.AccountSheetSnapshot
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.SheetIntent
import com.kinderman.sdo.domain.model.TargetKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetEditProjectionTest {
    private val sheet = Character(id = "hero", ownerId = "player")
    private val snapshot = AccountSheetSnapshot("player", sheet.id, confirmedCharacter = sheet)

    private fun changes(before: Character, after: Character, pending: List<SheetIntent> = emptyList()): List<SheetIntent> {
        val revisions = pending.flatMap { it.targets }.associate { it.canonicalTargetKey() to it.nextRevision }
        return SparkWireCodec.buildOperationBatches(
            before.toRecord(), after.toRecord(), "save-${pending.size}", "player", revisions,
        ).map { batch ->
            SheetIntent(
                batch.operationId, "player", sheet.id, batch.type,
                batch.targets.first().canonicalTargetKey(), batch.targets,
            )
        }
    }

    @Test
    fun packedAbilityRemainsEditableBeforeAcknowledgment() {
        val examples = mapOf(
            AbilityKind.POWER to AbilityCost.PowerCost(3),
            AbilityKind.SPELL to AbilityCost.SpellCost(),
            AbilityKind.RUNE to AbilityCost.RuneCost(),
            AbilityKind.ASH to AbilityCost.AshCost(),
        )
        for ((kind, cost) in examples) {
            val ability = Ability(id = "internal-id", kind = kind, name = "Nova habilidade", cost = cost, effect = "Initial")
            val initial = changes(sheet, sheet.copy(abilities = listOf(ability)))
            val local = projectReplay(snapshot, initial).projectedCharacter
            assertEquals(ability, local.abilities.single())
            val updated = ability.copy(name = "Edited", revision = 2)
            val next = changes(local, local.copy(abilities = listOf(updated)), initial)
            val result = projectReplay(snapshot, initial + next)
            assertTrue(result.conflicts.isEmpty())
            assertEquals(updated, result.projectedCharacter.abilities.single())
        }
    }

    @Test
    fun addingSeveralItemsKeepsPackedMetadataWithItsParent() {
        val items = List(4) { InventoryItem(id = "i-$it", name = "Item $it", quantity = 1, acquiredAt = 10L) }
        val pending = changes(sheet, sheet.copy(inventory = items))
        val roots = pending.flatMap { it.targets }.filter { it.kind == TargetKind.ITEM && it.itemId.startsWith("inv_") }
        assertEquals(items.size, roots.size)
        for (root in roots) {
            val batch = pending.single { root in it.targets }
            assertTrue(batch.targets.any { it.itemId == root.itemId && it.key == "meta" })
        }
        val replay = projectReplay(snapshot, pending)
        assertTrue(replay.conflicts.isEmpty())
        assertEquals(items.map { it.name }, replay.projectedCharacter.inventory.map { it.name })
    }
}
