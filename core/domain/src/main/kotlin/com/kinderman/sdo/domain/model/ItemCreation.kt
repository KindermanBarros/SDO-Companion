package com.kinderman.sdo.domain.model

data class ItemPart(
    val id: String,
    val name: String,
    val group: String,
    val creationCost: Int?,
    val price: Int,
    val load: Int = 0,
    val durability: Int = 0,
    val region: String = "",
    val effect: String = "",
    val pg: Int = 0,
    val pl: Int = 0,
    val agilityLimit: Int? = null,
    val backpackCapacity: Int = 0,
    val materialTier: String = "",
    val characterCreationVisible: Boolean = true,
    val traitIds: List<String> = emptyList(),
    val damageBonus: Int = 0,
    val damageReduction: Int = 0,
    val categoryDieShift: Int = 0,
    val enhancementSlots: Int = 0,
)

data class ItemCreationDraft(
    val step: Int = 1,
    val category: String = "Arma",
    val baseId: String = "",
    val materialId: String = "",
    val secondaryMaterialId: String = "",
    val quality: ItemQuality = ItemQuality.COMMON,
    val modificationIds: List<String> = emptyList(),
    val enhancementIds: List<String> = emptyList(),
    val enhancementSlots: Int = 0,
    @Deprecated("Use enhancementIds") val gemIds: List<String> = emptyList(),
    @Deprecated("Use enhancementIds") val technologyIds: List<String> = emptyList(),
    @Deprecated("Use enhancementSlots") val gemSlots: Int = 0,
    @Deprecated("Use enhancementSlots") val technologySlots: Int = 0,
    val customName: String = "",
    val manualPrice: String = "",
    val commonName: String = "",
    val commonEffect: String = "",
    val commonLoad: Int = 0,
    val commonQuantity: Int = 1,
    val commonCategory: String = "Item",
    val commonRegion: String = "",
    val commonDurability: Int = 1,
    val commonPg: Int = 0,
    val commonPl: Int = 0,
    val commonAgilityLimit: Int? = null,
    val commonAttack: Int = 0,
    val commonDamage: Int = 0,
    val commonRange: Int = 0,
)

enum class ItemEffectType {
    ATTRIBUTE,
    KNOWLEDGE,
    ATTACK,
    PHYSICAL_DAMAGE,
    MAGIC_DAMAGE,
    PG,
    PL,
    AGILITY_LIMIT,
    DURABILITY,
    DAMAGE_REDUCTION,
    DIE_CATEGORY,
    GEM_POWER,
    RULE,
}

enum class ItemEffectCondition { EQUIPPED, WIELDED }

data class ItemEffect(
    val id: String = "",
    val type: ItemEffectType = ItemEffectType.RULE,
    val value: Int = 0,
    val target: String = "",
    val condition: ItemEffectCondition = ItemEffectCondition.WIELDED,
    val description: String = "",
    val resolvedTargetId: String = "",
    val onConsume: EffectOperation? = null,
)

data class ActiveItemEffect(
    val itemId: String,
    val itemName: String,
    val effect: ItemEffect,
)

private val TWO_HANDED_WEAPON_BASES = setOf(
    "espada_bastarda", "guarda_dupla", "montante", "clava", "glaive", "arco_composto",
    "besta_pesada", "fuzil_vapor", "estilhacadora", "fuzil_tesla",
)

/** Canonical hand requirement extracted from the Pesado characteristic. */
fun InventoryItem.handsRequired(): Int = if (baseId in TWO_HANDED_WEAPON_BASES && materialId != "ossos_comuns") 2 else 1

val Character.wieldedHandsUsed: Int get() = inventory.filter { it.inventoryState == InventoryState.WIELDED }
    .sumOf(InventoryItem::handsRequired)

private val SCRAP_SUPPRESSED_EFFECT_TYPES = setOf(ItemEffectType.ATTACK, ItemEffectType.GEM_POWER)
private val SCRAP_HALVED_EFFECT_TYPES = setOf(ItemEffectType.PG, ItemEffectType.PL)
private val EQUIPPED_OR_WIELDED = setOf(InventoryState.EQUIPPED, InventoryState.WIELDED)

