package com.kinderman.sdo.data.local

import androidx.room.TypeConverter
import com.kinderman.sdo.domain.model.Ability
import com.kinderman.sdo.domain.model.AbilityCostType
import com.kinderman.sdo.domain.model.AbilityDuration
import com.kinderman.sdo.domain.model.AbilityExecution
import com.kinderman.sdo.domain.model.AbilityModifier
import com.kinderman.sdo.domain.model.AbilityModifierTarget
import com.kinderman.sdo.domain.model.AbilityRange
import com.kinderman.sdo.domain.model.AbilityResistance
import com.kinderman.sdo.domain.model.AbilitySource
import com.kinderman.sdo.domain.model.AbilityTimeUnit
import com.kinderman.sdo.domain.model.AshPurity
import com.kinderman.sdo.domain.model.BodyIntegrity
import com.kinderman.sdo.domain.model.BodyRegion
import com.kinderman.sdo.domain.model.CharacterFamiliar
import com.kinderman.sdo.domain.model.CharacterTransport
import com.kinderman.sdo.domain.model.ConditionEffect
import com.kinderman.sdo.domain.model.ConditionInstance
import com.kinderman.sdo.domain.model.EffectOperation
import com.kinderman.sdo.domain.model.EnhancementKind
import com.kinderman.sdo.domain.model.InstalledEnhancement
import com.kinderman.sdo.domain.model.InventoryItem
import com.kinderman.sdo.domain.model.ItemAcquisitionSource
import com.kinderman.sdo.domain.model.ItemCondition
import com.kinderman.sdo.domain.model.ItemCreationDraft
import com.kinderman.sdo.domain.model.ItemEffect
import com.kinderman.sdo.domain.model.ItemEffectCondition
import com.kinderman.sdo.domain.model.ItemEffectType
import com.kinderman.sdo.domain.model.ItemQuality
import com.kinderman.sdo.domain.model.ItemState
import com.kinderman.sdo.domain.model.KnowledgeMilestoneReward
import com.kinderman.sdo.domain.model.KnowledgeMilestoneRewardType
import com.kinderman.sdo.domain.model.Power
import com.kinderman.sdo.domain.model.PowerSourceType
import com.kinderman.sdo.domain.model.ResourceValue
import com.kinderman.sdo.domain.model.SpecialKnowledge
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private const val ROW = "\u001e"
private const val FIELD = "\u001f"
private const val NESTED = "\u0019"
private const val MODIFIER_ROW = "\u0018"
private const val MODIFIER_FIELD = "\u0017"
private const val MILESTONE_ROW = "\u0016"
private const val MILESTONE_FIELD = "\u0015"

private val CANONICAL_V4_PLUS = setOf("canonical-v4", "canonical-v5", "canonical-v6", "canonical-v7", "canonical-v8")
private val CANONICAL_V5_PLUS = setOf("canonical-v5", "canonical-v6", "canonical-v7", "canonical-v8")
private val CANONICAL_V7_PLUS = setOf("canonical-v7", "canonical-v8")
private val DRAFT_ALLOY_TAGS = setOf("alloy-v1", "enhancement-v1")

private fun String.parts() = split(FIELD)
private fun List<String>.row() = joinToString(FIELD)
private fun List<String>.nested() = joinToString(NESTED)
private fun String.toNestedList() = if (isBlank()) emptyList() else split(NESTED)

class CharacterConverters {
    private val canonicalJson = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    @TypeConverter fun canonicalAbilitiesToString(value: List<Ability>): String =
        canonicalJson.encodeToString(ListSerializer(Ability.serializer()), value)

    @TypeConverter fun stringToCanonicalAbilities(value: String): List<Ability> = value.takeIf(String::isNotBlank)
        ?.let { runCatching { canonicalJson.decodeFromString(ListSerializer(Ability.serializer()), it) }.getOrDefault(emptyList()) }
        .orEmpty()

    @TypeConverter fun canonicalConditionsToString(value: List<ConditionInstance>): String =
        canonicalJson.encodeToString(ListSerializer(ConditionInstance.serializer()), value)

    @TypeConverter fun stringToCanonicalConditions(value: String): List<ConditionInstance> = value.takeIf(String::isNotBlank)
        ?.let { runCatching { canonicalJson.decodeFromString(ListSerializer(ConditionInstance.serializer()), it) }.getOrDefault(emptyList()) }
        .orEmpty()

