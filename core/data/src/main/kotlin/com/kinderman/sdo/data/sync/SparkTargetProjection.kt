package com.kinderman.sdo.data.sync

import com.google.gson.reflect.TypeToken
import com.kinderman.sdo.data.local.CharacterRecord
import com.kinderman.sdo.data.local.toDomain
import com.kinderman.sdo.data.local.toRecord
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCost
import com.kinderman.sdo.domain.model.AbilityKind
import com.kinderman.sdo.domain.model.Character
import com.kinderman.sdo.domain.model.CharacterCreationStatus
import com.kinderman.sdo.domain.model.ConditionEffect
import com.kinderman.sdo.domain.model.ConditionInstance
import com.kinderman.sdo.domain.model.MechanicalEffect
import com.kinderman.sdo.domain.model.ItemState
import com.kinderman.sdo.domain.model.Duration
import com.kinderman.sdo.domain.model.Execution
import com.kinderman.sdo.domain.model.ProgressionRecord
import com.kinderman.sdo.domain.model.RangeSpec
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.model.SparkTargetSpec
import com.kinderman.sdo.domain.model.SpecialKnowledge
import com.kinderman.sdo.domain.model.TargetKind
import com.kinderman.sdo.domain.model.TargetOp
import com.kinderman.sdo.domain.model.decodeWireElementId
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

private val RESOURCE_FIELD_KEYS = setOf(
    "life", "sanity", "arcane", "energy", "destiny", "exhaustion", "corruption",
)

internal fun applyExtendedTargetProjection(
    character: Character,
    target: SparkTargetSpec,
    absoluteForDelta: Boolean = true,
): Character {
    if (target.op == TargetOp.DELTA && !absoluteForDelta) return character
    return when (target.kind) {
        TargetKind.FIELD -> applyFieldTargetProjection(character, target)
        TargetKind.ITEM -> if (target.op == TargetOp.TOMBSTONE) {
            applyItemTombstoneProjection(character, target.itemId)
        } else {
            character
        }
        TargetKind.ITEM_FIELD -> applyItemFieldProjection(character, target)
        else -> character
    }
}

private fun applyFieldTargetProjection(character: Character, target: SparkTargetSpec): Character {
    val plain = jsonToPlainValue(target.valueJson.orEmpty())
    return applyCreationOrBonusField(character, target.key, plain)
        ?: applyPayloadField(character, target.key, plain)
        ?: applyCollectionOrMoneyField(character, target, plain)
        ?: applyResourceField(character, target.key, plain)
        ?: character
}

private fun applyCreationOrBonusField(character: Character, key: String, plain: Any?): Character? = when (key) {
    "creationStatus" -> character.copy(
        creationStatus = runCatching {
            CharacterCreationStatus.valueOf(plain?.toString().orEmpty())
        }.getOrDefault(character.creationStatus),
    )
    "creationRulesVersion" -> character.copy(creationRulesVersion = intOrDefault(plain, character.creationRulesVersion))
    "creationCompletedAt" -> character.copy(creationCompletedAt = asLong(plain))
    "progressionLifeBonus" -> character.copy(progressionLifeBonus = intOrDefault(plain, character.progressionLifeBonus))
    "progressionSanityBonus" -> character.copy(progressionSanityBonus = intOrDefault(plain, character.progressionSanityBonus))
    "progressionArcaneBonus" -> character.copy(progressionArcaneBonus = intOrDefault(plain, character.progressionArcaneBonus))
    "progressionEnergyBonus" -> character.copy(progressionEnergyBonus = intOrDefault(plain, character.progressionEnergyBonus))
    else -> null
}