private fun InventoryItem.isEffectActive(effect: ItemEffect): Boolean {
    val suppressedByScrap = isScrap && (effect.id in modificationIds || effect.type in SCRAP_SUPPRESSED_EFFECT_TYPES)
    if (suppressedByScrap) return false
    return when (effect.condition) {
        ItemEffectCondition.EQUIPPED -> inventoryState in EQUIPPED_OR_WIELDED
        ItemEffectCondition.WIELDED -> inventoryState == InventoryState.WIELDED
    }
}

private fun InventoryItem.effectiveItemEffect(effect: ItemEffect): ItemEffect =
    if (isScrap && effect.type in SCRAP_HALVED_EFFECT_TYPES) {
        effect.copy(value = effect.value / 2)
    } else {
        effect
    }

fun Character.activeItemEffects(): List<ActiveItemEffect> = inventory.flatMap { item ->
    if (item.isBroken) {
        emptyList()
    } else {
        item.mechanicalEffects
            .filter(item::isEffectActive)
            .map { effect -> ActiveItemEffect(item.id, item.name, item.effectiveItemEffect(effect)) }
    }
}

val Character.hasScrapAttackDisadvantage: Boolean get() = inventory.any {
    it.inventoryState == InventoryState.WIELDED && it.isScrap && it.isWeaponItem()
}

/** Number of damage-die categories lost by the active weapon because it is Scrap. */
val Character.scrapDamageDieCategoryPenalty: Int get() = if (hasScrapAttackDisadvantage) 1 else 0

data class EquipmentEffectAudit(
    val itemId: String,
    val itemName: String,
    val effectId: String,
    val type: ItemEffectType,
    val targetId: String,
    val value: Int,
    val description: String,
)

data class EquipmentEffectResolution(val entries: List<EquipmentEffectAudit>) {
    fun total(type: ItemEffectType, targetId: String? = null): Int = entries
        .filter { it.type == type && (targetId == null || it.targetId.equals(targetId, true)) }
        .sumOf(EquipmentEffectAudit::value)

    val attackBonus: Int get() = total(ItemEffectType.ATTACK)
    val physicalDamageBonus: Int get() = total(ItemEffectType.PHYSICAL_DAMAGE)
    val magicDamageBonus: Int get() = total(ItemEffectType.MAGIC_DAMAGE)
    val agilityLimit: Int? get() = entries.filter { it.type == ItemEffectType.AGILITY_LIMIT }.map { it.value }.minOrNull()
    fun durabilityBonus(itemId: String): Int = entries.filter { it.type == ItemEffectType.DURABILITY && it.itemId == itemId }.sumOf { it.value }
    val activeRules: List<EquipmentEffectAudit> get() = entries.filter { it.type == ItemEffectType.RULE }
}

object EquipmentEffectEngine {
    fun resolve(character: Character): EquipmentEffectResolution {
        val effects = character.activeItemEffects()
        val limited = effects.filter { it.effect.type in setOf(ItemEffectType.ATTRIBUTE, ItemEffectType.KNOWLEDGE) }
            .groupBy { active ->
                val family = when {
                    active.effect.id.startsWith("gema_") -> "GEM"
                    active.effect.id.startsWith("tech_") -> "TECHNOLOGY"
                    else -> "OTHER:${active.effect.id}"
                }
                Triple(active.effect.type, active.effect.resolvedTargetId.ifBlank { active.effect.target }, family)
            }.values.mapNotNull { group -> group.maxByOrNull { it.effect.value } }
        val stackable = effects.filterNot { it.effect.type in setOf(ItemEffectType.ATTRIBUTE, ItemEffectType.KNOWLEDGE) }
        return EquipmentEffectResolution((limited + stackable).map { active ->
            EquipmentEffectAudit(
                itemId = active.itemId,
                itemName = active.itemName,
                effectId = active.effect.id,
                type = active.effect.type,
                targetId = active.effect.resolvedTargetId.ifBlank { active.effect.target },
                value = active.effect.value,
                description = active.effect.description,
            )
        })
    }
}

