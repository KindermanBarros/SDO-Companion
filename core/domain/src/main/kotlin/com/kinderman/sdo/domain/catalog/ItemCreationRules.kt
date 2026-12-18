package com.kinderman.sdo.domain.catalog

import com.kinderman.sdo.domain.model.BuiltItem
import com.kinderman.sdo.domain.model.CatalogEntry
import com.kinderman.sdo.domain.model.CatalogKind
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemAcquisitionSource
import com.kinderman.sdo.domain.model.ItemPart
import com.kinderman.sdo.domain.model.ItemQuality
import com.kinderman.sdo.domain.model.ItemEffect
import com.kinderman.sdo.domain.model.ItemEffectCondition
import com.kinderman.sdo.domain.model.ItemEffectType
import com.kinderman.sdo.domain.model.EnhancementKind
import com.kinderman.sdo.domain.model.InstalledEnhancement
import com.kinderman.sdo.domain.model.resolvedItemCategory
import kotlin.math.roundToInt
import java.util.Locale

object ItemCreationRules {
    const val HERITAGE_BUDGET = 30

    private fun structuredMaterials(weapon: Boolean): List<ItemPart> =
        GeneratedStructuredItemCatalog.materials.map { material ->
            val effect = if (weapon) material.weapon else material.armor
            ItemPart(
                id = material.id,
                name = material.name,
                group = when (material.tier) {
                    MaterialTier.COMMON -> "Material comum"
                    MaterialTier.UNCOMMON -> "Material incomum"
                    MaterialTier.RARE -> "Material raro"
                    MaterialTier.ANCESTRAL -> "Material ancestral"
                },
                creationCost = material.ph,
                price = material.money,
                durability = effect.durability,
                agilityLimit = effect.agilityLimit,
                materialTier = material.tier.name,
                characterCreationVisible = material.characterCreationVisible,
                traitIds = effect.traitIds,
                damageBonus = effect.damageBonus,
                damageReduction = effect.damageReduction,
                pg = effect.pg,
                pl = effect.pl,
                categoryDieShift = effect.categoryDieShift,
            )
        }

    private fun mergeMaterials(legacy: List<ItemPart>, structured: List<ItemPart>): List<ItemPart> =
        (legacy.filterNot { old -> structured.any { it.id == old.id } } + structured)
            .sortedWith(compareBy(ItemPart::materialTier, ItemPart::name))

    val weaponMaterials = mergeMaterials(BundledItemCatalog.weaponMaterials, structuredMaterials(weapon = true))
    val armorMaterials = mergeMaterials(BundledItemCatalog.armorMaterials, structuredMaterials(weapon = false))
    val weaponBases = BundledItemCatalog.weaponBases
    val armorBases = BundledItemCatalog.armorBases
    val weaponModifications = BundledItemCatalog.modifications
        .filter { "Arma" in it.compatibleItemTypes }.map { it.part.copy(group = "Modificação de arma") }
    val armorModifications = BundledItemCatalog.modifications
        .filter { definition -> definition.compatibleItemTypes.any { it in setOf("Armadura", "Acessório", "Escudo") } }
        .map { it.part.copy(group = "Modificação de armadura") }

    fun compatibleModifications(base: ItemPart, weapon: Boolean): List<ItemPart> =
        (if (weapon) weaponModifications else armorModifications)
            .filter { modification ->
                BundledItemCatalog.modifications.firstOrNull { it.part.id == modification.id }?.supports(base) == true
            }

    /** Keeps item modifications valid when a prerequisite or an exclusive option changes. */
    fun toggleModification(current: List<ItemPart>, item: ItemPart): List<ItemPart> {
        if (current.any { it.id == item.id }) {
            val removedIds = when (item.id) {
                "ajustada" -> setOf("ajustada", "sob_medida")
                else -> setOf(item.id)
            }
            return current.filterNot { it.id in removedIds }
        }

        var next = current + item
        if (item.id.startsWith("encaixe_aprimoramento_")) {
            next = next.filterNot { it.id.startsWith("encaixe_aprimoramento_") && it.id != item.id }
        }
        if (item.id == "nobre") next = next.filterNot { it.id == "chamativa" }
        if (item.id == "chamativa") next = next.filterNot { it.id == "nobre" }
        if (item.id == "sob_medida" && next.none { it.id == "ajustada" }) {
            armorModifications.firstOrNull { it.id == "ajustada" }?.let { next = next + it }
        }
        return next.distinctBy(ItemPart::id)
    }

