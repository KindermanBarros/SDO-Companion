package com.kinderman.sdo.presentation.character

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.kinderman.sdo.domain.catalog.requestKnowledgeLevel
import com.kinderman.sdo.domain.creation.AptitudeEditLimits
import com.kinderman.sdo.domain.creation.CharacterCreation
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.KnowledgeCategory
import com.kinderman.sdo.domain.model.SpecialKnowledge
import com.kinderman.sdo.domain.model.catalogKind
import com.kinderman.sdo.domain.model.knowledges
import com.kinderman.sdo.domain.model.withKnowledges
import com.kinderman.sdo.ui.SectionHeader
import com.kinderman.sdo.ui.TechPanel

@Composable
internal fun SpecialKnowledgeSection(
    character: Character,
    catalog: List<CatalogEntry>,
    enabled: Boolean,
    onChange: (Character) -> Unit,
    selectionLimit: Int? = null,
    lockLevels: Boolean = false,
    allowEntryChanges: Boolean = true,
) {
    var specializationName by rememberSaveable(character.id) { mutableStateOf("") }
    var creatingSpecialization by rememberSaveable(character.id) { mutableStateOf(false) }
    val allKnowledges = CharacterCreation.specialKnowledges(character)
    val limits = AptitudeEditLimits(character)
    val pendingKnowledge = allKnowledges.firstOrNull { it.pendingMilestoneLevels.isNotEmpty() }
    val totalEntries = allKnowledges.count { it.specializationParentId.isBlank() }
    val canAddEntry = allowEntryChanges && (selectionLimit == null || totalEntries < selectionLimit)
    val attributeOptions = character.attributes.map { it.acronym to it.name }
    val options = KnowledgeEditorOptions(
        enabled = enabled,
        allowEntryChanges = allowEntryChanges,
        creationMode = character.isInCreation,
        initialLevel = if (lockLevels) 0 else null,
        limits = limits,
    )
    val onLevelChange: (SpecialKnowledge, Int) -> Unit = { knowledge, level ->
        if (!lockLevels) onChange(character.requestKnowledgeLevel(knowledge.id, level, catalog))
    }
    TechPanel {
        SectionHeader("05", "Conhecimentos especiais")
        KnowledgeCategory.entries.forEach { category ->
            key(character.id, category) {
                SpecialKnowledgeList(
                    title = category.title,
                    kind = category.catalogKind,
                    values = character.knowledges(category),
                    catalog = catalog,
                    options = options,
                    totalValue = character::acquiredKnowledgeValue,
                    attributeOptions = attributeOptions,
                    onLevelChange = onLevelChange,
                    canAddEntry = canAddEntry,
                ) { onChange(character.withKnowledges(category, it)) }
            }
        }
    }
    pendingKnowledge?.let { knowledge ->
        PendingKnowledgeMilestoneDialogs(
            character = character,
            knowledge = knowledge,
            catalog = catalog,
            creatingSpecialization = creatingSpecialization,
            specializationName = specializationName,
            onSpecializationNameChange = { specializationName = it },
            onStartSpecialization = { creatingSpecialization = true },
            onCancelSpecialization = {
                creatingSpecialization = false
                specializationName = ""
            },
            onChange = onChange,
        )
    }
}

private val KnowledgeCategory.title: String
    get() = when (this) {
        KnowledgeCategory.Adquirido -> "Conhecimentos adquiridos"
        KnowledgeCategory.Arcano -> "Conhecimentos arcanos"
        KnowledgeCategory.TecnicaDeCombate -> "Técnicas de batalha"
    }
