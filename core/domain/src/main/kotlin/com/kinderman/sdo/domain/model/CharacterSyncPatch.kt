package com.kinderman.sdo.domain.model

import java.util.Base64

private const val PENDING_PREFIX = "@pending/"
private const val DELETED_PREFIX = "@deleted/"
private const val SERVER_REVISION = "@revision"
private const val BASE_REVISION = "@baseRevision"
private const val PROTOCOL_VERSION = "@protocol"

private fun elementKey(id: String): String = Base64.getUrlEncoder().withoutPadding().encodeToString(id.toByteArray(Charsets.UTF_8))
fun Character.pendingSyncKeys(): Set<String> = fieldUpdatedAt.keys.filter { it.startsWith(PENDING_PREFIX) }
    .mapTo(mutableSetOf()) { it.removePrefix(PENDING_PREFIX) }
fun Character.serverSyncRevision(): Long = fieldUpdatedAt[SERVER_REVISION] ?: 0L
fun needsLegacySyncReview(local: Character, remote: Character): Boolean = local.dirty &&
    local.pendingSyncKeys().isEmpty() && local.fieldUpdatedAt[PROTOCOL_VERSION] != 1L &&
    remote.fieldUpdatedAt[PROTOCOL_VERSION] == 1L && characterConflictFields(local, remote).isNotEmpty()
fun Character.withoutPendingSyncKeys(): Character = copy(
    fieldUpdatedAt = fieldUpdatedAt.filterKeys { !it.startsWith(PENDING_PREFIX) && it != BASE_REVISION },
)

private fun <T> elementChanges(group: String, before: List<T>, after: List<T>, id: (T) -> String, fields: (T, T) -> Set<String>): Set<String> {
    if (before == after) return emptySet()
    require(before.map(id).distinct().size == before.size && after.map(id).distinct().size == after.size) {
        "A ficha contém identificadores repetidos em uma lista. Revise os itens antes de salvar."
    }
    val old = before.associateBy(id)
    val new = after.associateBy(id)
    return buildSet {
        (old.keys + new.keys).forEach { key ->
            val path = "$group/${elementKey(key)}"
            val previous = old[key]
            val next = new[key]
            if (previous == null || next == null) add(path)
            else fields(previous, next).forEach { add("$path/$it") }
        }
    }
}

/** Actual edit paths, rather than differences between unrelated complete snapshots. */
fun characterEditKeys(before: Character, after: Character): Set<String> = buildSet {
    val collections = setOf("inventory", "itemStates", "conditionInstances", "abilities", "personalNotes", "attributes")
    addAll(characterConflictFields(before, after).map { it.id }.filterNot { it in collections })
    addAll(elementChanges("inventory", before.inventory, after.inventory, { it.id }, ::changedInventoryItemFields))
    addAll(elementChanges("itemStates", before.itemStates, after.itemStates, { it.id.value }, ::changedItemStateFields))
    addAll(elementChanges("conditionInstances", before.conditionInstances, after.conditionInstances, { it.instanceId.value }, ::changedConditionInstanceFields))
    addAll(elementChanges("conditions", before.conditions, after.conditions, { it.id }, ::changedConditionEffectFields))
    addAll(elementChanges("abilities", before.abilities, after.abilities, { it.id }, ::changedAbilityFields))
    addAll(elementChanges("powers", before.powers, after.powers, { it.id }, ::changedPowerFields))
    addAll(elementChanges("mysticAbilities", before.mysticAbilities, after.mysticAbilities, { it.id }, ::changedMysticAbilityFields))
    addAll(elementChanges("personalNotes", before.personalNotes, after.personalNotes, { it.id }, ::changedPersonalNoteFields))
    addAll(elementChanges("attributes", before.attributes, after.attributes, { it.acronym.ifBlank { it.name } }, ::changedAttributeValueFields))
}

private class ElementPatchContext<T>(
    val keys: Set<String>,
    val metadata: Map<String, Long>,
    val copy: (T, T, Set<String>) -> T,
)

private fun <T> patchElements(
    group: String,
    target: List<T>,
    source: List<T>,
    keys: Set<String>,
    metadata: Map<String, Long>,
    id: (T) -> String,
    copy: (T, T, Set<String>) -> T,
): List<T> {
    if (group in keys) return source
    val prefix = "$group/"
    if (keys.none { it.startsWith(prefix) }) return target
    val result = target.associateByTo(linkedMapOf(), id)
    val incoming = source.associateBy(id)
    val editedIds = keys.filter { it.startsWith(prefix) }
        .mapTo(mutableSetOf()) { it.removePrefix(prefix).substringBefore('/') }
    val ctx = ElementPatchContext(keys, metadata, copy)
    (result.keys + incoming.keys).forEach { key ->
        val encoded = elementKey(key)
        if (encoded !in editedIds) return@forEach
        val resolved = resolvePatchedElement("$group/$encoded", result[key], incoming[key], ctx)
        if (resolved == null) result.remove(key) else result[key] = resolved
    }
    return result.values.toList()
}

private fun <T> resolvePatchedElement(
    path: String,
    existing: T?,
    incoming: T?,
    ctx: ElementPatchContext<T>,
): T? {
    val isDeleted = ctx.metadata[DELETED_PREFIX + path] != null
    return when {
        path in ctx.keys && incoming == null -> null
        incoming == null -> existing
        existing == null -> incoming.takeUnless { isDeleted }
        path in ctx.keys -> {
            val properties = childProperties(ctx.keys, path)
            if (properties.isNotEmpty()) ctx.copy(existing, incoming, properties) else existing
        }
        else -> ctx.copy(existing, incoming, childProperties(ctx.keys, path))
    }
}

