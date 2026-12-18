package com.kinderman.sdo.domain.model

val KnowledgeCategory.catalogKind: CatalogKind
    get() = when (this) {
        KnowledgeCategory.Adquirido -> CatalogKind.ACQUIRED_KNOWLEDGE
        KnowledgeCategory.Arcano -> CatalogKind.ARCANE_KNOWLEDGE
        KnowledgeCategory.TecnicaDeCombate -> CatalogKind.BATTLE_TECHNIQUE
    }

fun Character.knowledges(category: KnowledgeCategory): List<SpecialKnowledge> = when (category) {
    KnowledgeCategory.Adquirido -> learnedKnowledges
    KnowledgeCategory.Arcano -> arcaneKnowledges
    KnowledgeCategory.TecnicaDeCombate -> battleTechniques
}

/** Replaces one category while preserving the other knowledge collections. */
fun Character.withKnowledges(category: KnowledgeCategory, values: List<SpecialKnowledge>): Character =
    when (category) {
        KnowledgeCategory.Adquirido -> copy(learnedKnowledges = values)
        KnowledgeCategory.Arcano -> copy(arcaneKnowledges = values)
        KnowledgeCategory.TecnicaDeCombate -> copy(battleTechniques = values)
    }