    val gemComponents = BundledItemCatalog.gems.map { it.part }
    val technologyComponents = BundledItemCatalog.technologies.map { it.part }
    val enhancementComponents = gemComponents + technologyComponents

    fun compatibleEnhancements(base: ItemPart, initialCreation: Boolean): List<ItemPart> {
        val itemType = when (base.group) {
            "Armadura" -> "Armadura"; "Escudo" -> "Escudo"; "Acessório" -> "Acessório"; else -> "Arma"
        }
        return BundledItemCatalog.enhancements.filter { definition ->
            itemType in definition.compatibleItemTypes && definition.supports(base) &&
                (!initialCreation || definition.characterCreationVisible)
        }.map(ItemComponentDefinition::part)
    }

    fun enhancementIsTechnology(id: String): Boolean =
        BundledItemCatalog.technologies.any { it.part.id == id }

    fun enhancementCategory(id: String): String =
        BundledItemCatalog.enhancements.first { it.part.id == id }.category

    fun enhancementRarity(id: String): String =
        BundledItemCatalog.enhancements.first { it.part.id == id }.part.materialTier

    fun enhancementCreationOptions(technology: Boolean): List<ItemPart> =
        BundledItemCatalog.enhancements.filter {
            (it.kind == "TECHNOLOGY") == technology && it.characterCreationVisible
        }.map(ItemComponentDefinition::part)

    fun traitName(id: String): String = GeneratedStructuredItemCatalog.traits.firstOrNull { it.id == id }?.name ?: id

    fun traitDescription(id: String): String = GeneratedStructuredItemCatalog.traits.firstOrNull { it.id == id }?.description.orEmpty()

    fun qualitiesFor(initialCreation: Boolean): List<ItemQuality> =
        ItemQuality.entries.filterNot { initialCreation && it == ItemQuality.ANCIENT }

    fun materialsFor(materials: List<ItemPart>, initialCreation: Boolean): List<ItemPart> =
        materials.filter { material ->
            !initialCreation || (material.creationCost != null && material.characterCreationVisible && material.materialTier != MaterialTier.ANCESTRAL.name)
        }

    fun mixMaterials(primary: ItemPart, secondary: ItemPart?): ItemPart {
        if (secondary == null) return primary
        require(primary.id != secondary.id) { "Uma liga precisa de dois materiais diferentes." }
        val creationCost = listOf(primary.creationCost, secondary.creationCost)
            .takeUnless { costs -> costs.any { it == null } }
            ?.filterNotNull()?.sum()
        val tierOrder = listOf("", MaterialTier.COMMON.name, MaterialTier.UNCOMMON.name, MaterialTier.RARE.name, MaterialTier.ANCESTRAL.name)
        val tier = listOf(primary.materialTier, secondary.materialTier).maxBy { tierOrder.indexOf(it) }
        return primary.copy(
            id = "${primary.id}+${secondary.id}",
            name = "${primary.name} + ${secondary.name}",
            group = "Liga ${tier.lowercase(Locale.ROOT)}",
            creationCost = creationCost,
            price = primary.price + secondary.price,
            load = (primary.load + secondary.load + 1) / 2,
            durability = (primary.durability + secondary.durability + 1) / 2,
            agilityLimit = listOfNotNull(primary.agilityLimit, secondary.agilityLimit).minOrNull(),
            materialTier = tier,
            characterCreationVisible = primary.characterCreationVisible && secondary.characterCreationVisible && tier != MaterialTier.ANCESTRAL.name,
            traitIds = (primary.traitIds + secondary.traitIds).distinct(),
            damageBonus = (primary.damageBonus + secondary.damageBonus + 1) / 2,
            damageReduction = (primary.damageReduction + secondary.damageReduction + 1) / 2,
            pg = (primary.pg + secondary.pg + 1) / 2,
            pl = (primary.pl + secondary.pl + 1) / 2,
            categoryDieShift = (primary.categoryDieShift + secondary.categoryDieShift + 1) / 2,
        )
    }

