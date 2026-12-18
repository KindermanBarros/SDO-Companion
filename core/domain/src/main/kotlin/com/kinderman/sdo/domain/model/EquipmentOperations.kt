package com.kinderman.sdo.domain.model

private val ACTIVE_EQUIPMENT_STATES = setOf(InventoryState.EQUIPPED, InventoryState.WIELDED)

/**
 * Single authoritative equipment mutation engine shared by the Inventory tab, Body tab, and Session Mode.
 * Guarantees that [Character.inventory], [Character.bodyState], and legacy [Character.bodyRegions]
 * remain synchronized after every transition.
 */
object EquipmentOperations {

    fun safeUnequipFallback(character: Character, excludingItemId: String? = null): InventoryState {
        val hasUsableBackpack = character.inventory.any {
            it.id != excludingItemId && !it.isBroken && it.inventoryState == InventoryState.EQUIPPED && it.isContainerItem()
        }
        return if (hasUsableBackpack) InventoryState.BACKPACK else InventoryState.STORED
    }

    /** Moves an item to a non-equipped storage state (`STORED`, `BACKPACK`, `QUICK_ACCESS`), clearing body and hand bindings. */
    fun moveToStorage(character: Character, itemId: String, state: InventoryState): Character {
        require(state !in ACTIVE_EQUIPMENT_STATES) { "Use wearItem or wieldItem for active equipment states." }
        val item = character.inventory.firstOrNull { it.id == itemId } ?: return character
        if (state == InventoryState.QUICK_ACCESS && !canSetQuickAccess(character, item)) return character
        if (state == InventoryState.BACKPACK && character.backpackCapacity == 0) return character
        val updatedInventory = character.inventory.map { row ->
            if (row.id == itemId) row.withInventoryState(state).copy(wieldedHands = emptyList()) else row
        }
        val clearedBody = clearItemFromBody(character, setOf(itemId))
        return character.withSynchronizedEquipment(updatedInventory, clearedBody)
    }

    /**
     * Wears an item on [targetSlots] (`InventoryState.EQUIPPED`).
     * Enforces exclusive Armor/Accessory slots per region while allowing shields on the back (`Torso`)
     * without colliding with torso armor or accessories.
     */
    fun wearItem(
        character: Character,
        itemId: String,
        targetSlots: Set<BodyRegionSlot>? = null,
    ): Character {
        val item = character.inventory.firstOrNull { it.id == itemId } ?: return character
        if (item.isBroken) return character
        val slots = resolveWearSlots(item, targetSlots)
        val itemsById = character.inventory.associateBy(InventoryItem::id)
        val displacedIds = linkedSetOf<String>()
        val updatedBody = character.safeCanonicalBody()?.let { body ->
            applyWearToBody(body, item, slots, itemsById, displacedIds)
        }
        val stillWornIds = updatedBody?.regions
            ?.flatMap { it.equippedItemIds }
            ?.mapTo(hashSetOf()) { it.value }
            .orEmpty()
        val fallback = safeUnequipFallback(character, excludingItemId = itemId.takeIf { item.isContainerItem() })
        val updatedInventory = character.inventory.map { row ->
            updateInventoryRowAfterWear(row, item, displacedIds, stillWornIds, fallback)
        }
        return character.withSynchronizedEquipment(updatedInventory, updatedBody)
    }

    private fun resolveWearSlots(item: InventoryItem, targetSlots: Set<BodyRegionSlot>?): Set<BodyRegionSlot> =
        (targetSlots?.takeIf { it.isNotEmpty() } ?: item.resolvedTargetRegions().toSet())
            .filterTo(linkedSetOf()) { item.matchesRegionSlot(it) || targetSlots != null }

    private fun applyWearToBody(
        body: BodyState,
        item: InventoryItem,
        slots: Set<BodyRegionSlot>,
        itemsById: Map<String, InventoryItem>,
        displacedIds: MutableSet<String>,
    ): BodyState = body.copy(
        regions = body.regions.map { region ->
            val withoutSelf = region.equippedItemIds.filterNot { it.value == item.id }
            if (region.region !in slots) {
                region.copy(equippedItemIds = withoutSelf)
            } else {
                val kept = keepNonConflictingRegionItems(withoutSelf, item.exclusiveRegionSlot(), itemsById, displacedIds)
                region.copy(equippedItemIds = kept + ItemInstanceId(item.id))
            }
        },
    )