private fun applyPayloadField(character: Character, key: String, plain: Any?): Character? {
    val payload = plain?.toString().orEmpty()
    return when (key) {
        "canonicalBodyPayload" -> {
            val rec = character.toRecord().copy(canonicalBodyPayload = payload).toDomain()
            character.copy(bodyState = rec.bodyState, bodyRegions = rec.bodyRegions, organs = rec.organs)
        }
        "activeModifiersPayload" -> {
            val rec = character.toRecord().copy(activeModifiersPayload = payload).toDomain()
            character.copy(activeModifiers = rec.activeModifiers)
        }
        "scopedItemCatalogPayload" -> {
            val rec = character.toRecord().copy(scopedItemCatalogPayload = payload).toDomain()
            character.copy(customItemCatalog = rec.customItemCatalog)
        }
        "canonicalProgressionPayload" -> {
            val rec = character.toRecord().copy(canonicalProgressionPayload = payload).toDomain()
            character.copy(progression = rec.progression)
        }
        "migrationReviewPayload" -> {
            val rec = character.toRecord().copy(migrationReviewPayload = payload).toDomain()
            character.copy(migrationReviews = rec.migrationReviews)
        }
        "unrecognizedFieldsPayload" -> character.copy(unrecognizedFieldsJson = payload)
        "achievementsPayload" -> {
            val rec = character.toRecord().copy(achievementsPayload = payload).toDomain()
            character.copy(achievements = rec.achievements)
        }
        "itemCreationDraft" -> character.copy(itemCreationDraft = sharedConverters.stringToItemCreationDraft(payload))
        else -> null
    }
}

private fun applyCollectionOrMoneyField(character: Character, target: SparkTargetSpec, plain: Any?): Character? =
    when (target.key) {
        "learnedKnowledges" -> character.copy(learnedKnowledges = decodeListViaGson<SpecialKnowledge>(plain))
        "transports" -> character.copy(transports = sharedConverters.stringToTransports(plain?.toString().orEmpty()))
        "familiars" -> character.copy(familiars = sharedConverters.stringToFamiliars(plain?.toString().orEmpty()))
        "arcaneKnowledges" -> character.copy(arcaneKnowledges = decodeListViaGson<SpecialKnowledge>(plain))
        "battleTechniques" -> character.copy(battleTechniques = decodeListViaGson<SpecialKnowledge>(plain))
        "progressionHistory" -> character.copy(progressionHistory = decodeListViaGson<ProgressionRecord>(plain))
        "money" -> if (target.op == TargetOp.DELTA && target.valueJson == null) {
            character
        } else {
            character.copy(money = intOrDefault(plain, character.money))
        }
        else -> null
    }

private fun applyResourceField(character: Character, key: String, plain: Any?): Character? {
    if (key !in RESOURCE_FIELD_KEYS) return null
    val map = plain as? Map<*, *> ?: return character
    val res = ResourceValue(
        current = intOrDefault(map["current"], 0),
        maximum = intOrDefault(map["maximum"], 0),
        adjustment = intOrDefault(map["adjustment"], 0),
    )
    return when (key) {
        "life" -> character.copy(life = res)
        "sanity" -> character.copy(sanity = res)
        "arcane" -> character.copy(arcane = res)
        "energy" -> character.copy(energy = res)
        "destiny" -> character.copy(destiny = res)
        "exhaustion" -> character.copy(exhaustion = res)
        "corruption" -> character.copy(corruption = res)
        else -> character
    }
}

private fun applyItemTombstoneProjection(character: Character, itemId: String): Character = when {
    itemId.startsWith("abil_") -> {
        val id = decodeWireElementId("abil", itemId)
        character.copy(abilities = character.abilities.filterNot { it.id == id })
    }
    itemId.startsWith("cond_") -> {
        val id = decodeWireElementId("cond", itemId)
        character.copy(
            conditionInstances = character.conditionInstances.filterNot { it.instanceId.value == id },
            conditions = character.conditions.filterNot { it.id == id },
        )
    }
    itemId.startsWith("lcond_") -> {
        val id = decodeWireElementId("lcond", itemId)
        character.copy(conditions = character.conditions.filterNot { it.id == id })
    }
    itemId.startsWith("istate_") -> {
        val id = decodeWireElementId("istate", itemId)
        character.copy(itemStates = character.itemStates.filterNot { it.id.value == id })
    }
    else -> character
}

private fun applyItemFieldProjection(character: Character, target: SparkTargetSpec): Character {
    val plain = jsonToPlainValue(target.valueJson.orEmpty())
    return when {
        isInventoryQuantityDelta(target) -> applyInventoryQuantityDelta(character, target.itemId, plain)
        target.itemId.startsWith("cond_") -> applyCanonicalConditionField(character, target, plain)
        target.itemId.startsWith("lcond_") -> applyLegacyConditionField(character, target, plain)
        target.itemId.startsWith("abil_") -> applyAbilityField(character, target, plain)
        else -> character
    }
}