    private val armorGroups = setOf("Armadura", "Escudo", "Acessório")
    private val protectiveGroups = setOf("Armadura", "Escudo")
    private val standardPrices = intArrayOf(
        5, 20, 45, 90, 150, 250,
        400, 600, 850, 1_250, 1_700,
        2_200, 2_800, 3_500, 4_200, 5_000,
        6_000, 7_000, 8_200, 9_500, 11_000,
        13_000, 15_500, 18_000, 21_500, 25_000,
        30_000, 36_000, 43_000, 51_000, 60_000,
    )

    fun build(
        base: ItemPart,
        material: ItemPart,
        modifications: List<ItemPart>,
        gemSlots: Int,
        technologySlots: Int,
        customName: String = "",
        quality: ItemQuality = ItemQuality.COMMON,
        components: List<ItemPart> = emptyList(),
        technologies: List<ItemPart> = emptyList(),
        priceOverride: Int? = null,
        secondaryMaterial: ItemPart? = null,
        enhancementSlots: Int? = null,
    ): BuiltItem {
        val effectiveMaterial = mixMaterials(material, secondaryMaterial)
        val installedComponents = if (quality == ItemQuality.MUNDANE) emptyList() else components
        val effectiveSlots = resolveEnhancementSlots(
            base, modifications, enhancementSlots, gemSlots + technologySlots, quality,
        )
        require(installedComponents.size + technologies.size <= effectiveSlots) {
            "Cada Gema ou Tecnologia precisa de um Espaço de Aprimoramento."
        }
        val allParts = listOf(base, effectiveMaterial) + modifications + installedComponents + technologies
        val armor = base.group in armorGroups
        val protective = base.group in protectiveGroups
        val (pg, pl) = computeProtection(base, effectiveMaterial, modifications, quality)
        val agilityLimit = computeAgilityLimit(base, effectiveMaterial, modifications)
        val referencePrice = (allParts.sumOf(ItemPart::price) * quality.priceMultiplier).roundToInt().coerceAtLeast(0)
        val mechanicalEffects = (
            componentEffects(modifications.map(ItemPart::id), installedComponents.map(ItemPart::id), technologies.map(ItemPart::id)) +
                materialMechanicalEffects(effectiveMaterial, armor, protective) +
                equipmentEffects(base, pg, pl, agilityLimit, quality)
            ).distinctBy(ItemEffect::id)
        return BuiltItem(
            name = customName.ifBlank { "${base.name} de ${effectiveMaterial.name}" },
            category = base.group,
            creationCost = computeCreationCost(allParts, quality),
            price = priceOverride?.coerceAtLeast(0) ?: referencePrice,
            load = (base.load + effectiveMaterial.load + modifications.sumOf(ItemPart::load)).coerceAtLeast(1),
            durability = effectiveMaterial.durability,
            region = base.region,
            effect = buildEffectDetails(allParts, quality, armor),
            pg = pg,
            pl = pl,
            agilityLimit = agilityLimit,
            quality = quality,
            baseId = base.id,
            materialId = material.id,
            secondaryMaterialId = secondaryMaterial?.id.orEmpty(),
            modificationIds = modifications.map(ItemPart::id),
            installedEnhancements = installedComponents.map { enhancementState(it.id, EnhancementKind.GEM) } +
                technologies.map { enhancementState(it.id, EnhancementKind.TECHNOLOGY) },
            enhancementSlots = effectiveSlots,
            mechanicalEffects = mechanicalEffects,
        )
    }

    private fun resolveEnhancementSlots(
        base: ItemPart,
        modifications: List<ItemPart>,
        requestedExplicit: Int?,
        legacySlotSum: Int,
        quality: ItemQuality,
    ): Int {
        val catalogSlots = base.enhancementSlots + modifications.sumOf(ItemPart::enhancementSlots).coerceAtMost(5)
        val requestedSlots = requestedExplicit ?: legacySlotSum.takeIf { it > 0 } ?: catalogSlots
        return if (quality == ItemQuality.MUNDANE) 0 else requestedSlots.coerceAtMost(base.enhancementSlots + 5)
    }

