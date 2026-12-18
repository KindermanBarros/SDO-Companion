package com.kinderman.sdo.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EquipmentOperationsTest {

    @Test
    fun wearingAndStoringItemSynchronizesBodyStateAndLegacyBodyRegions() {
        val armor = CustomItemSpec(
            name = "Couraça de Aço",
            category = CanonicalItemCategory.ARMOR,
            targetRegions = setOf(BodyRegionSlot.Torso, BodyRegionSlot.ArmLeft, BodyRegionSlot.ArmRight),
            pg = 2,
            pl = 3,
            agilityLimit = 3,
        ).toInventoryItem()
        val initial = Character(inventory = listOf(armor))

        val worn = initial.wearInventoryItem(armor.id)
        val loadout = worn.equipmentLoadout()

        assertEquals(InventoryState.EQUIPPED, worn.inventory.single().inventoryState)
        assertEquals(
            listOf(BodyRegionSlot.Torso, BodyRegionSlot.ArmLeft, BodyRegionSlot.ArmRight),
            loadout.wornRegionsOf(armor.id),
        )
        assertEquals(2, worn.equippedGeneralProtection)
        assertEquals(3, worn.localProtection(worn.canonicalBodyState().region(BodyRegionSlot.Torso)))
        assertEquals(3, worn.localProtection(worn.bodyRegions.first { it.name == "Torso" }))

        val stored = worn.withItemInventoryState(armor.id, InventoryState.STORED)
        assertEquals(InventoryState.STORED, stored.inventory.single().inventoryState)
        assertTrue(stored.equipmentLoadout().wornRegionsOf(armor.id).isEmpty())
        assertTrue(stored.bodyRegions.all { armor.id !in it.equippedItemIds })
        assertTrue(stored.canonicalBodyState().regions.all { region -> region.equippedItemIds.none { it.value == armor.id } })
    }

    @Test
    fun wieldingDifferentiatesLeftRightAndTwoHandsWithoutConflictingWithWornGauntlets() {
        val gauntlets = CustomItemSpec(
            name = "Manoplas",
            category = CanonicalItemCategory.ARMOR,
            targetRegions = setOf(BodyRegionSlot.HandLeft, BodyRegionSlot.HandRight),
            pl = 2,
        ).toInventoryItem()
        val sword = CustomItemSpec(
            name = "Espada Curta",
            category = CanonicalItemCategory.GENERIC_WEAPON,
            handsRequired = 1,
            attackBonus = 1,
        ).toInventoryItem()
        val dagger = CustomItemSpec(
            name = "Adaga",
            category = CanonicalItemCategory.GENERIC_WEAPON,
            handsRequired = 1,
        ).toInventoryItem()
        val greatsword = CustomItemSpec(
            name = "Montante Customizada",
            category = CanonicalItemCategory.GENERIC_WEAPON,
            handsRequired = 2,
        ).toInventoryItem()

        val armed = Character(inventory = listOf(gauntlets, sword, dagger, greatsword))
            .wearInventoryItem(gauntlets.id)
            .wieldInventoryItem(sword.id, WieldHandSelection.RIGHT, replaceOccupied = true)
            .wieldInventoryItem(dagger.id, WieldHandSelection.LEFT, replaceOccupied = true)

        val dualLoadout = armed.equipmentLoadout()
        assertEquals(sword.id, dualLoadout.wieldedIn(BodyRegionSlot.HandRight)?.id)
        assertEquals(dagger.id, dualLoadout.wieldedIn(BodyRegionSlot.HandLeft)?.id)
        assertEquals(listOf(gauntlets.id), dualLoadout.wornIn(BodyRegionSlot.HandRight).map(InventoryItem::id))
        assertEquals(listOf(gauntlets.id), dualLoadout.wornIn(BodyRegionSlot.HandLeft).map(InventoryItem::id))

        val twoHanded = armed.wieldInventoryItem(greatsword.id, WieldHandSelection.BOTH, replaceOccupied = true)
        val twoHandedLoadout = twoHanded.equipmentLoadout()
        assertEquals(greatsword.id, twoHandedLoadout.wieldedIn(BodyRegionSlot.HandLeft)?.id)
        assertEquals(greatsword.id, twoHandedLoadout.wieldedIn(BodyRegionSlot.HandRight)?.id)
        assertEquals(InventoryState.STORED, twoHanded.inventory.first { it.id == sword.id }.inventoryState)
        assertEquals(InventoryState.STORED, twoHanded.inventory.first { it.id == dagger.id }.inventoryState)
        // Gauntlets remain worn!
        assertEquals(InventoryState.EQUIPPED, twoHanded.inventory.first { it.id == gauntlets.id }.inventoryState)
    }

    @Test
    fun shieldOnBackDoesNotActivatePgOrDisplaceTorsoArmorUntilWielded() {
        val armor = CustomItemSpec(
            name = "Gibão",
            category = CanonicalItemCategory.ARMOR,
            targetRegions = setOf(BodyRegionSlot.Torso),
            pg = 1,
            pl = 2,
        ).toInventoryItem()
        val shield = CustomItemSpec(
            name = "Escudo Redondo",
            category = CanonicalItemCategory.SHIELD,
            pg = 2,
            handsRequired = 1,
        ).toInventoryItem()

        val withShieldOnBack = Character(inventory = listOf(armor, shield))
            .wearInventoryItem(armor.id)
            .wearShieldOnBack(shield.id)

        val backLoadout = withShieldOnBack.equipmentLoadout()
        assertTrue(backLoadout.isWornOnBack(withShieldOnBack.inventory.first { it.id == shield.id }))
        assertNull(backLoadout.wieldedIn(BodyRegionSlot.HandLeft))
        assertNull(backLoadout.wieldedIn(BodyRegionSlot.HandRight))
        assertEquals(1, withShieldOnBack.equippedGeneralProtection)
        assertEquals(InventoryState.EQUIPPED, withShieldOnBack.inventory.first { it.id == armor.id }.inventoryState)

        val wieldedShield = withShieldOnBack.wieldInventoryItem(shield.id, WieldHandSelection.LEFT, replaceOccupied = true)
        val wieldedLoadout = wieldedShield.equipmentLoadout()
        assertFalse(wieldedLoadout.isWornOnBack(wieldedShield.inventory.first { it.id == shield.id }))
        assertEquals(shield.id, wieldedLoadout.wieldedIn(BodyRegionSlot.HandLeft)?.id)
        assertEquals(3, wieldedShield.equippedGeneralProtection)
        assertEquals(InventoryState.EQUIPPED, wieldedShield.inventory.first { it.id == armor.id }.inventoryState)
    }

    @Test
    fun unequippingFromBodyWithoutBackpackFallsBackToStoredAndDamageClearsBodyState() {
        val helm = CustomItemSpec(
            name = "Elmo",
            category = CanonicalItemCategory.ARMOR,
            targetRegions = setOf(BodyRegionSlot.Head),
            durabilityCurrent = 1,
            durabilityMax = 1,
            pg = 1,
            pl = 2,
        ).toInventoryItem()

        val worn = Character(inventory = listOf(helm)).equipItems(0, setOf(helm.id))
        val unequipped = worn.equipItems(0, emptySet())
        assertEquals(InventoryState.STORED, unequipped.inventory.single().inventoryState)

        val broken = worn
            .damageInventoryItem(helm.id, 1) // Scrap
            .damageInventoryItem(helm.id, 1) // Broken
        assertTrue(broken.inventory.single().isBroken)
        assertTrue(broken.canonicalBodyState().region(BodyRegionSlot.Head).equippedItemIds.isEmpty())
        assertTrue(broken.bodyRegions.first { it.name == "Cabeça" }.equippedItemIds.isEmpty())
    }

    @Test
    fun legacyRegionParserAvoidsPeitoralFootFalsePositiveAndCustomSpecPreservesAllFields() {
        assertEquals(listOf(BodyRegionSlot.Torso), EquipmentRegions.parseLegacyRegionText("Peitoral reforçado"))
        assertEquals(
            listOf(BodyRegionSlot.FootLeft, BodyRegionSlot.FootRight),
            EquipmentRegions.parseLegacyRegionText("Pés"),
        )

        val created = CustomItemSpec(
            name = "Rifle Artesanal",
            category = CanonicalItemCategory.GENERIC_WEAPON,
            handsRequired = 2,
            attackBonus = 2,
            damageBonus = 3,
            range = 45,
            durabilityCurrent = 4,
            durabilityMax = 4,
            enhancementSlots = 2,
        ).toInventoryItem()

        assertEquals(2, created.handsRequired())
        assertEquals(45, created.range)
        assertEquals(2, created.enhancementSlots)

        val roundTripped = CustomItemSpec.fromItem(created).copy(range = 60, handsRequired = 1).toInventoryItem(created)
        assertEquals(created.id, roundTripped.id)
        assertEquals(60, roundTripped.range)
        assertEquals(1, roundTripped.handsRequired())
    }

    @Test
    fun personalNotesKeepCreationAndNaturalOrderAfterDecoding() {
        val first = PersonalNote(id = nextPersonalNoteId(emptyList(), nowMs = 1_700_000_000_000L), title = "Registro Pessoal 1")
        val second = PersonalNote(id = nextPersonalNoteId(listOf(first), nowMs = 1_700_000_000_000L), title = "Registro Pessoal 2")
        val third = PersonalNote(id = nextPersonalNoteId(listOf(first, second), nowMs = 1_700_000_000_000L), title = "Registro Pessoal 10")
        val legacyTwo = PersonalNote(id = "zzzz-legacy", title = "Registro Pessoal 2")
        val legacyTen = PersonalNote(id = "aaaa-legacy", title = "Registro Pessoal 10")

        assertEquals(listOf(first.id, second.id, third.id), sortPersonalNotes(listOf(third, first, second)).map(PersonalNote::id))
        assertEquals(listOf(legacyTwo.id, legacyTen.id), sortPersonalNotes(listOf(legacyTen, legacyTwo)).map(PersonalNote::id))
    }
}