    private fun keepNonConflictingRegionItems(
        existingIds: List<ItemInstanceId>,
        slotClass: ExclusiveRegionSlot,
        itemsById: Map<String, InventoryItem>,
        displacedIds: MutableSet<String>,
    ): List<ItemInstanceId> = existingIds.filter { existingId ->
        val conflicts = slotClass != ExclusiveRegionSlot.NONE &&
            itemsById[existingId.value]?.exclusiveRegionSlot() == slotClass
        if (conflicts) displacedIds += existingId.value
        !conflicts
    }

    private fun updateInventoryRowAfterWear(
        row: InventoryItem,
        wornItem: InventoryItem,
        displacedIds: Set<String>,
        stillWornIds: Set<String>,
        fallback: InventoryState,
    ): InventoryItem = when {
        row.id == wornItem.id -> row.withInventoryState(InventoryState.EQUIPPED).copy(wieldedHands = emptyList())
        row.id in displacedIds && row.id !in stillWornIds && row.inventoryState == InventoryState.EQUIPPED ->
            row.withInventoryState(fallback)
        row.isContainerItem() && wornItem.isContainerItem() && row.id != wornItem.id && row.inventoryState == InventoryState.EQUIPPED ->
            row.withInventoryState(InventoryState.STORED)
        else -> row
    }

    /** Slings a shield onto the back (`Torso`, `EQUIPPED`) without occupying hands or activating shield PG. */
    fun wearShieldOnBack(character: Character, itemId: String): Character {
        val item = character.inventory.firstOrNull { it.id == itemId } ?: return character
        if (item.isBroken || !item.isShieldItem()) return character
        return wearItem(character, itemId, setOf(EquipmentRegions.BACK_SLOT))
    }

    /**
     * Wields a weapon or shield in [selection] (`HandLeft`, `HandRight`, or both for 2-handed items).
     * Never conflicts with worn gloves/gauntlets (`EQUIPPED`) on hand regions.
     * When [replaceOccupied] is false, returns [character] unchanged if required hands are unavailable.
     */
    fun wieldItem(
        character: Character,
        itemId: String,
        selection: WieldHandSelection? = null,
        replaceOccupied: Boolean = false,
    ): Character {
        val item = character.inventory.firstOrNull { it.id == itemId } ?: return character
        if (item.isBroken) return character
        val required = item.handsRequired()
        val desiredSlots = resolveDesiredHandSlots(character, item, selection, required, replaceOccupied)
            ?: return character
        val displacedIds = character.inventory
            .filter { other ->
                other.id != itemId &&
                    other.inventoryState == InventoryState.WIELDED &&
                    occupiesAnyHand(character, other, desiredSlots)
            }
            .mapTo(hashSetOf(), InventoryItem::id)
        if (!replaceOccupied && displacedIds.isNotEmpty()) return character
        val fallback = safeUnequipFallback(character)
        val updatedInventory = character.inventory.map { row ->
            when {
                row.id == itemId -> row.withInventoryState(InventoryState.WIELDED).copy(wieldedHands = desiredSlots)
                row.id in displacedIds -> row.withInventoryState(fallback).copy(wieldedHands = emptyList())
                else -> row
            }
        }
        // Wielding a shield removes it from back/torso worn slots; weapons aren't worn on body regions.
        val clearedBody = clearItemFromBody(character, setOf(itemId))
        return character.withSynchronizedEquipment(updatedInventory, clearedBody)
    }