private fun childProperties(keys: Set<String>, path: String): Set<String> =
    keys.filter { it.startsWith("$path/") }.mapTo(mutableSetOf()) { it.removePrefix("$path/") }

/** Apply an intent patch to the latest snapshot, preserving unrelated fields/elements. */
fun applyCharacterEditKeys(target: Character, source: Character, keys: Set<String>): Character {
    val scalarKeys = keys.filterTo(mutableSetOf()) { '/' !in it }
    val base = mergeCharacterConflict(target, source, scalarKeys)
    return base.copy(
        inventory = patchElements("inventory", target.inventory, source.inventory, keys, target.fieldUpdatedAt, { it.id }, ::patchInventoryItem),
        itemStates = patchElements("itemStates", target.itemStates, source.itemStates, keys, target.fieldUpdatedAt, { it.id.value }, ::patchItemState),
        conditionInstances = patchElements("conditionInstances", target.conditionInstances, source.conditionInstances, keys, target.fieldUpdatedAt, { it.instanceId.value }, ::patchConditionInstance),
        conditions = patchElements("conditions", target.conditions, source.conditions, keys, target.fieldUpdatedAt, { it.id }, ::patchConditionEffect),
        abilities = patchElements("abilities", target.abilities, source.abilities, keys, target.fieldUpdatedAt, { it.id }, ::patchAbility),
        powers = patchElements("powers", target.powers, source.powers, keys, target.fieldUpdatedAt, { it.id }, ::patchPower),
        mysticAbilities = patchElements("mysticAbilities", target.mysticAbilities, source.mysticAbilities, keys, target.fieldUpdatedAt, { it.id }, ::patchMysticAbility),
        personalNotes = patchElements("personalNotes", target.personalNotes, source.personalNotes, keys, target.fieldUpdatedAt, { it.id }, ::patchPersonalNote),
        attributes = patchElements("attributes", target.attributes, source.attributes, keys, target.fieldUpdatedAt, { it.acronym.ifBlank { it.name } }) { a, b, fields ->
            val prefix = "@deleted/attributes/${elementKey(a.acronym.ifBlank { a.name })}/"
            val nestedMetadata = target.fieldUpdatedAt.filterKeys { it.startsWith(prefix) }
                .mapKeys { "@deleted/" + it.key.removePrefix(prefix) }
            patchAttributeValue(a, b, fields, nestedMetadata)
        },
        fieldUpdatedAt = target.fieldUpdatedAt,
        appliedDeliveryIds = (target.appliedDeliveryIds + source.appliedDeliveryIds).distinct(),
    )
}

/** A transaction assigns this revision; client wall clocks never choose the committed winner. */
fun commitCharacterEditKeys(remote: Character, local: Character, keys: Set<String> = local.pendingSyncKeys()): Character {
    check(remote.serverSyncRevision() in 0 until Long.MAX_VALUE) { "A revisão da ficha atingiu um valor inválido." }
    val revision = remote.serverSyncRevision() + 1
    val merged = applyCharacterEditKeys(remote, local, keys)
    val metadata = remote.withoutPendingSyncKeys().fieldUpdatedAt.toMutableMap()
    metadata[SERVER_REVISION] = revision
    metadata[PROTOCOL_VERSION] = 1L
    keys.forEach { path ->
        metadata["@server/$path"] = revision
        if (isTrackableElementRootPath(path)) {
            if (merged.containsSyncElement(path)) metadata.remove(DELETED_PREFIX + path)
            else metadata[DELETED_PREFIX + path] = revision
        }
    }
    val now = System.currentTimeMillis()
    check(remote.updatedAt < Long.MAX_VALUE) { "O horário registrado na ficha é inválido." }
    val committedAt = maxOf(now, remote.updatedAt + 1)
    keys.forEach { path ->
        val group = when (val g = path.substringBefore('/')) {
            "powers", "mysticAbilities" -> "abilities"
            "conditions" -> "conditionInstances"
            else -> g
        }
        metadata[group] = maxOf(committedAt, metadata[group] ?: 0L)
    }
    return merged.copy(fieldUpdatedAt = metadata, updatedAt = committedAt, dirty = false,
        lastEditedBy = local.lastEditedBy, lastSyncedAt = committedAt)
}

private fun isTrackableElementRootPath(path: String): Boolean {
    if (path.count { it == '/' } == 1) return true
    val parts = path.split('/')
    return parts.size == 4 && parts[0] == "attributes" && parts[2] == "skills"
}

private fun Character.containsSyncElement(path: String): Boolean {
    val parts = path.split('/')
    if (parts.size == 4 && parts[0] == "attributes" && parts[2] == "skills") {
        return attributes.firstOrNull { elementKey(it.acronym.ifBlank { it.name }) == parts[1] }
            ?.skills?.any { elementKey(it.name) == parts[3] } == true
    }
    val group = path.substringBefore('/')
    val encoded = path.substringAfter('/')
    return when (group) {
        "inventory" -> inventory.any { elementKey(it.id) == encoded }
        "itemStates" -> itemStates.any { elementKey(it.id.value) == encoded }
        "conditionInstances" -> conditionInstances.any { elementKey(it.instanceId.value) == encoded }
        "conditions" -> conditions.any { elementKey(it.id) == encoded }
        "abilities" -> abilities.any { elementKey(it.id) == encoded }
        "powers" -> powers.any { elementKey(it.id) == encoded }
        "mysticAbilities" -> mysticAbilities.any { elementKey(it.id) == encoded }
        "personalNotes" -> personalNotes.any { elementKey(it.id) == encoded }
        "attributes" -> attributes.any { elementKey(it.acronym.ifBlank { it.name }) == encoded }
        else -> true
    }
}

