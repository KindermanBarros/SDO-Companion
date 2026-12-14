package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CutCornerShape
import com.kinderman.sdo.ui.SdoCard
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.PersonalNote
import com.kinderman.sdo.domain.model.nextPersonalNoteTitle
import com.kinderman.sdo.R
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoActionButton
import com.kinderman.sdo.ui.SdoActionStyle
import com.kinderman.sdo.ui.TechPanel

internal fun LazyListScope.personalNoteItems(
    character: Character,
    enabled: Boolean,
    newNoteId: String? = null,
    onNoteAdded: (String) -> Unit = {},
    onChange: (Character) -> Unit,
) {
    item("notes-actions") {
        TechPanel(accent = MaterialTheme.colorScheme.primary) {
            SdoActionButton(
                label = stringResource(R.string.sheet_note_add),
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("sheet_note_add"),
                style = SdoActionStyle.PRIMARY,
                onClick = {
                    val note = PersonalNote(title = nextPersonalNoteTitle(character.personalNotes))
                    onChange(character.copy(personalNotes = character.personalNotes + note))
                    onNoteAdded(note.id)
                },
            )
        }
    }
    itemsIndexed(character.personalNotes, key = { _, note -> "note:${note.id}" }) { index, note ->
        PersonalNoteCard(
            index = index,
            note = note,
            enabled = enabled,
            initiallyEditing = note.id == newNoteId,
            onRemove = {
                onChange(character.copy(personalNotes = character.personalNotes.filterNot { it.id == note.id }))
            },
            onValue = { updated ->
                onChange(character.copy(personalNotes = character.personalNotes.replace(index, updated)))
            },
        )
    }
}

@Composable
private fun PersonalNoteCard(
    index: Int,
    note: PersonalNote,
    enabled: Boolean,
    initiallyEditing: Boolean,
    onRemove: () -> Unit,
    onValue: (PersonalNote) -> Unit,
) {
    var editing by rememberSaveable(note.id) {
        mutableStateOf(initiallyEditing || (note.title.isBlank() && note.text.isBlank()))
    }
    val showEditor = enabled && editing
    SdoCard(
        modifier = Modifier
            .testTag("sheet_note_${note.id}")
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = CutCornerShape(topEnd = 18.dp, bottomStart = 10.dp),
            ),
        shape = CutCornerShape(topEnd = 18.dp, bottomStart = 10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SdoMetadataText(
                    "REGISTRO ${(index + 1).toString().padStart(2, '0')}",
                    modifier = Modifier.weight(1f),
                    color = MaterialTheme.colorScheme.secondary,
                )
                CompactEditToggleButton(
                    editing = showEditor,
                    enabled = enabled,
                    onClick = { editing = !editing },
                )
                RemoveButton(enabled, "Remover registro", onClick = onRemove)
            }
            if (showEditor) {
                PersonalNoteEditor(note = note, enabled = enabled, onValue = onValue)
            } else {
                PersonalNoteReadOnly(note = note)
            }
        }
    }
}

@Composable
private fun PersonalNoteEditor(
    note: PersonalNote,
    enabled: Boolean,
    onValue: (PersonalNote) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CollaborativeSheetField("personalNotes/${note.id}/title", "Título", note.title, enabled = enabled) {
            onValue(note.copy(title = it))
        }
        Box(Modifier.testTag("sheet_note_text_${note.id}")) {
            CollaborativeSheetField(
                "personalNotes/${note.id}/text",
                "Anotação",
                note.text,
                enabled = enabled,
                multiline = true,
            ) {
                onValue(note.copy(text = it))
            }
        }
    }
}

@Composable
private fun PersonalNoteReadOnly(note: PersonalNote) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = note.title.trim().ifBlank { "Registro sem título" },
            color = if (note.title.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = note.text.trim().ifBlank { "Nenhuma anotação registrada." },
            color = if (note.text.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
