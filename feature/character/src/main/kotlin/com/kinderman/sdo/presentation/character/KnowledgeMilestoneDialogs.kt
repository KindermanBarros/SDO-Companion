package com.kinderman.sdo.presentation.character

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.kinderman.sdo.domain.catalog.cancelKnowledgeLevelRequest
import com.kinderman.sdo.domain.catalog.eligibleMilestoneRewards
import com.kinderman.sdo.domain.catalog.resolveKnowledgeMilestone
import com.kinderman.sdo.domain.catalog.resolveKnowledgeSpecialization
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.SpecialKnowledge
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoTextButton

@Composable
internal fun PendingKnowledgeMilestoneDialogs(
    character: Character,
    knowledge: SpecialKnowledge,
    catalog: List<CatalogEntry>,
    creatingSpecialization: Boolean,
    specializationName: String,
    onSpecializationNameChange: (String) -> Unit,
    onStartSpecialization: () -> Unit,
    onCancelSpecialization: () -> Unit,
    onChange: (Character) -> Unit,
) {
    val level = knowledge.pendingMilestoneLevels.firstOrNull() ?: return
    val rewards = eligibleMilestoneRewards(knowledge, catalog)
    if (!creatingSpecialization) {
        CatalogPickerDialog(
            title = "RECOMPENSA DE DOMÍNIO // NÍVEL $level",
            entries = rewards,
            onDismiss = { onChange(character.cancelKnowledgeLevelRequest(knowledge.id)) },
            extraActionLabel = "+ ESPECIALIZAÇÃO",
            onExtraAction = onStartSpecialization,
            onSelect = { reward ->
                onChange(character.resolveKnowledgeMilestone(knowledge.id, reward, catalog))
            },
        )
    } else {
        AlertDialog(
            onDismissRequest = onCancelSpecialization,
            title = { Text("CONHECIMENTO ESPECIALIZADO // NÍVEL $level") },
            text = { HudTextField("Nome da especialização", specializationName, onValue = onSpecializationNameChange) },
            confirmButton = {
                SdoTextButton(
                    enabled = specializationName.isNotBlank(),
                    onClick = {
                        onChange(character.resolveKnowledgeSpecialization(knowledge.id, specializationName, catalog))
                        onCancelSpecialization()
                    },
                ) { Text("CRIAR") }
            },
            dismissButton = { SdoTextButton(onClick = onCancelSpecialization) { Text("CANCELAR") } },
        )
    }
}
