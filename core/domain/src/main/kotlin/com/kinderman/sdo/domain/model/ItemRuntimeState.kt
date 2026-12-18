package com.kinderman.sdo.domain.model

import com.kinderman.sdo.domain.catalog.BuiltInCatalog

private val ashCatalogIds by lazy { BuiltInCatalog.entries.filter { it.kind == CatalogKind.ASH }.mapTo(mutableSetOf()) { it.id } }

/** Consumable counters projected from canonical state, with explicit legacy compatibility. */
data class ItemRuntimeState(val kind: ConsumableStateKind, val remaining: Int)

fun Character.isAshItem(item: InventoryItem, catalogKind: CatalogKind? = null): Boolean =
    catalogKind == CatalogKind.ASH || item.catalogEntryId in ashCatalogIds || item.linkedAshId.isNotBlank() || item.category.equals("Cinza", true) ||
        allCanonicalAbilitiesSafely().any { it.kind == AbilityKind.ASH && it.ashData?.linkedItemId?.value == item.id }

fun Character.itemRuntimeStates(item: InventoryItem, catalogKind: CatalogKind? = null): List<ItemRuntimeState> {
    val state = itemStates.firstOrNull { it.id.value == item.id }
    val ash = isAshItem(item, catalogKind)
    return buildList {
        if (ash) add(ItemRuntimeState(ConsumableStateKind.Ash, state?.consumable?.doses ?: item.quantity))
        else if (state?.consumable?.let { it.doses > 0 || it.charges == null } == true || item.category.contains("Consumível", true)) {
            add(ItemRuntimeState(ConsumableStateKind.Dose, state?.consumable?.doses ?: item.quantity))
        }
        if (state?.ammo != null || item.category.equals("Munição", true)) {
            add(ItemRuntimeState(ConsumableStateKind.Ammo, state?.ammo?.loaded ?: item.quantity))
        }
        if (state?.consumable?.charges != null || item.enhancementChargesMax > 0) {
            add(ItemRuntimeState(ConsumableStateKind.Charge, state?.consumable?.charges ?: item.enhancementChargesCurrent))
        }
    }
}

fun Character.consumptionEffects(item: InventoryItem): List<EffectOperation> {
    val state = itemStates.firstOrNull { it.id.value == item.id }
    val itemEffects = state?.let { current ->
        customItemCatalog.firstOrNull { it.reference == current.definition }?.mechanicalEffect
    }?.takeIf { it.trigger == null || it.trigger == TriggerSpec.Manual || it.trigger == TriggerSpec.OnApply }
        ?.operations.orEmpty()
    val ash = allCanonicalAbilitiesSafely().firstOrNull {
        it.kind == AbilityKind.ASH && (it.ashData?.linkedItemId?.value == item.id || it.id == item.linkedAshId)
    }
    if (ash != null && !ash.available) throw DomainError.ValidationError("Esta Cinza está indisponível.")
    return itemEffects + item.mechanicalEffects.mapNotNull { it.onConsume } + ash?.mechanicalEffect?.operations.orEmpty()
}

private data class ConsumptionAudit(
    val actorId: String,
    val idempotencyKey: String,
    val reason: String,
    val stack: Set<String>,
)

/** Counter update and all declared effects are one mutation; failure leaves the original intact. */
internal fun Character.consumeRuntimeItem(
    operation: EffectOperation.ConsumeItemState,
    actorId: String,
    idempotencyKey: String,
    reason: String,
    stack: Set<String>,
): Character {
    val item = resolveConsumableTarget(operation, stack)
    val canonical = itemStates.firstOrNull { it.id == operation.itemInstanceId }
    val available = resolveAvailableConsumable(item, canonical, operation)
    val remaining = available.remaining - operation.amount
    val changedItem = item.withConsumedCounter(
        state = operation.state,
        remaining = remaining,
        hasCanonicalAmmo = canonical?.ammo != null,
    )
    val changedState = canonical?.withConsumedCounter(operation.state, remaining)
    val updated = copy(
        inventory = inventory.map { if (it.id == item.id) changedItem else it },
        itemStates = itemStates.map { if (it.id == canonical?.id) changedState!! else it },
    )
    if (!operation.applyEffects) return updated
    val key = "${item.id}:${operation.state}"
    return updated.applyConsumptionEffects(
        item = item,
        amount = operation.amount,
        audit = ConsumptionAudit(actorId, idempotencyKey, reason, stack + key),
    )
}

private fun Character.resolveConsumableTarget(
    operation: EffectOperation.ConsumeItemState,
    stack: Set<String>,
): InventoryItem {
    val item = inventory.firstOrNull { it.id == operation.itemInstanceId.value }
        ?: throw DomainError.InvalidReference("Item não encontrado no inventário.")
    val key = "${item.id}:${operation.state}"
    if (operation.applyEffects && (key in stack || stack.size >= 32)) {
        throw DomainError.ValidationError("Ciclo nos efeitos de consumo do item.")
    }
    return item
}

private fun Character.resolveAvailableConsumable(
    item: InventoryItem,
    canonical: ItemState?,
    operation: EffectOperation.ConsumeItemState,
): ItemRuntimeState {
    val available = itemRuntimeStates(item).firstOrNull { it.kind == operation.state }
        ?: if (operation.state == ConsumableStateKind.Ash && canonical?.consumable != null) {
            ItemRuntimeState(ConsumableStateKind.Ash, canonical.consumable.doses)
        } else {
            throw DomainError.InvalidReference("O item não possui este estado de consumo.")
        }
    if (available.remaining < operation.amount) {
        throw DomainError.InsufficientResource("Quantidade insuficiente do item.")
    }
    return available
}

private fun InventoryItem.withConsumedCounter(
    state: ConsumableStateKind,
    remaining: Int,
    hasCanonicalAmmo: Boolean,
): InventoryItem = when (state) {
    ConsumableStateKind.Dose, ConsumableStateKind.Ash -> copy(quantity = remaining)
    ConsumableStateKind.Ammo -> if (!hasCanonicalAmmo) copy(quantity = remaining) else this
    ConsumableStateKind.Charge -> if (enhancementChargesMax > 0) copy(enhancementChargesCurrent = remaining) else this
}

private fun ItemState.withConsumedCounter(
    state: ConsumableStateKind,
    remaining: Int,
): ItemState = when (state) {
    ConsumableStateKind.Dose, ConsumableStateKind.Ash -> copy(
        stack = stack.copy(quantity = remaining),
        consumable = (consumable ?: ConsumableState()).copy(doses = remaining),
    )
    ConsumableStateKind.Ammo -> if (ammo != null) {
        copy(
            ammo = ammo.copy(loaded = remaining),
            reload = if (remaining == 0) ReloadState(ReloadPhase.Empty) else reload,
        )
    } else {
        copy(stack = stack.copy(quantity = remaining))
    }
    ConsumableStateKind.Charge -> copy(
        consumable = (consumable ?: ConsumableState()).copy(charges = remaining),
    )
}

private fun Character.applyConsumptionEffects(
    item: InventoryItem,
    amount: Int,
    audit: ConsumptionAudit,
): Character {
    val effects = consumptionEffects(item)
    var result = this
    repeat(amount) { dose ->
        effects.forEachIndexed { index, effect ->
            result = result.applyEffectOperation(
                effect,
                audit.actorId,
                "${audit.idempotencyKey}:consume:$dose:$index",
                audit.reason,
                consumptionStack = audit.stack,
            ).character
        }
    }
    return result
}
