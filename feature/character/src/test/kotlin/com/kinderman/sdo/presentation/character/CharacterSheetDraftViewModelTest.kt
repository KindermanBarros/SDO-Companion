package com.kinderman.sdo.presentation.character

import com.kinderman.sdo.domain.model.Character
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import org.junit.Assert.assertEquals
import org.junit.Test

class CharacterSheetDraftViewModelTest {
    @Test
    fun remoteResourceChangeDoesNotErasePendingNote() {
        val note = com.kinderman.sdo.domain.model.PersonalNote(id = "note", text = "Before")
        val initial = Character(personalNotes = listOf(note))
        val draft = CharacterSheetDraftViewModel(initial)
        draft.current.value = initial.copy(personalNotes = listOf(note.copy(text = "Typing")))
        val remote = initial.copy(life = initial.life.copy(current = 7), fieldUpdatedAt = mapOf("@revision" to 2))

        draft.accept(remote)

        assertEquals("Typing", draft.current.value.personalNotes.single().text)
        assertEquals(7, draft.current.value.life.current)
    }

    @Test
    fun acknowledgedEditDoesNotMaskLaterRemoteChange() {
        val initial = Character(name = "Before")
        val draft = CharacterSheetDraftViewModel(initial)
        val edited = initial.copy(name = "Edited", fieldUpdatedAt = mapOf("@revision" to 1))
        draft.current.value = edited
        draft.accept(edited)
        draft.accept(edited.copy(name = "Remote", fieldUpdatedAt = mapOf("@revision" to 2)))

        assertEquals("Remote", draft.current.value.name)
    }

    @Test
    fun olderConfirmedRevisionCannotRollBackDraft() {
        val initial = Character(name = "Current", fieldUpdatedAt = mapOf("@revision" to 3))
        val draft = CharacterSheetDraftViewModel(initial)
        draft.accept(initial.copy(name = "Old", fieldUpdatedAt = mapOf("@revision" to 2)))
        assertEquals("Current", draft.current.value.name)
    }

    @Test
    fun editingDraftRemainsOwnedByTheRetainedViewModel() {
        val initial = Character(name = "Antes")
        val retainedStore = ViewModelStore()
        val factory = viewModelFactory { initializer { CharacterSheetDraftViewModel(initial) } }
        val draft = ViewModelProvider(retainedStore, factory)[CharacterSheetDraftViewModel::class.java]
        draft.current.value = initial.copy(name = "Edição pendente")

        val recreatedOwner = ViewModelProvider(retainedStore, factory)
        val restored = recreatedOwner[CharacterSheetDraftViewModel::class.java]
        assertEquals("Edição pendente", restored.current.value.name)
        assertEquals(initial.id, restored.current.value.id)
        retainedStore.clear()
    }

    @Test
    fun undoAndRedoPreserveUnrelatedRemoteEdits() {
        val initial = Character(name = "Antes", occupation = "Original")
        val draft = CharacterSheetDraftViewModel(initial)
        val edited = initial.copy(name = "Depois")
        draft.recordEdit(initial, edited)
        draft.accept(edited.copy(occupation = "Atualizada pelo mestre"))

        val undone = requireNotNull(draft.undo())
        assertEquals("Antes", undone.name)
        assertEquals("Atualizada pelo mestre", undone.occupation)

        val redone = requireNotNull(draft.redo())
        assertEquals("Depois", redone.name)
        assertEquals("Atualizada pelo mestre", redone.occupation)
        assertEquals(0, draft.redoCount.value)
    }

    @Test
    fun editFromAnOlderCompositionKeepsAnotherPendingChangeAndClearsRedo() {
        val initial = Character(name = "Antes", occupation = "Original")
        val draft = CharacterSheetDraftViewModel(initial)
        val edited = requireNotNull(draft.recordEdit(initial, initial.copy(name = "Depois")))
        draft.recordEdit(initial, initial.copy(occupation = "Jogador"))

        assertEquals("Depois", draft.current.value.name)
        assertEquals("Jogador", draft.current.value.occupation)
        draft.undo()
        draft.recordEdit(edited, edited.copy(occupation = "Nova"))
        assertEquals(0, draft.redoCount.value)
    }

    @Test
    fun undoBeforeThePreviousSaveIsObservedSurvivesItsEcho() {
        val initial = Character(name = "Antes")
        val draft = CharacterSheetDraftViewModel(initial)
        val edited = requireNotNull(draft.recordEdit(initial, initial.copy(name = "Depois")))

        val undone = requireNotNull(draft.undo())
        draft.accept(edited.copy(editingBase = null))

        assertEquals("Depois", undone.editingBase?.name)
        assertEquals("Antes", draft.current.value.name)
    }
}