/** Preserve edits made while a committed response was in flight. */
fun preservePendingCharacterEdits(remote: Character, current: Character): Character {
    val pending = current.pendingSyncKeys()
    if (pending.isEmpty()) return remote
    val baseRevision = current.fieldUpdatedAt[BASE_REVISION] ?: current.serverSyncRevision()
    return applyCharacterEditKeys(remote, current, pending).copy(
        fieldUpdatedAt = remote.fieldUpdatedAt +
            current.fieldUpdatedAt.filterKeys { it.startsWith(PENDING_PREFIX) } +
            (BASE_REVISION to baseRevision),
        updatedAt = maxOf(remote.updatedAt, current.updatedAt), lastSyncedAt = remote.updatedAt,
        lastEditedBy = current.lastEditedBy, dirty = true,
    )
}

fun Character.withPendingEditKeys(keys: Set<String>, at: Long = 1L): Character = copy(
    fieldUpdatedAt = fieldUpdatedAt + keys.associate { PENDING_PREFIX + it to maxOf(1L, at) },
)

/** Acknowledging an older upload must remove only the intent that it actually included. */
fun preserveEditsAfterUpload(remote: Character, current: Character, uploaded: Character): Character {
    val pending = current.pendingSyncKeys()
    val changedSinceUpload = characterEditKeys(uploaded, current)
    val remaining = changedSinceUpload.filterTo(mutableSetOf()) { change ->
        pending.any { it == change || it.startsWith("$change/") || change.startsWith("$it/") }
    }
    return preservePendingCharacterEdits(remote, current.withoutPendingSyncKeys().withPendingEditKeys(remaining))
}

private fun MutableSet<String>.diff(name: String, a: Any?, b: Any?) {
    if (a != b) add(name)
}

private fun <T> Set<String>.pick(name: String, target: T, source: T): T =
    if (name in this) source else target

private fun changedInventoryItemFields(a: InventoryItem, b: InventoryItem): Set<String> = buildSet {
    diff("id", a.id, b.id)
    diff("state", a.state, b.state)
    diff("name", a.name, b.name)
    diff("load", a.load, b.load)
    diff("backpackCapacity", a.backpackCapacity, b.backpackCapacity)
    diff("durabilityCurrent", a.durabilityCurrent, b.durabilityCurrent)
    diff("durabilityMax", a.durabilityMax, b.durabilityMax)
    diff("itemCondition", a.itemCondition, b.itemCondition)
    diff("region", a.region, b.region)
    diff("effect", a.effect, b.effect)
    diff("pg", a.pg, b.pg)
    diff("pl", a.pl, b.pl)
    diff("category", a.category, b.category)
    diff("agilityLimit", a.agilityLimit, b.agilityLimit)
    diff("quality", a.quality, b.quality)
    diff("quantity", a.quantity, b.quantity)
    diff("linkedAshId", a.linkedAshId, b.linkedAshId)
    diff("ashPurity", a.ashPurity, b.ashPurity)
    diff("acquisitionSource", a.acquisitionSource, b.acquisitionSource)
    diff("heritageCost", a.heritageCost, b.heritageCost)
    diff("purchasePrice", a.purchasePrice, b.purchasePrice)
    diff("catalogEntryId", a.catalogEntryId, b.catalogEntryId)
    diff("catalogVersion", a.catalogVersion, b.catalogVersion)
    diff("acquiredAt", a.acquiredAt, b.acquiredAt)
    diff("canonical", a.canonical, b.canonical)
    diff("baseId", a.baseId, b.baseId)
    diff("materialId", a.materialId, b.materialId)
    diff("secondaryMaterialId", a.secondaryMaterialId, b.secondaryMaterialId)
    diff("modificationIds", a.modificationIds, b.modificationIds)
    diff("gemIds", a.gemIds, b.gemIds)
    diff("technologyIds", a.technologyIds, b.technologyIds)
    diff("gemSlots", a.gemSlots, b.gemSlots)
    diff("technologySlots", a.technologySlots, b.technologySlots)
    diff("installedEnhancements", a.installedEnhancements, b.installedEnhancements)
    diff("enhancementSlots", a.enhancementSlots, b.enhancementSlots)
    diff("enhancementChargesCurrent", a.enhancementChargesCurrent, b.enhancementChargesCurrent)
    diff("enhancementChargesMax", a.enhancementChargesMax, b.enhancementChargesMax)
    diff("mechanicalEffects", a.mechanicalEffects, b.mechanicalEffects)
    diff("targetRegions", a.targetRegions, b.targetRegions)
    diff("wieldedHands", a.wieldedHands, b.wieldedHands)
    diff("handsRequiredOverride", a.handsRequiredOverride, b.handsRequiredOverride)
    diff("range", a.range, b.range)
    diff("dataVersion", a.dataVersion, b.dataVersion)
}

