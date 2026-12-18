package com.kinderman.sdo.domain.catalog

import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterDivineAscension
import com.kinderman.sdo.domain.model.DivinePillarKind
import com.kinderman.sdo.domain.model.DivinePillars
import com.kinderman.sdo.domain.model.DivineTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DivineAscensionTemplatesTest {
    @Test
    fun allTemplatesResolveValidPresetsAndCompleteLesserGodFlow() {
        val passiveIds = DivinePassiveCatalog.presets.mapTo(hashSetOf()) { it.id }
        val actIds = DivineDomainActCatalog.presets.mapTo(hashSetOf()) { it.id }
        val unlocked = DivineAscensionCreation.unlockPromotion(Character(id = "char-tpl", name = "Kael"), DivineTier.LESSER_GOD)

        assertTrue(DivineAscensionTemplates.entries.size >= 6)
        DivineAscensionTemplates.entries.forEach { template ->
            assertEquals(DivineAscensionCreation.LESSER_GOD_PILLAR_BUDGET, template.suggestedPillars.totalPoints)
            DivinePillarKind.entries.forEach { pillar ->
                assertTrue(template.suggestedPillars.get(pillar) in 0..4)
            }
            assertTrue(template.starterPassiveIds.size in 2..3)
            assertTrue(template.starterPassiveIds.all { it in passiveIds })
            assertTrue(template.starterActIds.isNotEmpty())
            assertTrue(template.starterActIds.all { it in actIds })

            val applied = DivineAscensionTemplates.applyToDraft(
                draft = DivineAscensionCreation.currentDraft(unlocked),
                template = template,
                targetTier = DivineTier.LESSER_GOD,
            )
            val ready = DivineAscensionCreation.updateDraft(unlocked, applied)
            assertNull("Template ${template.id} should pass step 1", DivineAscensionCreation.validateStep(1, ready))
            assertNull("Template ${template.id} should pass step 2", DivineAscensionCreation.validateStep(2, ready))
            assertNull("Template ${template.id} should pass step 3", DivineAscensionCreation.validateStep(3, ready))
            assertNull("Template ${template.id} should pass review", DivineAscensionCreation.validateStep(4, ready))
        }
    }

    @Test
    fun applyingTemplateForGreaterGodPreservesExistingPermanentPillars() {
        val lesser = Character(
            id = "char-greater",
            name = "Aurelia",
            divineAscension = CharacterDivineAscension(
                tier = DivineTier.LESSER_GOD,
                pillars = DivinePillars(aspecto = 3, dominio = 3, santuario = 1, presenca = 1),
            ),
        )
        val unlocked = DivineAscensionCreation.unlockPromotion(lesser, DivineTier.GREATER_GOD)
        val template = DivineAscensionTemplates.entries.first()

        val applied = DivineAscensionTemplates.applyToDraft(
            draft = DivineAscensionCreation.currentDraft(unlocked),
            template = template,
            targetTier = DivineTier.GREATER_GOD,
            applySuggestedPillars = true,
        )

        assertEquals(lesser.divineAscension.pillars, applied.pillars)
        assertEquals(template.dominio, applied.dominio)
    }

    @Test
    fun pillarGuideProvidesDescriptionsForAllPillarsAndRanks() {
        DivinePillarKind.entries.forEach { pillar ->
            val info = DivinePillarGuide.info(pillar)
            assertTrue(info.shortTitle.isNotBlank())
            assertTrue(info.summary.isNotBlank())
            assertTrue(info.mechanicalImpact.isNotBlank())
            (0..5).forEach { rank ->
                assertTrue(DivinePillarGuide.rankLabel(rank).isNotBlank())
                assertTrue(DivinePillarGuide.rankDescription(pillar, rank).isNotBlank())
            }
        }
        assertNotNull(DivineAscensionTemplates.find(DivineAscensionTemplates.entries.first().id))
    }
}