    /** Updates the worn equipment list for a single body region from the Body tab picker. */
    fun setRegionWornEquipment(
        character: Character,
        regionIndex: Int,
        selectedItemIds: Set<String>,
    ): Character {
        val body = character.safeCanonicalBody() ?: return character
        if (regionIndex !in body.regions.indices) return character
        val targetRegion = body.regions[regionIndex]
        val candidates = character.inventory.filter {
            it.id in selectedItemIds && !it.isBroken && it.matchesRegionSlot(targetRegion.region)
        }
        val armor = candidates.filter { it.exclusiveRegionSlot() == ExclusiveRegionSlot.ARMOR }.takeLast(1)
        val accessory = candidates.filter { it.exclusiveRegionSlot() == ExclusiveRegionSlot.ACCESSORY }.takeLast(1)
        val other = candidates.filter { it.exclusiveRegionSlot() == ExclusiveRegionSlot.NONE }
        val resolvedIds = (other + armor + accessory).mapTo(linkedSetOf(), InventoryItem::id)

        val previousRegionIds = targetRegion.equippedItemIds.mapTo(hashSetOf()) { it.value }
        val updatedBody = body.withUpdatedRegion(targetRegion.region) { current ->
            current.copy(equippedItemIds = resolvedIds.map(::ItemInstanceId))
        }
        val allWornIds = updatedBody.regions
            .flatMap { it.equippedItemIds }
            .mapTo(hashSetOf()) { it.value }
        val removedIds = previousRegionIds - allWornIds
        val fallback = safeUnequipFallback(character)

        val updatedInventory = character.inventory.map { item ->
            when {
                item.id in resolvedIds -> {
                    val keepWielded = item.inventoryState == InventoryState.WIELDED && item.isWieldableItem()
                    if (keepWielded) item else item.withInventoryState(InventoryState.EQUIPPED).copy(wieldedHands = emptyList())
                }
                item.id in removedIds && item.inventoryState == InventoryState.EQUIPPED ->
                    item.withInventoryState(fallback)
                else -> item
            }
        }
        return character.withSynchronizedEquipment(updatedInventory, updatedBody)
    }

    /** Replaces an existing item after post-creation edits and re-validates equipment bindings. */
    fun replaceItem(character: Character, updated: InventoryItem): Character {
        val exists = character.inventory.any { it.id == updated.id }
        if (!exists) return character
        val nextInventory = character.inventory.map { if (it.id == updated.id) updated else it }
        return character.copy(inventory = nextInventory).reconcileEquipmentState()
    }

    /** Applies durability damage, transitioning Normal -> Scrap -> Broken and clearing body/hand bindings when broken. */
    fun damageItem(character: Character, itemId: String, amount: Int = 1): Character {
        if (amount <= 0) return character
        val current = character.inventory.firstOrNull { it.id == itemId } ?: return character
        val damaged = when {
            current.isBroken -> current
            current.isScrap -> current.copy(
                itemCondition = ItemCondition.BROKEN,
                durabilityCurrent = 0,
                state = InventoryState.STORED.storageCode,
                wieldedHands = emptyList(),
            )
            else -> {
                val durability = (current.durabilityCurrent - amount).coerceAtLeast(0)
                current.copy(
                    durabilityCurrent = durability,
                    itemCondition = if (durability == 0) ItemCondition.SCRAP else ItemCondition.NORMAL,
                )
            }
        }
        val updatedInventory = character.inventory.map { if (it.id == itemId) damaged else it }
        val updatedBody = if (damaged.isBroken) clearItemFromBody(character, setOf(itemId)) else character.safeCanonicalBody()
        return character.withSynchronizedEquipment(updatedInventory, updatedBody)
    }