private fun isInventoryQuantityDelta(target: SparkTargetSpec): Boolean {
    if (target.op != TargetOp.DELTA || target.valueJson == null) return false
    return target.itemId.startsWith("inv_") && target.key == "quantity"
}

private fun applyInventoryQuantityDelta(character: Character, itemId: String, plain: Any?): Character {
    val invId = decodeWireElementId("inv", itemId)
    val newQty = asInt(plain) ?: return character
    return character.copy(
        inventory = character.inventory.map { item ->
            if (item.id == invId) item.copy(quantity = newQty) else item
        },
    )
}

private fun applyCanonicalConditionField(character: Character, target: SparkTargetSpec, plain: Any?): Character =
    when (target.key) {
        "summary" -> applyConditionSummaryField(character, target.itemId, plain)
        "payload" -> applyConditionPayloadField(character, plain)
        else -> character
    }

private fun applyConditionSummaryField(character: Character, itemId: String, plain: Any?): Character {
    val id = decodeWireElementId("cond", itemId)
    val nextSummary = plain?.toString().orEmpty()
    val exists = character.conditions.any { it.id == id }
    val updatedConditions = if (exists) {
        character.conditions.map { if (it.id == id) it.copy(summary = nextSummary) else it }
    } else {
        val base = character.conditionInstances.firstOrNull { it.instanceId.value == id }
            ?.let(::canonicalConditionToLegacyEffect)
            ?: ConditionEffect(id = id)
        character.conditions + base.copy(summary = nextSummary)
    }
    return character.copy(conditions = updatedConditions)
}

private fun applyConditionPayloadField(character: Character, plain: Any?): Character {
    val instance = runCatching {
        sharedJson.decodeFromString(ConditionInstance.serializer(), sharedPlainGson.toJson(plain))
    }.getOrNull() ?: return character
    val existing = character.conditionInstances.any { it.instanceId == instance.instanceId }
    val nextInstances = if (existing) {
        character.conditionInstances.map { if (it.instanceId == instance.instanceId) instance else it }
    } else {
        character.conditionInstances + instance
    }
    val summaries = character.conditions.associate { it.id to it.summary }
    val syncedLegacy = nextInstances.map { inst ->
        val canonicalEffect = canonicalConditionToLegacyEffect(inst) ?: ConditionEffect(id = inst.instanceId.value)
        val existingSummary = summaries[inst.instanceId.value]
        if (!existingSummary.isNullOrBlank()) canonicalEffect.copy(summary = existingSummary) else canonicalEffect
    }
    return character.copy(conditionInstances = nextInstances, conditions = syncedLegacy)
}

private fun canonicalConditionToLegacyEffect(instance: ConditionInstance): ConditionEffect? =
    CharacterRecord(
        canonicalConditionsPayload = sharedConverters.canonicalConditionsToString(listOf(instance)),
    ).toDomain().conditions.firstOrNull()

private fun applyLegacyConditionField(character: Character, target: SparkTargetSpec, plain: Any?): Character {
    val id = decodeWireElementId("lcond", target.itemId)
    val existing = character.conditions.firstOrNull { it.id == id } ?: ConditionEffect(id = id)
    val text = plain?.toString().orEmpty()
    val updated = when (target.key) {
        "name" -> existing.copy(name = text)
        "intensity" -> existing.copy(intensity = text)
        "duration" -> existing.copy(duration = text)
        "summary" -> existing.copy(summary = text)
        "origin" -> existing.copy(origin = text)
        else -> existing
    }
    val exists = character.conditions.any { it.id == id }
    return character.copy(
        conditions = if (exists) {
            character.conditions.map { if (it.id == id) updated else it }
        } else {
            character.conditions + updated
        },
    )
}

private fun applyAbilityField(character: Character, target: SparkTargetSpec, plain: Any?): Character {
    val id = decodeWireElementId("abil", target.itemId)
    val existing = character.abilities.firstOrNull { it.id == id }
        ?: Ability(
            id = id,
            name = "Nova habilidade",
            kind = AbilityKind.POWER,
            cost = AbilityCost.PowerCost(0),
        )
    val updated = updateAbilityFieldValue(existing, target.key, plain) ?: return character
    val exists = character.abilities.any { it.id == id }
    return character.copy(
        abilities = if (exists) {
            character.abilities.map { if (it.id == id) updated else it }
        } else {
            character.abilities + updated
        },
    )
}

