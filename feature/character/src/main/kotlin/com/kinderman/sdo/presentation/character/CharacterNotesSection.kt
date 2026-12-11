package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.PersonalNote
import com.kinderman.sdo.domain.model.nextPersonalNoteTitle
import com.kinderman.sdo.ui.SdoMetadataText
import com.kinderman.sdo.ui.SdoTextButton
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.TechPanel

@Composable
fun NotesSection(
    character: Character,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    modifier: Modifier = Modifier,
) {
    TechPanel(modifier = modifier, accent = MaterialTheme.colorScheme.primary) {
        SectionHeader("14", "Registros pessoais")
        Text(
            "Crie registros separados para pistas, memórias e acontecimentos da campanha.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )

        character.personalNotes.forEachIndexed { index, note ->
            PersonalNoteCard(
                index = index,
                note = note,
                enabled = enabled,
                onRemove = {
                    onChange(
                        character.copy(
                            personalNotes = character.personalNotes.filterIndexed { noteIndex, _ ->
                                noteIndex != index
                            },
                        ),
                    )
                },
                onValue = { updated ->
                    onChange(
                        character.copy(
                            personalNotes = character.personalNotes.replace(index, updated),
                        ),
                    )
                },
            )
        }

        AddButton("Novo registro pessoal", enabled) {
            onChange(
                character.copy(
                    personalNotes = character.personalNotes + PersonalNote(
                        title = nextPersonalNoteTitle(character.personalNotes),
                    ),
                ),
            )
        }
    }
}

@Composable
private fun PersonalNoteCard(
    index: Int,
    note: PersonalNote,
    enabled: Boolean,
    onRemove: () -> Unit,
    onValue: (PersonalNote) -> Unit,
) {
    var editing by rememberSaveable(note.id) {
        mutableStateOf(note.title.isBlank() && note.text.isBlank())
    }
    val showEditor = enabled && editing
    SdoCard(
        modifier = Modifier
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
        CollaborativeSheetField("personalNotes/${note.id}/text", "Anotação", note.text, multiline = true, enabled = enabled) {
            onValue(note.copy(text = it))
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