    /** Single-pass sanitizer repairing invalid states across inventory, hands, [Character.bodyState], and [Character.bodyRegions]. */
    fun reconcile(character: Character): Character {
        val usableContainerId = character.inventory
            .filter { !it.isBroken && it.inventoryState == InventoryState.EQUIPPED && it.isContainerItem() }
            .maxByOrNull(InventoryItem::backpackCapacity)?.id
        val sanitizer = EquipmentSanitizer(usableContainerId, ::reserveHands)
        val sanitized = character.inventory.map(sanitizer::sanitize)
        val activeIds = sanitized.asSequence()
            .filterNot(InventoryItem::isBroken)
            .filter { it.inventoryState in ACTIVE_EQUIPMENT_STATES }
            .mapTo(hashSetOf(), InventoryItem::id)
        val sanitizedBody = sanitizeBodyState(character.bodyState, activeIds)
        val sanitizedRegions = sanitizeLegacyRegions(character.bodyRegions, character.bodyState, sanitizedBody, activeIds)
        return if (sanitized == character.inventory && sanitizedRegions == character.bodyRegions && sanitizedBody == character.bodyState) {
            character
        } else {
            character.copy(inventory = sanitized, bodyRegions = sanitizedRegions, bodyState = sanitizedBody).synchronizeItemPowers()
        }
    }

    private fun sanitizeBodyState(body: BodyState?, activeIds: Set<String>): BodyState? = body?.copy(
        regions = body.regions.map { region ->
            region.copy(equippedItemIds = region.equippedItemIds.filter { it.value in activeIds })
        },
    )

    private fun sanitizeLegacyRegions(
        regions: List<BodyRegion>,
        originalBody: BodyState?,
        sanitizedBody: BodyState?,
        activeIds: Set<String>,
    ): List<BodyRegion> = if (sanitizedBody != null && sanitizedBody != originalBody) {
        sanitizedBody.regions.map(BodyRegionState::toLegacyRegion)
    } else {
        regions.map { region -> region.copy(equippedItemIds = region.equippedItemIds.filter(activeIds::contains)) }
    }

    private class EquipmentSanitizer(
        private val usableContainerId: String?,
        private val reserveHands: (InventoryItem, Set<BodyRegionSlot>) -> List<BodyRegionSlot>?,
    ) {
        private val hasBackpack = usableContainerId != null
        private var quickSlots = 0
        private val occupiedHands = linkedSetOf<BodyRegionSlot>()

        fun sanitize(item: InventoryItem): InventoryItem {
            if (item.isBroken && item.inventoryState in ACTIVE_EQUIPMENT_STATES) return storeCleared(item)
            return when (item.inventoryState) {
                InventoryState.EQUIPPED -> sanitizeEquipped(item)
                InventoryState.BACKPACK -> if (hasBackpack) item.copy(wieldedHands = emptyList()) else storeCleared(item)
                InventoryState.QUICK_ACCESS -> sanitizeQuickAccess(item)
                InventoryState.WIELDED -> sanitizeWielded(item)
                InventoryState.STORED -> item.copy(wieldedHands = emptyList())
            }
        }

        private fun sanitizeEquipped(item: InventoryItem): InventoryItem =
            if (item.isContainerItem() && item.id != usableContainerId) storeCleared(item)
            else item.copy(wieldedHands = emptyList())

        private fun sanitizeQuickAccess(item: InventoryItem): InventoryItem =
            if (item.effectiveLoad() <= 1 && quickSlots < 2) {
                quickSlots++
                item.copy(wieldedHands = emptyList())
            } else {
                storeCleared(item)
            }

        private fun sanitizeWielded(item: InventoryItem): InventoryItem {
            val assigned = reserveHands(item, occupiedHands) ?: return storeCleared(item)
            occupiedHands += assigned
            return item.withInventoryState(InventoryState.WIELDED).copy(wieldedHands = assigned)
        }

        private fun storeCleared(item: InventoryItem): InventoryItem =
            item.withInventoryState(InventoryState.STORED).copy(wieldedHands = emptyList())
    }

    private fun resolveDesiredHandSlots(
        character: Character,
        item: InventoryItem,
        selection: WieldHandSelection?,
        required: Int,
        replaceOccupied: Boolean,
    ): List<BodyRegionSlot>? {
        if (required >= 2) {
            return if (replaceOccupied || character.wieldedHandsUsedExcluding(item.id) == 0) {
                WieldHandSelection.BOTH.slots
            } else {
                null
            }
        }
        if (selection != null) {
            val chosen = if (selection == WieldHandSelection.BOTH) WieldHandSelection.RIGHT.slots else selection.slots
            return chosen
        }
        val loadout = character.equipmentLoadout()
        val freeHand = EquipmentRegions.HAND_SLOTS.firstOrNull { slot ->
            val holder = loadout.wieldedIn(slot)
            holder == null || holder.id == item.id
        }
        return when {
            freeHand != null -> listOf(freeHand)
            replaceOccupied -> listOf(BodyRegionSlot.HandRight)
            else -> null
        }
    }

