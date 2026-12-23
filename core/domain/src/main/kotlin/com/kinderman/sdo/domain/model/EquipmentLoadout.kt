package com.kinderman.sdo.domain.model

/** Explicit hand selection for wielding 1-handed or 2-handed items. */
enum class WieldHandSelection(val label: String, val slots: List<BodyRegionSlot>) {
    LEFT("Mão esquerda", listOf(BodyRegionSlot.HandLeft)),
    RIGHT("Mão direita", listOf(BodyRegionSlot.HandRight)),
    BOTH("Ambas as mãos", listOf(BodyRegionSlot.HandLeft, BodyRegionSlot.HandRight));

    companion object {
        fun fromSlots(slots: Collection<BodyRegionSlot>): WieldHandSelection? = when {
            BodyRegionSlot.HandLeft in slots && BodyRegionSlot.HandRight in slots -> BOTH
            BodyRegionSlot.HandLeft in slots -> LEFT
            BodyRegionSlot.HandRight in slots -> RIGHT
            else -> null
        }
    }
}

private val TWO_HANDED_WEAPON_BASES = setOf(
    "espada_bastarda", "guarda_dupla", "montante", "clava", "glaive", "arco_composto",
    "besta_pesada", "fuzil_vapor", "estilhacadora", "fuzil_tesla",
)

/** Canonical hand requirement honoring custom override before catalog Pesado base defaults. */
fun InventoryItem.handsRequired(): Int =
    handsRequiredOverride?.coerceIn(1, 2)
        ?: if (baseId in TWO_HANDED_WEAPON_BASES && materialId != "ossos_comuns") 2 else 1

/** Resolves which hand slots a wielded item currently occupies. */
fun InventoryItem.resolvedWieldedHands(): List<BodyRegionSlot> =
    wieldedHands.filter { it in EquipmentRegions.HAND_SLOTS }.distinct()

/**
 * Single-pass O(N) projection of a character's equipment across inventory, body regions, and hands.
 * Eliminates repeated linear scans across Compose cards and domain queries.
 */
data class CharacterEquipmentLoadout(
    val itemsById: Map<String, InventoryItem>,
    val wornByRegion: Map<BodyRegionSlot, List<InventoryItem>>,
    val wieldedByHand: Map<BodyRegionSlot, InventoryItem>,
    val wornRegionsByItemId: Map<String, List<BodyRegionSlot>>,
    val wieldedHandsByItemId: Map<String, List<BodyRegionSlot>>,
    val backShields: List<InventoryItem>,
    val activeContainer: InventoryItem?,
    val quickAccessItems: List<InventoryItem>,
) {
    fun wornIn(slot: BodyRegionSlot): List<InventoryItem> = wornByRegion[slot].orEmpty()

    fun wieldedIn(slot: BodyRegionSlot): InventoryItem? = wieldedByHand[slot]

    fun wornRegionsOf(itemId: String): List<BodyRegionSlot> = wornRegionsByItemId[itemId].orEmpty()

    fun wieldedHandsOf(itemId: String): List<BodyRegionSlot> = wieldedHandsByItemId[itemId].orEmpty()

    fun isWornOnBack(item: InventoryItem): Boolean =
        item.isShieldItem() && item.inventoryState == InventoryState.EQUIPPED && !item.isBroken

    fun placementBadge(item: InventoryItem): String {
        if (item.isBroken) return "QUEBRADO · GUARDADO"
        return when (item.inventoryState) {
            InventoryState.WIELDED -> {
                val handLabel = WieldHandSelection.fromSlots(wieldedHandsOf(item.id))?.label
                    ?: "${item.handsRequired()} mão(s)"
                "EMPUNHADO · ${handLabel.uppercase()}"
            }
            InventoryState.EQUIPPED -> when {
                item.isShieldItem() -> "NAS COSTAS (INATIVO)"
                item.isContainerItem() -> "VESTIDO · COSTAS (+${item.backpackCapacity} CARGA)"
                else -> {
                    val regions = EquipmentRegions.formatSlots(wornRegionsOf(item.id))
                    if (regions.isNotBlank()) "VESTIDO · ${regions.uppercase()}" else "VESTIDO"
                }
            }
            InventoryState.QUICK_ACCESS -> "ACESSO RÁPIDO"
            InventoryState.BACKPACK -> "MOCHILA"
            InventoryState.STORED -> "GUARDADO"
        }
    }
}