fun Character.addInventoryItem(item: InventoryItem): Character {
    val targets = (attributes.flatMap { attribute -> attribute.skills.map { "${attribute.acronym}:${it.name}" } } +
        learnedKnowledges.map { it.id } + arcaneKnowledges.map { it.id } + battleTechniques.map { it.id })
        .filter(String::isNotBlank).sorted()
    val itemWithDurability = if (item.durabilityMax <= 0) item.copy(durabilityCurrent = 1, durabilityMax = 1)
        else item.copy(durabilityCurrent = item.durabilityCurrent.coerceIn(0, item.durabilityMax))
    val resolved = itemWithDurability.copy(mechanicalEffects = itemWithDurability.mechanicalEffects.map { effect ->
        if (effect.target != "*" || effect.resolvedTargetId.isNotBlank() || targets.isEmpty()) effect
        else effect.copy(resolvedTargetId = targets[Math.floorMod("${itemWithDurability.id}:${effect.id}".hashCode(), targets.size)])
    })
    val ammunitionName = when (resolved.baseId) {
        "arco_curto", "arco_longo", "arco_composto" -> "Flechas padrão"
        "besta_leve", "besta_pesada", "besta_repeticao", "lancadora" -> "Virotes padrão"
        "pistola_vapor", "rifle_vapor", "fuzil_vapor", "estilhacadora" -> "Projéteis de vapor padrão"
        "pistola_tesla", "rifle_tesla", "fuzil_tesla" -> "Bobinas Tesla padrão"
        "lanca_chamas" -> "Cargas incendiárias padrão"
        "canhao_acido" -> "Cápsulas ácidas padrão"
        "lanca_granadas" -> "Granadas padrão"
        else -> null
    }
    val ammunition = ammunitionName
        ?.takeIf { name -> inventory.none { existing -> existing.name.equals(name, ignoreCase = true) } }
        ?.let { name ->
            InventoryItem(
                name = name,
                category = "Munição",
                quantity = 10,
                load = 1,
                durabilityCurrent = 1,
                durabilityMax = 1,
                effect = "Munição compatível com ${resolved.name}.",
                catalogEntryId = "ammo.standard.${resolved.baseId}",
                canonical = true,
                acquisitionSource = resolved.acquisitionSource,
                heritageCost = 0.takeIf { resolved.acquisitionSource == ItemAcquisitionSource.HERITAGE },
            )
        }
    return copy(inventory = inventory + resolved + listOfNotNull(ammunition)).synchronizeItemPowers()
}

private fun InventoryItem.isPlainStackable(): Boolean =
    isStackableItem() && installedEnhancements.isEmpty() && modificationIds.isEmpty()

private fun InventoryItem.canMergeIntoCatalogStack(): Boolean =
    isPlainStackable() && durabilityMax <= 1

private fun InventoryItem.hasSameCatalogIdentity(candidate: InventoryItem): Boolean =
    if (candidate.catalogEntryId.isNotBlank()) {
        catalogEntryId == candidate.catalogEntryId
    } else {
        name.equals(candidate.name, ignoreCase = true) &&
            resolvedCategory().canonical == candidate.resolvedCategory().canonical
    }

private fun InventoryItem.matchesCatalogStack(candidate: InventoryItem): Boolean {
    if (!isPlainStackable()) return false
    if (acquisitionSource != candidate.acquisitionSource || linkedAshId != candidate.linkedAshId) return false
    return hasSameCatalogIdentity(candidate)
}

