package com.kinderman.sdo.data.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AchievementSvgParserTest {
    private fun parse(body: String) = AchievementSvgParser.parse(body.toByteArray())
    @Test fun acceptsBoundedPathSvg() {
        val icon = parse("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M1 1L20 1L10 20Z"/></svg>""")
        assertEquals(1, icon.paths.size)
        assertEquals(24f, icon.viewBox[2])
    }
    @Test fun rejectsScriptEntitiesExternalReferencesAndUnsupportedShapes() {
        listOf("<script>alert(1)</script>", "<image href='https://example.com/i'/>",
            "<path onclick='alert(1)' d='M0 0Z'/>", "<rect width='24' height='24'/>",
            "<g transform='scale(2)'><path d='M0 0Z'/></g>", "<path d='M0 0L1e999 1Z'/>").forEach {
            assertThrows(Exception::class.java) { parse("<svg viewBox='0 0 24 24'>$it</svg>") }
        }
        assertThrows(Exception::class.java) { parse("<!DOCTYPE svg [<!ENTITY x SYSTEM 'file:///secret'>]><svg viewBox='0 0 24 24'>&x;</svg>") }
        assertThrows(Exception::class.java) { parse(" ".repeat(32_769)) }
    }
}
