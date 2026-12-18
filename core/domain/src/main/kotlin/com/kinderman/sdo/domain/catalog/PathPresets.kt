package com.kinderman.sdo.domain.catalog

import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.Power

data class PathPreset(
    val catalogId: String,
    val motto: String,
    val keywords: List<String>,
    val pillars: List<String>,
    val powers: List<PathPower>,
)

data class PathPower(
    val name: String,
    val effect: String,
    val cost: String = "Sem custo",
    val action: String = "Passiva",
    val range: String = "Pessoal",
    val duration: String = "Instantânea",
    val limit: String = "Sem limite adicional",
    val category: String = "Poder de Caminho",
    val activationCondition: String = "Sempre ativo",
    val enhancements: String = "Sem aprimoramento publicado",
    val deactivationCondition: String = "Não aplicável",
    val costType: com.kinderman.sdo.domain.model.AbilityCostType = com.kinderman.sdo.domain.model.AbilityCostType.NONE,
    val costValue: Int = 0,
    val destinyCostEligible: Boolean = false,
    val executionType: com.kinderman.sdo.domain.model.AbilityExecution = com.kinderman.sdo.domain.model.AbilityExecution.PASSIVE,
    val rangeType: com.kinderman.sdo.domain.model.AbilityRange = com.kinderman.sdo.domain.model.AbilityRange.PERSONAL,
    val durationType: com.kinderman.sdo.domain.model.AbilityDuration = com.kinderman.sdo.domain.model.AbilityDuration.INSTANT,
    val durationValue: Int = 0,
    val durationUnit: com.kinderman.sdo.domain.model.AbilityTimeUnit = com.kinderman.sdo.domain.model.AbilityTimeUnit.HOURS,
    val resistance: com.kinderman.sdo.domain.model.AbilityResistance = com.kinderman.sdo.domain.model.AbilityResistance.NONE,
)

object PathPresets {
    val entries: List<PathPreset> = buildPathPresetEntries()

    fun find(catalogId: String): PathPreset? = entries.firstOrNull { it.catalogId == catalogId }
}

fun Character.withPathPreset(entry: CatalogEntry): Character {
    val preset = PathPresets.find(entry.id) ?: return copy(pathName = entry.name)
    val retainedPowers = powers.filterNot { it.origin.startsWith("Caminho — ") }
    val pathPowers = preset.powers.map { power ->
        Power(name = power.name, origin = "Caminho — ${entry.name}", effect = power.effect)
    }
    return copy(
        pathName = entry.name,
        pathMotto = preset.motto,
        pathKeywords = preset.keywords,
        pathPillars = preset.pillars,
        powers = retainedPowers + pathPowers,
    )
}