private fun patchInventoryItem(target: InventoryItem, source: InventoryItem, fields: Set<String>): InventoryItem = target.copy(
    id = fields.pick("id", target.id, source.id),
    state = fields.pick("state", target.state, source.state),
    name = fields.pick("name", target.name, source.name),
    load = fields.pick("load", target.load, source.load),
    backpackCapacity = fields.pick("backpackCapacity", target.backpackCapacity, source.backpackCapacity),
    durabilityCurrent = fields.pick("durabilityCurrent", target.durabilityCurrent, source.durabilityCurrent),
    durabilityMax = fields.pick("durabilityMax", target.durabilityMax, source.durabilityMax),
    itemCondition = fields.pick("itemCondition", target.itemCondition, source.itemCondition),
    region = fields.pick("region", target.region, source.region),
    effect = fields.pick("effect", target.effect, source.effect),
    pg = fields.pick("pg", target.pg, source.pg),
    pl = fields.pick("pl", target.pl, source.pl),
    category = fields.pick("category", target.category, source.category),
    agilityLimit = fields.pick("agilityLimit", target.agilityLimit, source.agilityLimit),
    quality = fields.pick("quality", target.quality, source.quality),
    quantity = fields.pick("quantity", target.quantity, source.quantity),
    linkedAshId = fields.pick("linkedAshId", target.linkedAshId, source.linkedAshId),
    ashPurity = fields.pick("ashPurity", target.ashPurity, source.ashPurity),
    acquisitionSource = fields.pick("acquisitionSource", target.acquisitionSource, source.acquisitionSource),
    heritageCost = fields.pick("heritageCost", target.heritageCost, source.heritageCost),
    purchasePrice = fields.pick("purchasePrice", target.purchasePrice, source.purchasePrice),
    catalogEntryId = fields.pick("catalogEntryId", target.catalogEntryId, source.catalogEntryId),
    catalogVersion = fields.pick("catalogVersion", target.catalogVersion, source.catalogVersion),
    acquiredAt = fields.pick("acquiredAt", target.acquiredAt, source.acquiredAt),
    canonical = fields.pick("canonical", target.canonical, source.canonical),
    baseId = fields.pick("baseId", target.baseId, source.baseId),
    materialId = fields.pick("materialId", target.materialId, source.materialId),
    secondaryMaterialId = fields.pick("secondaryMaterialId", target.secondaryMaterialId, source.secondaryMaterialId),
    modificationIds = fields.pick("modificationIds", target.modificationIds, source.modificationIds),
    gemIds = fields.pick("gemIds", target.gemIds, source.gemIds),
    technologyIds = fields.pick("technologyIds", target.technologyIds, source.technologyIds),
    gemSlots = fields.pick("gemSlots", target.gemSlots, source.gemSlots),
    technologySlots = fields.pick("technologySlots", target.technologySlots, source.technologySlots),
    installedEnhancements = fields.pick("installedEnhancements", target.installedEnhancements, source.installedEnhancements),
    enhancementSlots = fields.pick("enhancementSlots", target.enhancementSlots, source.enhancementSlots),
    enhancementChargesCurrent = fields.pick("enhancementChargesCurrent", target.enhancementChargesCurrent, source.enhancementChargesCurrent),
    enhancementChargesMax = fields.pick("enhancementChargesMax", target.enhancementChargesMax, source.enhancementChargesMax),
    mechanicalEffects = fields.pick("mechanicalEffects", target.mechanicalEffects, source.mechanicalEffects),
    targetRegions = fields.pick("targetRegions", target.targetRegions, source.targetRegions),
    wieldedHands = fields.pick("wieldedHands", target.wieldedHands, source.wieldedHands),
    handsRequiredOverride = fields.pick("handsRequiredOverride", target.handsRequiredOverride, source.handsRequiredOverride),
    range = fields.pick("range", target.range, source.range),
    dataVersion = fields.pick("dataVersion", target.dataVersion, source.dataVersion),
)

private fun changedItemStateFields(a: ItemState, b: ItemState): Set<String> = buildSet {
    diff("id", a.id, b.id)
    diff("definition", a.definition, b.definition)
    diff("scope", a.scope, b.scope)
    diff("material", a.material, b.material)
    diff("installations", a.installations, b.installations)
    diff("stack", a.stack, b.stack)
    diff("consumable", a.consumable, b.consumable)
    diff("ammo", a.ammo, b.ammo)
    diff("reload", a.reload, b.reload)
    diff("container", a.container, b.container)
}

private fun patchItemState(target: ItemState, source: ItemState, fields: Set<String>): ItemState = target.copy(
    id = fields.pick("id", target.id, source.id),
    definition = fields.pick("definition", target.definition, source.definition),
    scope = fields.pick("scope", target.scope, source.scope),
    material = fields.pick("material", target.material, source.material),
    installations = fields.pick("installations", target.installations, source.installations),
    stack = fields.pick("stack", target.stack, source.stack),
    consumable = fields.pick("consumable", target.consumable, source.consumable),
    ammo = fields.pick("ammo", target.ammo, source.ammo),
    reload = fields.pick("reload", target.reload, source.reload),
    container = fields.pick("container", target.container, source.container),
)

private fun changedConditionInstanceFields(a: ConditionInstance, b: ConditionInstance): Set<String> = buildSet {
    diff("instanceId", a.instanceId, b.instanceId)
    diff("payload", a.payload, b.payload)
    diff("source", a.source, b.source)
    diff("appliedAt", a.appliedAt, b.appliedAt)
}

private fun patchConditionInstance(target: ConditionInstance, source: ConditionInstance, fields: Set<String>): ConditionInstance = target.copy(
    instanceId = fields.pick("instanceId", target.instanceId, source.instanceId),
    payload = fields.pick("payload", target.payload, source.payload),
    source = fields.pick("source", target.source, source.source),
    appliedAt = fields.pick("appliedAt", target.appliedAt, source.appliedAt),
)

private fun changedConditionEffectFields(a: ConditionEffect, b: ConditionEffect): Set<String> = buildSet {
    diff("id", a.id, b.id)
    diff("name", a.name, b.name)
    diff("intensity", a.intensity, b.intensity)
    diff("duration", a.duration, b.duration)
    diff("origin", a.origin, b.origin)
    diff("summary", a.summary, b.summary)
}

private fun patchConditionEffect(target: ConditionEffect, source: ConditionEffect, fields: Set<String>): ConditionEffect = target.copy(
    id = fields.pick("id", target.id, source.id),
    name = fields.pick("name", target.name, source.name),
    intensity = fields.pick("intensity", target.intensity, source.intensity),
    duration = fields.pick("duration", target.duration, source.duration),
    origin = fields.pick("origin", target.origin, source.origin),
    summary = fields.pick("summary", target.summary, source.summary),
)