    private fun computeCreationCost(parts: List<ItemPart>, quality: ItemQuality): Int? {
        val numericCosts = parts.map(ItemPart::creationCost)
        if (numericCosts.any { it == null }) return null
        return (numericCosts.filterNotNull().sum() + quality.creationAdjustment).coerceAtLeast(1)
    }

    private fun qualityPgBonus(quality: ItemQuality, protective: Boolean): Int =
        if (!protective) 0 else when (quality) {
            ItemQuality.IMPROVED, ItemQuality.ICONIC -> 1
            ItemQuality.MASTERPIECE, ItemQuality.ARTIFACT, ItemQuality.ANCIENT -> 2
            else -> 0
        }

    private fun qualityPlBonus(quality: ItemQuality, armor: Boolean): Int =
        if (!armor) 0 else when (quality) {
            ItemQuality.ICONIC -> 1
            ItemQuality.MASTERPIECE, ItemQuality.ARTIFACT, ItemQuality.ANCIENT -> 2
            else -> 0
        }

    private fun computeProtection(
        base: ItemPart,
        material: ItemPart,
        modifications: List<ItemPart>,
        quality: ItemQuality,
    ): Pair<Int, Int> {
        val armor = base.group in armorGroups
        val protective = base.group in protectiveGroups
        val materialPg = if (protective) material.pg else 0
        val rawPg = base.pg + materialPg + modifications.sumOf(ItemPart::pg) + qualityPgBonus(quality, protective)
        val rawPl = if (quality == ItemQuality.MUNDANE) {
            0
        } else {
            base.pl + material.pl + modifications.sumOf(ItemPart::pl) + qualityPlBonus(quality, armor)
        }
        val scrapArmor = armor && material.id == "sucata"
        val pg = if (scrapArmor) rawPg / 2 else rawPg
        val pl = if (scrapArmor) rawPl / 2 else rawPl
        return pg to pl
    }

    private fun computeAgilityLimit(
        base: ItemPart,
        material: ItemPart,
        modifications: List<ItemPart>,
    ): Int? {
        val baseLimit = if (base.id in setOf("jaqueta_revestida", "sapatilhas")) {
            base.agilityLimit
        } else {
            listOfNotNull(base.agilityLimit, material.agilityLimit).minOrNull()
        }
        val adjustment = modifications.sumOf { modification ->
            when (modification.id) {
                "robusta" -> -1
                "ajustada" -> 1
                "sob_medida" -> 2
                else -> 0
            }
        }
        return baseLimit?.let { (it + adjustment).coerceAtLeast(0) }
    }

    private fun buildEffectDetails(parts: List<ItemPart>, quality: ItemQuality, armor: Boolean): String =
        (parts.map(ItemPart::effect) + listOfNotNull(qualityEffect(quality, armor)))
            .filter(String::isNotBlank)
            .joinToString("\n")

    private fun materialMechanicalEffects(
        material: ItemPart,
        armor: Boolean,
        protective: Boolean,
    ): List<ItemEffect> = buildList {
        if (material.damageBonus != 0) {
            add(
                ItemEffect(
                    id = "material:${material.id}:damage",
                    type = ItemEffectType.PHYSICAL_DAMAGE,
                    value = material.damageBonus,
                    condition = ItemEffectCondition.WIELDED,
                    description = "Bônus de dano concedido pelo material.",
                ),
            )
        }
        if (protective && material.damageReduction != 0) {
            add(
                ItemEffect(
                    id = "material:${material.id}:reduction",
                    type = ItemEffectType.DAMAGE_REDUCTION,
                    value = material.damageReduction,
                    condition = ItemEffectCondition.EQUIPPED,
                    description = "Redução de dano concedida pelo material.",
                ),
            )
        }
        if (!armor && material.categoryDieShift != 0) {
            add(
                ItemEffect(
                    id = "material:${material.id}:die-category",
                    type = ItemEffectType.DIE_CATEGORY,
                    value = material.categoryDieShift,
                    condition = ItemEffectCondition.WIELDED,
                    description = "Alteração da categoria de dado concedida pelo material.",
                ),
            )
        }
    }

