package com.kinderman.sdo.presentation.achievements

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.kinderman.sdo.data.media.AchievementSvgParser
import com.kinderman.sdo.domain.catalog.AchievementCatalog
import com.kinderman.sdo.domain.model.Achievement
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.ui.SdoPreferences
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.SdoVisualMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Parameterized::class)
class AchievementsScreenTest(private val mode: SdoVisualMode) {
    @get:Rule val compose = createComposeRule()

    @Test fun awardAdornAndCreateWithBundledIcon() {
        val state = mutableStateOf(Character(id = "achievements", ownerId = "player", name = "Ayla"))
        compose.setContent {
            SdoTheme(SdoPreferences(visualMode = mode)) {
                AchievementsSheetPanel(
                    character = state.value,
                    editable = true,
                    onAward = { id -> state.value = state.value.copy(achievements = state.value.achievements.award(id, "player", 1)) },
                    onFeature = { id -> state.value = state.value.copy(achievements = state.value.achievements.feature(id)) },
                    onCreate = { name, description, icon ->
                        state.value = state.value.copy(
                            achievements = state.value.achievements.create(
                                Achievement("custom-test", name, description, icon),
                            ),
                        )
                    },
                    onImportIcon = { _, _ -> },
                )
            }
        }
        compose.onNodeWithTag("achievements_screen").performScrollToNode(hasText("Conceder à ficha"))
        compose.onAllNodesWithText("Conceder à ficha").onFirst().performClick()
        compose.onNodeWithText("Usar no cartão").performClick()
        compose.runOnIdle {
            assertEquals(AchievementCatalog.entries.first().id, state.value.achievements.featuredId)
        }
        screenshot("achievements-${mode.name.lowercase()}")
        compose.onNodeWithTag("achievements_screen").performScrollToNode(hasTestTag("achievement_create"))
        compose.onNodeWithTag("achievement_create").performClick()
        compose.onNode(hasText("Nome") and hasSetTextAction()).performScrollTo().performTextInput("Companheiro das Cinzas")
        compose.onNode(hasText("Descrição") and hasSetTextAction()).performScrollTo().performTextInput("Ajude um aliado.")
        compose.onNodeWithTag("achievement_icon_nulvara-common-01").performScrollTo().performClick()
        compose.onNodeWithTag("achievement_save_custom").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("Companheiro das Cinzas", state.value.achievements.custom.single().name) }
        compose.onNodeWithTag("achievements_screen").performScrollToNode(hasText("1 de 101 conquistas obtidas"))
        compose.onNodeWithText("1 de 101 conquistas obtidas").assertIsDisplayed()
    }

    @Test fun phoneSvgParserUsesSafeAndroidXmlImplementation() {
        val icon = AchievementSvgParser.parse("""<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path d="M1 1L20 1L10 20Z"/></svg>""".toByteArray())
        assertEquals(1, icon.paths.size)
        assertThrows(Exception::class.java) {
            AchievementSvgParser.parse("""<svg viewBox="0 0 24 24"><script>alert(1)</script></svg>""".toByteArray())
        }
    }

    private fun screenshot(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/SDO-achievements")
        }
        val resolver = instrumentation.targetContext.contentResolver
        val uri = requireNotNull(resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        requireNotNull(resolver.openOutputStream(uri)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    companion object {
        @JvmStatic @Parameterized.Parameters(name = "{0}")
        fun modes(): List<Array<SdoVisualMode>> = SdoVisualMode.entries.map { arrayOf(it) }
    }
}