private fun changedAbilityFields(a: Ability, b: Ability): Set<String> = buildSet {
    diff("id", a.id, b.id)
    diff("name", a.name, b.name)
    diff("kind", a.kind, b.kind)
    diff("source", a.source, b.source)
    diff("execution", a.execution, b.execution)
    diff("range", a.range, b.range)
    diff("duration", a.duration, b.duration)
    diff("resistance", a.resistance, b.resistance)
    diff("cost", a.cost, b.cost)
    diff("effect", a.effect, b.effect)
    diff("mechanicalEffect", a.mechanicalEffect, b.mechanicalEffect)
    diff("definition", a.definition, b.definition)
    diff("spellData", a.spellData, b.spellData)
    diff("runeData", a.runeData, b.runeData)
    diff("ashData", a.ashData, b.ashData)
    diff("powerData", a.powerData, b.powerData)
    diff("favorite", a.favorite, b.favorite)
    diff("available", a.available, b.available)
    diff("revision", a.revision, b.revision)
}

private fun patchAbility(target: Ability, source: Ability, fields: Set<String>): Ability = target.copy(
    id = fields.pick("id", target.id, source.id),
    name = fields.pick("name", target.name, source.name),
    kind = fields.pick("kind", target.kind, source.kind),
    source = fields.pick("source", target.source, source.source),
    execution = fields.pick("execution", target.execution, source.execution),
    range = fields.pick("range", target.range, source.range),
    duration = fields.pick("duration", target.duration, source.duration),
    resistance = fields.pick("resistance", target.resistance, source.resistance),
    cost = fields.pick("cost", target.cost, source.cost),
    effect = fields.pick("effect", target.effect, source.effect),
    mechanicalEffect = fields.pick("mechanicalEffect", target.mechanicalEffect, source.mechanicalEffect),
    definition = fields.pick("definition", target.definition, source.definition),
    spellData = fields.pick("spellData", target.spellData, source.spellData),
    runeData = fields.pick("runeData", target.runeData, source.runeData),
    ashData = fields.pick("ashData", target.ashData, source.ashData),
    powerData = fields.pick("powerData", target.powerData, source.powerData),
    favorite = fields.pick("favorite", target.favorite, source.favorite),
    available = fields.pick("available", target.available, source.available),
    revision = fields.pick("revision", target.revision, source.revision),
)

private fun changedPowerFields(a: Power, b: Power): Set<String> = buildSet {
    diff("id", a.id, b.id)
    diff("name", a.name, b.name)
    diff("origin", a.origin, b.origin)
    diff("cost", a.cost, b.cost)
    diff("action", a.action, b.action)
    diff("range", a.range, b.range)
    diff("duration", a.duration, b.duration)
    diff("limit", a.limit, b.limit)
    diff("effect", a.effect, b.effect)
    diff("category", a.category, b.category)
    diff("prerequisites", a.prerequisites, b.prerequisites)
    diff("activationCondition", a.activationCondition, b.activationCondition)
    diff("enhancements", a.enhancements, b.enhancements)
    diff("deactivationCondition", a.deactivationCondition, b.deactivationCondition)
    diff("ruleReference", a.ruleReference, b.ruleReference)
    diff("sourceType", a.sourceType, b.sourceType)
    diff("sourceId", a.sourceId, b.sourceId)
    diff("catalogEntryId", a.catalogEntryId, b.catalogEntryId)
    diff("catalogVersion", a.catalogVersion, b.catalogVersion)
    diff("favorite", a.favorite, b.favorite)
    diff("available", a.available, b.available)
    diff("canonicalSource", a.canonicalSource, b.canonicalSource)
    diff("knowledgeId", a.knowledgeId, b.knowledgeId)
    diff("knowledgeLevel", a.knowledgeLevel, b.knowledgeLevel)
    diff("costType", a.costType, b.costType)
    diff("costValue", a.costValue, b.costValue)
    diff("destinyCostEligible", a.destinyCostEligible, b.destinyCostEligible)
    diff("executionType", a.executionType, b.executionType)
    diff("rangeType", a.rangeType, b.rangeType)
    diff("targetArea", a.targetArea, b.targetArea)
    diff("durationType", a.durationType, b.durationType)
    diff("durationValue", a.durationValue, b.durationValue)
    diff("durationUnit", a.durationUnit, b.durationUnit)
    diff("resistance", a.resistance, b.resistance)
    diff("timeValue", a.timeValue, b.timeValue)
    diff("timeUnit", a.timeUnit, b.timeUnit)
    diff("grantsPermanentBonus", a.grantsPermanentBonus, b.grantsPermanentBonus)
    diff("modifiers", a.modifiers, b.modifiers)
    diff("active", a.active, b.active)
    diff("linkedItemId", a.linkedItemId, b.linkedItemId)
    diff("revision", a.revision, b.revision)
}