private fun Character.mergeIntoCatalogStack(
    matchingStack: InventoryItem,
    candidate: InventoryItem,
): Character {
    val incomingQty = candidate.quantity.coerceAtLeast(1)
    val baseQty = matchingStack.quantity.coerceAtLeast(0)
    val keepExistingLoad = matchingStack.linkedAshId.isNotBlank() ||
        matchingStack.resolvedCategory().canonical == CanonicalItemCategory.AMMUNITION
    val mergedLoad = if (keepExistingLoad) matchingStack.load else matchingStack.load + candidate.load
    val mergedCost = if (matchingStack.acquisitionSource == ItemAcquisitionSource.HERITAGE) {
        (matchingStack.heritageCost ?: 0) + (candidate.heritageCost ?: 0)
    } else {
        matchingStack.heritageCost
    }
    val updatedInventory = inventory.map { row ->
        if (row.id == matchingStack.id) {
            row.copy(quantity = baseQty + incomingQty, load = mergedLoad, heritageCost = mergedCost)
        } else {
            row
        }
    }
    return copy(inventory = updatedInventory).synchronizeItemPowers()
}

/**
 * Adds multiple selected catalogue items in a single atomic confirmation while respecting
 * stacking for stackable consumables/ammunition/materials, distinct instances for equipment/tools,
 * and automatic starter ammunition rules.
 */
fun Character.addCatalogInventoryItems(items: List<InventoryItem>): Character {
    if (items.isEmpty()) return this
    return items.fold(this) { acc, candidate ->
        val matchingStack = if (candidate.canMergeIntoCatalogStack()) {
            acc.inventory.firstOrNull { it.matchesCatalogStack(candidate) }
        } else {
            null
        }
        if (matchingStack != null) {
            acc.mergeIntoCatalogStack(matchingStack, candidate)
        } else {
            acc.addInventoryItem(candidate)
        }
    }
}

private fun Character.canSetQuickAccess(item: InventoryItem): Boolean {
    if (item.effectiveLoad() > 1) return false
    val otherQuickAccessCount = inventory.count {
        it.id != item.id && it.inventoryState == InventoryState.QUICK_ACCESS
    }
    return otherQuickAccessCount < 2
}

private fun Character.canWieldItem(item: InventoryItem): Boolean {
    val otherWieldedHands = inventory
        .filter { it.id != item.id && it.inventoryState == InventoryState.WIELDED }
        .sumOf(InventoryItem::handsRequired)
    return otherWieldedHands + item.handsRequired() <= 2
}

fun Character.withItemInventoryState(itemId: String, state: InventoryState): Character {
    val item = inventory.firstOrNull { it.id == itemId } ?: return this
    if (item.isBroken && state in EQUIPPED_OR_WIELDED) return this
    if (state == InventoryState.QUICK_ACCESS && !canSetQuickAccess(item)) return this
    if (state == InventoryState.BACKPACK && backpackCapacity == 0) return this
    if (state == InventoryState.WIELDED && !canWieldItem(item)) return this
    return copy(inventory = inventory.map { if (it.id == itemId) it.withInventoryState(state) else it })
        .synchronizeItemPowers()
}

private fun InventoryItem.isLoadContainer(): Boolean =
    category.equals("Recipiente de Carga", true) || backpackCapacity > 0

private class InventoryStateSanitizer(private val usableContainerId: String?) {
    private var quickSlots = 0
    private var hands = 0
    private val hasBackpack = usableContainerId != null

    fun sanitize(item: InventoryItem): InventoryItem {
        val state = item.inventoryState
        val valid = isStateValid(item, state)
        return if (valid) item.withInventoryState(state) else item.withInventoryState(InventoryState.STORED)
    }

    private fun isStateValid(item: InventoryItem, state: InventoryState): Boolean {
        if (item.isBroken && state in EQUIPPED_OR_WIELDED) return false
        return when (state) {
            InventoryState.EQUIPPED -> !item.isLoadContainer() || item.id == usableContainerId
            InventoryState.BACKPACK -> hasBackpack
            InventoryState.QUICK_ACCESS -> item.effectiveLoad() <= 1 && quickSlots++ < 2
            InventoryState.WIELDED -> tryReserveHands(item.handsRequired())
            InventoryState.STORED -> true
        }
    }

    private fun tryReserveHands(required: Int): Boolean {
        if (hands + required > 2) return false
        hands += required
        return true
    }
}

