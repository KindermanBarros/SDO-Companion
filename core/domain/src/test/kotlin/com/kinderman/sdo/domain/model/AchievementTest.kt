package com.kinderman.sdo.domain.model

import com.kinderman.sdo.domain.catalog.AchievementCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AchievementTest {
    @Test fun catalogHasTwentyValidUniqueEntriesPerRarity() {
        val entries = AchievementCatalog.entries
        assertEquals(100, entries.size)
        AchievementRarity.entries.forEach { rarity ->
            assertEquals(20, entries.count { it.rarity == rarity })
        }
        assertEquals(100, entries.map { it.id }.distinct().size)
        assertEquals(100, entries.map { it.name }.distinct().size)
        assertTrue(entries.all { it.isValid() && it.credit.contains("CC BY 3.0") })
        assertEquals("Sobreviva à primeira noite", entries.first().description)
    }

    @Test fun selfAndGmAwardsAreIdempotentAndPerSheet() {
        val first = CharacterAchievements().award("one", "player", 1).award("one", "gm", 2)
        assertEquals(1, first.awards.size)
        assertEquals("player", first.awards.single().awardedBy)
        assertEquals(0, CharacterAchievements().awards.size)
        assertEquals("two", first.award("two", "gm", 3).awards.last().achievementId)
    }

    @Test fun onlyEarnedIconsCanBeFeaturedAndRemoved() {
        assertThrows(IllegalArgumentException::class.java) { CharacterAchievements().feature("locked") }
        val state = CharacterAchievements().award("earned", "player", 1).feature("earned")
        assertEquals("earned", state.featuredId)
        assertNull(state.feature(null).featuredId)
    }

    @Test fun customRequiresNameDescriptionAndIcon() {
        val entry = Achievement("custom-1", "Nome", "Descrição", AchievementIcon(listOf("M0 0L1 1Z")))
        assertEquals(entry, CharacterAchievements().create(entry).custom.single())
        assertThrows(IllegalArgumentException::class.java) { CharacterAchievements().create(entry.copy(name = " ")) }
        assertThrows(IllegalArgumentException::class.java) { CharacterAchievements().create(entry.copy(description = "")) }
        assertThrows(IllegalArgumentException::class.java) { CharacterAchievements().create(entry.copy(icon = AchievementIcon(emptyList()))) }
    }
}