    fun canonicalItemsToString(value: List<ItemState>): String =
        canonicalJson.encodeToString(ListSerializer(ItemState.serializer()), value)

    fun stringToCanonicalItems(value: String): List<ItemState> = value.takeIf(String::isNotBlank)
        ?.let { runCatching { canonicalJson.decodeFromString(ListSerializer(ItemState.serializer()), it) }.getOrDefault(emptyList()) }
        .orEmpty()

    @TypeConverter fun itemCreationDraftToString(value: ItemCreationDraft?): String? = value?.let {
        listOf(
            it.step.toString(), it.category, it.baseId, it.materialId, it.quality.name,
            it.modificationIds.nested(), "", "0",
            "0", it.customName, it.manualPrice, it.commonName,
            it.commonEffect, it.commonLoad.toString(), it.commonQuantity.toString(),
            it.commonCategory, it.commonRegion, it.commonDurability.toString(), it.commonPg.toString(),
            it.commonPl.toString(), it.commonAgilityLimit?.toString().orEmpty(), it.commonAttack.toString(),
            it.commonDamage.toString(), it.commonRange.toString(), "",
            it.secondaryMaterialId, "enhancement-v1", it.enhancementIds.nested(), it.enhancementSlots.toString(),
        ).row()
    }

    @TypeConverter fun stringToItemCreationDraft(value: String?): ItemCreationDraft? =
        value?.takeIf(String::isNotBlank)?.parts()?.let(::decodeItemCreationDraft)

    @TypeConverter fun resourceToString(value: ResourceValue) =
        "${value.current}|${value.maximum}|${value.adjustment}"

    @TypeConverter fun stringToResource(value: String) = value.split('|').let {
        ResourceValue(
            current = it.intAt(0, 0),
            maximum = it.intAt(1, 0),
            adjustment = it.intAt(2, 0),
        )
    }

    @TypeConverter fun powersToString(value: List<Power>) = value.joinToString(ROW) {
        listOf(
            it.id, it.name, it.origin, it.cost, it.action, it.range, it.duration, it.limit, it.effect,
            it.category, it.prerequisites.nested(), it.activationCondition, it.enhancements,
            it.deactivationCondition, it.ruleReference, it.sourceType.name, it.sourceId,
            it.catalogEntryId, it.catalogVersion.toString(), it.favorite.toString(), it.available.toString(),
            "canonical-v2", it.canonicalSource.name, it.knowledgeId, it.knowledgeLevel?.toString().orEmpty(),
            it.costType.name, it.costValue.toString(), it.executionType.name, it.rangeType.name,
            it.targetArea, it.durationType.name, it.resistance.name, it.timeValue.toString(), it.timeUnit.name,
            it.grantsPermanentBonus.toString(),
            it.modifiers.joinToString(MODIFIER_ROW) { modifier ->
                listOf(modifier.id, modifier.targetType.name, modifier.targetId, modifier.value.toString()).joinToString(MODIFIER_FIELD)
            },
            it.active.toString(), it.linkedItemId, it.revision.toString(),
            it.durationValue.toString(), it.durationUnit.name,
        ).row()
    }

    @TypeConverter fun stringToPowers(value: String): List<Power> =
        if (value.isEmpty()) emptyList() else value.split(ROW).map { decodePowerRow(it.parts()) }