/** Repairs invalid persisted states without changing the item order or deleting valid items. */
fun Character.withValidInventoryStates(): Character {
    val usableContainerId = inventory
        .filter { !it.isBroken && it.inventoryState == InventoryState.EQUIPPED && it.isLoadContainer() }
        .maxByOrNull(InventoryItem::backpackCapacity)?.id
    val sanitizer = InventoryStateSanitizer(usableContainerId)
    val sanitized = inventory.map(sanitizer::sanitize)
    val activeEquipmentIds = sanitized.asSequence()
        .filterNot(InventoryItem::isBroken)
        .filter { it.inventoryState in EQUIPPED_OR_WIELDED }
        .mapTo(hashSetOf(), InventoryItem::id)
    val sanitizedRegions = bodyRegions.map { region ->
        region.copy(equippedItemIds = region.equippedItemIds.filter(activeEquipmentIds::contains))
    }
    return if (sanitized == inventory && sanitizedRegions == bodyRegions) {
        this
    } else {
        copy(inventory = sanitized, bodyRegions = sanitizedRegions).synchronizeItemPowers()
    }
}

/** Applies durability loss following the equipment rules: zero creates Scrap and
 * any further loss dealt to Scrap makes the item Broken. */
fun Character.damageInventoryItem(itemId: String, amount: Int = 1): Character {
    if (amount <= 0) return this
    val current = inventory.firstOrNull { it.id == itemId } ?: return this
    val damaged = when {
        current.isBroken -> current
        current.isScrap -> current.copy(
            itemCondition = ItemCondition.BROKEN,
            durabilityCurrent = 0,
            state = InventoryState.STORED.storageCode,
        )
        else -> {
            val durability = (current.durabilityCurrent - amount).coerceAtLeast(0)
            current.copy(
                durabilityCurrent = durability,
                itemCondition = if (durability == 0) ItemCondition.SCRAP else ItemCondition.NORMAL,
            )
        }
    }
    val brokenItemIds = setOfNotNull(itemId.takeIf { damaged.isBroken })
    return copy(
        inventory = inventory.map { item -> if (item.id == itemId) damaged else item },
        bodyRegions = bodyRegions.map { region ->
            region.copy(equippedItemIds = region.equippedItemIds.filterNot(brokenItemIds::contains))
        },
    )
        .synchronizeItemPowers()
}

/** Recycles a destroyed item into one narrative unit of scrap, without hidden currency. */
fun Character.recycleBrokenItem(itemId: String): Character {
    val broken = inventory.firstOrNull { it.id == itemId && it.isBroken } ?: return this
    val withoutBroken = removeInventoryItem(itemId)
    return withoutBroken.addInventoryItem(
        InventoryItem(
            name = "Sucata recuperada de ${broken.name.ifBlank { "item quebrado" }}",
            category = "Material",
            quantity = 1,
            load = 1,
            acquisitionSource = ItemAcquisitionSource.NARRATIVE,
        ),
    )
}

fun Character.synchronizeItemPowers(): Character {
    val gemEffects = activeItemEffects().filter { it.effect.type == ItemEffectType.GEM_POWER }
    val activeKeys = gemEffects.mapTo(hashSetOf()) { "${it.itemId}:${it.effect.id}" }
    val retained = powers.filterNot { it.sourceType == PowerSourceType.ITEM && it.linkedItemId.isNotBlank() && "${it.linkedItemId}:${it.catalogEntryId}" !in activeKeys }
    val existingKeys = retained.mapTo(hashSetOf()) { "${it.linkedItemId}:${it.catalogEntryId}" }
    val granted = gemEffects.filter { "${it.itemId}:${it.effect.id}" !in existingKeys }.map { active ->
        Power(
            id = "item:${active.itemId}:${active.effect.id}",
            name = active.effect.description.substringBefore('.').ifBlank { "Poder de gema" },
            effect = active.effect.description,
            sourceType = PowerSourceType.ITEM,
            sourceId = active.itemId,
            catalogEntryId = active.effect.id,
            canonicalSource = AbilitySource.ITEM,
            linkedItemId = active.itemId,
        )
    }
    return copy(powers = retained + granted)
}