    private fun occupiesAnyHand(
        character: Character,
        item: InventoryItem,
        targetSlots: List<BodyRegionSlot>,
    ): Boolean {
        val existing = item.resolvedWieldedHands()
        if (existing.isNotEmpty()) return existing.any(targetSlots::contains)
        val loadoutHands = character.equipmentLoadout().wieldedHandsOf(item.id)
        return loadoutHands.any(targetSlots::contains)
    }

    private fun reserveHands(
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

    private fun canSetQuickAccess(character: Character, item: InventoryItem): Boolean {
        if (item.effectiveLoad() > 1) return false
        return character.inventory.count { it.id != item.id && it.inventoryState == InventoryState.QUICK_ACCESS } < 2
    }

    private fun clearItemFromBody(character: Character, itemIds: Set<String>): BodyState? {
        val body = character.safeCanonicalBody() ?: return null
        return body.copy(
            regions = body.regions.map { region ->
                region.copy(equippedItemIds = region.equippedItemIds.filterNot { it.value in itemIds })
            },
        )
    }

    private fun Character.safeCanonicalBody(): BodyState? = runCatching { canonicalBodyState() }.getOrNull()

    private fun Character.wieldedHandsUsedExcluding(itemId: String): Int =
        inventory.filter { it.id != itemId && it.inventoryState == InventoryState.WIELDED }
            .sumOf(InventoryItem::handsRequired)

    private fun Character.withSynchronizedEquipment(
        updatedInventory: List<InventoryItem>,
        updatedBody: BodyState?,
    ): Character {
        val nextRegions = updatedBody?.regions?.map(BodyRegionState::toLegacyRegion) ?: bodyRegions
        return copy(
            inventory = updatedInventory,
            bodyRegions = nextRegions,
            bodyState = updatedBody ?: bodyState,
        ).synchronizeItemPowers()
    }
}

fun Character.reconcileEquipmentState(): Character = EquipmentOperations.reconcile(this)

fun Character.wearInventoryItem(itemId: String, targetSlots: Set<BodyRegionSlot>? = null): Character =
    EquipmentOperations.wearItem(this, itemId, targetSlots)

fun Character.wearShieldOnBack(itemId: String): Character =
    EquipmentOperations.wearShieldOnBack(this, itemId)

fun Character.wieldInventoryItem(
    itemId: String,
    selection: WieldHandSelection? = null,
    replaceOccupied: Boolean = false,
): Character = EquipmentOperations.wieldItem(this, itemId, selection, replaceOccupied)

fun Character.replaceInventoryItem(updated: InventoryItem): Character =
    EquipmentOperations.replaceItem(this, updated)

/** Backward-compatible state transition entry point delegating to [EquipmentOperations]. */
fun Character.withItemInventoryState(itemId: String, state: InventoryState): Character = when (state) {
    InventoryState.WIELDED -> EquipmentOperations.wieldItem(this, itemId, selection = null, replaceOccupied = false)
    InventoryState.EQUIPPED -> EquipmentOperations.wearItem(this, itemId, targetSlots = null)
    InventoryState.STORED,
    InventoryState.BACKPACK,
    InventoryState.QUICK_ACCESS,
    -> EquipmentOperations.moveToStorage(this, itemId, state)
}

/** Repairs invalid persisted states across inventory, hands, and body regions. */
fun Character.withValidInventoryStates(): Character = EquipmentOperations.reconcile(this)

/** Applies durability loss following SDO equipment rules and clears body/hand bindings when broken. */
fun Character.damageInventoryItem(itemId: String, amount: Int = 1): Character =
    EquipmentOperations.damageItem(this, itemId, amount)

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