    fun complexity(cost: Int?): String = when (cost) {
        null -> "CD 25+; projeto definido pelo Historiador"
        in 0..2 -> "CD 9; 2 Progressos; 1 hora por teste"
        in 3..5 -> "CD 12; 3 Progressos; 2 horas por teste"
        in 6..8 -> "CD 15; 5 Progressos; 4 horas por teste"
        in 9..12 -> "CD 18; 7 Progressos; 1 dia por teste"
        in 13..17 -> "CD 20; 9 Progressos; 2 dias por teste"
        in 18..22 -> "CD 22; 12 Progressos; 1 semana por teste"
        else -> "CD 25; 15 Progressos; 2 semanas por teste"
    }

    fun standardPrice(cost: Int): Int = standardPrices[cost.coerceIn(0, standardPrices.lastIndex)]

    fun qualityEffect(quality: ItemQuality, armor: Boolean): String? = when (quality) {
        ItemQuality.MUNDANE -> if (armor) "Mundana: não concede PL nem possui espaços." else "Mundana: -1 Categoria de Dado e sem espaços."
        ItemQuality.COMMON -> null
        ItemQuality.IMPROVED -> if (armor) "Aprimorada: +1 PG." else "Aprimorada: +1 Ataque e +1 dano."
        ItemQuality.ICONIC -> if (armor) "Icônica: +1 PG, +1 PL e +1 espaço de melhoria." else "Icônica: +1 Ataque, +1 dano e +1 espaço de melhoria."
        ItemQuality.MASTERPIECE -> if (armor) "Obra-Prima: +2 PG, +2 PL e +2 espaços de melhoria." else "Obra-Prima: +2 Ataque, +2 dano e +2 espaços de melhoria."
        ItemQuality.ARTIFACT -> "Artefato: imune ao desgaste normal e possui um Poder de Item."
        ItemQuality.ANCIENT -> "Anciã: habilidade única; exige Maestria 7 para criação."
    }

    private data class CatalogBundle(
        val entries: List<CatalogEntry>,
        val inventoryTemplates: Map<String, BuiltItem>,
    )

    private val catalogBundle: CatalogBundle by lazy {
        val commonWeapon = weaponMaterials.firstOrNull { it.id == "ligas_comuns" } ?: weaponMaterials.firstOrNull()
        val commonArmor = armorMaterials.firstOrNull { it.id == "ligas_comuns" } ?: armorMaterials.firstOrNull()
        val built = commonWeapon?.let { material ->
            weaponBases.map { build(it, material, emptyList(), 0, 0) }
        }.orEmpty() + armorBases.mapNotNull { base ->
            val material = if (base.id == "gibao") {
                armorMaterials.firstOrNull { it.id == "organico" }
            } else commonArmor
            material?.let { build(base, it, emptyList(), 0, 0) }
        }
        val regular = built.mapIndexed { index, item -> item.catalogEntry("item.regular_$index") }
        val starterItems = BundledItemCatalog.catalogItems.map { definition ->
            definition.part.toBuiltItem()
        }
        val starters = BundledItemCatalog.catalogItems.zip(starterItems).map { (definition, item) ->
            item.catalogEntry(definition.part.id, definition.source, definition.ruleReference)
        }
        val entries = (regular + starters).distinctBy { it.name }
        CatalogBundle(
            entries = entries,
            inventoryTemplates = (regular.zip(built) + starters.zip(starterItems)).associate { (entry, item) -> entry.id to item },
        )
    }

    val catalog: List<CatalogEntry> get() = catalogBundle.entries

    internal fun inventoryTemplate(catalogEntryId: String): BuiltItem? =
        catalogBundle.inventoryTemplates[catalogEntryId]

