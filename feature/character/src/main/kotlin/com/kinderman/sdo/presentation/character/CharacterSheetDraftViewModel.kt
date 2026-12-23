package com.kinderman.sdo.presentation.character

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.applyCharacterEditKeys
import com.kinderman.sdo.domain.model.characterEditKeys
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.model.serverSyncRevision
import com.kinderman.sdo.domain.model.withChangedCeilingsFrom
import com.kinderman.sdo.domain.model.reconcileEquipmentState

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
        val updated = next.withChangedCeilingsFrom(previous).copy(updatedAt = nextTimestamp(previous))
        undoHistory.addLast(Edit(previous, updated, changedKeys))
        redoHistory.clear()
        return updateDraft(updated)
    }

    fun undo(expected: Character? = null): Character? =
        restore(undoHistory, redoHistory, reversing = true, expected = expected)

    fun redo(): Character? = restore(redoHistory, undoHistory, reversing = false)

    private fun restore(
        source: ArrayDeque<Edit>,
        destination: ArrayDeque<Edit>,
        reversing: Boolean,
        expected: Character? = null,
    ): Character? {
        val edit = source.lastOrNull() ?: return null
        val latest = current.value
        val baseline = if (reversing) edit.after else edit.before
        val target = if (reversing) edit.before else edit.after
        if (!edit.canRestore(expected, baseline, latest)) return null
        val restored = applyCharacterEditKeys(latest, target, edit.keys)
        if (restored.inventory != latest.inventory && restored.reconcileEquipmentState().inventory != restored.inventory) return null
        destination.addLast(source.removeLast())
        return updateDraft(restored.withChangedCeilingsFrom(latest))
    }

    private fun Edit.canRestore(expected: Character?, baseline: Character, latest: Character): Boolean {
        if (expected != null && after.updatedAt != expected.updatedAt) return false
        return !overlaps(characterEditKeys(baseline, latest))
    }

    private fun Edit.overlaps(changes: Set<String>): Boolean = changes.any { change ->
        keys.any { it == change || it.startsWith("$change/") || change.startsWith("$it/") }
    }

    private fun nextTimestamp(previous: Character) = maxOf(System.currentTimeMillis(), previous.updatedAt + 1)

    private fun updateDraft(next: Character): Character {
        val previous = current.value
        val keys = characterEditKeys(previous, next)
        val baseline = previous.editingBase ?: observed
        // A reversal can match the last observed value while an earlier autosave is still in flight.
        val reversedKeys = keys - characterEditKeys(baseline, next)
        val updated = next.copy(
            editingBase = applyCharacterEditKeys(baseline, previous, reversedKeys),
            updatedAt = next.updatedAt.takeIf { it > previous.updatedAt } ?: nextTimestamp(previous),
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
        val base = local.editingBase ?: observed
        val pendingKeys = characterEditKeys(base, local)
        val rebased = applyCharacterEditKeys(incoming, local, pendingKeys)
        val next = if (pendingKeys.isEmpty()) incoming else rebased.copy(
            life = rebased.life.mergeCeiling(base.life, incoming.life),
            sanity = rebased.sanity.mergeCeiling(base.sanity, incoming.sanity),
            energy = rebased.energy.mergeCeiling(base.energy, incoming.energy),
            arcane = rebased.arcane.mergeCeiling(base.arcane, incoming.arcane),
            destiny = rebased.destiny.mergeCeiling(base.destiny, incoming.destiny),
        ).withChangedCeilingsFrom(incoming)
        current.value = next.copy(
            editingBase = incoming,
            dirty = incoming.dirty || pendingKeys.isNotEmpty(),
        )
        observed = incoming
    }

    // A derived ceiling alone must not overwrite another editor's payment or adjustment.
    private fun ResourceValue.mergeCeiling(base: ResourceValue, incoming: ResourceValue): ResourceValue =
        if (maximum != base.maximum && current == base.current && adjustment == base.adjustment) incoming else this

    private data class Edit(val before: Character, val after: Character, val keys: Set<String>)

    private companion object {
        const val MAX_UNDO_STEPS = 5
    }
}
