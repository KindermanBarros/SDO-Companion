package com.kinderman.sdo.data.local

import com.kinderman.sdo.data.sync.SparkWireCodec
import com.kinderman.sdo.domain.catalog.AchievementCatalog
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.AchievementCodec
import com.kinderman.sdo.domain.model.CharacterAchievements
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class AchievementCodecTest {
    @Test fun customAwardAndAdornPersistThroughRoomRecordAndSpark() {
        val custom = AchievementCatalog.entries.first().copy(id = "custom-test", credit = "")
        val state = CharacterAchievements().create(custom).award(custom.id, "player", 123).feature(custom.id)
        val character = Character(id = "sheet", ownerId = "player", achievements = state)
        val record = character.toRecord()
        assertEquals(state, record.toDomain().achievements)
        assertEquals(state, SparkWireCodec.fromSparkDocuments(SparkWireCodec.toSparkDocuments(record)).toDomain().achievements)
    }
    @Test fun blankMalformedAndOversizedPayloadsDefaultSafely() {
        listOf("", "{}broken", "x".repeat(240_001)).forEach {
            assertEquals(CharacterAchievements(), AchievementCodec.decode(it))
        }
    }
}
