package com.kinderman.sdo.domain.model

/** Editable custom mechanical effect attached to a user-created or edited item. */
data class CustomItemEffectDraft(
    val id: String = "",
    val type: ItemEffectType = ItemEffectType.RULE,
    val value: Int = 0,
    val target: String = "",
    val condition: ItemEffectCondition = ItemEffectCondition.EQUIPPED,
    val description: String = "",
)

/**
 * Unified specification for creating an item from scratch or editing an existing item (DRY).
 * Replaces scattered draft fields and preserves all equipment attributes (regions, hands, range, LA, container capacity).
 */
data class CustomItemSpec(
    val name: String = "",
    val category: CanonicalItemCategory = CanonicalItemCategory.GENERAL_ITEM,
    val customCategoryLabel: String = "",
    val quality: ItemQuality = ItemQuality.COMMON,
    val quantity: Int = 1,
    val load: Int = 1,
    val backpackCapacity: Int = 0,
    val durabilityCurrent: Int = 1,
    val durabilityMax: Int = 1,
    val targetRegions: Set<BodyRegionSlot> = emptySet(),
    val handsRequired: Int = 1,
    val pg: Int = 0,
    val pl: Int = 0,
    val agilityLimit: Int? = null,
    val attackBonus: Int = 0,
    val damageBonus: Int = 0,
    val range: Int = 0,
    val enhancementSlots: Int = 0,
    val description: String = "",
    val extraEffects: List<CustomItemEffectDraft> = emptyList(),
) {
    val capabilities: ItemCategoryCapabilities get() = category.capabilities

    fun toInventoryItem(existing: InventoryItem? = null): InventoryItem {
        val orderedRegions = BodyRegionSlot.entries.filter(targetRegions::contains)
        val safeMaxDurability = durabilityMax.coerceAtLeast(1)
        val safeCurrentDurability = durabilityCurrent.coerceIn(0, safeMaxDurability)
        val base = existing ?: InventoryItem(
            state = InventoryState.STORED.storageCode,
            acquisitionSource = ItemAcquisitionSource.NARRATIVE,
            dataVersion = CURRENT_ITEM_DATA_VERSION,
        )
        return base.copy(
            name = name.trim().ifBlank { "Item sem nome" },
            category = resolveCategoryLabel(),
            quality = quality,
            quantity = quantity.coerceAtLeast(if (capabilities.isStackable) 0 else 1),
            load = load.coerceAtLeast(0),
            backpackCapacity = if (capabilities.isContainer) backpackCapacity.coerceAtLeast(0) else 0,
            durabilityCurrent = safeCurrentDurability,
            durabilityMax = safeMaxDurability,
            itemCondition = resolveCondition(existing, safeCurrentDurability),
            region = EquipmentRegions.formatSlots(orderedRegions),
            targetRegions = orderedRegions,
            handsRequiredOverride = if (capabilities.canWield) handsRequired.coerceIn(1, 2) else null,
            pg = if (capabilities.supportsProtectionStats) pg else 0,
            pl = if (capabilities.supportsProtectionStats) pl else 0,
            agilityLimit = if (capabilities.supportsProtectionStats) agilityLimit?.coerceAtLeast(0) else null,
            range = if (capabilities.supportsCombatStats) range.coerceAtLeast(0) else 0,
            enhancementSlots = enhancementSlots.coerceAtLeast(base.installedEnhancements.size),
            effect = description.trim(),
            mechanicalEffects = buildMechanicalEffects(orderedRegions, existing),
        )
    }

    private fun resolveCategoryLabel(): String =
        if (category == CanonicalItemCategory.UNKNOWN && customCategoryLabel.isNotBlank()) {
            customCategoryLabel.trim()
        } else {
            category.canonicalLabel
        }

    private fun resolveCondition(existing: InventoryItem?, currentDurability: Int): ItemCondition = when {
        existing?.isBroken == true && currentDurability == 0 -> ItemCondition.BROKEN
        currentDurability == 0 -> ItemCondition.SCRAP
        else -> ItemCondition.NORMAL
    }

    private fun buildMechanicalEffects(
        orderedRegions: List<BodyRegionSlot>,
        existing: InventoryItem?,
    ): List<ItemEffect> {
        val retainedExternal = retainUnmanagedEffects(existing)
        val generated = protectionEffects(orderedRegions) + combatEffects() + customExtraEffects()
        return (retainedExternal + generated).distinctBy(ItemEffect::id)
    }

    private fun retainUnmanagedEffects(existing: InventoryItem?): List<ItemEffect> {
        val managedIds = setOf("custom:pg", "custom:pl", "custom:la", "custom:attack", "custom:damage")
        return existing?.mechanicalEffects.orEmpty().filterNot { effect ->
            effect.id in managedIds ||
                effect.id.startsWith("custom:extra:") ||
                effect.id.endsWith(":pg") ||
                effect.id.endsWith(":pl") ||
                effect.id.endsWith(":la")
        }
    }

    private fun protectionEffects(orderedRegions: List<BodyRegionSlot>): List<ItemEffect> {
        if (!capabilities.supportsProtectionStats) return emptyList()
        val regionTarget = EquipmentRegions.formatSlots(orderedRegions)
        val pgCondition = if (category == CanonicalItemCategory.SHIELD) ItemEffectCondition.WIELDED else ItemEffectCondition.EQUIPPED
        return listOfNotNull(
            ItemEffect("custom:pg", ItemEffectType.PG, pg, condition = pgCondition, description = "Proteção geral do item.").takeIf { pg != 0 },
            ItemEffect("custom:pl", ItemEffectType.PL, pl, target = regionTarget, condition = ItemEffectCondition.EQUIPPED, description = "Proteção local do item.").takeIf { pl != 0 },
            agilityLimit?.let { ItemEffect("custom:la", ItemEffectType.AGILITY_LIMIT, it.coerceAtLeast(0), condition = ItemEffectCondition.EQUIPPED, description = "Limite de Agilidade do item.") },
        )
    }

    private fun combatEffects(): List<ItemEffect> {
        if (!capabilities.supportsCombatStats) return emptyList()
        return listOfNotNull(
            ItemEffect("custom:attack", ItemEffectType.ATTACK, attackBonus, condition = ItemEffectCondition.WIELDED, description = "Bônus de ataque do item.").takeIf { attackBonus != 0 },
            ItemEffect("custom:damage", ItemEffectType.PHYSICAL_DAMAGE, damageBonus, condition = ItemEffectCondition.WIELDED, description = "Bônus de dano do item.").takeIf { damageBonus != 0 },
        )
    }

    private fun customExtraEffects(): List<ItemEffect> = extraEffects.mapIndexed { idx, draft ->
        ItemEffect(
            id = draft.id.ifBlank { "custom:extra:$idx:${draft.type.name.lowercase()}" },
            type = draft.type,
            value = draft.value,
            target = draft.target.trim(),
            condition = draft.condition,
            description = draft.description.trim(),
        )
    }

    companion object {
        val editableCategories: List<CanonicalItemCategory> = listOf(
            CanonicalItemCategory.GENERIC_WEAPON,
            CanonicalItemCategory.ARMOR,
            CanonicalItemCategory.SHIELD,
            CanonicalItemCategory.ACCESSORY,
            CanonicalItemCategory.CONTAINER,
            CanonicalItemCategory.CONSUMABLE,
            CanonicalItemCategory.AMMUNITION,
            CanonicalItemCategory.TOOL,
            CanonicalItemCategory.TECHNOLOGY,
            CanonicalItemCategory.GENERAL_ITEM,
        )

        fun fromItem(item: InventoryItem): CustomItemSpec {
            val resolved = item.resolvedCategory()
            val attack = item.mechanicalEffects.firstOrNull { it.id == "custom:attack" || it.type == ItemEffectType.ATTACK }?.value ?: 0
            val damage = item.mechanicalEffects.firstOrNull { it.id == "custom:damage" || it.type == ItemEffectType.PHYSICAL_DAMAGE }?.value ?: 0
            val extra = item.mechanicalEffects
                .filter { it.id.startsWith("custom:extra:") }
                .map { effect ->
                    CustomItemEffectDraft(
                        id = effect.id,
                        type = effect.type,
                        value = effect.value,
                        target = effect.target,
                        condition = effect.condition,
                        description = effect.description,
                    )
                }
            return CustomItemSpec(
                name = item.name,
                category = resolved.canonical,
                customCategoryLabel = if (resolved.canonical == CanonicalItemCategory.UNKNOWN) item.category else "",
                quality = item.quality,
                quantity = item.quantity.coerceAtLeast(if (item.isStackableItem()) 0 else 1),
                load = item.load,
                backpackCapacity = item.backpackCapacity,
                durabilityCurrent = item.durabilityCurrent.coerceAtLeast(0),
                durabilityMax = item.durabilityMax.coerceAtLeast(1),
                targetRegions = item.resolvedTargetRegions().toSet(),
                handsRequired = item.handsRequired(),
                pg = item.pg,
                pl = item.pl,
                agilityLimit = item.agilityLimit,
                attackBonus = attack,
                damageBonus = damage,
                range = item.range,
                enhancementSlots = item.enhancementSlots,
                description = item.effect,
                extraEffects = extra,
            )
        }
    }
}
