package com.kinderman.sdo.domain.catalog

import com.kinderman.sdo.domain.model.CanonicalItemCategory
import com.kinderman.sdo.domain.model.CURRENT_ITEM_DATA_VERSION
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemEffect
import com.kinderman.sdo.domain.model.ItemEffectCondition
import com.kinderman.sdo.domain.model.ItemEffectType
import com.kinderman.sdo.domain.model.ItemPart
import com.kinderman.sdo.domain.model.inventoryState
import com.kinderman.sdo.domain.model.resolvedCategory
import com.kinderman.sdo.domain.model.resolvedTargetRegions
import com.kinderman.sdo.domain.model.resolvedWieldedHands
import com.kinderman.sdo.domain.model.withValidInventoryStates

fun Character.withNormalizedInventory(): Character {
    val normalized = inventory.mapNotNull(InventoryItem::normalized)
    return (if (normalized == inventory) this else copy(inventory = normalized)).withValidInventoryStates()
}

internal fun InventoryItem.normalized(): InventoryItem? {
    val durabilityWasNotDefined = durabilityMax <= 0
    val cleaned = normalizeBaseFields(durabilityWasNotDefined)
    val resolved = ItemCreationRules.inventoryTemplate(catalogEntryId, name)
    return if (dataVersion >= CURRENT_ITEM_DATA_VERSION) {
        cleaned.normalizeCurrentVersion(resolved)
    } else {
        cleaned.normalizeLegacyVersion(original = this, resolved = resolved, durabilityWasNotDefined = durabilityWasNotDefined)
    }
}

private fun InventoryItem.normalizeBaseFields(durabilityWasNotDefined: Boolean): InventoryItem {
    val knownMaterialIds = (ItemCreationRules.weaponMaterials + ItemCreationRules.armorMaterials)
        .mapTo(hashSetOf(), ItemPart::id)
    val normalizedSecondaryMaterialId = secondaryMaterialId.takeIf { it != materialId && it in knownMaterialIds }.orEmpty()
    val validEnhancementIds = BundledItemCatalog.enhancements.mapTo(hashSetOf()) { it.part.id }
    val cleanedEnhancements = installedEnhancements.filter {
        it.catalogEntryId in validEnhancementIds && it.durabilityMax > 0 && it.durabilityCurrent > 0
    }.distinctBy { it.catalogEntryId }
    val cleanedEffects = mechanicalEffects.filterNot { effect ->
        effect.id.startsWith("gema_") || effect.id.startsWith("tech_") ||
            effect.id in gemIds || effect.id in technologyIds
    }
    val finalDurabilityMax = if (durabilityWasNotDefined) 1 else durabilityMax
    val finalDurabilityCurrent = if (durabilityWasNotDefined) 1 else durabilityCurrent.coerceIn(0, durabilityMax)
    return copy(
        durabilityCurrent = finalDurabilityCurrent,
        durabilityMax = finalDurabilityMax,
        secondaryMaterialId = normalizedSecondaryMaterialId,
        gemIds = emptyList(),
        technologyIds = emptyList(),
        gemSlots = 0,
        technologySlots = 0,
        installedEnhancements = cleanedEnhancements,
        enhancementSlots = enhancementSlots.coerceAtLeast(cleanedEnhancements.size),
        mechanicalEffects = (cleanedEffects + ItemCreationRules.enhancementEffects(cleanedEnhancements)).distinctBy(ItemEffect::id),
        targetRegions = resolvedTargetRegions(),
        wieldedHands = resolvedWieldedHands(),
        handsRequiredOverride = handsRequiredOverride?.coerceIn(1, 2),
        range = range.coerceAtLeast(0),
    )
}

private fun InventoryItem.normalizeCurrentVersion(
    resolved: Pair<com.kinderman.sdo.domain.model.CatalogEntry, com.kinderman.sdo.domain.model.BuiltItem>?,
): InventoryItem {
    if (resolved == null) {
        val mapped = resolvedCategory()
        val normalizedCategory = when (mapped.canonical) {
            CanonicalItemCategory.UNKNOWN, CanonicalItemCategory.UNCATEGORIZED -> category
            CanonicalItemCategory.LEGACY_NARRATIVE -> "LEGACY_NARRATIVE"
            else -> mapped.displayLabel
        }
        return copy(category = normalizedCategory)
    }
    val (entry, template) = resolved
    val resolvedCategoryLabel = category
        .takeUnless { it.isBlank() || it.equals("LEGACY_NARRATIVE", true) }
        ?.let { copy(category = it).resolvedCategory().displayLabel }
        ?: template.category
    return copy(
        category = resolvedCategoryLabel,
        catalogEntryId = catalogEntryId.ifBlank { entry.id },
        catalogVersion = maxOf(catalogVersion, entry.version),
        canonical = true,
        backpackCapacity = backpackCapacity.takeIf { it > 0 } ?: template.backpackCapacity,
    )
}

private fun InventoryItem.normalizeLegacyVersion(
    original: InventoryItem,
    resolved: Pair<com.kinderman.sdo.domain.model.CatalogEntry, com.kinderman.sdo.domain.model.BuiltItem>?,
    durabilityWasNotDefined: Boolean,
): InventoryItem {
    val normalizedState = inventoryState.storageCode
    val retainedEffects = (
        ItemCreationRules.componentEffects(original.modificationIds, emptyList(), emptyList()) + mechanicalEffects
        ).distinctBy(ItemEffect::id)
    if (resolved == null) {
        return copy(
            state = normalizedState,
            category = "LEGACY_NARRATIVE".takeIf { original.catalogEntryId.isBlank() && original.baseId.isBlank() } ?: original.category,
            mechanicalEffects = retainedEffects,
            dataVersion = CURRENT_ITEM_DATA_VERSION,
        )
    }
    val (entry, template) = resolved
    val canonical = template.toInventoryItem(
        original.acquisitionSource == com.kinderman.sdo.domain.model.ItemAcquisitionSource.HERITAGE,
    )
    val finalDurabilityMax = if (durabilityWasNotDefined) canonical.durabilityMax else maxOf(durabilityMax, canonical.durabilityMax)
    val finalDurabilityCurrent = if (durabilityWasNotDefined) {
        canonical.durabilityCurrent
    } else {
        durabilityCurrent.coerceIn(0, finalDurabilityMax)
    }
    return canonical.copy(
        id = original.id,
        state = normalizedState,
        quantity = original.quantity,
        linkedAshId = original.linkedAshId,
        ashPurity = original.ashPurity,
        acquisitionSource = original.acquisitionSource,
        heritageCost = original.heritageCost ?: canonical.heritageCost,
        purchasePrice = original.purchasePrice ?: canonical.purchasePrice,
        catalogEntryId = entry.id,
        catalogVersion = entry.version,
        canonical = true,
        acquiredAt = original.acquiredAt,
        secondaryMaterialId = secondaryMaterialId,
        durabilityCurrent = finalDurabilityCurrent,
        durabilityMax = finalDurabilityMax,
        mechanicalEffects = (canonical.mechanicalEffects + retainedEffects).distinctBy(ItemEffect::id),
        dataVersion = CURRENT_ITEM_DATA_VERSION,
    )
}