    internal fun componentEffects(modificationIds: List<String>, gemIds: List<String>, technologyIds: List<String> = emptyList()) =
        (BundledItemCatalog.modifications.filter { it.part.id in modificationIds }.map { it.effect } +
            BundledItemCatalog.gems.filter { it.part.id in gemIds }.map { it.effect } +
            BundledItemCatalog.technologies.filter { it.part.id in technologyIds }.map { it.effect })
            .distinctBy { it.id }

    internal fun enhancementEffects(enhancements: List<InstalledEnhancement>) =
        BundledItemCatalog.enhancements
            .filter { definition -> enhancements.any {
                it.catalogEntryId == definition.part.id && it.durabilityCurrent > 0 &&
                    (definition.maxCharges == 0 || it.chargesCurrent > 0)
            } }
            .map(ItemComponentDefinition::effect)
            .distinctBy(ItemEffect::id)

    fun installEnhancement(item: InventoryItem, catalogEntryId: String): InventoryItem {
        require(item.installedEnhancements.size < item.enhancementSlots) { "O item não possui Espaço de Aprimoramento livre." }
        val definition = BundledItemCatalog.enhancements.first { it.part.id == catalogEntryId }
        require(definition.kind != "TECHNOLOGY" || item.installedEnhancements.none { it.catalogEntryId == catalogEntryId }) {
            "A mesma Tecnologia não pode ser instalada duas vezes no item."
        }
        val kind = if (definition.kind == "TECHNOLOGY") EnhancementKind.TECHNOLOGY else EnhancementKind.GEM
        val installed = item.installedEnhancements + enhancementState(catalogEntryId, kind)
        val componentIds = BundledItemCatalog.enhancements.mapTo(hashSetOf()) { it.effect.id }
        return item.copy(
            installedEnhancements = installed,
            mechanicalEffects = (item.mechanicalEffects.filterNot { it.id in componentIds } + enhancementEffects(installed)).distinctBy(ItemEffect::id),
        )
    }

    fun removeEnhancement(item: InventoryItem, installationId: String): InventoryItem {
        val installed = item.installedEnhancements.filterNot { it.id == installationId }
        val componentIds = BundledItemCatalog.enhancements.mapTo(hashSetOf()) { it.effect.id }
        return item.copy(
            installedEnhancements = installed,
            mechanicalEffects = (item.mechanicalEffects.filterNot { it.id in componentIds } + enhancementEffects(installed)).distinctBy(ItemEffect::id),
        )
    }

    private fun enhancementState(id: String, kind: EnhancementKind): InstalledEnhancement {
        val definition = BundledItemCatalog.enhancements.first { it.part.id == id }
        return InstalledEnhancement(
            catalogEntryId = id,
            kind = kind,
            durabilityCurrent = definition.part.durability.coerceAtLeast(1),
            durabilityMax = definition.part.durability.coerceAtLeast(1),
            chargesCurrent = definition.maxCharges,
            chargesMax = definition.maxCharges,
        )
    }

    private fun weaponQualityBonus(quality: ItemQuality): Int = when (quality) {
        ItemQuality.IMPROVED, ItemQuality.ICONIC -> 1
        ItemQuality.MASTERPIECE, ItemQuality.ARTIFACT, ItemQuality.ANCIENT -> 2
        else -> 0
    }

    private fun weaponQualityEffects(baseId: String, quality: ItemQuality): List<ItemEffect> {
        val bonus = weaponQualityBonus(quality)
        if (bonus <= 0) return emptyList()
        return listOf(
            ItemEffect("$baseId:quality:attack", ItemEffectType.ATTACK, bonus, condition = ItemEffectCondition.WIELDED, description = "Ataque concedido pela qualidade ${quality.label}."),
            ItemEffect("$baseId:quality:damage", ItemEffectType.PHYSICAL_DAMAGE, bonus, condition = ItemEffectCondition.WIELDED, description = "Dano concedido pela qualidade ${quality.label}."),
        )
    }

