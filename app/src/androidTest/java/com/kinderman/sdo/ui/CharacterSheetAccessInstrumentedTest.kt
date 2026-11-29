package com.kinderman.sdo.ui

import androidx.compose.ui.test.junit4.createComposeRule
import android.graphics.Bitmap
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onNodeWithText
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterCreationStatus
import com.kinderman.sdo.domain.model.canonicalBodyState
import com.kinderman.sdo.domain.model.UserRole
import com.kinderman.sdo.domain.model.UserSession
import com.kinderman.sdo.presentation.character.CharacterSheetScreen
import com.kinderman.sdo.presentation.character.CharacterSheetPager
import org.junit.Rule
import org.junit.Test

class CharacterSheetAccessInstrumentedTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun cybergrungePreservesArchivedReadOnlyExplanation() {
        mountArchivedSheet(SdoVisualMode.CYBERGRUNGE)
        compose.onNodeWithText("Campanha arquivada · somente leitura").assertExists()
    }

    @Test
    fun standardPreservesArchivedReadOnlyExplanation() {
        mountArchivedSheet(SdoVisualMode.STANDARD)
        compose.onNodeWithText("Campanha arquivada · somente leitura").assertExists()
    }

    @Test
    fun standardPlayerCanExpandEveryBodyRegion() {
        expandPlayerBodyRegions(SdoVisualMode.STANDARD, editable = true)
    }

    @Test
    fun cybergrungePlayerCanExpandEveryBodyRegion() {
        expandPlayerBodyRegions(SdoVisualMode.CYBERGRUNGE, editable = true)
    }

    @Test
    fun standardReadOnlyPlayerCanExpandEveryBodyRegion() {
        expandPlayerBodyRegions(SdoVisualMode.STANDARD, editable = false)
    }

    @Test
    fun cybergrungeReadOnlyPlayerCanExpandEveryBodyRegion() {
        expandPlayerBodyRegions(SdoVisualMode.CYBERGRUNGE, editable = false)
    }

    private fun expandPlayerBodyRegions(mode: SdoVisualMode, editable: Boolean) {
        var character by mutableStateOf(Character(id = "player-body", ownerId = "owner"))
        val regionNames = character.canonicalBodyState().regions.map { it.name }
        compose.setContent {
            SdoTheme(SdoPreferences(visualMode = mode, collapseLongSections = false)) {
                CharacterSheetPager(
                    character = character,
                    session = UserSession("owner", "", "Player", UserRole.USER),
                    catalog = emptyList(),
                    editable = editable,
                    modifier = Modifier.width(360.dp).testTag("player-body-viewport"),
                    onChange = { character = it },
                )
            }
        }
        compose.onNodeWithContentDescription("Escolher seção").performClick()
        compose.onNodeWithText("CORPO").performClick()
        regionNames.forEach { name ->
            compose.onNodeWithContentDescription("Expandir $name").performScrollTo().performClick()
            compose.onNodeWithText("Falhas // 0").assertExists()
            compose.onNodeWithText("Ajuste PL").assertExists()
            if (name == regionNames.first()) {
                val folder = File(
                    InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),
                    "adaptive-ui",
                )
                check(folder.isDirectory || folder.mkdirs())
                File(folder, "body-${mode.name.lowercase()}-editable-$editable.png")
                    .outputStream().use { stream ->
                        check(compose.onNodeWithTag("player-body-viewport").captureToImage()
                            .asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, stream))
                    }
            }
            compose.onNodeWithContentDescription("Recolher $name").performScrollTo().performClick()
            compose.onNodeWithText("Falhas // 0").assertDoesNotExist()
        }
    }

    private fun mountArchivedSheet(mode: SdoVisualMode) {
        compose.setContent {
            SdoTheme(SdoPreferences(visualMode = mode)) {
                CharacterSheetScreen(
                    character = Character(
                        id = "archived-sheet",
                        ownerId = "owner",
                        name = "Archived character",
                        creationStatus = CharacterCreationStatus.COMPLETED,
                    ),
                    session = UserSession("owner", "", "Owner", UserRole.USER),
                    catalog = emptyList(),
                    readOnly = true,
                    snackbarHost = {},
                    onBack = {},
                    onClose = {},
                    onOpenSession = {},
                    onSave = {},
                    onAutosave = {},
                    onPlayerLock = { _, _ -> },
                    onHistorianLock = { _, _ -> },
                    onDelete = {},
                )
            }
        }
    }
}
