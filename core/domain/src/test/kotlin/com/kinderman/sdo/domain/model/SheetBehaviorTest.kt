package com.kinderman.sdo.domain.model

import com.kinderman.sdo.domain.policy.CharacterAccessPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SheetBehaviorTest {
    private val sheet = Character(id = "hero", ownerId = "owner")

    @Test
    fun undoAndRedoPreserveAnotherEditorsNoteTitleAndOwnership() {
        val note = PersonalNote("entry", "Before", "Original")
        val base = sheet.copy(personalNotes = listOf(note))
        val local = base.copy(personalNotes = listOf(note.copy(text = "Edited")))
        val remote = base.copy(ownerId = "recipient", personalNotes = listOf(note.copy(title = "Remote")))
        val keys = characterEditKeys(base, local)
        val merged = applyCharacterEditKeys(remote, local, keys)
        val undone = applyCharacterEditKeys(merged, base, keys)
        assertEquals(remote.personalNotes, undone.personalNotes)
        assertEquals("recipient", undone.ownerId)
        val redone = applyCharacterEditKeys(undone, local, keys)
        assertEquals(note.copy(title = "Remote", text = "Edited"), redone.personalNotes.single())
    }

    @Test
    fun changingMaximumPreservesOverflowAndManualAdjustment() {
        val base = sheet.copy(life = ResourceValue(90, 100, 3), progressionLifeBonus = 10)
        val changed = base.copy(progressionLifeBonus = 0).withChangedCeilingsFrom(base)
        assertEquals(base.lifeMaximum - 10, changed.life.maximum)
        assertEquals(90, changed.life.current)
        assertEquals(3, changed.life.adjustment)
    }

    @Test
    fun wieldingAppliesBonusOnceAndStoringRemovesIt() {
        val item = InventoryItem(
            id = "blade",
            quantity = 1,
            durabilityCurrent = 5,
            durabilityMax = 5,
            mechanicalEffects = listOf(ItemEffect("edge", ItemEffectType.ATTACK, 3)),
        )
        fun bonus(state: InventoryState): Int {
            val equipped = sheet.copy(inventory = listOf(item.copy(state = state.storageCode)))
            return EquipmentEffectEngine.resolve(equipped).attackBonus
        }
        assertEquals(0, bonus(InventoryState.BACKPACK))
        assertEquals(3, bonus(InventoryState.WIELDED))
        assertEquals(3, bonus(InventoryState.WIELDED))
        assertEquals(0, bonus(InventoryState.STORED))
    }

    @Test
    fun suppressionAndPaymentDoNotSeverLinks() {
        val links = List(12) { DivineLink(id = "link-$it", active = true) }
        val deity = sheet.copy(destiny = ResourceValue(4, 8), divineRuntime = sheet.divineRuntime.copy(links = links))
        val changed = deity.withPillarSuppression(DivinePillarKind.PRESENCA, 3, sceneOnly = false)
        assertTrue(changed.divineLinkOverloadCost() > 0)
        assertEquals(4, changed.destiny.current)
        assertEquals(links, changed.divineRuntime.links)
        val paid = changed.payDivineCost(4)
        assertEquals(0, paid.destiny.current)
        assertEquals(links, paid.divineRuntime.links)
        assertEquals(paid, paid.payDivineCost(1))
    }

    @Test
    fun campaignEditingDoesNotGrantDeletionOrBypassOwnerLock() {
        val owner = UserSession("owner", "", "", UserRole.USER)
        val other = owner.copy(uid = "other")
        val locked = sheet.copy(lockType = CharacterLock.HISTORIAN)
        assertTrue(CharacterAccessPolicy.canEdit(owner, sheet))
        assertFalse(CharacterAccessPolicy.canEdit(owner, locked))
        assertFalse(CharacterAccessPolicy.canView(other, sheet))
        assertTrue(CharacterAccessPolicy.canEdit(other, sheet, isCampaignHistorian = true))
        assertFalse(CharacterAccessPolicy.canDelete(other, sheet, isCampaignHistorian = true))
        assertTrue(CharacterAccessPolicy.canEdit(other.copy(role = UserRole.ADMIN), locked))
    }
}
