package com.kinderman.sdo.presentation.character

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterCreationStatus
import com.kinderman.sdo.domain.model.PersonalNote
import com.kinderman.sdo.domain.model.UserRole
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.ui.SdoPreferences
import com.kinderman.sdo.ui.SdoTheme
import com.kinderman.sdo.ui.SdoVisualMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class CharacterSheetEditingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun tenthNoteCanBeCreatedEditedAndRedoneInStandard() {
        verifyTenthNoteAndRedo(SdoVisualMode.STANDARD, "sheet-note-redo-standard")
    }

    @Test fun tenthNoteCanBeCreatedEditedAndRedoneInCybergrunge() {
        verifyTenthNoteAndRedo(SdoVisualMode.CYBERGRUNGE, "sheet-note-redo-cybergrunge")
    }

    private fun verifyTenthNoteAndRedo(mode: SdoVisualMode, screenshot: String) {
        val session = UserSession("player", "", "Jogador", UserRole.USER)
        val initial = Character(
            ownerId = session.uid,
            name = "Aria",
            creationStatus = CharacterCreationStatus.COMPLETED,
            personalNotes = (1..9).map { PersonalNote(id = "note-$it", title = "Registro Pessoal $it") },
        )
        var saved = initial
        compose.setContent {
            SdoTheme(SdoPreferences(visualMode = mode)) {
                CharacterSheetScreen(
                    character = initial,
                    session = session,
                    catalog = emptyList(),
                    snackbarHost = {},
                    onBack = {},
                    onClose = {},
                    onOpenSession = {},
                    onSave = {},
                    onAutosave = { saved = it },
                    onPlayerLock = { _, _ -> },
                    onHistorianLock = { _, _ -> },
                    onDelete = {},
                )
            }
        }

        compose.onNodeWithTag("sheet_redo").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Escolher seção").performClick()
        compose.onNodeWithText("ANOTAÇÕES").performClick()
        compose.onNodeWithTag("sheet_note_add").performClick()
        compose.onNodeWithText("Registro Pessoal 10").assertIsDisplayed()
        val noteId = compose.runOnIdle { saved.personalNotes.last().id }
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("sheet_note_text_$noteId")))
            .performScrollTo()
            .performTextReplacement("Pista encontrada")
        compose.onNodeWithContentDescription("Salvar").performClick()
        compose.runOnIdle { assertEquals("Pista encontrada", saved.personalNotes.last().text) }

        compose.onNodeWithContentDescription("Desfazer (2)").performClick()
        compose.runOnIdle { assertEquals("", saved.personalNotes.last().text) }
        captureReviewScreenshot(screenshot)
        compose.onNodeWithTag("sheet_redo").performClick()
        compose.runOnIdle {
            assertEquals(10, saved.personalNotes.size)
            assertEquals("Pista encontrada", saved.personalNotes.last().text)
        }
    }
}