private val abilityFieldUpdaters: Map<String, (Ability, Any?) -> Ability?> = mapOf(
    "name" to { e, p -> p?.toString()?.takeIf { it.isNotBlank() }?.let { e.copy(name = it) } ?: e },
    "effect" to { e, p -> e.copy(effect = p?.toString().orEmpty()) },
    "favorite" to { e, p -> e.copy(favorite = p as? Boolean ?: e.favorite) },
    "available" to { e, p -> e.copy(available = p as? Boolean ?: e.available) },
    "cost" to { e, p -> decodeAbilityPart(p, AbilityCost.serializer(), e) { e.copy(cost = it) } },
    "action" to { e, p -> decodeAbilityPart(p, Execution.serializer(), e) { e.copy(execution = it) } },
    "range" to { e, p -> decodeAbilityPart(p, RangeSpec.serializer(), e) { e.copy(range = it) } },
    "duration" to ::updateAbilityDuration,
    "meta" to ::updateAbilityFromMeta,
    "modifiers" to { e, p ->
        if (p == null) e.copy(mechanicalEffect = null)
        else decodeAbilityPart(p, MechanicalEffect.serializer(), e) { e.copy(mechanicalEffect = it) }
    },
)

private fun updateAbilityFieldValue(existing: Ability, key: String, plain: Any?): Ability? =
    abilityFieldUpdaters[key]?.invoke(existing, plain) ?: existing

private fun <T> decodeAbilityPart(
    plain: Any?,
    serializer: KSerializer<T>,
    fallback: Ability,
    apply: (T) -> Ability,
): Ability = runCatching {
    sharedJson.decodeFromString(serializer, sharedPlainGson.toJson(plain))
}.getOrNull()?.let(apply) ?: fallback

private fun updateAbilityDuration(existing: Ability, plain: Any?): Ability {
    if (plain == null) return existing.copy(duration = null)
    return decodeAbilityPart(plain, Duration.serializer(), existing) { existing.copy(duration = it) }
}

// Creation packs the full ability into meta. Later metadata patches omit dedicated fields.
private fun updateAbilityFromMeta(existing: Ability, plain: Any?): Ability? {
    if (plain !is Map<*, *>) return null
    val base = sharedJson.encodeToJsonElement(Ability.serializer(), existing).jsonObject
    val patch = sharedJson.parseToJsonElement(SparkWireCodec.gson.toJson(plain)).jsonObject
    val merged = JsonObject(base + patch + ("id" to JsonPrimitive(existing.id)))
    return runCatching { sharedJson.decodeFromJsonElement(Ability.serializer(), merged) }.getOrNull()
}

private fun intOrDefault(plain: Any?, fallback: Int): Int = asInt(plain) ?: fallback

private inline fun <reified T> decodeListViaGson(plain: Any?): List<T> {
    val list = plain as? List<*> ?: return emptyList()
    val type = TypeToken.getParameterized(List::class.java, T::class.java).type
    return runCatching {
        sharedPlainGson.fromJson<List<T>>(sharedPlainGson.toJson(list), type)
    }.getOrDefault(emptyList())
}

// New item states require both definition and scope. Decode them together, just as a pull does.
internal fun projectItemStates(character: Character, targets: List<SparkTargetSpec>): Character {
    val changes = targets.filter { it.kind == TargetKind.ITEM_FIELD && it.itemId.startsWith("istate_") }
    if (changes.isEmpty()) return character
    val states = character.itemStates.associateByTo(linkedMapOf()) { it.id.value }
    changes.groupBy(SparkTargetSpec::itemId).forEach { (wireId, edits) ->
        val id = decodeWireElementId("istate", wireId)
        val fields = linkedMapOf<String, Map<String, Any?>>()
        states[id]?.let { current ->
            val encoded = sharedJson.encodeToString(ItemState.serializer(), current)
            SparkWireCodec.asMap(jsonToPlainValue(encoded)).forEach { (key, value) ->
                fields[key] = mapOf("value" to value)
            }
        }
        edits.forEach { fields[it.key] = mapOf("value" to jsonToPlainValue(it.valueJson)) }
        if ("definition" in fields && "scope" in fields) {
            states[id] = decodeItemState(wireId, SparkItemBundle(emptyMap(), fields))
        }
    }
    return character.copy(itemStates = states.values.toList())
}
