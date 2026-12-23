package com.kinderman.sdo.presentation.character

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kinderman.sdo.domain.catalog.withKnowledgeLevel
import com.kinderman.sdo.domain.catalog.cancelKnowledgeLevelRequest
import com.kinderman.sdo.domain.catalog.eligibleMilestoneRewards
import com.kinderman.sdo.domain.catalog.resolveKnowledgeMilestone
import com.kinderman.sdo.domain.catalog.resolveKnowledgeSpecialization
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.SpecialKnowledge
import com.kinderman.sdo.feature.character.R
import com.kinderman.sdo.ui.AdaptiveSingleLineText
import com.kinderman.sdo.ui.HudTextField
import com.kinderman.sdo.ui.SdoAdaptiveDialog
import com.kinderman.sdo.ui.SdoTextButton

@Composable
internal fun PendingKnowledgeMilestoneDialogs(
    character: Character,
    knowledge: SpecialKnowledge,
    catalog: List<CatalogEntry>,
    onChange: (Character) -> Unit,
) {
    val level = knowledge.pendingMilestoneLevels.firstOrNull() ?: return
    var creatingSpecialization by rememberSaveable(knowledge.id, level) { mutableStateOf(false) }
    var specializationName by rememberSaveable(knowledge.id, level) { mutableStateOf("") }
    var error by rememberSaveable(knowledge.id, level) { mutableStateOf<String?>(null) }
    var rewardApplied by remember(knowledge.id, level) { mutableStateOf(false) }
    val fallback = stringResource(R.string.knowledge_reward_failed)
    fun applyReward(resolve: () -> Character) {
        if (rewardApplied) return
        runCatching(resolve).fold(
            onSuccess = { updated ->
                rewardApplied = true
                error = null
                onChange(updated)
            },
            onFailure = { failure -> error = failure.message ?: fallback },
        )
    }
    var choosing by rememberSaveable(knowledge.id, level) { mutableStateOf(false) }
    if (!choosing) {
        MilestoneChoice(
            level = level,
            cancel = { onChange(character.cancelKnowledgeLevelRequest(knowledge.id)) },
            choose = { choosing = true },
            skip = {
                val target = knowledge.pendingTargetLevel ?: level
                val cleared = character.cancelKnowledgeLevelRequest(knowledge.id)
                onChange(cleared.withKnowledgeLevel(knowledge.id, target, catalog))
            },
        )
    } else if (!creatingSpecialization) {
        CatalogPickerDialog(
            title = stringResource(R.string.knowledge_milestone_title, level),
            entries = character.eligibleMilestoneRewards(knowledge, catalog),
            onDismiss = { onChange(character.cancelKnowledgeLevelRequest(knowledge.id)) },
            extraActionLabel = stringResource(R.string.knowledge_specialization_action),
            onExtraAction = {
                creatingSpecialization = true
                error = null
            },
            errorMessage = error,
            helpMessage = stringResource(R.string.knowledge_milestone_help, knowledge.attribute),
            onSelect = { reward ->
                applyReward { character.resolveKnowledgeMilestone(knowledge.id, reward, catalog) }
            },
        )
    } else {
        val cancel = {
            creatingSpecialization = false
            specializationName = ""
            error = null
        }
        SdoAdaptiveDialog(
            title = stringResource(R.string.knowledge_specialization_title, level),
            onDismiss = cancel,
            actions = {
                SdoTextButton(onClick = cancel) {
                    AdaptiveSingleLineText(stringResource(R.string.knowledge_cancel))
                }
                SdoTextButton(
                    enabled = specializationName.isNotBlank(),
                    modifier = Modifier.testTag("knowledge_specialization_create"),
                    onClick = {
                        applyReward {
                            character.resolveKnowledgeSpecialization(knowledge.id, specializationName, catalog)
                        }
                    },
                ) { AdaptiveSingleLineText(stringResource(R.string.knowledge_create)) }
            },
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HudTextField(
                    stringResource(R.string.knowledge_specialization_name),
                    specializationName,
                    Modifier.fillMaxWidth().testTag("knowledge_specialization_name"),
                    onValue = {
                        specializationName = it
                        error = null
                    },
                )
                error?.let {
                    AdaptiveSingleLineText(
                        text = it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("knowledge_milestone_error"),
                    )
                }
            }
        }
    }
}

@Composable
private fun MilestoneChoice(level: Int, cancel: () -> Unit, choose: () -> Unit, skip: () -> Unit) {
    SdoAdaptiveDialog(
        title = "Marco de nível $level",
        onDismiss = cancel,
        actions = {
            SdoTextButton(onClick = cancel) { AdaptiveSingleLineText("Cancelar") }
        },
    ) {
        Column {
            SdoTextButton(onClick = choose) { AdaptiveSingleLineText("Escolher recompensa") }
            SdoTextButton(onClick = skip) { AdaptiveSingleLineText("Pular escolhas restantes e aplicar nível") }
        }
    }
}