private fun patchPower(target: Power, source: Power, fields: Set<String>): Power = target.copy(
    id = fields.pick("id", target.id, source.id),
    name = fields.pick("name", target.name, source.name),
    origin = fields.pick("origin", target.origin, source.origin),
    cost = fields.pick("cost", target.cost, source.cost),
    action = fields.pick("action", target.action, source.action),
    range = fields.pick("range", target.range, source.range),
    duration = fields.pick("duration", target.duration, source.duration),
    limit = fields.pick("limit", target.limit, source.limit),
    effect = fields.pick("effect", target.effect, source.effect),
    category = fields.pick("category", target.category, source.category),
    prerequisites = fields.pick("prerequisites", target.prerequisites, source.prerequisites),
    activationCondition = fields.pick("activationCondition", target.activationCondition, source.activationCondition),
    enhancements = fields.pick("enhancements", target.enhancements, source.enhancements),
    deactivationCondition = fields.pick("deactivationCondition", target.deactivationCondition, source.deactivationCondition),
    ruleReference = fields.pick("ruleReference", target.ruleReference, source.ruleReference),
    sourceType = fields.pick("sourceType", target.sourceType, source.sourceType),
    sourceId = fields.pick("sourceId", target.sourceId, source.sourceId),
    catalogEntryId = fields.pick("catalogEntryId", target.catalogEntryId, source.catalogEntryId),
    catalogVersion = fields.pick("catalogVersion", target.catalogVersion, source.catalogVersion),
    favorite = fields.pick("favorite", target.favorite, source.favorite),
    available = fields.pick("available", target.available, source.available),
    canonicalSource = fields.pick("canonicalSource", target.canonicalSource, source.canonicalSource),
    knowledgeId = fields.pick("knowledgeId", target.knowledgeId, source.knowledgeId),
    knowledgeLevel = fields.pick("knowledgeLevel", target.knowledgeLevel, source.knowledgeLevel),
    costType = fields.pick("costType", target.costType, source.costType),
    costValue = fields.pick("costValue", target.costValue, source.costValue),
    destinyCostEligible = fields.pick("destinyCostEligible", target.destinyCostEligible, source.destinyCostEligible),
    executionType = fields.pick("executionType", target.executionType, source.executionType),
    rangeType = fields.pick("rangeType", target.rangeType, source.rangeType),
    targetArea = fields.pick("targetArea", target.targetArea, source.targetArea),
    durationType = fields.pick("durationType", target.durationType, source.durationType),
    durationValue = fields.pick("durationValue", target.durationValue, source.durationValue),
    durationUnit = fields.pick("durationUnit", target.durationUnit, source.durationUnit),
    resistance = fields.pick("resistance", target.resistance, source.resistance),
    timeValue = fields.pick("timeValue", target.timeValue, source.timeValue),
    timeUnit = fields.pick("timeUnit", target.timeUnit, source.timeUnit),
    grantsPermanentBonus = fields.pick("grantsPermanentBonus", target.grantsPermanentBonus, source.grantsPermanentBonus),
    modifiers = fields.pick("modifiers", target.modifiers, source.modifiers),
    active = fields.pick("active", target.active, source.active),
    linkedItemId = fields.pick("linkedItemId", target.linkedItemId, source.linkedItemId),
    revision = fields.pick("revision", target.revision, source.revision),
)

private fun changedMysticAbilityFields(a: MysticAbility, b: MysticAbility): Set<String> = buildSet {
    diff("id", a.id, b.id)
    diff("type", a.type, b.type)
    diff("name", a.name, b.name)
    diff("cost", a.cost, b.cost)
    diff("action", a.action, b.action)
    diff("range", a.range, b.range)
    diff("duration", a.duration, b.duration)
    diff("effect", a.effect, b.effect)
    diff("favorite", a.favorite, b.favorite)
    diff("available", a.available, b.available)
    diff("category", a.category, b.category)
    diff("source", a.source, b.source)
    diff("ruleReference", a.ruleReference, b.ruleReference)
    diff("catalogEntryId", a.catalogEntryId, b.catalogEntryId)
    diff("catalogVersion", a.catalogVersion, b.catalogVersion)
    diff("canonicalSource", a.canonicalSource, b.canonicalSource)
    diff("knowledgeId", a.knowledgeId, b.knowledgeId)
    diff("knowledgeLevel", a.knowledgeLevel, b.knowledgeLevel)
    diff("costType", a.costType, b.costType)
    diff("costValue", a.costValue, b.costValue)
    diff("executionType", a.executionType, b.executionType)
    diff("rangeType", a.rangeType, b.rangeType)
    diff("targetArea", a.targetArea, b.targetArea)
    diff("durationType", a.durationType, b.durationType)
    diff("durationValue", a.durationValue, b.durationValue)
    diff("durationUnit", a.durationUnit, b.durationUnit)
    diff("resistance", a.resistance, b.resistance)
    diff("timeValue", a.timeValue, b.timeValue)
    diff("timeUnit", a.timeUnit, b.timeUnit)
    diff("ashSource", a.ashSource, b.ashSource)
    diff("ashPurity", a.ashPurity, b.ashPurity)
    diff("linkedInventoryItemId", a.linkedInventoryItemId, b.linkedInventoryItemId)
    diff("inscriberId", a.inscriberId, b.inscriberId)
    diff("inscriberPower", a.inscriberPower, b.inscriberPower)
    diff("inscriberRunicKnowledge", a.inscriberRunicKnowledge, b.inscriberRunicKnowledge)
    diff("revision", a.revision, b.revision)
}