enum class ItemQuality(
    val label: String,
    val creationAdjustment: Int,
    val priceMultiplier: Double,
) {
    MUNDANE("Mundana", -1, 0.25),
    COMMON("Comum", 0, 1.0),
    IMPROVED("Aprimorada", 3, 1.5),
    ICONIC("Icônica", 5, 2.0),
    MASTERPIECE("Obra-Prima", 8, 5.0),
    ARTIFACT("Artefato", 15, 100.0),
    ANCIENT("Anciã", 25, 10_000.0),
}

data class BuiltItem(
    val name: String,
    val category: String,
    val creationCost: Int?,
    val price: Int,
    val load: Int,
    val backpackCapacity: Int = 0,
    val durability: Int,
    val region: String,
    val effect: String,
    val pg: Int = 0,
    val pl: Int = 0,
    val agilityLimit: Int? = null,
    val quality: ItemQuality = ItemQuality.COMMON,
    val baseId: String = "",
    val materialId: String = "",
    val secondaryMaterialId: String = "",
    val modificationIds: List<String> = emptyList(),
    val installedEnhancements: List<InstalledEnhancement> = emptyList(),
    val enhancementSlots: Int = 0,
    @Deprecated("Use installedEnhancements") val gemIds: List<String> = emptyList(),
    @Deprecated("Use installedEnhancements") val technologyIds: List<String> = emptyList(),
    @Deprecated("Use enhancementSlots") val gemSlots: Int = 0,
    @Deprecated("Use enhancementSlots") val technologySlots: Int = 0,
    val mechanicalEffects: List<ItemEffect> = emptyList(),
) {
    fun toInventoryItem(initialCreation: Boolean = false) = InventoryItem(
        name = name,
        load = load,
        backpackCapacity = backpackCapacity,
        durabilityCurrent = durability.coerceAtLeast(1),
        durabilityMax = durability.coerceAtLeast(1),
        itemCondition = ItemCondition.NORMAL,
        region = region,
        effect = effect,
        pg = pg,
        pl = pl,
        category = category,
        agilityLimit = agilityLimit,
        quality = quality,
        quantity = if (category.equals("Munição", true)) 10 else 0,
        baseId = baseId,
        materialId = materialId,
        secondaryMaterialId = secondaryMaterialId,
        modificationIds = modificationIds,
        installedEnhancements = installedEnhancements,
        enhancementSlots = enhancementSlots,
        mechanicalEffects = mechanicalEffects,
        dataVersion = CURRENT_ITEM_DATA_VERSION,
        acquisitionSource = if (initialCreation) ItemAcquisitionSource.HERITAGE else ItemAcquisitionSource.CRAFTED,
        heritageCost = creationCost.takeIf { initialCreation },
        purchasePrice = null,
    )
}

const val CURRENT_ITEM_DATA_VERSION = 8

fun InventoryItem.initialCreationCost(): Int = heritageCost.takeIf { acquisitionSource == ItemAcquisitionSource.HERITAGE } ?: 0

fun InventoryItem.participatesInInitialCreation(): Boolean = acquisitionSource == ItemAcquisitionSource.HERITAGE

/** Inventory-state choices shared by the sheet and player session actions. */
fun Character.validInventoryStates(item: InventoryItem): List<InventoryState> = buildList {
    if (item.isWieldableItem()) add(InventoryState.WIELDED)
    if (item.isBodyEquippableItem()) add(InventoryState.EQUIPPED)
    val quickAccessCount = inventory.count { it.inventoryState == InventoryState.QUICK_ACCESS && it.id != item.id }
    if (item.effectiveLoad() <= 1 && (item.inventoryState == InventoryState.QUICK_ACCESS || quickAccessCount < 2)) {
        add(InventoryState.QUICK_ACCESS)
    }
    if (backpackCapacity > 0) add(InventoryState.BACKPACK)
    add(InventoryState.STORED)
}
