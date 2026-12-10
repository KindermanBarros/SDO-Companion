package com.kinderman.sdo.presentation.character

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CharacterSheetPagerTest {
    @Test
    fun `mystic page is immediately to the right of powers`() {
        val pages = SheetPage.entries
        val powersIndex = pages.indexOf(SheetPage.POWERS)

        assertEquals(SheetPage.MYSTIC, pages[powersIndex + 1])
    }

    @Test
    fun `inventory page is immediately to the right of mystic`() {
        val pages = SheetPage.entries
        val mysticIndex = pages.indexOf(SheetPage.MYSTIC)

        assertEquals(SheetPage.INVENTORY, pages[mysticIndex + 1])
    }

    @Test
    fun `sheet pages do not expose standalone divine tab`() {
        assertFalse(SheetPage.entries.any { it.name == "DIVINE" })
    }

    @Test
    fun `conceptual deity tabs start with essence acts and passives`() {
        val entries = SheetPage.entries
        assertEquals(SheetPage.DIVINE_ESSENCE, entries[0])
        assertEquals(SheetPage.DIVINE_ACTS_LINKS, entries[1])
        assertEquals(SheetPage.DIVINE_PASSIVES, entries[2])
    }
}