    private fun equipmentEffects(
        base: ItemPart,
        pg: Int,
        pl: Int,
        agilityLimit: Int?,
        quality: ItemQuality,
    ): List<ItemEffect> = buildList {
        val armor = base.group in armorGroups
        val isShield = base.group == "Escudo"
        if (pg != 0) {
            val condition = if (isShield) ItemEffectCondition.WIELDED else ItemEffectCondition.EQUIPPED
            add(ItemEffect("${base.id}:pg", ItemEffectType.PG, pg, condition = condition, description = "Proteção geral do item."))
        }
        if (pl != 0) {
            add(ItemEffect("${base.id}:pl", ItemEffectType.PL, pl, condition = ItemEffectCondition.EQUIPPED, description = "Proteção local do item."))
        }
        agilityLimit?.let {
            add(ItemEffect("${base.id}:la", ItemEffectType.AGILITY_LIMIT, it, condition = ItemEffectCondition.EQUIPPED, description = "Limite de Agilidade do item."))
        }
        if (!armor) addAll(weaponQualityEffects(base.id, quality))
    }

    internal fun inventoryTemplate(catalogEntryId: String, name: String): Pair<CatalogEntry, BuiltItem>? {
        val entry = catalogBundle.entries.firstOrNull { it.id == catalogEntryId }
            ?: catalogBundle.entries.firstOrNull { it.name.normalizedItemName() == name.normalizedItemName() }
            ?: return null
        return entry to (catalogBundle.inventoryTemplates[entry.id] ?: return null)
    }

    private fun BuiltItem.catalogEntry(
        id: String,
        source: String = "Tabelas canônicas de equipamentos",
        ruleReference: String = "03 - Regras/Balanceamento de Criação e Equipamentos.md",
    ) = CatalogEntry(
        id = id, kind = CatalogKind.ITEM, name = name, group = category, summary = effect,
        source = source, creationCost = creationCost?.toString() ?: "#",
        price = price, load = load, durability = durability.takeIf { it > 0 }?.let { "$it/$it" }.orEmpty(), region = region,
        version = BuiltInCatalog.VERSION,
        ruleReference = ruleReference,
    )

    private fun ItemPart.toBuiltItem() = BuiltItem(
        name = name,
        category = group,
        creationCost = creationCost,
        price = price,
        load = load,
        backpackCapacity = backpackCapacity,
        durability = durability,
        region = region,
        effect = effect,
        pg = pg,
        pl = pl,
        agilityLimit = agilityLimit,
    )
}

private fun String.normalizedItemName(): String = trim().lowercase(Locale.ROOT)

fun CatalogEntry.toInventoryItem(initialCreation: Boolean = false): InventoryItem {
    val template = ItemCreationRules.inventoryTemplate(id)
    if (template != null) {
        return template.toInventoryItem(initialCreation).copy(
            catalogEntryId = id,
            catalogVersion = version,
            canonical = true,
        )
    }
    val resolvedCategory = resolvedItemCategory().displayLabel
    return InventoryItem(
        name = name,
        load = load,
        backpackCapacity = backpackCapacity,
        durabilityCurrent = durability.toDurabilityPair().first,
        durabilityMax = durability.toDurabilityPair().second,
        region = region,
        effect = listOfNotNull(
            "Categoria: $resolvedCategory".takeIf { resolvedCategory.isNotBlank() },
            summary.takeIf(String::isNotBlank),
        ).joinToString("\n"),
        category = resolvedCategory,
        acquisitionSource = if (initialCreation) ItemAcquisitionSource.HERITAGE else ItemAcquisitionSource.NARRATIVE,
        heritageCost = if (initialCreation) (creationCost.toIntOrNull() ?: 1).coerceAtLeast(1) else null,
        purchasePrice = null,
        catalogEntryId = id,
        catalogVersion = version,
        canonical = true,
        dataVersion = com.kinderman.sdo.domain.model.CURRENT_ITEM_DATA_VERSION,
    )
}

private fun String.toDurabilityPair(): Pair<Int, Int> {
    val values = split('/')
    val maximum = values.getOrNull(1)?.toIntOrNull() ?: values.firstOrNull()?.toIntOrNull() ?: 1
    return (values.firstOrNull()?.toIntOrNull() ?: maximum).coerceIn(0, maximum) to maximum
}