    @TypeConverter fun inventoryToString(value: List<InventoryItem>) = value.joinToString(ROW) { item ->
        listOf(
            item.id, item.state, item.name, item.load.toString(), item.durabilityCurrent.toString(), item.region,
            item.effect, item.pg.toString(), item.pl.toString(), item.category,
            item.agilityLimit?.toString().orEmpty(), item.quality.name,
            "", // reserved legacy slot; ItemBonus is no longer part of the domain model
            "canonical-v8", item.quantity.toString(), item.linkedAshId, item.ashPurity.name,
            item.acquisitionSource.name, item.heritageCost?.toString().orEmpty(), item.purchasePrice?.toString().orEmpty(),
            item.catalogEntryId, item.catalogVersion.toString(), item.acquiredAt.toString(), item.canonical.toString(),
            item.baseId, item.materialId, item.modificationIds.nested(), "",
            item.mechanicalEffects.joinToString(MODIFIER_ROW) { effect ->
                listOf(
                    effect.id,
                    effect.type.name,
                    effect.value.toString(),
                    effect.target,
                    effect.condition.name,
                    effect.description,
                    effect.resolvedTargetId,
                    effect.onConsume?.let { canonicalJson.encodeToString(EffectOperation.serializer(), it) }.orEmpty(),
                ).joinToString(MODIFIER_FIELD)
            },
            item.dataVersion.toString(), item.durabilityMax.toString(), item.itemCondition.name,
            item.backpackCapacity.toString(), "", "0", "0",
            item.secondaryMaterialId,
            item.installedEnhancements.joinToString(MODIFIER_ROW) { enhancement ->
                listOf(
                    enhancement.id,
                    enhancement.catalogEntryId,
                    enhancement.kind.name,
                    enhancement.durabilityCurrent.toString(),
                    enhancement.durabilityMax.toString(),
                    enhancement.chargesCurrent.toString(),
                    enhancement.chargesMax.toString(),
                ).joinToString(MODIFIER_FIELD)
            },
            item.enhancementSlots.toString(),
            item.enhancementChargesCurrent.toString(),
            item.enhancementChargesMax.toString(),
        ).row()
    }

    @TypeConverter fun stringToInventory(value: String): List<InventoryItem> =
        if (value.isEmpty()) emptyList() else value.split(ROW).map { decodeInventoryRow(it.parts(), canonicalJson) }

    @TypeConverter fun knowledgesToString(value: List<SpecialKnowledge>) = value.joinToString(ROW) {
        listOf(
            it.id, it.name, it.attribute, it.value.toString(), it.catalogEntryId, it.catalogVersion.toString(),
            it.category, it.description, it.prerequisites.nested(), it.mechanicalEffect, it.source,
            it.ruleReference, it.keywords.nested(), it.repeatable.toString(), it.adjustment.toString(),
            "canonical-v3", it.milestoneLevels.joinToString(","), it.specializationParentId,
            it.milestoneRewards.joinToString(MILESTONE_ROW) { reward ->
                listOf(reward.level.toString(), reward.type.name, reward.rewardCatalogId, reward.grantedEntityId)
                    .joinToString(MILESTONE_FIELD)
            },
            it.pendingMilestoneLevels.joinToString(","),
            it.pendingTargetLevel?.toString().orEmpty(),
        ).row()
    }

    @TypeConverter fun stringToKnowledges(value: String): List<SpecialKnowledge> =
        if (value.isEmpty()) emptyList() else value.split(ROW).map { decodeKnowledgeRow(it.parts()) }

    @TypeConverter fun bodyToString(value: List<BodyRegion>) = value.joinToString(ROW) {
        listOf(
            it.roll.toString(), it.name, it.failures.toString(), it.damage, it.implants, it.equipment,
            it.localProtection.toString(), it.generalProtection.toString(), it.equippedItemIds.joinToString(","),
            it.state.name, it.implantInstanceIds.joinToString(","), it.prosthesisInstanceId,
        ).row()
    }

    @TypeConverter fun stringToBody(value: String): List<BodyRegion> =
        if (value.isEmpty()) emptyList() else value.split(ROW).map { decodeBodyRegionRow(it.parts()) }

    @TypeConverter fun conditionsToString(value: List<ConditionEffect>) = value.joinToString(ROW) {
        listOf(it.id, it.name, it.intensity, it.duration, it.origin, it.summary).row()
    }

    @TypeConverter fun stringToConditions(value: String) =
        if (value.isEmpty()) emptyList() else value.split(ROW).map { row ->
            row.parts().let { p ->
                ConditionEffect(p[0], p.strAt(1), p.strAt(2), p.strAt(3), p.strAt(4), p.strAt(5))
            }
        }

    @TypeConverter fun transportsToString(value: List<CharacterTransport>): String =
        if (value.isEmpty()) "" else canonicalJson.encodeToString(ListSerializer(CharacterTransport.serializer()), value)

    @TypeConverter fun stringToTransports(value: String): List<CharacterTransport> =
        value.takeIf(String::isNotBlank)
            ?.let { runCatching { canonicalJson.decodeFromString(ListSerializer(CharacterTransport.serializer()), it) }.getOrDefault(emptyList()) }
            .orEmpty()

