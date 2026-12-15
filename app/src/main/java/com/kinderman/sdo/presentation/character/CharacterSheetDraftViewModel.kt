package com.kinderman.sdo.presentation.character

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.applyCharacterEditKeys
import com.kinderman.sdo.domain.model.characterEditKeys
import com.kinderman.sdo.domain.model.serverSyncRevision

/** Keeps the current draft and up to five local edit steps through Activity recreation. */
internal class CharacterSheetDraftViewModel(initial: Character) : ViewModel() {
    val current = mutableStateOf(initial)
    val undoCount = mutableIntStateOf(0)
    val redoCount = mutableIntStateOf(0)
    private var observed = initial
    private val undoHistory = ArrayDeque<Edit>()
    private val redoHistory = ArrayDeque<Edit>()

    fun recordEdit(rendered: Character, changed: Character): Character? {
        val keys = characterEditKeys(rendered, changed)
        val previous = current.value
        val next = applyCharacterEditKeys(previous, changed, keys)
        val changedKeys = characterEditKeys(previous, next)
        if (changedKeys.isEmpty()) return null
        if (undoHistory.size >= MAX_UNDO_STEPS) undoHistory.removeFirst()
        undoHistory.addLast(Edit(previous, next, changedKeys))
        redoHistory.clear()
        return updateDraft(next, changedKeys)
    }

    fun undo(): Character? {
        val edit = undoHistory.removeLastOrNull() ?: return null
        redoHistory.addLast(edit)
        return updateDraft(applyCharacterEditKeys(current.value, edit.before, edit.keys), edit.keys)
    }

    fun redo(): Character? {
        val edit = redoHistory.removeLastOrNull() ?: return null
        undoHistory.addLast(edit)
        return updateDraft(applyCharacterEditKeys(current.value, edit.after, edit.keys), edit.keys)
    }

    private fun updateDraft(next: Character, keys: Set<String>): Character {
        val previous = current.value
        val baseline = previous.editingBase ?: observed
        // A reversal can match the last observed value while an earlier autosave is still in flight.
        val reversedKeys = keys - characterEditKeys(baseline, next)
        val updated = next.copy(
            editingBase = applyCharacterEditKeys(baseline, previous, reversedKeys),
            updatedAt = maxOf(System.currentTimeMillis(), previous.updatedAt + 1),
            dirty = true,
        )
        current.value = updated
        undoCount.value = undoHistory.size
        redoCount.value = redoHistory.size
        return updated
    }

    /** Rebase only edits not yet reflected by the repository; unrelated remote fields stay live. */
    fun accept(incoming: Character) {
        if (incoming.serverSyncRevision() < observed.serverSyncRevision()) return
        val local = current.value
        val pendingKeys = characterEditKeys(local.editingBase ?: observed, local)
        current.value = applyCharacterEditKeys(incoming, local, pendingKeys).copy(
            editingBase = incoming,
            dirty = incoming.dirty || pendingKeys.isNotEmpty(),
        )
        observed = incoming
    }

    private data class Edit(val before: Character, val after: Character, val keys: Set<String>)

    private companion object {
        const val MAX_UNDO_STEPS = 5
    }
}