private fun patchMysticAbility(target: MysticAbility, source: MysticAbility, fields: Set<String>): MysticAbility = target.copy(
    id = fields.pick("id", target.id, source.id),
    type = fields.pick("type", target.type, source.type),
    name = fields.pick("name", target.name, source.name),
    cost = fields.pick("cost", target.cost, source.cost),
    action = fields.pick("action", target.action, source.action),
    range = fields.pick("range", target.range, source.range),
    duration = fields.pick("duration", target.duration, source.duration),
    effect = fields.pick("effect", target.effect, source.effect),
    favorite = fields.pick("favorite", target.favorite, source.favorite),
    available = fields.pick("available", target.available, source.available),
    category = fields.pick("category", target.category, source.category),
    source = fields.pick("source", target.source, source.source),
    ruleReference = fields.pick("ruleReference", target.ruleReference, source.ruleReference),
    catalogEntryId = fields.pick("catalogEntryId", target.catalogEntryId, source.catalogEntryId),
    catalogVersion = fields.pick("catalogVersion", target.catalogVersion, source.catalogVersion),
    canonicalSource = fields.pick("canonicalSource", target.canonicalSource, source.canonicalSource),
    knowledgeId = fields.pick("knowledgeId", target.knowledgeId, source.knowledgeId),
    knowledgeLevel = fields.pick("knowledgeLevel", target.knowledgeLevel, source.knowledgeLevel),
    costType = fields.pick("costType", target.costType, source.costType),
    costValue = fields.pick("costValue", target.costValue, source.costValue),
    executionType = fields.pick("executionType", target.executionType, source.executionType),
    rangeType = fields.pick("rangeType", target.rangeType, source.rangeType),
    targetArea = fields.pick("targetArea", target.targetArea, source.targetArea),
    durationType = fields.pick("durationType", target.durationType, source.durationType),
    durationValue = fields.pick("durationValue", target.durationValue, source.durationValue),
    durationUnit = fields.pick("durationUnit", target.durationUnit, source.durationUnit),
    resistance = fields.pick("resistance", target.resistance, source.resistance),
    timeValue = fields.pick("timeValue", target.timeValue, source.timeValue),
    timeUnit = fields.pick("timeUnit", target.timeUnit, source.timeUnit),
    ashSource = fields.pick("ashSource", target.ashSource, source.ashSource),
    ashPurity = fields.pick("ashPurity", target.ashPurity, source.ashPurity),
    linkedInventoryItemId = fields.pick("linkedInventoryItemId", target.linkedInventoryItemId, source.linkedInventoryItemId),
    inscriberId = fields.pick("inscriberId", target.inscriberId, source.inscriberId),
    inscriberPower = fields.pick("inscriberPower", target.inscriberPower, source.inscriberPower),
    inscriberRunicKnowledge = fields.pick("inscriberRunicKnowledge", target.inscriberRunicKnowledge, source.inscriberRunicKnowledge),
    revision = fields.pick("revision", target.revision, source.revision),
)

private fun changedPersonalNoteFields(a: PersonalNote, b: PersonalNote): Set<String> = buildSet {
    if (a.id != b.id) add("id")
    if (a.title != b.title) add("title")
    if (a.text != b.text) add("text")
}

private fun patchPersonalNote(target: PersonalNote, source: PersonalNote, fields: Set<String>): PersonalNote = target.copy(
    id = if ("id" in fields) source.id else target.id,
    title = if ("title" in fields) source.title else target.title,
    text = if ("text" in fields) source.text else target.text,
)

private fun changedAttributeValueFields(a: AttributeValue, b: AttributeValue): Set<String> = buildSet {
    if (a.name != b.name) add("name")
    if (a.acronym != b.acronym) add("acronym")
    if (a.value != b.value) add("value")
    if (a.modifier != b.modifier) add("modifier")
    addAll(elementChanges("skills", a.skills, b.skills, { it.name }, ::changedSkillFields))
}

private fun patchAttributeValue(target: AttributeValue, source: AttributeValue, fields: Set<String>, metadata: Map<String, Long>): AttributeValue = target.copy(
    name = if ("name" in fields) source.name else target.name,
    acronym = if ("acronym" in fields) source.acronym else target.acronym,
    value = if ("value" in fields) source.value else target.value,
    modifier = if ("modifier" in fields) source.modifier else target.modifier,
    skills = patchElements("skills", target.skills, source.skills, fields, metadata, { it.name }, ::patchSkill),
)

/** Legacy dirty records have no intent markers; prefer only their previously selected groups. */
fun pendingCharacterEditKeys(local: Character, remote: Character): Set<String> {
    val pending = local.pendingSyncKeys()
    if (pending.isNotEmpty() || !local.dirty) return pending
    if (needsLegacySyncReview(local, remote)) {
        throw DomainError.RevisionConflict("Há alterações locais de uma versão anterior. Sincronize e revise a ficha antes de executar esta ação.")
    }
    val conflict = CharacterSyncConflict(local, remote, remote.updatedAt)
    val localGroups = conflict.fields.mapTo(mutableSetOf()) { it.id } - automaticRemoteFieldIds(conflict)
    return characterEditKeys(remote, local).filterTo(mutableSetOf()) {
        val group = it.substringBefore('/')
        val selected = group in localGroups || group in setOf("powers", "mysticAbilities") && "abilities" in localGroups ||
            group == "conditions" && "conditionInstances" in localGroups
        selected && (it.count { c -> c == '/' } != 1 || local.containsSyncElement(it) || "@deleted/$it" in local.fieldUpdatedAt)
    }
}

private fun changedSkillFields(a: SkillValue, b: SkillValue): Set<String> = buildSet {
    if (a.value != b.value) add("value")
    if (a.modifier != b.modifier) add("modifier")
}

private fun patchSkill(target: SkillValue, source: SkillValue, fields: Set<String>): SkillValue = target.copy(
    value = if ("value" in fields) source.value else target.value,
    modifier = if ("modifier" in fields) source.modifier else target.modifier,
)

/**
 * Resolve pending edit keys against a committed remote sheet.
 * Independent fields and independent properties of the same list element are always preserved.
 * Same-field collisions use latest-timestamp LWW with ties favoring the committed remote value,
 * and remote element deletions (tombstones) are never resurrected by stale property edits.
 */
fun resolveConcurrentEditKeys(
    local: Character,
    remote: Character,
    keys: Set<String>,
): Set<String> {
    if (keys.isEmpty()) return emptySet()
    val baseRevision = local.fieldUpdatedAt[BASE_REVISION] ?: local.serverSyncRevision()
    val hasNewerRemoteRevision = remote.serverSyncRevision() > baseRevision
    val hasLegacyEdit = !hasNewerRemoteRevision && hasConcurrentLegacyEdit(local, remote)

    if (!hasNewerRemoteRevision && !hasLegacyEdit) return keys
    if (remote.fieldUpdatedAt[PROTOCOL_VERSION] != 1L || !hasNewerRemoteRevision) {
        return filterLegacyConcurrentKeys(local, remote, keys)
    }

    return keys.filterTo(mutableSetOf()) { key ->
        shouldKeepLocalEditKey(local, remote, key, baseRevision)
    }
}