    @TypeConverter fun familiarsToString(value: List<CharacterFamiliar>): String =
        if (value.isEmpty()) "" else canonicalJson.encodeToString(ListSerializer(CharacterFamiliar.serializer()), value)

    @TypeConverter fun stringToFamiliars(value: String): List<CharacterFamiliar> =
        value.takeIf(String::isNotBlank)
            ?.let { runCatching { canonicalJson.decodeFromString(ListSerializer(CharacterFamiliar.serializer()), it) }.getOrDefault(emptyList()) }
            .orEmpty()
}

private fun decodeItemCreationDraft(fields: List<String>): ItemCreationDraft {
    val versionTag = fields.strAt(26)
    val isEnhancementV1 = versionTag == "enhancement-v1"
    val hasAlloyTag = versionTag in DRAFT_ALLOY_TAGS
    return ItemCreationDraft(
        step = decodeDraftStep(fields, hasAlloyTag),
        category = fields.getOrElse(1) { "Arma" },
        baseId = fields.strAt(2),
        materialId = fields.strAt(3),
        quality = fields.enumAt(4, ItemQuality.COMMON),
        modificationIds = fields.strAt(5).toNestedList(),
        enhancementIds = fields.flaggedStr(27, isEnhancementV1).toNestedList(),
        enhancementSlots = fields.flaggedInt(28, isEnhancementV1, 0),
        customName = fields.strAt(9),
        manualPrice = fields.strAt(10),
        commonName = fields.strAt(11),
        commonEffect = fields.strAt(12),
        commonLoad = fields.intAt(13, 0).coerceAtLeast(0),
        commonQuantity = fields.intAt(14, 1).coerceAtLeast(1),
        commonCategory = fields.getOrElse(15) { "Item" },
        commonRegion = fields.strAt(16),
        commonDurability = fields.intAt(17, 1).coerceAtLeast(1),
        commonPg = fields.intAt(18, 0),
        commonPl = fields.intAt(19, 0),
        commonAgilityLimit = fields.getOrNull(20)?.toIntOrNull(),
        commonAttack = fields.intAt(21, 0),
        commonDamage = fields.intAt(22, 0),
        commonRange = fields.intAt(23, 0).coerceAtLeast(0),
        secondaryMaterialId = fields.flaggedStr(25, hasAlloyTag),
    )
}

private fun decodeDraftStep(fields: List<String>, hasAlloyTag: Boolean): Int {
    val legacyStep = fields.intAt(0, 1)
    val adjusted = if (!hasAlloyTag && fields.getOrNull(1) != "Item" && legacyStep >= 3) legacyStep + 1 else legacyStep
    return adjusted.coerceIn(1, 7)
}

private fun decodePowerRow(p: List<String>): Power =
    if (p.size >= 9) decodeCanonicalPower(p) else decodeLegacyPower(p)

private fun decodeCanonicalPower(p: List<String>): Power {
    val versionTag = p.strAt(21)
    val isCanonical = versionTag.startsWith("canonical-")
    val isV2 = versionTag == "canonical-v2"
    val origin = p[2]
    return Power(
        id = p[0], name = p[1], origin = origin, cost = p[3], action = p[4],
        range = p[5], duration = p[6], limit = p[7], effect = p[8],
        category = p.strAt(9),
        prerequisites = p.strAt(10).toNestedList(),
        activationCondition = p.strAt(11),
        enhancements = p.strAt(12),
        deactivationCondition = p.strAt(13),
        ruleReference = p.strAt(14),
        sourceType = p.enumAt(15, inferLegacyPowerSource(origin)),
        sourceId = p.strAt(16),
        catalogEntryId = p.strAt(17),
        catalogVersion = p.intAt(18, 0),
        favorite = p.boolAt(19, false),
        available = p.boolAt(20, true),
        canonicalSource = p.enumAt(22, AbilitySource.NARRATIVE),
        knowledgeId = p.flaggedStr(23, isCanonical),
        knowledgeLevel = p.flaggedIntOrNull(24, isCanonical),
        costType = p.enumAt(25, legacyCostType(p[3])),
        costValue = p.flaggedIntOrNull(26, isCanonical) ?: legacyCostValue(p[3]),
        executionType = p.enumAt(27, legacyExecution(p[4])),
        rangeType = p.enumAt(28, legacyRange(p[5])),
        targetArea = p.flaggedStr(29, isCanonical),
        durationType = p.enumAt(30, legacyDuration(p[6])),
        durationValue = p.flaggedInt(39, isV2, 0),
        durationUnit = p.enumAt(40, AbilityTimeUnit.HOURS),
        resistance = p.enumAt(31, AbilityResistance.NONE),
        timeValue = p.flaggedInt(32, isCanonical, 0),
        timeUnit = p.enumAt(33, AbilityTimeUnit.MINUTES),
        grantsPermanentBonus = p.flaggedBool(34, isCanonical, false),
        modifiers = p.flaggedStr(35, isCanonical).toModifiers(),
        active = p.flaggedBool(36, isCanonical, false),
        linkedItemId = p.flaggedStr(37, isCanonical),
        revision = p.flaggedInt(38, isCanonical, 1),
    )
}

