package com.kinderman.sdo.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CanonicalAbilityEditsTest {
    @Test
    fun mechanicalEditIncrementsCurrentRevisionAndKeepsNonMechanicalState() {
        val current = ability().copy(revision = 4, favorite = true, available = false)
        val other = ability("other")
        val sheet = Character(abilities = listOf(other, current))
        val replacement = ability().copy(name = "Edited", revision = 1)

        val result = sheet.withUpdatedCanonicalAbility(replacement)

        assertEquals(listOf(other, current.copy(name = "Edited", revision = 5)), result.abilities)
    }

    @Test
    fun publishedMechanicsCannotBeEditedButTheirFavoriteCanBeToggled() {
        val published = ability().copy(definition = CatalogReference(AbilityCatalogId("catalog"), 1))
        val sheet = Character(abilities = listOf(published))

        assertSame(sheet, sheet.withUpdatedCanonicalAbility(published.copy(name = "Not allowed")))
        assertEquals(
            listOf(published.copy(favorite = true)),
            sheet.withCanonicalAbilityFavoriteToggled(published.id).abilities,
        )
    }

    @Test
    fun racialAbilityMechanicsCannotBeEdited() {
        val racial = ability().copy(source = Source.race(RaceId.Elfo))
        val sheet = Character(abilities = listOf(racial))

        assertSame(sheet, sheet.withUpdatedCanonicalAbility(racial.copy(name = "Not allowed")))
    }

    @Test
    fun noOpOrMissingAbilityDoesNotRewriteSheet() {
        val current = ability()
        val sheet = Character(abilities = listOf(current))

        assertSame(sheet, sheet.withUpdatedCanonicalAbility(current))
        assertSame(sheet, sheet.withUpdatedCanonicalAbility(ability("missing")))
        assertSame(sheet, sheet.withCanonicalAbilityFavoriteToggled("missing"))
    }

    @Test
    fun favoriteCanBeToggledOnAnAbilityFromTheLegacyPowerList() {
        val legacy = Power(id = "legacy", name = "Legacy", sourceId = "manual-entry")
        val sheet = Character(powers = listOf(legacy))

        val updated = sheet.withCanonicalAbilityFavoriteToggled(legacy.id)

        assertTrue(updated.allCanonicalAbilitiesSafely().single().favorite)
        assertEquals(listOf(legacy), updated.powers)
    }

    private fun ability(id: String = "power") =
        Ability(id = id, name = "Power", kind = AbilityKind.POWER, cost = AbilityCost.PowerCost())
}