/** Builds a single-pass [CharacterEquipmentLoadout] from canonical [Character.bodyState] and [Character.inventory]. */
fun Character.equipmentLoadout(): CharacterEquipmentLoadout {
    val itemsById = inventory.associateBy(InventoryItem::id)
    val body = runCatching { canonicalBodyState() }.getOrNull()
    val (wornByRegion, wornRegionsByItemId) = indexWornEquipment(body, itemsById)
    val active = indexActiveInventorySlots(inventory)

    return CharacterEquipmentLoadout(
        itemsById = itemsById,
        wornByRegion = wornByRegion,
        wieldedByHand = active.wieldedByHand,
        wornRegionsByItemId = wornRegionsByItemId,
        wieldedHandsByItemId = active.wieldedHandsByItemId,
        backShields = active.backShields,
        activeContainer = active.activeContainer,
        quickAccessItems = active.quickAccessItems,
    )
}

private data class ActiveSlotIndex(
    val wieldedByHand: Map<BodyRegionSlot, InventoryItem>,
    val wieldedHandsByItemId: Map<String, List<BodyRegionSlot>>,
    val backShields: List<InventoryItem>,
    val activeContainer: InventoryItem?,
    val quickAccessItems: List<InventoryItem>,
)

private fun indexWornEquipment(
    body: BodyState?,
    itemsById: Map<String, InventoryItem>,
): Pair<Map<BodyRegionSlot, List<InventoryItem>>, Map<String, List<BodyRegionSlot>>> {
    val wornByRegion = linkedMapOf<BodyRegionSlot, MutableList<InventoryItem>>()
    val wornRegionsByItemId = linkedMapOf<String, MutableList<BodyRegionSlot>>()
    body?.regions?.forEach { region ->
        region.equippedItemIds.forEach { instanceId ->
            val item = itemsById[instanceId.value]
            if (item != null && !item.isBroken && item.inventoryState == InventoryState.EQUIPPED) {
                wornByRegion.getOrPut(region.region) { mutableListOf() }.add(item)
                wornRegionsByItemId.getOrPut(item.id) { mutableListOf() }.add(region.region)
            }
        }
    }
    return wornByRegion.mapValues { it.value.toList() } to wornRegionsByItemId.mapValues { it.value.toList() }
}

private fun indexActiveInventorySlots(inventory: List<InventoryItem>): ActiveSlotIndex {
    val wieldedByHand = linkedMapOf<BodyRegionSlot, InventoryItem>()
    val wieldedHandsByItemId = linkedMapOf<String, List<BodyRegionSlot>>()
    val backShields = mutableListOf<InventoryItem>()
    val quickAccess = mutableListOf<InventoryItem>()
    var activeContainer: InventoryItem? = null

    inventory.filterNot(InventoryItem::isBroken).forEach { item ->
        when (item.inventoryState) {
            InventoryState.WIELDED -> {
                val slots = reserveHands(item, wieldedByHand.keys) ?: return@forEach
                slots.forEach { slot -> wieldedByHand[slot] = item }
                wieldedHandsByItemId[item.id] = slots
            }
            InventoryState.EQUIPPED -> {
                if (item.isShieldItem()) backShields += item
                activeContainer = pickStrongerContainer(activeContainer, item)
            }
            InventoryState.QUICK_ACCESS -> quickAccess += item
            InventoryState.BACKPACK, InventoryState.STORED -> Unit
        }
    }
    return ActiveSlotIndex(
        wieldedByHand = wieldedByHand.toMap(),
        wieldedHandsByItemId = wieldedHandsByItemId.toMap(),
        backShields = backShields.toList(),
        activeContainer = activeContainer,
        quickAccessItems = quickAccess.toList(),
    )
}

private fun pickStrongerContainer(current: InventoryItem?, candidate: InventoryItem): InventoryItem? =
    if (candidate.isContainerItem() && (current == null || candidate.backpackCapacity > current.backpackCapacity)) {
        candidate
    } else {
        current
    }

internal fun reserveHands(
    item: InventoryItem,
    occupied: Set<BodyRegionSlot>,
): List<BodyRegionSlot>? {
    val required = item.handsRequired()
    val explicit = item.resolvedWieldedHands().filter { it !in occupied }
    if (explicit.size >= required) return explicit.take(required)
    val free = EquipmentRegions.HAND_SLOTS.filter { it !in occupied }
    val combined = (explicit + free).distinct()
    return if (combined.size >= required) combined.take(required) else null
}