private fun decodeLegacyPower(p: List<String>): Power = Power(
    name = p.strAt(0),
    origin = p.strAt(1),
    cost = p.strAt(2),
    action = p.strAt(3),
    range = p.strAt(4),
    duration = p.strAt(5),
    limit = p.strAt(6),
    effect = p.strAt(7),
    sourceType = inferLegacyPowerSource(p.strAt(1)),
)

private fun decodeInventoryRow(p: List<String>, json: Json): InventoryItem {
    val tag = p.strAt(13)
    val isCanonical = tag.startsWith("canonical-")
    val isV8 = tag == "canonical-v8"
    val legacyDur = legacyDurability(p.strAt(4))
    val defaultCondition = if (legacyDur.second == 0) ItemCondition.SCRAP else ItemCondition.NORMAL
    return InventoryItem(
        id = p[0],
        state = p.getOrElse(1) { "M" },
        name = p.strAt(2),
        load = p.intAt(3, 0),
        durabilityCurrent = if (isCanonical) p.intAt(4, 0) else legacyDur.first,
        durabilityMax = if (isCanonical) p.intAt(30, 0) else legacyDur.second,
        region = p.strAt(5),
        effect = p.strAt(6),
        pg = p.intAt(7, 0),
        pl = p.intAt(8, 0),
        category = p.strAt(9),
        agilityLimit = p.getOrNull(10)?.toIntOrNull(),
        quality = decodeItemQuality(p.getOrElse(11) { "COMMON" }),
        quantity = p.flaggedInt(14, isCanonical, 0),
        linkedAshId = p.flaggedStr(15, isCanonical),
        ashPurity = p.enumAt(16, AshPurity.RAW),
        acquisitionSource = p.enumAt(17, ItemAcquisitionSource.NARRATIVE),
        heritageCost = p.flaggedIntOrNull(18, isCanonical),
        purchasePrice = p.flaggedIntOrNull(19, isCanonical),
        catalogEntryId = p.flaggedStr(20, isCanonical),
        catalogVersion = p.flaggedInt(21, isCanonical, 0),
        acquiredAt = p.flaggedLong(22, isCanonical, 0L),
        canonical = p.flaggedBool(23, isCanonical, false),
        baseId = p.flaggedStr(24, isCanonical),
        materialId = p.flaggedStr(25, isCanonical),
        modificationIds = p.flaggedStr(26, isCanonical).toNestedList(),
        mechanicalEffects = decodeMechanicalEffects(p.flaggedStr(28, isCanonical), json),
        secondaryMaterialId = p.flaggedStr(36, tag in CANONICAL_V7_PLUS),
        installedEnhancements = decodeInstalledEnhancements(p.flaggedStr(37, isV8)),
        enhancementSlots = p.flaggedInt(38, isV8, 0),
        enhancementChargesCurrent = p.flaggedInt(39, isV8, 0),
        enhancementChargesMax = p.flaggedInt(40, isV8, 0),
        dataVersion = p.flaggedInt(29, tag in CANONICAL_V4_PLUS, 0),
        itemCondition = p.enumAt(31, defaultCondition),
        backpackCapacity = p.flaggedInt(32, tag in CANONICAL_V5_PLUS, 0),
    )
}

private fun decodeItemQuality(raw: String): ItemQuality =
    runCatching { ItemQuality.valueOf(raw) }
        .getOrElse { ItemQuality.entries.firstOrNull { it.label.equals(raw, true) } ?: ItemQuality.COMMON }

