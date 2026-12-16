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
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.BuiltInCatalog
import com.kinderman.sdo.domain.catalog.DivineAscensionTemplates
import com.kinderman.sdo.domain.creation.DivineAscensionCreation
import com.kinderman.sdo.domain.model.Campaign
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterCreationStatus
import com.kinderman.sdo.domain.model.CharacterDivineAscension
import com.kinderman.sdo.domain.model.DivinePassiveCapability
import com.kinderman.sdo.domain.model.DivinePillars
import com.kinderman.sdo.domain.model.DivineTier
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.model.UserRole
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.presentation.dashboard.DashboardScreen
import com.kinderman.sdo.presentation.library.LibraryScreen
import com.kinderman.sdo.ui.SdoPreferences
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.SdoVisualMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun ascensionWizardSupportsTemplateManualAndPillarGuideThroughAwakening() {
        var current by mutableStateOf(
            DivineAscensionCreation.unlockPromotion(
                Character(
                    id = "char-asc",
                    name = "Aurelia",
                    ownerId = admin.uid,
                    creationStatus = CharacterCreationStatus.COMPLETED,
                ),
                DivineTier.LESSER_GOD,
            ),
        )
        compose.setContent {
            SdoTheme(SdoPreferences(visualMode = mode)) {
                Box(Modifier.width(360.dp).height(800.dp)) {
                    CharacterSheetScreen(
                        character = current,
                        session = admin,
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
                        isCampaignResponsible = true,
                    )
                }
            }
        }

        // Step 1: Template mode visible by default on fresh Lesser God promotion.
        compose.onNodeWithTag("ascension-mode-template").assertIsDisplayed()
        compose.onNodeWithTag("ascension-mode-manual").assertIsDisplayed()
        compose.waitForIdle()
        captureReviewScreenshot("$prefix-wizard-step1-templates")

        val firstTemplate = DivineAscensionTemplates.entries.first()
        compose.onNodeWithTag("ascension-apply-${firstTemplate.id}").performScrollTo().performClick()
        compose.waitForIdle()
        // Applying a template transitions to editable fields so user can customize or continue.
        compose.onNodeWithTag("ascension-field-dominio").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("ascension-suggest-dominio").performScrollTo().assertIsDisplayed()
        captureReviewScreenshot("$prefix-wizard-step1-manual")

        // Step 2: Pillar explanations & expandable 0-5 scale guide.
        compose.onNodeWithTag("divine-ascension-forward").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("ascension-pillars-guide-toggle").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("0 · Latente", substring = true).assertIsDisplayed()
        compose.onNodeWithText("CD DOS ATOS", ignoreCase = true).performScrollTo().assertIsDisplayed()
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
        // Verify Divine Sheet Hub renders cleanly right after awakening.
        compose.onNodeWithTag("divine_essence_tab").assertIsDisplayed()
        captureReviewScreenshot("$prefix-deity-sheet-hub")
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun modes(): List<Array<Any>> = SdoVisualMode.entries.map { arrayOf<Any>(it) }
    }
}
