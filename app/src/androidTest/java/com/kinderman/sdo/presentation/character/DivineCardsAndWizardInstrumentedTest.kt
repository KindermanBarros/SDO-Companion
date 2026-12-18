package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.BuiltInCatalog
import com.kinderman.sdo.domain.catalog.DivineAscensionTemplates
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterCreationStatus
import com.kinderman.sdo.domain.model.CharacterDivineAscension
import com.kinderman.sdo.domain.model.CharacterDivineRuntime
import com.kinderman.sdo.domain.model.DivineLinkTargetType
import com.kinderman.sdo.domain.model.DivinePassiveCapability
import com.kinderman.sdo.domain.model.DivinePillars
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.model.SpendableResource
import com.kinderman.sdo.domain.model.UserRole
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.presentation.dashboard.DashboardScreen
import com.kinderman.sdo.presentation.library.LibraryScreen
import com.kinderman.sdo.presentation.session.SessionModeScreen
import com.kinderman.sdo.ui.SdoPreferences
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.SdoVisualMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class DivineCardsAndWizardInstrumentedTest(private val mode: SdoVisualMode) {
    @get:Rule
    val compose = createComposeRule()

    private val admin = UserSession("admin", "admin@example.invalid", "Admin", UserRole.ADMIN)
    private val prefix = mode.name.lowercase()

    @Test
    fun deityCardsInDashboardAndLibraryHaveBalancedDimensions() {
        val campaign = Campaign(id = "camp-1", name = "Crônicas de Nulvara", ownerId = admin.uid)
        val deity = Character(
            id = "char-deity",
            name = "Namaris",
            campaignId = campaign.id,
            ownerId = admin.uid,
            destiny = ResourceValue(current = 4, maximum = 5),
            divineAscension = CharacterDivineAscension(
                tier = DivineTier.LESSER_GOD,
                dominio = "Bruma",
                postura = "Preservação",
                santuario = "Ilha Velada",
                tabu = "Jamais trair refugiados.",
                pillars = DivinePillars(1, 3, 2, 2),
                passiveCapabilities = listOf(
                    DivinePassiveCapability(id = "p1", name = "Pulso do Conceito", description = "Sente a bruma."),
                ),
            ),
        )
        val pending = DivineAscensionCreation.unlockPromotion(
            Character(id = "char-pending", name = "Kaelen", race = "Humano", occupation = "Exilado", campaignId = campaign.id, ownerId = admin.uid),
            DivineTier.LESSER_GOD,
        )
        val mortal = Character(id = "char-mortal", name = "Ronan", race = "Anão", occupation = "Ferreiro", campaignId = campaign.id, ownerId = admin.uid)

        compose.setContent {
            SdoTheme(SdoPreferences(visualMode = mode)) {
                Box(Modifier.width(360.dp).height(800.dp)) {
                    DashboardScreen(
                        characters = listOf(deity, pending, mortal),
                        campaigns = listOf(campaign),
                        memberships = emptyList(),
                        campaignInvites = emptyList(),
                        campaignMembers = emptyList(),
                        owners = emptyList(),
                        session = admin,
                        compactCards = false,
                        collapseCampaignCards = true,
                        showArchivedCampaigns = false,
                        invitePreview = null,
                        snackbarHost = {},
                        onAdd = {},
                        onAddToCampaign = { _, _ -> },
                        onLinkCharacter = { _, _ -> },
                        onUnlinkCharacter = {},
                        onOpen = {},
                        onOwnerTransfer = { _, _ -> },
                        onCreateCampaign = { _, _ -> },
                        onArchiveCampaign = { _, _ -> },
                        onDeleteCampaign = {},
                        onLeaveCampaign = {},
                        onPreviewInvite = {},
                        onAcceptInvite = { _, _, _ -> },
                        onDismissInvitePreview = {},
                        onOpenSettings = {},
                        deliveries = emptyList(),
                        onRespondDelivery = { _, _ -> },
                        onLogout = {},
                    )
                }
            }
        }

        compose.onNodeWithText("NAMARIS").assertIsDisplayed()
        compose.onNodeWithText("DEUS MENOR · 4/5 PD", substring = true).assertIsDisplayed()
        compose.waitForIdle()
        captureReviewScreenshot("$prefix-deity-dashboard-cards")
    }

    @Test
    fun libraryDeityCardUsesFullWidthDetailButtonWithoutCompendiumFallback() {
        val deities = BuiltInCatalog.entries.filter { it.kind == CatalogKind.DEITY }.take(3)
        compose.setContent {
            SdoTheme(SdoPreferences(visualMode = mode)) {
                Box(Modifier.width(360.dp).height(800.dp)) {
                    LibraryScreen(
                        campaigns = emptyList(),
                        characters = emptyList(),
                        catalog = deities,
                        campaignLibrary = emptyList(),
                        audit = emptyList(),
                        onBack = {},
                        session = admin,
                    )
                }
            }
        }

        val detailBtn = compose.onAllNodesWithTag("deity_detail_open").onFirst()
        detailBtn.performScrollTo().assertIsDisplayed()
        detailBtn.assertWidthIsAtLeast(240.dp)
        compose.onNodeWithText("Ver todos os valores ▾").assertDoesNotExist()
        compose.waitForIdle()
        captureReviewScreenshot("$prefix-deity-library-cards")
    }

    @Test
    fun playerCanEditDivineResourcesAndCompleteUnlockedAscension() {
        val player = UserSession("player", "player@example.invalid", "Jogador", UserRole.USER)
        var current by mutableStateOf(
            Character(
                id = "char-asc",
                name = "Aurelia",
                ownerId = player.uid,
                creationStatus = CharacterCreationStatus.COMPLETED,
                divineAscension = CharacterDivineAscension(tier = DivineTier.AVATAR),
            ),
        )
        compose.setContent {
            SdoTheme(SdoPreferences(visualMode = mode)) {
                Box(Modifier.width(360.dp).height(800.dp)) {
                    CharacterSheetScreen(
                        character = current,
                        session = player,
                        catalog = emptyList(),
                        snackbarHost = {},
                        onBack = {},
                        onClose = {},
                        onOpenSession = {},
                        onSave = { current = it },
                        onAutosave = { current = it },
                        onPlayerLock = { _, _ -> },
                        onHistorianLock = { _, _ -> },
                        onDelete = {},
                    )
                }
            }
        }

        // The owner can use their Avatar controls before a GM unlocks ascension.
        val corruptionAction = "character_divine_corruption"
        compose.onNodeWithTag("sheet_page_PROFILE").performScrollToNode(hasTestTag(corruptionAction))
        compose.onNodeWithTag(corruptionAction).assertIsEnabled()
        compose.onNodeWithTag("divine-ascension-wizard").assertDoesNotExist()
        compose.runOnIdle {
            current = DivineAscensionCreation.unlockPromotion(current, DivineTier.LESSER_GOD)
        }

        compose.onNodeWithTag("ascension-mode-template").assertIsDisplayed()
        compose.onNodeWithTag("ascension-mode-manual").assertIsDisplayed()
        compose.onNodeWithTag("divine-ascension-cancel").assertDoesNotExist()
        compose.waitForIdle()
        captureReviewScreenshot("$prefix-wizard-step1-templates")

        val firstTemplate = DivineAscensionTemplates.entries.first()
        compose.onNodeWithTag("ascension-apply-${firstTemplate.id}").performScrollTo().performClick()
        compose.waitForIdle()
        // Applying a template transitions to editable fields so user can customize or continue.
        compose.onNodeWithTag("ascension-field-dominio").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("ascension-suggest-dominio").performScrollTo().assertIsDisplayed()
        captureReviewScreenshot("$prefix-wizard-step1-manual")

        // Step 2: Pillar explanations & 0-5 scale guide via reusable (i) info modal.
        compose.onNodeWithTag("divine-ascension-forward").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("ascension-pillars-guide-toggle").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("0 · Latente", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Fechar").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("CD DOS ATOS", ignoreCase = true).performScrollTo().assertIsDisplayed()
        val aspectInfoBtn = compose.onNodeWithTag("ascension-pillar-toggle-ASPECTO")
        val aspectImpact = compose.onNodeWithText("Impacto Mecânico", substring = true)
        aspectInfoBtn.performScrollTo()
        aspectImpact.assertDoesNotExist()
        aspectInfoBtn.performClick()
        compose.waitForIdle()
        aspectImpact.assertIsDisplayed()
        compose.onNodeWithText("Fechar").performClick()
        compose.waitForIdle()
        aspectImpact.assertDoesNotExist()
        compose.onNodeWithTag("ascension-pillar-inc-ASPECTO").performScrollTo().assertIsDisplayed()
        captureReviewScreenshot("$prefix-wizard-step2-pillars")

        // Step 3: Collapsed template Passivas & Atos with clear top catalog/manual actions.
        compose.onNodeWithTag("divine-ascension-forward").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("ascension-passive-catalog-btn").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("ascension-passive-manual-btn").assertIsDisplayed()
        captureReviewScreenshot("$prefix-wizard-step3-capabilities")

        // Step 4: Review & Awaken.
        compose.onNodeWithTag("divine-ascension-forward").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("REVISÃO & DESPERTAR", ignoreCase = true).assertIsDisplayed()
        captureReviewScreenshot("$prefix-wizard-step4-review")

        compose.onNodeWithTag("divine-ascension-finish").performClick()
        compose.waitForIdle()
        assertEquals(DivineTier.LESSER_GOD, current.divineAscension.tier)
        assertFalse(current.divineAscension.pendingPromotionTier != null)
        // Verify Divine Sheet Hub renders cleanly right after awakening and opens reusable (i) info modal.
        compose.onNodeWithTag("divine_essence_tab").assertIsDisplayed()
        compose.onNodeWithTag("divine_essence_edit_ascension").assertDoesNotExist()
        compose.onNodeWithTag("divine_essence_rollback_ascension").assertDoesNotExist()
        captureReviewScreenshot("$prefix-deity-sheet-hub")
        compose.onNodeWithTag("divine_essence_info_btn").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("3 Camadas de Ação Divina").assertIsDisplayed()
        compose.onNodeWithText("0 PD · À vontade").assertIsDisplayed()
        captureReviewScreenshot("$prefix-deity-info-modal")
        compose.onNodeWithText("Fechar").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Aumentar Corrupção Divina").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1, current.corruption.current) }

        compose.onNodeWithTag("sheet_page_next").performClick()
        compose.onNodeWithTag("divine_acts_manual_btn").performScrollTo().assertIsEnabled()
        compose.onNodeWithTag("divine_gm_controls_toggle").assertDoesNotExist()

        compose.onNodeWithTag("sheet_page_next").performClick()
        compose.onNodeWithTag("character_divine_passives_section").assertIsDisplayed()
        compose.onNodeWithTag("divine_passives_presets_btn").assertIsEnabled()
        compose.onNodeWithTag("divine_passives_create_btn").assertIsEnabled()
        val passive = current.divineAscension.passiveCapabilities.first()
        val passiveCard = hasAnyAncestor(hasTestTag("divine_passive_${passive.id}"))
        compose.onNode(hasText("EDITAR", ignoreCase = true) and passiveCard).performScrollTo().assertIsEnabled()
        captureReviewScreenshot("$prefix-player-divine-passives")
        compose.onNode(hasText("REMOVER", ignoreCase = true) and passiveCard).performScrollTo().performClick()
        compose.runOnIdle {
            assertFalse(current.divineAscension.passiveCapabilities.any { it.id == passive.id })
            assertFalse(current.abilities.any { it.id == "divine-passive:${passive.id}" })
        }
    }

    @Test
    fun deitySessionModeLinksAndVesselNavigatorWorkCleanly() {
        val companion = Character(
            id = "char-companion",
            name = "Kaelen",
            race = "Humano",
            campaignId = "camp-1",
            ownerId = "player-2",
        )
        var deity by mutableStateOf(
            Character(
                id = "char-eloah",
                name = "Eloah Fjōrn",
                campaignId = "camp-1",
                ownerId = admin.uid,
                creationStatus = CharacterCreationStatus.COMPLETED,
                life = ResourceValue(current = 18, maximum = 18),
                destiny = ResourceValue(current = 5, maximum = 5),
                divineAscension = CharacterDivineAscension(
                    tier = DivineTier.LESSER_GOD,
                    dominio = "Bruma",
                    postura = "Preservação",
                    santuario = "Ilha Velada",
                    tabu = "Jamais quebrar um juramento.",
                    pillars = DivinePillars(aspecto = 2, dominio = 2, santuario = 1, presenca = 3),
                ),
                divineRuntime = CharacterDivineRuntime(vesselActive = true, hideVesselTabs = false),
                abilities = listOf(
                    Ability(
                        id = "act-pressagio",
                        name = "Presságio do Domínio",
                        kind = AbilityKind.POWER,
                        cost = AbilityCost.PowerCost(1, SpendableResource.PD, isDivineOrLuckBased = true),
                        effect = "Envia um sinal inconfundível sobre perigo iminente.",
                    ),
                ),
            ),
        )
        var showSheet by mutableStateOf(false)
        var readOnly by mutableStateOf(false)

        compose.setContent {
            SdoTheme(SdoPreferences(visualMode = mode)) {
                Box(Modifier.width(360.dp).height(800.dp)) {
                    if (!showSheet) {
                        SessionModeScreen(
                            characters = listOf(deity, companion),
                            selectedId = deity.id,
                            compact = false,
                            readOnly = readOnly,
                            onSelect = {},
                            onOpenSheet = {},
                            onCommand = { _, _ -> },
                            onBack = {},
                            catalog = BuiltInCatalog.entries.take(20),
                            onUpdateCharacter = { deity = it },
                        )
                    } else {
                        CharacterSheetScreen(
                            character = deity,
                            characters = listOf(deity, companion),
                            session = admin,
                            catalog = BuiltInCatalog.entries.take(20),
                            snackbarHost = {},
                            onBack = {},
                            onClose = {},
                            onOpenSession = {},
                            onSave = { deity = it },
                            onAutosave = { deity = it },
                            onPlayerLock = { _, _ -> },
                            onHistorianLock = { _, _ -> },
                            onDelete = {},
                            isCampaignResponsible = true,
                        )
                    }
                }
            }
        }

        // Scroll to Atos e Vínculos in Session Mode, execute Domain Act, and add Companion + NPC links.
        compose.onNodeWithTag("session_list").assertIsDisplayed()
        compose.onNodeWithTag("divine_domain_acts_card").performScrollTo()
        compose.onNodeWithText("Registrar violação de Tabu").assertDoesNotExist()
        compose.runOnIdle { readOnly = true }
        compose.onNodeWithTag("divine_execute_act_act-pressagio").assertDoesNotExist()
        compose.runOnIdle { readOnly = false }
        compose.onNodeWithTag("divine_execute_act_act-pressagio").performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(4, deity.destiny.current)

        compose.onNodeWithTag("divine_links_add_btn").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("divine_link_companion_${companion.id}").performScrollTo().performClick()
        compose.onNodeWithTag("divine_link_add_power").performScrollTo().performClick()
        compose.onNodeWithTag("divine_link_add_spell").performScrollTo().performClick()
        compose.onNodeWithTag("divine_link_save_btn").performClick()
        compose.waitForIdle()

        val companionLink = deity.divineRuntime.links.firstOrNull {
            it.targetType == DivineLinkTargetType.CAMPAIGN_COMPANION
        }
        assertTrue(companionLink != null)
        assertEquals(companion.id, companionLink?.targetCharacterId)
        assertEquals(
            listOf(AbilityKind.POWER, AbilityKind.SPELL),
            companionLink?.grantedAbilities?.map(Ability::kind),
        )

        compose.onNodeWithTag("divine_links_add_btn").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("divine_link_target_type_npc").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNode(
            hasSetTextAction() and (
                hasTestTag("divine_link_target_name") or hasAnyAncestor(hasTestTag("divine_link_target_name"))
                ),
        ).performScrollTo().performTextInput("Guardião de Ferro")
        compose.onNodeWithTag("divine_link_save_btn").performClick()
        compose.waitForIdle()
        assertTrue(
            deity.divineRuntime.links.any {
                it.targetType == DivineLinkTargetType.MANUAL_NPC && it.targetName == "Guardião de Ferro"
            },
        )
        compose.onNodeWithTag("divine_links_section").performScrollTo()
        compose.waitForIdle()
        captureReviewScreenshot("$prefix-deity-session-acts-links")

        // Switch to Character Sheet and verify Receptáculo navigator formatting and Acts/Links tab.
        showSheet = true
        compose.waitForIdle()
        compose.onNodeWithTag("sheet_page_next").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("divine_acts_links_tab").assertIsDisplayed()
        compose.onNodeWithTag("divine_domain_acts_card").performScrollTo()
        compose.onNodeWithTag("divine_execute_act_act-pressagio").assertDoesNotExist()
        compose.onNodeWithText("Registrar violação de Tabu").assertDoesNotExist()
        captureReviewScreenshot("$prefix-deity-sheet-acts-links")

        // Advance to Receptáculo PERFIL page (Essência -> Atos -> Passivas -> Perfil).
        compose.onNodeWithTag("sheet_page_next").performClick()
        compose.onNodeWithTag("sheet_page_next").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("RECEPTÁCULO · SEÇÃO", substring = true).assertIsDisplayed()
        captureReviewScreenshot("$prefix-deity-vessel-navigator")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun modes(): List<Array<Any>> = SdoVisualMode.entries.map { arrayOf<Any>(it) }
    }
}