private fun decodeMechanicalEffects(raw: String, json: Json): List<ItemEffect> =
    raw.split(MODIFIER_ROW).filter(String::isNotBlank).map { encoded ->
        val fields = encoded.split(MODIFIER_FIELD)
        ItemEffect(
            id = fields.strAt(0),
            type = fields.enumAt(1, ItemEffectType.DURABILITY),
            value = fields.intAt(2, 0),
            target = fields.strAt(3),
            condition = fields.enumAt(4, ItemEffectCondition.WIELDED),
            description = fields.strAt(5),
            resolvedTargetId = fields.strAt(6),
            onConsume = fields.getOrNull(7)?.takeIf(String::isNotBlank)?.let {
                json.decodeFromString(EffectOperation.serializer(), it)
            },
        )
    }

private fun decodeInstalledEnhancements(raw: String): List<InstalledEnhancement> =
    raw.split(MODIFIER_ROW).filter(String::isNotBlank).map { encoded ->
        val fields = encoded.split(MODIFIER_FIELD)
        InstalledEnhancement(
            id = fields.strAt(0),
            catalogEntryId = fields.strAt(1),
            kind = fields.enumAt(2, EnhancementKind.GEM),
            durabilityCurrent = fields.intAt(3, 1),
            durabilityMax = fields.intAt(4, 1),
            chargesCurrent = fields.intAt(5, 0),
            chargesMax = fields.intAt(6, 0),
        )
    }

private fun decodeKnowledgeRow(p: List<String>): SpecialKnowledge {
    val tag = p.strAt(15)
    val isCanonical = tag.startsWith("canonical-")
    val isV3 = tag == "canonical-v3"
    return SpecialKnowledge(
        id = p.strAt(0), name = p.strAt(1), attribute = p.strAt(2), value = p.intAt(3, 0),
        catalogEntryId = p.strAt(4), catalogVersion = p.intAt(5, 0), category = p.strAt(6),
        description = p.strAt(7), prerequisites = p.strAt(8).toNestedList(),
        mechanicalEffect = p.strAt(9), source = p.strAt(10), ruleReference = p.strAt(11),
        keywords = p.strAt(12).toNestedList(), repeatable = p.boolAt(13, false),
        adjustment = p.intAt(14, 0),
        milestoneLevels = p.flaggedStr(16, isCanonical).split(',').mapNotNull(String::toIntOrNull),
        specializationParentId = p.flaggedStr(17, isCanonical),
        milestoneRewards = decodeMilestoneRewards(p.flaggedStr(18, tag == "canonical-v2" || isV3)),
        pendingMilestoneLevels = p.flaggedStr(19, isV3).split(',').mapNotNull(String::toIntOrNull),
        pendingTargetLevel = p.flaggedIntOrNull(20, isV3),
    )
}

private fun decodeMilestoneRewards(raw: String): List<KnowledgeMilestoneReward> =
    raw.split(MILESTONE_ROW).filter(String::isNotBlank).map { encoded ->
        val fields = encoded.split(MILESTONE_FIELD)
        KnowledgeMilestoneReward(
            level = fields.intAt(0, 3),
            type = fields.enumAt(1, KnowledgeMilestoneRewardType.POWER),
            rewardCatalogId = fields.strAt(2),
            grantedEntityId = fields.strAt(3),
        )
    }

private fun decodeBodyRegionRow(p: List<String>): BodyRegion = BodyRegion(
    p.intAt(0, 0),
    p.strAt(1),
    p.intAt(2, 0),
    p.strAt(3),
    p.strAt(4),
    p.strAt(5),
    p.intAt(6, 0),
    p.intAt(7, 0),
    p.strAt(8).split(',').filter(String::isNotBlank),
    p.enumAt(9, BodyIntegrity.Intact),
    p.strAt(10).split(',').filter(String::isNotBlank),
    p.strAt(11),
)

private fun legacyDurability(value: String): Pair<Int, Int> {
    val parts = value.split('/')
    val maximum = parts.getOrNull(1)?.toIntOrNull() ?: parts.firstOrNull()?.toIntOrNull() ?: 0
    val current = parts.firstOrNull()?.toIntOrNull()?.coerceIn(0, maximum) ?: maximum
    return current to maximum
}