private fun hasConcurrentLegacyEdit(local: Character, remote: Character): Boolean =
    remote.updatedAt > local.lastSyncedAt &&
        remote.lastEditedBy.isNotBlank() &&
        remote.lastEditedBy != local.lastEditedBy

private fun filterLegacyConcurrentKeys(
    local: Character,
    remote: Character,
    keys: Set<String>,
): Set<String> {
    val conflict = CharacterSyncConflict(local, remote, remote.updatedAt)
    val remoteWins = automaticRemoteFieldIds(conflict)
    return keys.filterNotTo(mutableSetOf()) { key -> syncGroupFor(key) in remoteWins }
}

private fun shouldKeepLocalEditKey(
    local: Character,
    remote: Character,
    key: String,
    baseRevision: Long,
): Boolean {
    if (!remote.isPathTouchedAfter(key, baseRevision)) return true
    if (remote.isPathDeletedAfter(key, baseRevision) && '/' in key) return false
    val group = syncGroupFor(key)
    val localPendingAt = local.fieldUpdatedAt["$PENDING_PREFIX$key"]?.takeIf { it > 1L }
    val localTime = localPendingAt ?: local.syncFieldTimestamp(group, local.updatedAt)
    val remoteTime = remote.syncFieldTimestamp(group, remote.updatedAt)
    return localTime > remoteTime
}

private fun syncGroupFor(key: String): String = when (val group = key.substringBefore('/')) {
    "powers", "mysticAbilities" -> "abilities"
    "conditions" -> "conditionInstances"
    else -> group
}

private fun ancestorSyncPaths(key: String): List<String> = buildList {
    var idx = key.indexOf('/')
    while (idx >= 0) {
        add(key.substring(0, idx))
        idx = key.indexOf('/', idx + 1)
    }
}

private fun Character.isPathDeletedAfter(key: String, baseRevision: Long): Boolean {
    if ((fieldUpdatedAt["$DELETED_PREFIX$key"] ?: 0L) > baseRevision) return true
    return ancestorSyncPaths(key).any { (fieldUpdatedAt["$DELETED_PREFIX$it"] ?: 0L) > baseRevision }
}

private fun Character.isPathTouchedAfter(key: String, baseRevision: Long): Boolean {
    val directlyTouched = (fieldUpdatedAt["@server/$key"] ?: 0L) > baseRevision ||
        (fieldUpdatedAt["$DELETED_PREFIX$key"] ?: 0L) > baseRevision
    if (directlyTouched) return true
    val ancestorTouched = ancestorSyncPaths(key).any {
        (fieldUpdatedAt["@server/$it"] ?: 0L) > baseRevision ||
            (fieldUpdatedAt["$DELETED_PREFIX$it"] ?: 0L) > baseRevision
    }
    if (ancestorTouched) return true
    val childServerPrefix = "@server/$key/"
    val childDeletedPrefix = "$DELETED_PREFIX$key/"
    return fieldUpdatedAt.any { (metaKey, rev) ->
        rev > baseRevision && (metaKey.startsWith(childServerPrefix) || metaKey.startsWith(childDeletedPrefix))
    }
}

private fun Character.syncFieldTimestamp(group: String, fallback: Long): Long {
    val lookup = if (group == "inventory" || group == "itemStates") listOf("inventory", "itemStates") else listOf(group)
    val hasGroupTimestamps = fieldUpdatedAt.keys.any { !it.startsWith("@") }
    return lookup.maxOf { id ->
        fieldUpdatedAt[id] ?: if (!hasGroupTimestamps) fallback else 0L
    }
}

/**
 * Splits targets into bounded batches matching Spark's Rules access budget
 * (at most 5 targets when any ITEM_FIELD is present, otherwise at most 7).
 */
fun chunkSparkTargets(
    targets: List<SparkTargetSpec>,
    maxTargets: Int = MAX_SPARK_TARGETS_PER_OPERATION,
): List<List<SparkTargetSpec>> {
    require(maxTargets in 1..MAX_SPARK_TARGETS_PER_OPERATION) {
        "Spark protocol allows 1..$MAX_SPARK_TARGETS_PER_OPERATION targets per operation."
    }
    if (targets.isEmpty()) return emptyList()
    val result = mutableListOf<List<SparkTargetSpec>>()
    var current = mutableListOf<SparkTargetSpec>()
    for (target in targets) {
        val candidate = current + target
        if (candidate.size > maxTargets || !isWithinSparkTransactionBudget(candidate)) {
            if (current.isNotEmpty()) {
                result += current.toList()
                current = mutableListOf()
            }
        }
        current += target
    }
    if (current.isNotEmpty()) result += current.toList()
    return result
}

/**
 * Transitions a recoverable [SheetIntentStatus.ACCESS_DENIED] or [SheetIntentStatus.DRAFT] intent
 * back to [SheetIntentStatus.PENDING] without silently altering its original [SheetIntent.baseRevision].
 */
fun SheetIntent.retryAsPending(now: Long = updatedAt): SheetIntent {
    require(status == SheetIntentStatus.ACCESS_DENIED || status == SheetIntentStatus.DRAFT) {
        "Somente rascunhos ou intenções sem acesso podem ser reenviados diretamente."
    }
    return copy(status = SheetIntentStatus.PENDING, error = "", updatedAt = now)
}