private fun List<String>.strAt(index: Int): String = getOrElse(index) { "" }
private fun List<String>.intAt(index: Int, default: Int): Int = getOrNull(index)?.toIntOrNull() ?: default
private fun List<String>.boolAt(index: Int, default: Boolean): Boolean = getOrNull(index)?.toBooleanStrictOrNull() ?: default
private fun List<String>.flaggedStr(index: Int, enabled: Boolean): String = if (enabled) strAt(index) else ""
private fun List<String>.flaggedInt(index: Int, enabled: Boolean, default: Int): Int = if (enabled) intAt(index, default) else default
private fun List<String>.flaggedIntOrNull(index: Int, enabled: Boolean): Int? = if (enabled) getOrNull(index)?.toIntOrNull() else null
private fun List<String>.flaggedLong(index: Int, enabled: Boolean, default: Long): Long = if (enabled) getOrNull(index)?.toLongOrNull() ?: default else default
private fun List<String>.flaggedBool(index: Int, enabled: Boolean, default: Boolean): Boolean = if (enabled) boolAt(index, default) else default

private fun inferLegacyPowerSource(origin: String): PowerSourceType = when {
    origin.startsWith("Caminho", ignoreCase = true) -> PowerSourceType.PATH
    origin.startsWith("Raça", ignoreCase = true) || origin.startsWith("Sub-raça", ignoreCase = true) -> PowerSourceType.RACE
    else -> PowerSourceType.MANUAL
}

private inline fun <reified T : Enum<T>> List<String>.enumAt(index: Int, fallback: T): T =
    runCatching { enumValueOf<T>(getOrElse(index) { "" }) }.getOrDefault(fallback)

private fun String?.toModifiers(): List<AbilityModifier> = this.orEmpty().split(MODIFIER_ROW).filter(String::isNotBlank).map { encoded ->
    val values = encoded.split(MODIFIER_FIELD)
    AbilityModifier(
        id = values.strAt(0),
        targetType = values.enumAt(1, AbilityModifierTarget.ATTRIBUTE),
        targetId = values.strAt(2),
        value = values.intAt(3, 0),
    )
}

private fun legacyCostType(cost: String): AbilityCostType = when {
    cost.contains("arcano", true) || cost.contains("PM", true) -> AbilityCostType.ARCANE
    cost.contains("energia", true) || cost.contains("PE", true) -> AbilityCostType.ENERGY
    cost.contains("destino", true) -> AbilityCostType.DESTINY
    cost.contains("sanidade", true) || cost.contains("PS", true) -> AbilityCostType.SANITY
    cost.contains("vida", true) || cost.contains("PV", true) || cost.contains("HP", true) -> AbilityCostType.LIFE
    else -> AbilityCostType.NONE
}

private fun legacyCostValue(cost: String): Int = Regex("\\d+").find(cost)?.value?.toIntOrNull() ?: 0

private fun legacyExecution(action: String): AbilityExecution = when {
    action.contains("reação", true) -> AbilityExecution.REACTION
    action.contains("turno", true) -> AbilityExecution.TURN
    action.contains("livre", true) -> AbilityExecution.FREE
    action.contains("passiv", true) -> AbilityExecution.PASSIVE
    action.contains("minuto", true) || action.contains("hora", true) || action.contains("dia", true) -> AbilityExecution.TIME
    else -> AbilityExecution.ACTION
}

private fun legacyRange(range: String): AbilityRange = when {
    range.contains("indefin", true) -> AbilityRange.INDEFINITE
    range.contains("pessoal", true) || range.contains("toque", true) -> AbilityRange.PERSONAL
    Regex("(?:9|[1-8])\\s*m", RegexOption.IGNORE_CASE).containsMatchIn(range) -> AbilityRange.SHORT
    Regex("(?:[12]\\d|30)\\s*m", RegexOption.IGNORE_CASE).containsMatchIn(range) -> AbilityRange.MEDIUM
    else -> AbilityRange.LONG
}

private fun legacyDuration(duration: String): AbilityDuration = when {
    duration.contains("turno", true) -> AbilityDuration.TURNS
    duration.contains("cena", true) -> AbilityDuration.SCENE
    duration.contains("sessão", true) -> AbilityDuration.SESSION
    duration.contains("instant", true) -> AbilityDuration.INSTANT
    else -> AbilityDuration.TIME
}
